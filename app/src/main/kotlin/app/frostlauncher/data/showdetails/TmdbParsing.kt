package app.frostlauncher.data.showdetails

import app.frostlauncher.data.watchnext.ShowArtUrls
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reading TMDB API v3 responses (developer.themoviedb.org). Pure, so it can be tested with
 * sample responses.
 */
internal object TmdbParsing {

    /**
     * A show or movie found on TMDB.
     *
     * @param isCertain false when others share its name and nothing told them apart: good enough
     *   for a summary, but its pictures could be another show's.
     */
    data class Match(val id: Long, val isMovie: Boolean, val isCertain: Boolean = true)

    /** A search result with the name asked for. */
    data class Named(val id: Long, val year: Int?)

    /**
     * The show or movie behind an IMDb id, from `/3/find/{id}?external_source=imdb_id`. An
     * episode's IMDb id resolves to its show.
     */
    fun findResult(json: JSONObject): Match? {
        json.optJSONArray("tv_results")?.firstObject()?.optLong("id")?.takeIf { it > 0 }
            ?.let { return Match(it, isMovie = false) }
        json.optJSONArray("movie_results")?.firstObject()?.optLong("id")?.takeIf { it > 0 }
            ?.let { return Match(it, isMovie = true) }
        json.optJSONArray("tv_episode_results")?.firstObject()?.optLong("show_id")
            ?.takeIf { it > 0 }?.let { return Match(it, isMovie = false) }
        return null
    }

    /**
     * The results of `/3/search/tv` or `/3/search/movie` whose name is [name], the most popular
     * first. Only an exact match (ignoring case and punctuation) counts.
     */
    fun searchResults(json: JSONObject, name: String, isMovie: Boolean): List<Named> {
        val results = json.optJSONArray("results") ?: return emptyList()
        val nameKeys =
            if (isMovie) listOf("title", "original_title") else listOf("name", "original_name")
        return results.objects()
            .filter { result -> nameKeys.any { key -> sameName(result.optString(key), name) } }
            .sortedByDescending { it.optDouble("popularity", 0.0) }
            .mapNotNull { result ->
                val date = result.text(if (isMovie) "release_date" else "first_air_date")
                result.optLong("id").takeIf { it > 0 }?.let { Named(it, date?.let(::yearOf)) }
            }
    }

    /**
     * Whether a show from `/3/tv/{id}` was made for the network behind the app [publisher], a
     * package name: a network called "ABC1" and `com.abcplayer.tv`, say.
     */
    fun isOnNetworkOf(show: JSONObject, publisher: String): Boolean =
        show.names("networks").any { network ->
            // An acronym alone, without a channel number; or the whole name.
            val acronym = network.split(' ').first().trimEnd { it.isDigit() }
                .takeIf { word -> word.all { it.isUpperCase() } }
            listOfNotNull(acronym, network.filter { it.isLetterOrDigit() })
                .filter { it.length >= MIN_NETWORK_NAME }
                .any { name -> publisher.split('.').any { it.startsWith(name, ignoreCase = true) } }
        }

    /**
     * A show from `/3/tv/{id}?append_to_response=content_ratings,aggregate_credits`, with
     * [country]'s age rating (or the US one when it has none).
     */
    fun show(json: JSONObject, country: String): ShowDetails {
        val overview = json.text("overview")
        val ratings = json.optJSONObject("content_ratings")?.optJSONArray("results")
        return ShowDetails(
            summary = overview,
            genres = json.names("genres"),
            year = json.text("first_air_date")?.let(::yearOf),
            rating = ratings?.let { ratingFor(it, country) { entry -> entry.text("rating") } },
            runtimeMinutes = json.optJSONArray("episode_run_time")?.let { runs ->
                (0 until runs.length()).map(runs::optInt).firstOrNull { it > 0 }
            },
            cast = json.optJSONObject("aggregate_credits")?.let(::leadCast).orEmpty(),
            sources = setOf(DetailsSource.Tmdb),
        )
    }

    /** An episode from `/3/tv/{id}/season/{s}/episode/{e}`: its own summary and running time. */
    fun episode(json: JSONObject): ShowDetails = ShowDetails(
        summary = json.text("overview"),
        runtimeMinutes = json.optInt("runtime").takeIf { it > 0 },
        sources = setOf(DetailsSource.Tmdb),
    )

    /** A movie from `/3/movie/{id}?append_to_response=release_dates,credits`. */
    fun movie(json: JSONObject, country: String): ShowDetails {
        val releases = json.optJSONObject("release_dates")?.optJSONArray("results")
        return ShowDetails(
            summary = json.text("overview"),
            genres = json.names("genres"),
            year = json.text("release_date")?.let(::yearOf),
            rating = releases?.let {
                ratingFor(it, country) { entry ->
                    entry.optJSONArray("release_dates")?.objects()
                        ?.mapNotNull { date -> date.text("certification") }?.firstOrNull()
                }
            },
            runtimeMinutes = json.optInt("runtime").takeIf { it > 0 },
            cast = json.optJSONObject("credits")?.let(::leadCast).orEmpty(),
            sources = setOf(DetailsSource.Tmdb),
        )
    }

