package app.frostlauncher.data.showdetails

import app.frostlauncher.data.watchnext.ShowArtUrls
import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test

class TmdbParsingTest {

    @Test
    fun originalLanguage_countsOnlyWhenItsTitleIsInTheSameScript() {
        fun languageOf(title: String, original: String) = TmdbParsing.readableOriginalLanguage(
            JSONObject().put("name", title).put("original_name", original)
                .put("original_language", "xx"),
        )
        assertThat(languageOf("The Quiet Orchard", "Sessiz Bahçe")).isEqualTo("xx")
        assertThat(languageOf("The Quiet Orchard", "조용한 과수원")).isNull()
        assertThat(languageOf("The Quiet Orchard", "Тихий сад")).isNull()
        // Digits and punctuation belong to every script.
        assertThat(languageOf("The Quiet Orchard", "1899!")).isEqualTo("xx")
        assertThat(TmdbParsing.readableOriginalLanguage(JSONObject())).isNull()
    }

    @Test
    fun aNetworkMatchesItsOwnApp() {
        fun show(network: String) = JSONObject("""{"networks":[{"name":"$network"}]}""")
        assertThat(TmdbParsing.isOnNetworkOf(show("QTV1"), "com.qtvplayer.tv")).isTrue()
        assertThat(TmdbParsing.isOnNetworkOf(show("Channel 9"), "com.channel9.app")).isTrue()
        assertThat(TmdbParsing.isOnNetworkOf(show("Network 10"), "com.qtvplayer.tv")).isFalse()
        // Only at the start of a part of the package name.
        assertThat(TmdbParsing.isOnNetworkOf(show("QTV1"), "com.myqtv.app")).isFalse()
        // Too short to mean anything.
        assertThat(TmdbParsing.isOnNetworkOf(show("TV 2"), "com.qtvplayer.tv")).isFalse()
    }

    @Test
    fun showArt_pairsTitleArtWithTheBestTextlessBackdrop() {
        val images = JSONObject(
            """{"logos":[{"iso_639_1":"en","file_path":"/logo.png","vote_average":5}],
               "backdrops":[
                 {"iso_639_1":"en","file_path":"/titled.jpg","vote_average":9,"width":3840},
                 {"iso_639_1":null,"file_path":"/small.jpg","vote_average":8,"width":1280},
                 {"iso_639_1":null,"file_path":"/plain.jpg","vote_average":5,"width":1920},
                 {"iso_639_1":null,"file_path":"/worse.jpg","vote_average":4,"width":3840}]}""",
        )
        assertThat(TmdbParsing.showArt(images, "en")).isEqualTo(
            ShowArtUrls(
                titleArtUrl = "https://image.tmdb.org/t/p/w500/logo.png",
                artworkUrl = "https://image.tmdb.org/t/p/w1280/plain.jpg",
            ),
        )
    }

    @Test
    fun showArt_needsBothTitleArtAndATextlessBackdrop() {
        val noLogo = """{"backdrops":[{"file_path":"/plain.jpg","width":1920}]}"""
        val onlyTitled = """{"logos":[{"iso_639_1":"en","file_path":"/logo.png"}],
            "backdrops":[{"iso_639_1":"en","file_path":"/titled.jpg","width":3840}]}"""
        listOf(noLogo, onlyTitled).forEach {
            assertThat(TmdbParsing.showArt(JSONObject(it), "en")).isNull()
        }
    }

    @Test
    fun find_prefersAShow_thenAMovie_thenAnEpisodesShow() {
        assertThat(TmdbParsing.findResult(JSONObject("""{"tv_results":[{"id":90002}]}""")))
            .isEqualTo(TmdbParsing.Match(90002, isMovie = false))
        assertThat(
            TmdbParsing.findResult(
                JSONObject("""{"tv_results":[],"movie_results":[{"id":90004}]}"""),
            ),
        ).isEqualTo(TmdbParsing.Match(90004, isMovie = true))
        assertThat(
            TmdbParsing.findResult(
                JSONObject("""{"tv_episode_results":[{"id":9,"show_id":90003}]}"""),
            ),
        ).isEqualTo(TmdbParsing.Match(90003, isMovie = false))
        assertThat(TmdbParsing.findResult(JSONObject("""{"tv_results":[]}"""))).isNull()
    }

