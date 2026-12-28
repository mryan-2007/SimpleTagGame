package app.simpletag.game.camera

import kotlin.math.floor
import kotlin.math.max

data class Point(val x: Float, val y: Float)

data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top

    fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom
}

data class Affine(
    val xx: Float, val xy: Float, val dx: Float,
    val yx: Float, val yy: Float, val dy: Float
) {
    fun map(x: Float, y: Float) = Point(xx * x + xy * y + dx, yx * x + yy * y + dy)
}

class SampleTransform(
    private val viewport: Bounds,
    private val crop: Bounds,
    private val viewToBuffer: Affine,
    private val zoom: Int
) {
    init {
        require(zoom in 1..3)
        require(viewport.width > 0 && viewport.height > 0 && crop.width > 0 && crop.height > 0)
    }

    fun pixel(screenX: Float, screenY: Float): Point? {
        if (!viewport.contains(screenX, screenY)) return null
        val centerX = viewport.width / 2f
        val centerY = viewport.height / 2f
        val point = viewToBuffer.map(
            centerX + (screenX - viewport.left - centerX) / zoom,
            centerY + (screenY - viewport.top - centerY) / zoom
        )
        if (!crop.contains(point.x, point.y)) return null
        // Matrix arithmetic can put an exact pixel edge a fraction below its integer coordinate.
        return Point(
            floor(point.x + 0.0001f).coerceAtMost((crop.right - 1).toFloat()),
            floor(point.y + 0.0001f).coerceAtMost((crop.bottom - 1).toFloat())
        )
    }

    companion object {
        // Synthetic source geometry for a centered fill and clockwise buffer rotation.
        fun centeredFill(view: Bounds, crop: Bounds, rotation: Int, zoom: Int): SampleTransform {
            require(rotation in listOf(0, 90, 180, 270))
            val sideways = rotation == 90 || rotation == 270
            val rotatedWidth = if (sideways) crop.height else crop.width
            val rotatedHeight = if (sideways) crop.width else crop.height
            val scale = max(view.width.toFloat() / rotatedWidth, view.height.toFloat() / rotatedHeight)
            val inverse = 1f / scale
            val x = (rotatedWidth - view.width * inverse) / 2f
            val y = (rotatedHeight - view.height * inverse) / 2f
            val matrix = when (rotation) {
                0 -> Affine(inverse, 0f, crop.left + x, 0f, inverse, crop.top + y)
                90 -> Affine(0f, inverse, crop.left + y, -inverse, 0f, crop.bottom - x)
                180 -> Affine(-inverse, 0f, crop.right - x, 0f, -inverse, crop.bottom - y)
                else -> Affine(0f, -inverse, crop.right - y, inverse, 0f, crop.top + x)
            }
            return SampleTransform(view, crop, matrix, zoom)
        }
    }
}
