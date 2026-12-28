package app.simpletag.game.network

import app.simpletag.game.navigation.EntryValidation
import org.java_websocket.WebSocket
import org.java_websocket.client.WebSocketClient
import org.java_websocket.drafts.Draft_6455
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.handshake.ServerHandshake
import org.java_websocket.server.WebSocketServer
import java.net.InetAddress
import app.simpletag.game.vision.Profile
import java.net.InetSocketAddress
import java.net.URI
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

internal const val UNREACHABLE = "Room unreachable. Check the code, allow local network access and use the same non-guest Wi-Fi with device isolation off."
internal const val DENIED = "Network access denied. Allow local network or nearby devices in app settings and retry."
private const val LOST = "Host disconnected. Room ended. Go back to create or join a room."
private fun draft() = Draft_6455(emptyList(), 24576)

// One queue owns both ends during a transfer. Socket callbacks only enqueue events.
internal class Room(
    private val local: InetAddress,
    private val code: String,
    private val nickname: String,
    private val factory: SocketFactory = SocketFactory.getDefault(),
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val changed: (RoomView) -> Unit
) {
    private val queue = Executors.newSingleThreadScheduledExecutor()
    private var server: Listener? = null
    private var current: Link? = null
    private var next: Link? = null
    private var state: Lobby? = null
    private var me = token()
    private var transfer: Transfer? = null
    private var closed = false
    private var match: Match? = null
    private var fight: Fight? = null
    private val absent = mutableMapOf<String, String>()

    private class Seat(val player: Player, val key: String = token(), var sequence: Long = 0)
    private val peers = mutableMapOf<WebSocket, Seat>()
    private val waiting = mutableMapOf<WebSocket, Player>()

    private class Transfer(val target: String, val tickets: Map<String, String>) {
        var committed = false
        val acknowledged = mutableSetOf<String>()
    }

    private fun post(delay: Long = 0, work: () -> Unit) {
        try {
            queue.schedule({ if (!closed) work() }, delay, TimeUnit.MILLISECONDS)
        } catch (_: RejectedExecutionException) {
            // Late socket callback after teardown.
        }
    }

    private fun render(message: String = if (state?.locked == true) "Lobby locked" else "Lobby open") {
        changed(RoomView(message, state, me, waiting.values.toList(), transfer != null,
            if (state?.host == me) server?.port ?: 0 else 0, fight = fight, credential = current?.key))
    }

    fun host() = post {
        state = Lobby(code, me, listOf(Player(me, nickname)))
        listen()
    }

    fun join(address: InetSocketAddress, credential: String? = null) = post {
        render("Connecting…")
        current = connect(address, if (credential == null) "JOIN\t$code\t$nickname"
            else "BACK\t$code\t$nickname\t$credential")
    }

    fun close() = post { finish(null) }

    private fun finish(reason: String?) {
        closed = true
        current?.close()
        next?.close()
        server?.shutdown()
        peers.clear()
        waiting.clear()
        state = null
        match = null
        fight = null
        absent.clear()
        transfer = null
        if (reason != null) changed(RoomView(reason, ended = true))
        queue.shutdownNow()
    }

    fun register(id: String, profile: Profile?) = post {
        val room = state ?: return@post
        if (fight != null || room.host != me || transfer != null || room.players.none { it.id == id }) return@post
        if (profile != null && room.players.any {
                it.id != id && it.profile?.conflicts(profile) == true
            }) return@post render("Too similar to another player. Choose a distinct appearance.")
        publish(room.copy(players = room.players.map {
            if (it.id == id) it.copy(profile = profile, ready = false) else it
        }))
    }

    fun ready(value: Boolean) = post {
        if (transfer == null) {
            if (current == null) setReady(me, value) else current?.command("READY", value.toString())
        }
    }

    private fun setReady(id: String, value: Boolean) {
        if (match != null) return
        val room = state ?: return
        publish(room.copy(players = room.players.map { if (it.id == id) it.copy(ready = value) else it }))
    }

    fun input(claim: Claim) = post {
        if (transfer != null || fight == null) return@post
        if (current == null) resolve(me, claim) else current?.command("INPUT", claim.encode())
    }

    private fun resolve(id: String, claim: Claim) {
        val game = match ?: return
        val now = clock()
        val result = game.apply(id, claim, now)
        sync(now, if (result == Match.Result.HIT) id else null, if (result == Match.Result.HIT) null else id)
    }

    private fun sync(now: Long, shooter: String? = null, only: String? = null) {
        val game = match ?: return
        peers.forEach { (socket, seat) ->
            val id = seat.player.id
            if (only == null || only == id) socket.tell("GAME\t" + game.view(id, now, id == shooter).encode())
        }
        if (only == null || only == me) {
            fight = game.view(me, now, shooter == me)
            render()
            fight = fight?.copy(hit = false)
        }
    }

    private var timer = 0L
    private fun countdown(game: Match) {
        val generation = ++timer
        val view = fight ?: return
        if (view.paused || view.countdown == 0L) return
        post(minOf(view.countdown, 1000L)) {
            if (timer == generation && match === game && transfer == null && !game.view(me, clock()).paused) {
                sync(clock())
                countdown(game)
            }
        }
    }

    enum class Action { START, PAUSE, RESUME, RESTART, END, APPROVE, REJECT, SWITCH, KICK, LOCK, TRANSFER }

    fun manage(action: Action, id: String = "") = post {
        val room = state ?: return@post
        if (room.host != me || transfer != null) return@post
        val game = match
        if (game != null && action !in listOf(Action.PAUSE, Action.RESUME, Action.RESTART,
                Action.END, Action.TRANSFER)) return@post
        val request = waiting.entries.firstOrNull { it.value.id == id }
        val peer = peers.entries.firstOrNull { it.value.player.id == id }
        val now = clock()
        when (action) {
            Action.START, Action.RESTART -> {
                if (!room.canStart || absent.isNotEmpty() || (action == Action.RESTART) != (game != null)) return@post
                waiting.keys.toList().forEach { it.reject("Match in progress.") }
                val fresh = Match(room.players, now)
                match = fresh
                sync(now)
                countdown(fresh)
            }
            Action.PAUSE, Action.RESUME -> if (game != null) {
                val before = game.view(me, now)
                game.pause(now, action == Action.PAUSE)
                sync(now)
                if (before.paused && !game.view(me, now).paused) countdown(game)
            }
            Action.END -> if (game != null) {
                match = null
                fight = null
                val retained = room.players.filter { it.id !in absent }.map { it.copy(ready = false) }
                absent.clear()
                publish(room.copy(players = retained))
            }
            Action.APPROVE -> if (request != null && !room.locked && room.players.size < 4) {
                val player = waiting.remove(request.key)!!
                val seat = Seat(player)
                peers[request.key] = seat
                request.key.tell("SEAT\t$id\t${seat.key}")
                publish(room.copy(players = room.players + player))
            }
            Action.REJECT -> request?.key?.reject("Host declined. Go back to retry.")
            Action.SWITCH -> publish(room.copy(players = room.players.map {
                if (it.id == id) it.copy(bravo = !it.bravo) else it
            }))
            Action.KICK -> peer?.key?.reject("Removed by host. Go back to join another room.")
            Action.LOCK -> {
                waiting.keys.toList().forEach { it.reject("Lobby locked. Ask the host to unlock it.") }
                publish(room.copy(locked = !room.locked))
            }
            Action.TRANSFER -> if (peer != null && absent.isEmpty() && fight?.winner == null) {
                if (game != null) {
                    game.pause(now, true)
                    sync(now)
                }
                if (waiting.isNotEmpty()) return@post render("Approve or decline pending requests first.")
                val tickets = room.players.filter { it.id != id }.associate { it.id to token() }
                freeze(id, tickets)
                peer.key.tell("PREPARE\t" + tickets.values.joinToString("\t"))
            }
        }
    }

    private fun publish(room: Lobby) {
        state = room
        val message = "STATE\t" + room.encode()
        peers.keys.forEach { it.tell(message) }
        render()
    }

    private fun WebSocket.tell(message: String) {
        if (isOpen) runCatching { send(message) }.onFailure { close() }
    }

    private fun WebSocket.reject(reason: String) {
        tell("ERROR\t$reason")
        close()
        departed(this)
    }

    private fun departed(socket: WebSocket) {
        if (waiting.remove(socket) != null) render()
        val seat = peers.remove(socket) ?: return
        val room = state ?: return
        if (transfer?.committed == true) return
        if (transfer != null) {
            abort()
            if (room.host != me) return
        }
        val game = match
        if (game != null) {
            val now = clock()
            absent[seat.player.id] = seat.key
            game.disconnect(seat.player.id, now)
            sync(now)
            return
        }
        publish(room.copy(players = room.players.filter { it.id != seat.player.id }))
    }

    private fun receive(socket: WebSocket, parts: List<String>) {
        val room = state ?: return
        val seat = peers[socket]
        val move = transfer
        if (seat == null) {
            require(socket !in waiting && socket.isOpen)
            if (move != null && room.host != me) {
                require(parts.size == 4 && parts[0] == "RESUME" && parts[1] == code)
                val id = parts[2]
                require(move.tickets[id] == parts[3] && peers.values.none { it.player.id == id })
                val restored = Seat(room.players.single { it.id == id })
                peers[socket] = restored
                socket.tell("SEAT\t$id\t${restored.key}")
                return
            }
            if (parts[0] == "BACK" && parts.size == 4 && move == null) {
                val player = room.players.find { it.name == parts[2] }
                val game = match
                if (parts[1] != code || game == null || player == null || absent[player.id] != parts[3] ||
                    !game.reconnect(player.id)) return socket.reject("Seat unavailable. Check the room or try again.")
                absent.remove(player.id)
                val restored = Seat(player)
                peers[socket] = restored
                socket.tell("SEAT\t${player.id}\t${restored.key}")
                socket.tell("STATE\t" + room.encode())
                sync(clock())
                return
            }
            require(parts.size == 3 && parts[0] == "JOIN")
            val name = EntryValidation.nickname(parts[2])
            val error = when {
                parts[1] != code -> "Wrong room. Check the four-character code."
                match != null -> "Match in progress."
                room.locked -> "Lobby locked. Ask the host to unlock it."
                move != null -> "Changing host. Try again shortly."
                name == null -> "Invalid nickname. Choose another name."
                (room.players + waiting.values).any { it.name.equals(name, true) } ->
                    "Nickname taken. Go back and choose another."
                room.players.size + waiting.size >= 4 -> "Room full. Try again when a seat opens."
                else -> null
            }
            if (error != null) return socket.reject(error)
            waiting[socket] = Player(token(), name!!)
            socket.tell("WAIT")
            render()
            return
        }
        require(parts.size == 4 && parts[0] == seat.key && parts[1].toLong() == seat.sequence + 1)
        seat.sequence++
        val id = seat.player.id
        when (parts[2]) {
            "ACK" -> {
                require(move != null && move.target == me && parts[3] == room.epoch.toString())
                require(move.acknowledged.add(id))
                if (move.acknowledged.size == move.tickets.size) current?.command("QUORUM", parts[3])
            }
            "INPUT" -> if (move == null) resolve(id, Claim.decode(parts[3]))
            "READY" -> if (move == null) setReady(id, parts[3].toBooleanStrict())
            "PORT" -> {
                require(move != null && move.target == id && next == null)
                val address = socket.remoteSocketAddress.address
                val port = parts[3].toInt()
                require(port in 1024..65535)
                peers.forEach { (other, guest) ->
                    val ticket = move.tickets[guest.player.id]
                    if (ticket != null) other.tell("MOVE\t$id\t${address.hostAddress}\t$port\t$ticket")
                }
                migrate(InetSocketAddress(address, port), move.tickets.getValue(me))
            }
            "QUORUM" -> {
                require(move != null && move.target == id && !move.committed)
                require(next?.key != null && parts[3] == room.epoch.toString())
                move.committed = true
                // Only the acknowledged successor receives the complete private state.
                val now = clock()
                val saved = match?.let { game ->
                    room.players.joinToString("") { "\t" + game.view(it.id, now).encode() }
                }.orEmpty()
                socket.tell("COMMIT$saved")
            }
            "FAIL" -> if (move != null && !move.committed) abort()
            else -> socket.reject("Unauthorized command.")
        }
    }

    private fun freeze(target: String, tickets: Map<String, String>) {
        val move = Transfer(target, tickets)
        transfer = move
        render("Verifying new host…")
        post(10000) {
            if (transfer === move) {
                if (move.committed || current?.isClosed == true) finish(LOST) else abort()
            }
        }
    }

    private fun abort() {
        val move = transfer ?: return
        if (move.committed) return finish(LOST)
        transfer = null
        if (state?.host == me) {
            peers.keys.forEach { it.tell("ABORT") }
        } else {
            current?.command("FAIL", "0")
            stopListener()
        }
        next?.close()
        next = null
        render("Transfer failed. Original host retained. Check Wi-Fi and retry.")
    }

    private fun migrate(address: InetSocketAddress, ticket: String) {
        next = connect(address, "RESUME\t$code\t$me\t$ticket")
    }

    private fun fromHost(link: Link, parts: List<String>) {
        val room = state
        val standby = link === next
        if (link !== current && !standby) return
        if (standby) require(parts.first() in listOf("SEAT", "STATE", "ERROR"))
        when (parts.first()) {
            "WAIT" -> render("Waiting for host approval…")
            "ERROR" -> if (standby) abort() else finish(parts[1])
            "SEAT" -> {
                require(link.key == null && (!standby || parts[1] == me))
                me = parts[1]
                link.key = parts[2]
                if (standby) link.command("ACK", room!!.epoch.toString())
            }
            "GAME" -> {
                require(room != null && link.key != null)
                fight = Fight.decode(parts[1])
                render()
                fight = fight?.copy(hit = false)
            }
            "STATE" -> {
                val update = Lobby.decode(parts.drop(1))
                require(link.key != null && update.code == code && update.players.any { it.id == me })
                if (standby) {
                    require(room != null && update == room.copy(host = transfer!!.target, epoch = room.epoch + 1))
                    current?.close()
                    current = link
                    next = null
                    transfer = null
                    match = null
                    stopListener()
                } else {
                    fight = null
                    require(update.host != me && (room == null || room.epoch == update.epoch))
                }
                state = update
                render()
            }
            "PREPARE" -> {
                require(room != null && transfer == null && parts.size == room.players.size)
                val ids = room.players.map { it.id }.filter { it != me }
                freeze(me, ids.zip(parts.drop(1)).toMap())
                listen()
            }
            "MOVE" -> {
                require(room != null && transfer == null && room.players.any { it.id == parts[1] })
                val address = InetAddress.getByName(parts[2])
                require(sameLan(address))
                freeze(parts[1], emptyMap())
                migrate(InetSocketAddress(address, parts[3].toInt()), parts[4])
            }
            "COMMIT" -> {
                require(room != null && transfer?.target == me && peers.size == room.players.size - 1)
                current?.close()
                current = null
                transfer = null
                if (fight != null) {
                    require(parts.size == room.players.size + 1)
                    match = Match(room.players, clock(), parts.drop(1).map(Fight::decode))
                }
                publish(room.copy(host = me, epoch = room.epoch + 1))
                sync(clock())
            }
            "ABORT" -> abort()
            else -> error("Invalid message")
        }
    }

    private fun stopListener() {
        server?.shutdown()
        server = null
        peers.clear()
        waiting.clear()
    }

    private fun listen() {
        val listener = Listener()
        server = listener
        listener.connectionLostTimeout = 3
        listener.start()
    }

    private inner class Listener : WebSocketServer(InetSocketAddress(local, 0), 1, listOf(draft())) {
        override fun onStart() = post {
            if (server === this) {
                if (transfer == null) render() else current?.command("PORT", port.toString())
            }
        }

        override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
            val address = conn.remoteSocketAddress?.address
            if (connections.size > 10 || address == null || !sameLan(address)) conn.close()
            post(6000) {
                if (server === this && conn !in peers && conn !in waiting) conn.close()
            }
        }

        override fun onMessage(conn: WebSocket, message: String) = post {
            if (server === this && conn.isOpen) {
                try {
                    receive(conn, message.split('\t'))
                } catch (_: RuntimeException) {
                    conn.reject("Invalid room command.")
                }
            }
        }

        override fun onMessage(conn: WebSocket, bytes: ByteBuffer) = conn.close()
        override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) = post {
            if (server === this) departed(conn)
        }

        override fun onError(conn: WebSocket?, ex: Exception) = post {
            if (server === this && conn == null) {
                if (transfer?.target == me) abort()
                else finish(if (ex is SecurityException) DENIED else UNREACHABLE)
            }
        }

        fun shutdown() {
            Thread { runCatching { stop(300) } }.start()
        }
    }

    private fun sameLan(address: InetAddress) = address.isLoopbackAddress == local.isLoopbackAddress &&
        (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress)

    private fun connect(address: InetSocketAddress, hello: String): Link {
        val link = Link(address, hello)
        link.connectionLostTimeout = 3
        link.setSocketFactory(factory)
        link.connect()
        post(6500) {
            if (link === current && state == null && !link.waiting) finish(UNREACHABLE)
        }
        return link
    }

    private inner class Link(address: InetSocketAddress, val hello: String) :
        WebSocketClient(URI("ws://${address.address.hostAddress}:${address.port}/"), draft(), emptyMap(), 4000) {
        var key: String? = null
        var waiting = false
        private var sequence = 0L

        fun command(action: String, value: String) {
            if (isOpen && key != null) runCatching { send("$key\t${++sequence}\t$action\t$value") }
        }

        override fun onOpen(handshake: ServerHandshake) = post {
            if (this === current || this === next) {
                if (isOpen) runCatching { send(hello) }
            } else close()
        }

        override fun onMessage(message: String) = post {
            try {
                waiting = message == "WAIT"
                fromHost(this, message.split('\t'))
            } catch (_: RuntimeException) {
                if (this === next) abort() else finish(LOST)
            }
        }

        override fun onMessage(bytes: ByteBuffer) = close()
        override fun onError(ex: Exception) = post {
            if (ex is SecurityException && this === current) finish(DENIED)
        }

        override fun onClose(code: Int, reason: String, remote: Boolean) = post {
            if (this === next) abort()
            if (this === current) {
                if (next == null) finish(if (state == null) UNREACHABLE else LOST)
                else post(1500) { if (this === current) finish(LOST) }
            }
        }
    }
}