    @Test
    fun search_takesOnlyAnExactName_mostPopularFirst() {
        val results = JSONObject(
            """{"results":[
                {"id":1,"name":"The Quiet Orchard Project","popularity":90},
                {"id":2,"name":"The Quiet Orchard","popularity":10},
                {"id":3,"name":"Quiet Orchard","original_name":"Quiet Orchard","popularity":50}
            ]}""",
        )
        // "The" is ignored, so both 2 and 3 match; the more popular comes first.
        val named = TmdbParsing.searchResults(results, "The Quiet Orchard", isMovie = false)
        assertThat(named.map { it.id }).containsExactly(3L, 2L).inOrder()
        assertThat(TmdbParsing.searchResults(results, "Something Else", isMovie = false)).isEmpty()
    }

    @Test
    fun show_readsDetails_withTheCountrysRating() {
        val json = JSONObject(
            """{
              "overview":"A family keeps a secret.",
              "genres":[{"id":18,"name":"Drama"},{"id":9648,"name":"Mystery"}],
              "first_air_date":"2020-10-25",
              "episode_run_time":[0,58],
              "content_ratings":{"results":[
                {"iso_3166_1":"US","rating":"TV-MA"},
                {"iso_3166_1":"GB","rating":"15"}
              ]},
              "aggregate_credits":{"cast":[
                {"name":"Avery Stone","order":1},
                {"name":"Blair Morgan","order":0},
                {"name":"Casey Reed","order":3},
                {"name":"Drew Hale","order":2}
              ]}
            }""",
        )
        assertThat(TmdbParsing.show(json, country = "GB")).isEqualTo(
            ShowDetails(
                summary = "A family keeps a secret.",
                genres = listOf("Drama", "Mystery"),
                year = 2020,
                rating = "15",
                runtimeMinutes = 58,
                cast = listOf("Blair Morgan", "Avery Stone", "Drew Hale"),
                sources = setOf(DetailsSource.Tmdb),
            ),
        )
        // No rating for the country: the US one.
        assertThat(TmdbParsing.show(json, country = "FR").rating).isEqualTo("TV-MA")
    }

    @Test
    fun movie_takesTheFirstCertificationForTheCountry() {
        val json = JSONObject(
            """{
              "overview":"A night-shift worker...",
              "genres":[{"name":"Drama"}],
              "release_date":"1999-10-15",
              "runtime":139,
              "release_dates":{"results":[
                {"iso_3166_1":"GB","release_dates":[{"certification":""},{"certification":"18"}]}
              ]},
              "credits":{"cast":[{"name":"Emery Lane","order":0}]}
            }""",
        )
        val movie = TmdbParsing.movie(json, country = "GB")
        assertThat(movie.rating).isEqualTo("18")
        assertThat(movie.year).isEqualTo(1999)
        assertThat(movie.runtimeMinutes).isEqualTo(139)
        assertThat(movie.cast).containsExactly("Emery Lane")
    }

    @Test
    fun nullsAndBlanks_areMissing() {
        val json = JSONObject("""{"overview":"","first_air_date":null,"genres":[]}""")
        assertThat(TmdbParsing.show(json, "GB"))
            .isEqualTo(ShowDetails(sources = setOf(DetailsSource.Tmdb)))
    }

    @Test
    fun withEpisode_putsTheEpisodeFirst_andTheShowUnderMoreInfo() {
        val show = ShowDetails(summary = "The show.", genres = listOf("Drama"))
        val episode = ShowDetails(summary = "This episode.", runtimeMinutes = 50)
        assertThat(withEpisode(show, episode)).isEqualTo(
            ShowDetails(
                summary = "This episode.",
                longSummary = "The show.",
                genres = listOf("Drama"),
                runtimeMinutes = 50,
            ),
        )
        assertThat(withEpisode(show, null)).isEqualTo(show)
    }
}
