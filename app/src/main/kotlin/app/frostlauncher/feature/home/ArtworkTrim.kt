package app.frostlauncher.feature.home

import android.graphics.Bitmap
import android.os.Build
import coil3.size.Size
import coil3.transform.Transformation

/**
 * Cuts off black bands that are part of a picture ([pictureBounds]), so the artwork fills the
 * screen: some apps publish key art pasted onto a larger black canvas.
 *
 * Coil decodes into a software bitmap when a request has transformations. That is copied back
 * into graphics memory, as without one, so drawing the first frame needn't upload it.
 *
 * @param isDrawn false to keep pixels that can be read.
 */
internal class ArtworkTrimTransformation(private val isDrawn: Boolean) : Transformation() {

    override val cacheKey: String = "ArtworkTrim(isDrawn=$isDrawn)"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val bounds = pictureBounds(
            width = input.width,
            height = input.height,
            row = { y ->
                IntArray(input.width).also { input.getPixels(it, 0, it.size, 0, y, it.size, 1) }
            },
            column = { x ->
                IntArray(input.height).also { input.getPixels(it, 0, 1, x, 0, 1, it.size) }
            },
        )
        val picture = if (bounds == null) {
            input
        } else {
            Bitmap.createBitmap(input, bounds.left, bounds.top, bounds.width, bounds.height)
        }
        // Coil itself avoids hardware bitmaps on some devices running Android 8.
        val canUseHardware = isDrawn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        return if (canUseHardware) {
            picture.copy(Bitmap.Config.HARDWARE, false) ?: picture
        } else {
            picture
        }
    }
}

/**
 * The part of a [width]×[height] picture inside the black bands along its edges, or null to keep
 * all of it: when there are none, or when filling the screen without them would enlarge the
 * picture beyond [MAX_ZOOM]. Edges that wide are more likely a dark scene around its subject.
 *
 * Only a line that is black from end to end counts. [row] and [column] return the ARGB pixels of
 * one line, and are asked only for the bands and the line that ends each, so most pictures cost
 * four.
 */
internal fun pictureBounds(
    width: Int,
    height: Int,
    row: (Int) -> IntArray,
    column: (Int) -> IntArray,
): PixelBounds? {
    val left = (0 until width).indexOfFirst { !isBlack(column(it)) }
    if (left < 0) return null
    val right = (width - 1 downTo left).first { !isBlack(column(it)) }
    val top = (0 until height).first { !isBlack(row(it)) }
    val bottom = (height - 1 downTo top).first { !isBlack(row(it)) }
    val bounds = PixelBounds(left, top, right - left + 1, bottom - top + 1)
    val zoom = maxOf(width / bounds.width.toFloat(), height / bounds.height.toFloat())
    return bounds.takeIf { zoom > 1f && zoom <= MAX_ZOOM }
}

private fun isBlack(line: IntArray): Boolean = line.all { pixel ->
    maxOf(pixel shr 16 and 0xFF, pixel shr 8 and 0xFF, pixel and 0xFF) <= MAX_BLACK
}

/** The brightest channel, of 255, that compression leaves in a black area. */
private const val MAX_BLACK = 4
private const val MAX_ZOOM = 1.25f