    /**
     * Title art and key art without text from an `images` response
     * (`/3/{tv|movie}/{id}/images`), or null unless there are both: either alone would show the
     * title twice or not at all.
     */
    fun showArt(images: JSONObject, language: String): ShowArtUrls? {
        val logo = titleArtUrl(images, language) ?: return null
        val textless = images.optJSONArray("backdrops")?.objects().orEmpty()
            .filter { it.text("iso_639_1") == null && it.text("file_path") != null }
        val backdrop = textless.filter { it.optInt("width") >= FULL_SCREEN_WIDTH }
            .ifEmpty { textless }
            .maxByOrNull { it.optDouble("vote_average", 0.0) }
            ?.text("file_path") ?: return null
        return ShowArtUrls(titleArtUrl = logo, artworkUrl = backdropUrl(backdrop))
    }

    /**
     * The title art to draw from an `images` response: in [language] if there is one, else
     * English, else one without text language; the best rated of those. PNG and SVG logos are
     * both listed by TMDB; only PNG is used, as SVG isn't decoded here.
     */
    fun titleArtUrl(images: JSONObject, language: String): String? {
        val logos = images.optJSONArray("logos")?.objects().orEmpty()
            .filter { it.text("file_path")?.endsWith(".png", ignoreCase = true) == true }
        return listOf(language, "en", null).distinct().firstNotNullOfOrNull { wanted ->
            logos.filter { it.text("iso_639_1") == wanted }
                .maxByOrNull { it.optDouble("vote_average", 0.0) }
        }?.text("file_path")?.let { IMAGE_BASE + LOGO_SIZE + it }
    }

    /**
     * The original language of a show or movie, if its original title is in the same script as
     * the title shown here, so title art in that language can be read; else null.
     */
    fun readableOriginalLanguage(json: JSONObject): String? {
        val title = json.text("title") ?: json.text("name") ?: return null
        val original = json.text("original_title") ?: json.text("original_name") ?: return null
        return json.text("original_language")
            ?.takeIf { scriptsOf(title).containsAll(scriptsOf(original)) }
    }

    /** The scripts of the letters in [text]; digits and punctuation belong to them all. */
    private fun scriptsOf(text: String): Set<Character.UnicodeScript> =
        text.filter { it.isLetter() }.map { Character.UnicodeScript.of(it.code) }.toSet()

    /** The address of a backdrop's `file_path`. */
    fun backdropUrl(path: String): String = IMAGE_BASE + BACKDROP_SIZE + path

    /**
     * The `include_image_language` value for [language]: it, English and art without text, then
     * the [original] language if given.
     */
    fun imageLanguages(language: String, original: String? = null): String =
        listOfNotNull(language, "en", "null", original).distinct().joinToString(",")

    /** The rating for [country] if it has one, else the US rating, else none. */
    private fun ratingFor(
        results: JSONArray,
        country: String,
        rating: (JSONObject) -> String?,
    ): String? {
        val byCountry = results.objects().associateBy { it.optString("iso_3166_1").uppercase() }
        return listOf(country.uppercase(), FALLBACK_COUNTRY).distinct()
            .firstNotNullOfOrNull { code -> byCountry[code]?.let(rating) }
    }

    /** The first few cast members by billing order. */
    private fun leadCast(credits: JSONObject): List<String> =
        credits.optJSONArray("cast")?.objects().orEmpty()
            .sortedBy { it.optInt("order", Int.MAX_VALUE) }
            .mapNotNull { it.text("name") }
            .distinct()
            .take(LEAD_CAST)

    private const val FALLBACK_COUNTRY = "US"
    private const val MIN_NETWORK_NAME = 3
    private const val FULL_SCREEN_WIDTH = 1920
    private const val IMAGE_BASE = "https://image.tmdb.org/t/p/"

    /** Raised to the screen's size when drawn (upgradeArtworkUrl). */
    private const val BACKDROP_SIZE = "w1280"
    private const val LOGO_SIZE = "w500"
}

/** How many cast members the summary names. */
internal const val LEAD_CAST = 3

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

internal fun JSONArray.firstObject(): JSONObject? = if (length() > 0) optJSONObject(0) else null

/** A non-blank string field, or null ("null" included, as org.json reads JSON nulls). */
internal fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }

/** The "name" of each object in an array field, such as genres. */
internal fun JSONObject.names(key: String): List<String> =
    optJSONArray(key)?.objects().orEmpty().mapNotNull { it.text("name") }
