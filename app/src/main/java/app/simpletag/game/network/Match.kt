package app.simpletag.game.network

import app.simpletag.game.hud.PreviewWeapon

internal data class Claim(val round: String, val number: Long, val target: String = "") {
    fun encode() = "$round,$number,$target"
    companion object {
        fun decode(value: String): Claim {
            val (round, number, target) = value.split(',')
            return Claim(round, number.toLong(), target)
        }
    }
}

// Private snapshot for one seat. All time values are relative to the host game clock.
internal data class Fight(
    val round: String,
    val countdown: Long,
    val paused: Boolean,
    val winner: Boolean?,
    val missing: Set<String>,
    val kills: List<Pair<String, String>>,
    val hp: Int,
    val ammo: Int,
    val cooldown: Long,
    val reload: Long,
    val sequence: Long,
    val hit: Boolean = false
) {
    val active get() = !paused && countdown == 0L && winner == null && hp > 0
    fun encode() = listOf(round, countdown, paused, winner, missing.joinToString(","),
        kills.joinToString(",") { it.first + ":" + it.second }, hp, ammo, cooldown, reload, sequence, hit)
        .joinToString("|")

    companion object {
        fun decode(value: String): Fight {
            val f = value.split('|')
            return Fight(f[0], f[1].toLong(), f[2].toBooleanStrict(),
                if (f[3] == "null") null else f[3].toBooleanStrict(),
                f[4].split(',').filter(String::isNotEmpty).toSet(),
                f[5].split(',').filter(String::isNotEmpty).map { it.substringBefore(':') to it.substringAfter(':') },
                f[6].toInt(), f[7].toInt(), f[8].toLong(), f[9].toLong(), f[10].toLong(), f[11].toBooleanStrict())
        }
    }
}

// Only the room queue owns this object. Timers advance together, including during countdown.
internal class Match(private val roster: List<Player>, now: Long, saved: List<Fight>? = null) {
    private class Life(snapshot: Fight?) {
        var hp = snapshot?.hp ?: 100
        var sequence = snapshot?.sequence ?: 0L
        val gun = PreviewWeapon().apply {
            if (snapshot != null) restore(0, snapshot.ammo, snapshot.cooldown, snapshot.reload)
        }
    }
    private val lives = roster.mapIndexed { i, p -> p.id to Life(saved?.get(i)) }.toMap()
    private val round = saved?.first()?.round ?: token()
    private val kills = saved?.first()?.kills.orEmpty().toMutableList()
    private val missing = mutableSetOf<String>()
    private var start = now
    private var elapsed = 0L
    private val delay = saved?.first()?.countdown ?: 3000L
    private var paused = saved != null
    private var winner: Boolean? = null

    private fun time(now: Long) = elapsed + if (paused || winner != null) 0 else now - start

    fun pause(now: Long, value: Boolean) {
        if (paused == value || winner != null || missing.isNotEmpty()) return
        elapsed = time(now)
        start = now
        paused = value
    }

    fun disconnect(id: String, now: Long) {
        pause(now, true)
        missing.add(id)
    }

    fun reconnect(id: String) = missing.remove(id)

    fun view(id: String, now: Long, hit: Boolean = false): Fight {
        val life = lives.getValue(id)
        val t = time(now)
        life.gun.update(t)
        return Fight(round, (delay - t).coerceAtLeast(0), paused, winner, missing.toSet(), kills.toList(),
            life.hp, life.gun.rounds, life.gun.cooldownLeft(t), life.gun.reloadLeft(t), life.sequence, hit)
    }

    enum class Result { REJECTED, MISS, HIT, RELOAD }

    fun apply(id: String, claim: Claim, now: Long): Result {
        val life = lives[id] ?: return Result.REJECTED
        if (claim.round != round || claim.number <= life.sequence) return Result.REJECTED
        life.sequence = claim.number
        val t = time(now)
        if (paused || t < delay || winner != null || life.hp == 0) return Result.REJECTED
        if (claim.target == "reload") return if (life.gun.reload(t)) Result.RELOAD else Result.REJECTED
        if (!life.gun.fire(t)) return Result.REJECTED
        val victim = lives[claim.target] ?: return Result.MISS
        if (victim === life || victim.hp == 0) return Result.MISS
        victim.hp -= 25
        if (victim.hp == 0) {
            kills.add(id to claim.target)
            val teams = roster.filter { lives.getValue(it.id).hp > 0 }.map { it.bravo }.distinct()
            if (teams.size == 1) {
                elapsed = t
                winner = teams.single()
            }
        }
        return Result.HIT
    }
}
