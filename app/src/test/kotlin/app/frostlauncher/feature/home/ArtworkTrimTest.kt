package app.frostlauncher.feature.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ArtworkTrimTest {

    private fun gray(level: Int) = (0xFF shl 24) or (level shl 16) or (level shl 8) or level

    /** The bounds found in a 160×90 picture whose pixels have the gray [level]s. */
    private fun bounds(level: (x: Int, y: Int) -> Int): PixelBounds? = pictureBounds(
        width = 160,
        height = 90,
        row = { y -> IntArray(160) { x -> gray(level(x, y)) } },
        column = { x -> IntArray(90) { y -> gray(level(x, y)) } },
    )

    @Test
    fun blackBandsAroundThePicture_areCutOff() {
        val found = bounds { x, y -> if (x < 10 || y >= 80) 0 else 120 }

        assertThat(found).isEqualTo(PixelBounds(left = 10, top = 0, width = 150, height = 80))
    }

    @Test
    fun compressionNoiseInABand_isStillBlack() {
        val found = bounds { x, y -> if (x < 10) (x + y) % 4 else 120 }

        assertThat(found?.left).isEqualTo(10)
    }

    @Test
    fun pictureThatReachesItsEdges_isLeftAlone() {
        assertThat(bounds { _, _ -> 120 }).isNull()
    }

    @Test
    fun darkSceneAroundALitSubject_isLeftAlone_asCuttingItWouldZoomIn() {
        assertThat(bounds { x, _ -> if (x < 20 || x >= 140) 0 else 120 }).isNull()
    }

    @Test
    fun nearlyBlackScenery_isPartOfThePicture() {
        assertThat(bounds { x, _ -> if (x < 10) 9 else 120 }).isNull()
    }

    @Test
    fun oneLitPixelInAnEdge_keepsIt() {
        assertThat(bounds { x, y -> if (x < 10 && y != 45) 0 else 120 }).isNull()
    }

    @Test
    fun blackPicture_isLeftAlone() {
        assertThat(bounds { _, _ -> 0 }).isNull()
    }
}
