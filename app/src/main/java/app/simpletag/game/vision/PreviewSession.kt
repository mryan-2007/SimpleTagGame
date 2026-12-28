package app.simpletag.game.vision

// Main-thread bridge between the lobby and its private preview activity.
internal object PreviewSession {
    var targets = emptyList<Target>()
    var disconnect: (() -> Unit)? = null
    fun clear() {
        disconnect = null
        targets = emptyList()
    }
}
