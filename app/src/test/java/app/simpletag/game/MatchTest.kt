package app.simpletag.game

import app.simpletag.game.network.*
import app.simpletag.game.network.Match.Result.*
import org.junit.Assert.*
import org.junit.Test

class MatchTest {
    private val players = listOf(Player("a", "A"), Player("b", "B", true))
    private val game = Match(players, 0)
    private val round = game.view("a", 0).round
    private var number = 0L
    private fun fire(time: Long, target: String = "", id: String = "a", match: Match = game) =
        match.apply(id, Claim(round, ++number, target), time)

    @Test fun countdownCooldownManualReloadAndReplay() {
        assertEquals(3000L, game.view("a", 0).countdown)
        assertEquals(REJECTED, fire(2999, "b"))
        assertEquals(MISS, fire(3000))
        assertEquals(14, game.view("a", 3000).ammo)
        assertEquals(REJECTED, fire(3274, "b"))
        assertEquals(HIT, fire(3275, "b"))
        assertEquals(REJECTED, game.apply("a", Claim(round, number, "b"), 3550))
        assertEquals(REJECTED, game.apply("a", Claim("old", 99, "b"), 3550))
        assertEquals(REJECTED, fire(3550, "b", "unknown"))
        assertEquals(75, game.view("b", 3550).hp)
        assertEquals(RELOAD, fire(3550, "reload"))
        assertEquals(REJECTED, fire(5549))
        assertEquals(MISS, fire(5550, "a"))
        assertEquals(14, game.view("a", 5550).ammo)
        assertEquals(100, game.view("a", 5550).hp)
    }

    @Test fun emptyMagazineAndPauseFreezeAcrossHandoff() {
        repeat(15) { assertEquals(MISS, fire(3000 + it * 275L)) }
        val empty = 6850L
        assertEquals(0, game.view("a", empty).ammo)
        game.pause(empty + 600, true)
        assertEquals(REJECTED, fire(15000, "b"))
        val saved = players.map { Fight.decode(game.view(it.id, 16000).encode()) }
        assertEquals(1400L, saved.first().reload)
        val restored = Match(players, 200, saved)
        restored.pause(300, false)
        assertEquals(REJECTED, fire(1699, match = restored))
        assertEquals(MISS, fire(1700, match = restored))
        assertEquals(14, restored.view("a", 1700).ammo)
    }

    @Test fun finalShotsResolveOnceInQueueOrder() {
        repeat(3) {
            val t = 3000 + it * 275L
            assertEquals(HIT, fire(t, "b"))
            assertEquals(HIT, fire(t, "a", "b"))
        }
        assertEquals(HIT, fire(3825, "a", "b"))
        assertEquals(REJECTED, fire(3825, "b"))
        assertEquals(REJECTED, fire(5000, "a", "b"))
        assertEquals(true, game.view("a", 5000).winner)
        assertEquals(25, game.view("b", 5000).hp)
        assertEquals(listOf("b" to "a"), game.view("b", 5000).kills)
    }

    @Test fun fullFriendlyDamageAndOneLife() {
        val team = Match(players + Player("c", "C"), 0)
        val id = team.view("a", 0).round
        repeat(4) { assertEquals(HIT, team.apply("a", Claim(id, it + 1L, "c"), 3000 + it * 275L)) }
        assertEquals(0, team.view("c", 5000).hp)
        assertNull(team.view("a", 5000).winner)
        assertEquals(REJECTED, team.apply("c", Claim(id, 1, "b"), 5000))
        assertEquals(MISS, team.apply("a", Claim(id, 5, "c"), 5000))
        assertEquals(100, team.view("b", 5000).hp)
        assertEquals(1, team.view("a", 5000).kills.size)
    }
}
