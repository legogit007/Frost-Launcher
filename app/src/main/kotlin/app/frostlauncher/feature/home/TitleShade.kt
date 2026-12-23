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

/** The average colour of [pixels], darkened to [TONE_BRIGHTNESS]; RGB, without alpha. */
private fun darkTone(pixels: IntArray): Int {
    val (red, green, blue) = listOf(16, 8, 0).map { shift ->
        pixels.sumOf { (it shr shift and 0xFF).toLong() }.toFloat()
    }
    val scale = TONE_BRIGHTNESS / maxOf(red, green, blue, 1f)
    return ((red * scale).toInt() shl 16) or
        ((green * scale).toInt() shl 8) or
        (blue * scale).toInt()
}

/**
 * Whether title art with these ARGB [pixels] has light and dark of its own, as metallic or
 * outlined lettering does: it then reads over any artwork.
 */
internal fun readsOnItsOwn(pixels: IntArray): Boolean {
    val visible = pixels.filter { it ushr 24 >= HALF_OPAQUE }.map(::luminance).sorted()
    if (visible.isEmpty()) return false
    // The darkest and lightest tenth are left out: smooth edges and specks.
    val dark = visible[visible.size / 10]
    val light = visible[visible.size * 9 / 10]
    return (light + FLARE) / (dark + FLARE) >= MIN_CONTRAST
}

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

/** The strongest channel of the shade's colour, of 255. */
private const val TONE_BRIGHTNESS = 48f
