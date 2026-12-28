package app.simpletag.game.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SampleTransformTest {
    private val buffer = Bounds(0, 0, 1280, 720)

    @Test
    fun centeredReticleSurvivesAllZoomsRotationsAndViewportShapes() {
        val crop = Bounds(80, 60, 1200, 660)
        for (viewport in listOf(Bounds(0, 0, 1600, 900), Bounds(0, 0, 2400, 1080),
            Bounds(57, 13, 777, 1293))) {
            for (rotation in listOf(0, 90, 180, 270)) {
                for (zoom in 1..3) {
                    val transform = SampleTransform.centeredFill(viewport, crop, rotation, zoom)
                    assertEquals(Point(640f, 360f), transform.pixel(
                        viewport.left + viewport.width / 2f, viewport.top + viewport.height / 2f))
                }
            }
        }
    }

    @Test
    fun offCenterOffsetsRotateBackIntoRawBufferAndShrinkWithZoom() {
        val viewport = Bounds(0, 0, 1280, 720)
        val portrait = Bounds(0, 0, 720, 1280)
        for (zoom in 1..3) {
            val offset = 120f / zoom
            assertEquals(Point(640f + offset, 360f), SampleTransform.centeredFill(viewport, buffer, 0, zoom)
                .pixel(760f, 360f))
            assertEquals(Point(640f - offset, 360f), SampleTransform.centeredFill(viewport, buffer, 180, zoom)
                .pixel(760f, 360f))
            assertEquals(Point(640f, 360f - offset), SampleTransform.centeredFill(portrait, buffer, 90, zoom)
                .pixel(480f, 640f))
            assertEquals(Point(640f, 360f + offset), SampleTransform.centeredFill(portrait, buffer, 270, zoom)
                .pixel(480f, 640f))
        }
    }

    @Test
    fun widescreenAndSquarerFillCropDifferentAxes() {
        val wide = SampleTransform.centeredFill(Bounds(0, 0, 2400, 1080), buffer, 0, 1)
        assertEquals(Point(640f, 72f), wide.pixel(1200f, 0f))
        val square = SampleTransform.centeredFill(Bounds(0, 0, 800, 800), buffer, 0, 1)
        assertEquals(Point(280f, 360f), square.pixel(0f, 400f))
    }

    @Test
    fun cameraAffineAndViewportOffsetComposeWithDigitalZoom() {
        val viewport = Bounds(20, 40, 620, 340)
        val cameraMatrix = Affine(0f, 2f, 200f, -1f, 0f, 700f)
        val transform = SampleTransform(viewport, buffer, cameraMatrix, 3)
        assertEquals(Point(540f, 370f), transform.pixel(410f, 250f))
        assertEquals(Point(500f, 400f), transform.pixel(320f, 190f))
    }

    @Test
    fun rejectsOutsideViewportCropAndInvalidGeometry() {
        val viewport = Bounds(10, 20, 1290, 740)
        val crop = Bounds(200, 150, 1080, 600)
        val transform = SampleTransform(viewport, crop, Affine(1f, 0f, 0f, 0f, 1f, 0f), 1)
        assertNull(transform.pixel(9f, 200f))
        assertNull(transform.pixel(1290f, 200f))
        assertNull(transform.pixel(100f, 200f))
        assertNull(transform.pixel(1090f, 220f))
        assertNull(transform.pixel(Float.NaN, 220f))
        assertThrows(IllegalArgumentException::class.java) {
            SampleTransform.centeredFill(viewport, buffer, 45, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SampleTransform.centeredFill(viewport, buffer, 0, 4)
        }
    }
}
