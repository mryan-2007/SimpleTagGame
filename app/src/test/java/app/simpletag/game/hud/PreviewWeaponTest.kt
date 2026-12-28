package app.simpletag.game.hud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewWeaponTest {
    @Test
    fun acceptsSingleShotsAtCooldownBoundaryAndBlocksShotsDuringManualReload() {
        val weapon = PreviewWeapon()
        assertFalse(weapon.reload(0))
        assertTrue(weapon.fire(0))
        assertFalse(weapon.fire(274))
        assertTrue(weapon.fire(275))
        assertEquals(13, weapon.rounds)
        assertTrue(weapon.reload(300))
        assertFalse(weapon.reload(301))
        assertEquals(0.5f, weapon.update(1_300) ?: -1f, 0f)
        assertFalse(weapon.fire(2_299))
        assertTrue(weapon.fire(2_300))
        assertEquals(14, weapon.rounds)
    }

    @Test
    fun emptyMagazineAutomaticallyReloadsAndRejectsFurtherShotsUntilFull() {
        val weapon = PreviewWeapon()
        repeat(15) { assertTrue(weapon.fire(it * 275L)) }
        assertEquals(0, weapon.rounds)
        assertFalse(weapon.fire(5_849))
        assertNull(weapon.update(5_850))
        assertEquals(15, weapon.rounds)
    }
}
