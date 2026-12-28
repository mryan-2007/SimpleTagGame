package app.simpletag.game.hud

class PreviewWeapon {
    var rounds = CAPACITY
        private set
    private var shotAt: Long? = null
    private var reloadAt: Long? = null

    fun fire(now: Long): Boolean {
        update(now)
        if (rounds == 0 || reloadAt != null || cooldown(now) > 0f) return false
        shotAt = now
        rounds--
        if (rounds == 0) reload(now)
        return true
    }

    fun reload(now: Long): Boolean {
        update(now)
        if (rounds == CAPACITY || reloadAt != null) return false
        reloadAt = now
        return true
    }

    fun cooldown(now: Long): Float = shotAt?.let {
        (1f - (now - it).toFloat() / COOLDOWN_MS).coerceIn(0f, 1f)
    } ?: 0f

    fun update(now: Long): Float? {
        val started = reloadAt ?: return null
        val elapsed = now - started
        if (elapsed < RELOAD_MS) return elapsed.toFloat() / RELOAD_MS
        rounds = CAPACITY
        reloadAt = null
        return null
    }

    companion object {
        const val CAPACITY = 15
        private const val COOLDOWN_MS = 275
        private const val RELOAD_MS = 2_000
    }
}
