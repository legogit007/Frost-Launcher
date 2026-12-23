package app.frostlauncher.data.watchnext

/**
 * Apps often publish Watch Next artwork as small thumbnails: an image resizer asked for
 * `?width=450` or `?w=460`, a width in the path such as `/image/upload/f_auto,w_544/`, or TMDB's
 * `/t/p/w500/`. Shown full screen, that is a 4× blow-up. Such servers
 * return the same image at any size up to 3840×2160, so this rewrites the URL to ask for at least
 * [targetWidth] pixels.
 *
 * Unrecognised URLs are returned unchanged. Callers should fall back to the original URL if the
 * rewritten one fails to load.
 */
fun upgradeArtworkUrl(url: String, targetWidth: Int): String = upgradeTmdb(url, targetWidth)
    ?: upgradeWidthQuery(url, targetWidth)
    ?: upgradeUploadPath(url, targetWidth)
    ?: url

/** TMDB widths, ascending; `original` is the full upload (3840 px for many backdrops). */
private val TMDB_WIDTHS = listOf(300, 500, 780, 1280)
private val TMDB_PATH = Regex("""^(https?://image\.tmdb\.org/t/p/)(w\d+|original)(/.*)$""")

private fun upgradeTmdb(url: String, targetWidth: Int): String? {
    val match = TMDB_PATH.matchEntire(url) ?: return null
    val (prefix, size, rest) = match.destructured
    val current = size.removePrefix("w").toIntOrNull() ?: return url // already "original"
    if (current >= targetWidth) return url
    val next = TMDB_WIDTHS.firstOrNull { it >= targetWidth }?.let { "w$it" } ?: "original"
    return prefix + next + rest
}

private val WIDTH_PARAM = Regex("""([?&](?:width|w)=)(\d+)(?=&|#|$)""")
private val HEIGHT_PARAM = Regex("""([?&](?:height|h)=)(\d+)(?=&|#|$)""")

/**
 * Image resizers that take `width=` or `w=` in the query. A `height=` or `h=` alongside it is
 * scaled by the same factor so the aspect ratio holds.
 */
private fun upgradeWidthQuery(url: String, targetWidth: Int): String? =
    upgradeWidth(url, targetWidth, WIDTH_PARAM, HEIGHT_PARAM)

/** The comma-separated options after `/image/upload/`, as in `f_auto,w_544,h_306`. */
private val UPLOAD_PATH = Regex("""^(https?://[^?#]*/image/upload/)([^/?#]+)(/.*)$""")
private val WIDTH_OPTION = Regex("""((?:^|,)w_)(\d+)(?=,|$)""")
private val HEIGHT_OPTION = Regex("""((?:^|,)h_)(\d+)(?=,|$)""")

/** Image resizers that take the width as an option in the path, Cloudinary's scheme. */
private fun upgradeUploadPath(url: String, targetWidth: Int): String? {
    val (prefix, options, rest) = UPLOAD_PATH.matchEntire(url)?.destructured ?: return null
    return upgradeWidth(options, targetWidth, WIDTH_OPTION, HEIGHT_OPTION)
        ?.let { prefix + it + rest }
}

/** Raises the number [width] finds in [text] to [targetWidth], and [height]'s in proportion. */
private fun upgradeWidth(text: String, targetWidth: Int, width: Regex, height: Regex): String? {
    val match = width.find(text) ?: return null
    val current = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
    if (current >= targetWidth) return text
    val withWidth = text.replaceRange(match.range, "${match.groupValues[1]}$targetWidth")
    return height.replace(withWidth) { found ->
        val scaled = found.groupValues[2].toLong() * targetWidth / current
        "${found.groupValues[1]}$scaled"
    }
}
