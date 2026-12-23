package app.frostlauncher.data.watchnext

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ArtworkUrlsTest {

    @Test
    fun shortWidthQueryIsRaisedToTarget() {
        assertThat(upgradeArtworkUrl("https://x.test/art/16x9?fallback=standard&w=460", 1920))
            .isEqualTo("https://x.test/art/16x9?fallback=standard&w=1920")
        assertThat(upgradeArtworkUrl("https://x.test/a.jpg?w=480&h=270", 1920))
            .isEqualTo("https://x.test/a.jpg?w=1920&h=1080")
    }

    @Test
    fun widthInAnImageUploadPathIsRaisedToTarget() {
        assertThat(upgradeArtworkUrl("https://x.test/image/upload/f_auto,w_544/a/1-h", 1920))
            .isEqualTo("https://x.test/image/upload/f_auto,w_1920/a/1-h")
        assertThat(upgradeArtworkUrl("https://x.test/image/upload/w_480,h_270,c_fill/a", 1920))
            .isEqualTo("https://x.test/image/upload/w_1920,h_1080,c_fill/a")
        listOf(
            "https://x.test/image/upload/f_auto,w_1920/a/1-h",
            "https://x.test/image/upload/f_auto/show_w_2/1-h",
            "https://x.test/files/w_544/a.jpg",
        ).forEach { url -> assertThat(upgradeArtworkUrl(url, 1920)).isEqualTo(url) }
    }

    @Test
    fun widthQueryIsRaisedToTarget() {
        val url = "https://images.example.test/image/abc123/0-16x9.jpg" +
            "?width=450"
        assertThat(upgradeArtworkUrl(url, 1920)).isEqualTo(
            "https://images.example.test/image/abc123/0-16x9.jpg" +
                "?width=1920",
        )
    }

    @Test
    fun heightIsScaledWithWidth() {
        assertThat(upgradeArtworkUrl("https://x.test/a.jpg?width=480&height=270&q=80", 1920))
            .isEqualTo("https://x.test/a.jpg?width=1920&height=1080&q=80")
    }

    @Test
    fun tmdbSizeStepsToFirstWidthAtLeastTarget() {
        val url = "https://image.tmdb.org/t/p/w500/n9Phw.jpg?v=horizontal_fix"
        assertThat(upgradeArtworkUrl(url, 1280))
            .isEqualTo("https://image.tmdb.org/t/p/w1280/n9Phw.jpg?v=horizontal_fix")
        assertThat(upgradeArtworkUrl(url, 1920))
            .isEqualTo("https://image.tmdb.org/t/p/original/n9Phw.jpg?v=horizontal_fix")
    }

    @Test
    fun largeEnoughOrUnknownUrlsAreUnchanged() {
        listOf(
            "https://image.tmdb.org/t/p/original/a.jpg",
            "https://x.test/a.jpg?width=3840",
            "https://x.test/a.jpg?maxwidth=450",
            "content://com.example/art/1",
        ).forEach { url -> assertThat(upgradeArtworkUrl(url, 1920)).isEqualTo(url) }
    }
}
