package app.simpletag.game

import app.simpletag.game.network.*
import app.simpletag.game.vision.*
import app.simpletag.game.network.Room.Action.*
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ServerHandshake
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class RoomTest {
    private val local = InetAddress.getByName("127.0.0.1")
    private val rooms = mutableListOf<Room>()
    @Volatile private var now = 0L

    @Test fun privateResultsReclaimHandoffAndFreshRematch() {
        val a = Phone("A")
        val b = Phone("B")
        a.room.host()
        a.approve(b)
        val first = a.view.me
        val second = b.view.me
        a.room.manage(SWITCH, second)
        a.room.register(first, patch(0))
        a.room.register(second, patch(80))
        b.await { it.lobby?.players?.all { p -> p.registered } == true }
        a.room.ready(true)
        b.room.ready(true)
        a.await { it.lobby?.canStart == true }
        a.room.manage(START)
        val seat = b.await { it.fight != null }
        val round = seat.fight!!.round
        val late = Phone("C")
        late.connect(a)
        late.await { it.ended && it.status.startsWith("Match in progress") }
        now = 3000
        b.room.input(Claim(round, 1, first))
        a.await { it.fight?.hp == 75 }
        b.await { it.fight?.run { hit && hp == 100 && ammo == 14 } == true }
        now = 3275
        b.room.input(Claim(round, 1, first))
        b.room.input(Claim(round, 2))
        b.await { it.fight?.ammo == 13 }
        b.room.close()
        a.await { it.fight?.run { paused && second in missing && hp == 75 } == true }
        val address = InetSocketAddress(local, a.view.port)
        val impostor = Phone("B")
        impostor.room.join(address, "wrong")
        impostor.await { it.ended && it.status.startsWith("Seat unavailable") }
        val back = Phone("B")
        back.room.join(address, seat.credential)
        back.await { it.me == second && it.fight?.run { paused && ammo == 13 && missing.isEmpty() } == true }
        a.room.manage(TRANSFER, second)
        back.await { it.hosting && !it.frozen && it.fight?.paused == true }
        a.await { !it.hosting && it.fight?.hp == 75 }
        back.room.manage(RESUME)
        a.await { it.fight?.active == true }
        repeat(3) {
            now += 275
            back.room.input(Claim(round, it + 3L, first))
            a.await { v -> v.fight?.hp == 50 - it * 25 }
        }
        assertEquals(true, a.view.fight?.winner)
        back.room.manage(RESTART)
        a.await { it.fight?.run { this.round != round && hp == 100 && kills.isEmpty() } == true }
        back.room.manage(END)
        a.await { it.fight == null && it.lobby?.players?.all { p -> p.registered && !p.ready } == true }
    }


    private inner class Phone(val name: String, code: String = "A123") {
        @Volatile var view = RoomView("")
        val room = Room(local, code, name, clock = { now }) { view = it }.also { rooms.add(it) }

        fun await(condition: (RoomView) -> Boolean): RoomView {
            val start = System.nanoTime()
            while (System.nanoTime() - start < 6_000_000_000L) {
                val snapshot = view
                if (condition(snapshot)) return snapshot
                Thread.sleep(10)
            }
            error("$name timed out with $view")
        }

        fun connect(host: Phone) {
            room.join(InetSocketAddress(local, host.await { it.port > 0 }.port))
        }

        fun approve(guest: Phone) {
            guest.connect(this)
            val request = await { it.requests.any { p -> p.name == guest.name } }
                .requests.single { it.name == guest.name }
            room.manage(APPROVE, request.id)
            guest.await { it.lobby != null }
        }
    }

    @After fun cleanup() = rooms.forEach { it.close() }

    @Test fun admissionLockKickAndHostLoss() {
        val host = Phone("A")
        host.room.host()
        fun refused(name: String, reason: String, code: String = "A123") {
            val guest = Phone(name, code)
            guest.connect(host)
            guest.await { it.status.startsWith(reason) && it.lobby == null }
        }
        refused("Guest", "Wrong room", "FFFF")
        refused("a", "Nickname taken")
        val pending = Phone("B")
        pending.connect(host)
        pending.await { it.status.startsWith("Waiting") }
        refused("b", "Nickname taken")
        host.room.manage(REJECT, host.await { it.requests.isNotEmpty() }.requests.single().id)
        pending.await { it.status.startsWith("Host declined") }
        val b = Phone("B")
        host.approve(b)
        host.room.manage(LOCK)
        b.await { it.lobby?.locked == true }
        refused("C", "Lobby locked")
        host.room.manage(LOCK)
        b.await { it.lobby?.locked == false }
        host.approve(Phone("C"))
        host.approve(Phone("D"))
        refused("E", "Room full")
        host.room.manage(KICK, b.view.me)
        b.await { it.status.startsWith("Removed") }
        val e = Phone("E")
        host.approve(e)
        host.room.close()
        e.await { it.status.startsWith("Host disconnected") && it.lobby == null }
    }

    private fun patch(hue: Int): Profile {
        val data = FloatArray(32)
        data[0] = 1f
        data[29] = hue.toFloat()
        data[30] = 1f
        return Profile(Method.PATCH, List(5) { Sample(data, ByteArray(512)) })
    }

    @Test fun registrationIsHostOnlyAndRejectsRedSeamConflict() {
        val a = Phone("A")
        a.room.host()
        val b = Phone("B")
        a.approve(b)
        a.room.register(a.view.me, patch(179))
        b.await { it.lobby?.players?.first()?.profile == patch(179) }
        b.room.register(b.view.me, patch(90))
        b.room.ready(true)
        a.await { it.lobby?.players?.last()?.ready == true }
        a.room.register(b.view.me, patch(2))
        assertFalse(a.await { it.status.startsWith("Too similar") }.lobby!!.players.last().registered)
        a.room.register(b.view.me, patch(90))
        b.await { it.lobby?.players?.last()?.run { registered && !ready } == true }
        a.room.register(b.view.me, null)
        b.await { it.lobby?.players?.last()?.registered == false }
        assertThrows(IllegalArgumentException::class.java) { Profile.decode("PATCH,AAAA") }
        assertThrows(IllegalArgumentException::class.java) { Profile(Method.PATCH, emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { Profile(Method.PATCH, patch(1).samples.take(1) + patch(2).samples) }
    }

    @Test fun transfersFrozenRosterAndAuthorityWithThreeClients() {
        val a = Phone("A")
        a.room.host()
        val b = Phone("B")
        val c = Phone("C")
        val d = Phone("D")
        listOf(b, c, d).forEach { a.approve(it) }
        a.room.manage(SWITCH, b.view.me)
        a.room.manage(SWITCH, c.view.me)
        a.room.manage(LOCK)
        listOf(a,b,c,d).forEach { it.room.ready(true) }
        val pending = a.await { it.lobby?.run { locked && players.all { p -> p.ready } } == true }.lobby!!
        assertFalse(pending.canStart)
        pending.players.forEachIndexed { i, player -> a.room.register(player.id, patch(i * 40)) }
        listOf(a,b,c,d).forEach { phone ->
            phone.await { it.lobby?.players?.all { p -> p.registered && !p.ready } == true }
        }
        listOf(a,b,c,d).forEach { it.room.ready(true) }
        val before = a.await { it.lobby?.canStart == true }.lobby!!
        assertTrue(before.canStart)
        a.room.manage(TRANSFER, b.view.me)
        val after = before.copy(host = b.view.me, epoch = 2)
        listOf(a,b,c,d).forEach { phone -> phone.await { it.lobby == after && !it.frozen } }
        a.room.manage(LOCK)
        b.room.manage(KICK, d.view.me)
        d.await { it.status.startsWith("Removed") }
        c.room.close()
        a.await { it.lobby?.players?.size == 2 && it.lobby.locked }
        b.room.manage(LOCK)
        a.await { it.lobby?.locked == false }
        b.approve(Phone("E"))
    }

    private fun rogue(host: Phone, inbox: LinkedBlockingQueue<String>): WebSocketClient {
        val port = host.await { it.port > 0 }.port
        val client = object : WebSocketClient(URI("ws://127.0.0.1:$port/")) {
            override fun onOpen(handshake: ServerHandshake) = send("JOIN\tA123\tX")
            override fun onMessage(text: String) { inbox.offer(text) }
            override fun onError(ex: Exception) = Unit
            override fun onClose(code: Int, reason: String, remote: Boolean) = Unit
        }
        assertTrue(client.connectBlocking(4, TimeUnit.SECONDS))
        host.room.manage(APPROVE, host.await { it.requests.isNotEmpty() }.requests.single().id)
        assertEquals("WAIT", inbox.poll(4, TimeUnit.SECONDS))
        return client
    }

    @Test fun unauthorizedCommandReplayAndFailedTransfer() {
        val a = Phone("A")
        a.room.host()
        val b = Phone("B")
        a.approve(b)
        for (action in listOf("LOCK", "READY", "TRANSFER")) {
            val inbox = LinkedBlockingQueue<String>()
            val client = rogue(a, inbox)
            try {
                val (_, id, key) = inbox.poll(4, TimeUnit.SECONDS)!!.split('\t')
                assertTrue(inbox.poll(4, TimeUnit.SECONDS)!!.startsWith("STATE"))
                when (action) {
                    "TRANSFER" -> {
                        a.room.manage(TRANSFER, id)
                        assertTrue(inbox.poll(4, TimeUnit.SECONDS)!!.startsWith("PREPARE"))
                        client.send("$key\t1\tFAIL\t0")
                        a.await { it.status.startsWith("Transfer failed") && it.hosting && !it.frozen }
                    }
                    else -> {
                        val message = "$key\t1\t$action\ttrue"
                        client.send(message)
                        if (action == "READY") {
                            assertTrue(inbox.poll(4, TimeUnit.SECONDS)!!.startsWith("STATE"))
                            client.send(message)
                        }
                        assertTrue(inbox.poll(4, TimeUnit.SECONDS)!!.startsWith("ERROR"))
                    }
                }
            } finally {
                client.close()
            }
            a.await { it.lobby?.players?.size == 2 && !it.lobby.locked }
        }
        a.room.manage(LOCK)
        b.await { it.lobby?.locked == true }
    }

    @Test fun discoveryMatchesExactCodeAndRejectsAmbiguity() {
        val lookup = CodeLookup("AB12")
        assertFalse(lookup.found("ST-AB13-first-1"))
        assertTrue(lookup.found("ST-AB12-first-1"))
        assertFalse(lookup.found("ST-AB12-first-1"))
        assertFalse(lookup.conflicts("first"))
        assertTrue(lookup.found("ST-AB12-other-1"))
        assertTrue(lookup.collision)
        assertTrue(lookup.conflicts("first"))
        assertNull(lookup.single)
        lookup.lost("ST-AB12-other-1")
        assertEquals("ST-AB12-first-1", lookup.single)
    }

    @Test fun pickerIsDifferentFromMinimize() {
        val lifetime = RoomLifetime()
        assertTrue(lifetime.disconnectOnStop())
        lifetime.pickerOpened()
        assertFalse(lifetime.disconnectOnStop())
        lifetime.pickerReturned()
        assertTrue(lifetime.disconnectOnStop())
    }
}
