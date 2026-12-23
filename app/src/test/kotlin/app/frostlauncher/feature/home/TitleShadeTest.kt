package app.frostlauncher.feature.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TitleShadeTest {

    private fun argb(gray: Int, alpha: Int = 255) =
        (alpha shl 24) or (gray shl 16) or (gray shl 8) or gray

    private fun pixels(gray: Int, alpha: Int = 255) = IntArray(100) { argb(gray, alpha) }

    /** The contrast of a [logo] gray over a background of [gray] once [shade] lies on it. */
    private fun contrastOver(logo: Int, gray: Int, shade: Int): Float {
        val opacity = (shade ushr 24) / 255f

        fun mix(shift: Int) =
            (gray * (1 - opacity) + (shade shr shift and 0xFF) * opacity).toInt() shl shift
        val shaded = luminance(mix(16) or mix(8) or mix(0))
        return (luminance(argb(logo)) + 0.05f) / (shaded + 0.05f)
    }

    @Test
    fun luminance_runsFromBlackToWhite() {
        assertThat(luminance(argb(0))).isWithin(0.001f).of(0f)
        assertThat(luminance(argb(255))).isWithin(0.001f).of(1f)
        assertThat(luminance(argb(128))).isWithin(0.005f).of(0.216f)
    }

    @Test
    fun paleTitle_overPaleArt_isShadedUntilItReads() {
        val shade = titleShade(titleLuminance(pixels(235)), pixels(225), pixels(180))

        assertThat(shade ushr 24).isGreaterThan(50)
        assertThat(contrastOver(235, 225, shade)).isAtLeast(2.9f)
    }

    @Test
    fun shade_isADarkToneOfTheArtworksOwnColour() {
        val golden = IntArray(100) { 0xFFC8A050.toInt() }

        val shade = titleShade(1f, pixels(240), golden)

        val (red, green, blue) = listOf(16, 8, 0).map { shade shr it and 0xFF }
        assertThat(red).isGreaterThan(green)
        assertThat(green).isGreaterThan(blue)
        assertThat(red).isLessThan(70)
    }

    @Test
    fun titleThatAlreadyReads_getsNoShade() {
        assertThat(titleShade(titleLuminance(pixels(255)), pixels(40), pixels(90))).isEqualTo(0)
        // Dark title art over bright art reads as it is.
        assertThat(titleShade(titleLuminance(pixels(20)), pixels(230), pixels(90))).isEqualTo(0)
    }

    @Test
    fun darkTitle_overDarkArt_isLeftAlone_asAShadeWouldHideIt() {
        assertThat(titleShade(titleLuminance(pixels(40)), pixels(50), pixels(90))).isEqualTo(0)
    }

    @Test
    fun brightPatchBehindPartOfTheTitle_counts() {
        val patchy = IntArray(100) { if (it < 40) argb(250) else argb(20) }

        assertThat(titleShade(1f, patchy, patchy)).isNotEqualTo(0)
    }

    @Test
    fun titleArtWithLightAndDarkOfItsOwn_readsOnAnything() {
        // Metallic lettering: bright faces, dark edges.
        val metallic = IntArray(100) { if (it < 20) argb(70) else argb(210) }
        val shaded = IntArray(100) { if (it < 20) argb(180) else argb(250) }

        assertThat(readsOnItsOwn(metallic)).isTrue()
        assertThat(readsOnItsOwn(shaded)).isFalse()
        assertThat(readsOnItsOwn(pixels(0, alpha = 0))).isFalse()
    }

    @Test
    fun transparentPixels_areNotPartOfTheTitle() {
        val logo = pixels(0, alpha = 0).also { for (i in 0 until 10) it[i] = argb(255) }

        assertThat(titleLuminance(logo)).isWithin(0.001f).of(1f)
        assertThat(titleLuminance(pixels(0, alpha = 0))).isNull()
    }

    /** Metallic lettering: dark edges, mid-toned faces, bright highlights. */
    private val metallic = IntArray(100) {
        when {
            it < 20 -> argb(50)
            it < 80 -> argb(130)
            else -> argb(180)
        }
    }

    @Test
    fun metallicTitle_overBusyArt_isShadedUntilItsHighlightsRead() {
        val busy = IntArray(100) { if (it < 40) argb(60) else argb(160) }

        val shade = titleShadeFor(metallic, busy, busy).color

        assertThat(shade ushr 24).isGreaterThan(50)
        assertThat(contrastOver(180, 160, shade)).isAtLeast(2.9f)
    }

    @Test
    fun metallicTitle_overEvenArt_getsNoShade() {
        assertThat(titleShadeFor(metallic, pixels(200), pixels(120)).color).isEqualTo(0)
    }

    @Test
    fun titleSetInType_isWhite() {
        assertThat(titleShadeFor(null, pixels(230), pixels(120)).color).isNotEqualTo(0)
        assertThat(titleShadeFor(null, pixels(40), pixels(120)).color).isEqualTo(0)
    }

    @Test
    fun shadeOnPaleArt_takesTheArtworksColour_notGray() {
        // A pale sky over golden desert.
        val sky = IntArray(100) { 0xFFDCD7C8.toInt() }
        val desert = IntArray(100) { 0xFF9E805A.toInt() }

        val shade = titleShade(1f, sky, desert)

        val opacity = (shade ushr 24) / 255f
        val shaded = listOf(16, 8, 0).map {
            (sky[0] shr it and 0xFF) * (1 - opacity) + (shade shr it and 0xFF) * opacity
        }
        val saturation = (shaded.max() - shaded.min()) / shaded.max()
        assertThat(saturation).isAtLeast(0.2f)
    }

    @Test
    fun shadeOnGrayArt_staysGray() {
        val shade = titleShade(1f, pixels(240), pixels(180))

        assertThat(shade shr 16 and 0xFF).isEqualTo(shade and 0xFF)
    }

    @Test
    fun shade_isAsWideAsItsTitle_soItStaysOffFacesBesideIt() {
        val pale = pixels(230)

        val wide = titleShadeFor(pixels(250), pale, pale, reach = 1f)
        val narrow = titleShadeFor(pixels(250), pale, pale, reach = 0.7f)

        assertThat(wide.width).isWithin(0.001f).of(1f)
        assertThat(narrow.width).isWithin(0.001f).of(0.7f)
        assertThat(narrow.height).isWithin(0.001f).of(1f)
    }

    @Test
    fun shadeOverBusyArt_isTighter_asItsEdgeDoesNotShow() {
        val busy = IntArray(100) { if (it < 40) argb(60) else argb(160) }

        val shade = titleShadeFor(metallic, busy, busy, reach = 0.7f)

        assertThat(shade.width).isLessThan(0.7f)
        assertThat(shade.height).isLessThan(1f)
    }
}
