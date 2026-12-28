package app.simpletag.game.vision

import app.simpletag.game.network.RoomView
import app.simpletag.game.network.WifiLobby

// Main-thread bridge. Only the lobby owns the room and its lifetime.
internal object PreviewSession {
    var targets = emptyList<Target>()
    var disconnect: (() -> Unit)? = null
    var wifi: WifiLobby? = null
    var view: RoomView? = null
    var listener: ((RoomView?) -> Unit)? = null

    fun publish(value: RoomView?) {
        view = value
        listener?.invoke(value)
    }

    fun clear() {
        publish(null)
        listener = null
        wifi = null
        disconnect = null
        targets = emptyList()
    }
}
