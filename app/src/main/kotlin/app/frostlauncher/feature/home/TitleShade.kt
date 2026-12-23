package app.frostlauncher.feature.home

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The shade the title needs over the artwork behind it, as an ARGB colour; 0 for none.
 *
 * Title art comes in any colour, so pale art can swallow a pale title. Below WCAG's 3:1 for
 * graphics and large text, the artwork is shaded just enough to reach it, up to
 * [MAX_TITLE_SHADE], in a dark tone of its own colour: black turns pale art a dull gray. A dark
 * title over dark art gets nothing, since a shade would only hide it.
 *
 * @param title the title's relative luminance ([titleLuminance]).
 * @param background the ARGB pixels of the artwork behind the title.
 * @param artwork the ARGB pixels of the whole artwork.
 */
internal fun titleShade(title: Float?, background: IntArray, artwork: IntArray): Int {
    if (title == null || background.isEmpty()) return 0
    // Not the average: a bright patch behind part of the title hides that part.
    val behind = background.map(::luminance).sorted()[background.size * 3 / 4]
    val contrast = (max(title, behind) + FLARE) / (min(title, behind) + FLARE)
    val target = (title + FLARE) / MIN_CONTRAST - FLARE
    val tone = darkTone(artwork)
    if (contrast >= MIN_CONTRAST || target <= luminance(tone)) return 0
    val opacity = (encoded(behind) - encoded(target)) /
        (encoded(behind) - encoded(luminance(tone)))
    return ((opacity.coerceIn(0f, MAX_TITLE_SHADE) * 255).roundToInt() shl 24) or tone
}

/**
 * A shade of ARGB [color] (0 for none), [width] and [height] times the size that covers the
 * widest title over even art.
 */
internal data class Shade(val color: Int, val width: Float = 1f, val height: Float = 1f)

/**
 * [titleShade] for the title drawn over [background]: title art with the ARGB pixels [titleArt],
 * or, without any, the title in white type.
 *
 * Title art with light and dark of its own reads over even art, but not over art that swings
 * between light and dark as much as it does, where each part is lost against its like. That art
 * is shaded until the title's light parts read.
 *
 * @param reach how far across the screen the title ends, of how far the widest one does: the
 *   shade goes no further than it needs, as there may be faces beside the title.
 */
internal fun titleShadeFor(
    titleArt: IntArray?,
    background: IntArray,
    artwork: IntArray,
    reach: Float = 1f,
): Shade {
    val isBusy = isBusy(background)
    val title = when {
        titleArt == null -> 1f
        !readsOnItsOwn(titleArt) -> titleLuminance(titleArt)
        isBusy -> visibleLuminances(titleArt).let { it[it.size * 9 / 10] }
        else -> return Shade(0)
    }
    // Even art needs a long, soft fade; in busy art a short one doesn't show.
    val size = if (isBusy) BUSY_SHADE_SIZE else 1f
    return Shade(titleShade(title, background, artwork), width = reach * size, height = size)
}

/** Whether the middle half of [pixels] alone spans [MIN_CONTRAST] between light and dark. */
private fun isBusy(pixels: IntArray): Boolean {
    if (pixels.isEmpty()) return false
    val sorted = pixels.map(::luminance).sorted()
    val dark = sorted[sorted.size / 4]
    val light = sorted[sorted.size * 3 / 4]
    return (light + FLARE) / (dark + FLARE) >= MIN_CONTRAST
}

/**
 * A dark, rich tone of the average colour of [pixels]; RGB, without alpha. Its strongest channel
 * is [TONE_BRIGHTNESS]. The average of a whole picture is dull, and blending it over pale art
 * dulls it again, to gray, so its colour is strengthened by [TONE_SATURATION]; grays stay gray.
 */
private fun darkTone(pixels: IntArray): Int {
    val channels = listOf(16, 8, 0).map { shift ->
        pixels.sumOf { (it shr shift and 0xFF).toLong() }.toFloat()
    }
    val strongest = maxOf(channels.max(), 1f)
    return channels.fold(0) { rgb, channel ->
        val missing = (1 - channel / strongest) * TONE_SATURATION
        (rgb shl 8) or (TONE_BRIGHTNESS * (1 - missing).coerceAtLeast(0f)).toInt()
    }
}

/**
 * Whether title art with these ARGB [pixels] has light and dark of its own, as metallic or
 * outlined lettering does: it then reads over any even artwork.
 */
internal fun readsOnItsOwn(pixels: IntArray): Boolean {
    val visible = visibleLuminances(pixels)
    if (visible.isEmpty()) return false
    // The darkest and lightest tenth are left out: smooth edges and specks.
    val dark = visible[visible.size / 10]
    val light = visible[visible.size * 9 / 10]
    return (light + FLARE) / (dark + FLARE) >= MIN_CONTRAST
}

/** The relative luminance of each visible pixel of title art, darkest first. */
private fun visibleLuminances(pixels: IntArray): List<Float> =
    pixels.filter { it ushr 24 >= HALF_OPAQUE }.map(::luminance).sorted()

/** The mean relative luminance of title art's visible ARGB [pixels]; null if there are none. */
internal fun titleLuminance(pixels: IntArray): Float? {
    var sum = 0f
    var weight = 0f
    pixels.forEach { pixel ->
        val alpha = (pixel ushr 24) / 255f
        if (alpha > 0f) {
            sum += luminance(pixel) * alpha
            weight += alpha
        }
    }
    return if (weight > 0f) sum / weight else null
}

/** WCAG's relative luminance of an ARGB [color], ignoring its alpha: 0 for black, 1 for white. */
internal fun luminance(color: Int): Float = 0.2126f * linear(color shr 16 and 0xFF) +
    0.7152f * linear(color shr 8 and 0xFF) +
    0.0722f * linear(color and 0xFF)

private fun linear(channel: Int): Float {
    val value = channel / 255f
    return if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)
}

/** The sRGB value of a gray of this [luminance]; colours are blended in these values. */
private fun encoded(luminance: Float): Float =
    if (luminance <= 0.0031308f) luminance * 12.92f else 1.055f * luminance.pow(1 / 2.4f) - 0.055f

private const val MIN_CONTRAST = 3f
private const val HALF_OPAQUE = 128

/** WCAG's allowance for light reflected off the screen. */
private const val FLARE = 0.05f
private const val MAX_TITLE_SHADE = 0.7f
private const val BUSY_SHADE_SIZE = 0.8f

/** The strongest channel of the shade's colour, of 255. */
private const val TONE_BRIGHTNESS = 64f

/** How much further from gray than the artwork's average the shade's colour is. */
private const val TONE_SATURATION = 2f
