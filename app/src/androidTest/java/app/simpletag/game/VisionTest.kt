package app.simpletag.game

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.simpletag.game.vision.*
import app.simpletag.game.vision.Target
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VisionTest {
    private fun image(pixel: (Int, Int) -> Int) = IntArray(1024) { pixel(it % 32, it / 32) }
    private val red = image { _, _ -> Color.rgb(245, 0, 9) }
    private val blue = image { _, _ -> Color.BLUE }
    private val cloth = image { x, _ -> if (x % 8 < 4) Color.BLUE else Color.YELLOW }

    private fun sample(pixels: IntArray): Sample {
        val f = FloatArray(32)
        Vision.extract(pixels, f)
        return Sample(f, ByteArray(512))
    }

    private fun patch(vararg pixels: IntArray) = Profile(Method.PATCH, pixels.map(::sample))
    private val matcher = Matcher()
    private var tick = 0L

    private fun read(players: List<Target>, field: IntArray, center: IntArray = field): String? {
        matcher.update(++tick, field, center)
        return matcher.identify(tick, players, true)
    }

    @Test fun minorBandRedWrapDimLightAndOcclusion() {
        val striped = image { x, y -> if (y in 7..9) Color.WHITE else red[x] }
        val profile = patch(striped, red)
        val players = listOf(Target("A", profile), Target("B", patch(blue)))
        val dim = image { _, _ -> Color.rgb(112, 5, 0) }
        assertTrue(profile.conflicts(patch(dim)))
        assertEquals("A", read(players, dim))
        assertEquals("B", read(players, blue))
        val partial = image { x, _ -> if (x < 9) Color.BLACK else red[x] }
        assertEquals("A", read(players, partial, red))
        assertNull(read(players, partial, blue))
        assertNull(read(players, image { _, _ -> Color.GRAY }))
        assertThrows(IllegalArgumentException::class.java) { patch(image { _, _ -> Color.WHITE }) }
    }

    @Test fun localPatternsAndSharedColors() {
        val shirt = Profile(Method.CLOTHING, listOf(sample(cloth)))
        val players = listOf(Target("B", shirt))
        assertEquals("B", read(players, cloth))
        val dim = image { x, _ -> if (x % 8 < 4) Color.rgb(0,0,138) else Color.rgb(140,140,0) }
        assertEquals("B", read(players, dim))
        assertNull(read(players, blue))
        assertNull(read(players, cloth, red))
        assertNull(read(players, image { x, _ -> if (x < 16) Color.BLUE else Color.YELLOW }))
        assertNull(read(players, image { x, _ -> if (x % 8 < 4) Color.BLUE else Color.GREEN }))
        assertTrue(shirt.conflicts(Profile.decode(shirt.encode())))
    }

    @Test fun missingAmbiguousAndExpiredEvidence() {
        val a = Target("A", patch(red))
        val players = listOf(a)
        assertNull(matcher.identify(1, players))
        assertNull(read(players + Target("B", patch(red)), red))
        // An identical chair produces the same evidence as the patch.
        assertEquals("A", read(players, red))
        assertNull(matcher.identify(tick + 150_000_001L, players, true))
        assertNull(matcher.identify(tick - 1, players))
        matcher.update(tick - 1, red, red)
        assertNull(matcher.identify(tick, players))
    }
}
