package app.simpletag.game.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.util.concurrent.Executor

private const val TYPE = "_simpletag._tcp."
private const val DISCOVERY = "Discovery unavailable. Check local network permissions, reconnect Wi-Fi and retry."
private const val COLLISION = "Two rooms share this code. Ask one host to reopen with a new code."
private const val WIFI = "Connect to the same private Wi-Fi with IPv4, then go back and retry."

@Suppress("DEPRECATION")
internal class WifiLobby(
    context: Context,
    private val nickname: String,
    entered: String,
    private val credential: String? = null,
    private val display: (RoomView) -> Unit
) {
    private val code = entered.ifEmpty { token().take(4).uppercase() }
    private val hosting = entered.isEmpty()
    private val lookup = CodeLookup(code)
    private val handler = Handler(Looper.getMainLooper())
    private val main = Executor { handler.post(it) }
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)!!
    private val nsd = context.getSystemService(NsdManager::class.java)
    private var network: Network? = null
    private var active = true
    private var searching = false
    private var resolving = false
    private var resolved = false
    private var published: NsdManager.RegistrationListener? = null
    private var snapshot = RoomView("Finding room…")
    private var session: Room? = null
    private val services = mutableMapOf<String, NsdServiceInfo>()

    fun register(id: String, profile: app.simpletag.game.vision.Profile?) { session?.register(id, profile) }
    fun input(claim: Claim) { session?.input(claim) }
    fun ready(value: Boolean) { session?.ready(value) }
    fun manage(action: Room.Action, id: String = "") { session?.manage(action, id) }

    private fun guarded(work: () -> Unit) {
        if (!active) return
        try {
            work()
        } catch (_: SecurityException) {
            fail(DENIED)
        } catch (_: RuntimeException) {
            fail(DISCOVERY)
        }
    }

    private fun later(delay: Long = 0, work: () -> Unit) {
        handler.postDelayed({ guarded(work) }, delay)
    }

    fun start() = guarded {
        val manager = nsd ?: return@guarded fail(DISCOVERY)
        val wifi = connectivity.activeNetwork ?: return@guarded fail(WIFI)
        if (connectivity.getNetworkCapabilities(wifi)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true)
            return@guarded fail(WIFI)
        val address = connectivity.getLinkProperties(wifi)?.linkAddresses?.map { it.address }
            ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress } ?: return@guarded fail(WIFI)
        network = wifi
        connectivity.registerDefaultNetworkCallback(watcher, handler)
        session = Room(address, code, nickname, wifi.socketFactory) { view -> later { update(view) } }
        display(RoomView(if (hosting) "Opening room…" else "Searching Wi-Fi…"))
        if (Build.VERSION.SDK_INT >= 33) {
            manager.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, wifi, main, discovery)
        } else {
            manager.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)
        }
        searching = true
        later(10000) {
            if (hosting && published == null && snapshot.lobby == null) fail(DISCOVERY)
            if (!hosting && !resolving) fail(UNREACHABLE)
        }
    }

    private val watcher = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(lost: Network) {
            if (lost == network) fail(WIFI)
        }
    }

    private val discovery = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) = later {
            if (hosting) session?.host()
        }
        override fun onServiceFound(info: NsdServiceInfo) = later {
            val name = info.serviceName
            if (!lookup.found(name)) return@later
            services[name] = info
            if (hosting) {
                snapshot.lobby?.let { if (lookup.conflicts(it.instance)) fail(COLLISION) }
            } else if (lookup.collision) {
                fail(COLLISION)
            } else if (!resolving) {
                later(1200) { resolve() }
            }
        }
        override fun onServiceLost(info: NsdServiceInfo) = later {
            lookup.lost(info.serviceName)
            services.remove(info.serviceName)
        }
        override fun onStartDiscoveryFailed(type: String, error: Int) = later { fail(DISCOVERY) }
        override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
    }

    private fun resolve() {
        val info = services[lookup.single] ?: return
        if (resolving) return
        resolving = true
        nsd?.resolveService(info, object : NsdManager.ResolveListener {
            override fun onResolveFailed(service: NsdServiceInfo, error: Int) = later { fail(DISCOVERY) }
            override fun onServiceResolved(service: NsdServiceInfo) = later {
                resolved = true
                val address = if (Build.VERSION.SDK_INT >= 34)
                    service.hostAddresses.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
                else service.host
                if (address !is Inet4Address || !address.isSiteLocalAddress || service.port !in 1024..65535 ||
                    (Build.VERSION.SDK_INT >= 33 && service.network?.let { it != network } == true)) {
                    fail(UNREACHABLE)
                } else session?.join(InetSocketAddress(address, service.port), credential)
            }
        })
        later(7000) { if (!resolved) fail(UNREACHABLE) }
    }

    private fun update(view: RoomView) {
        snapshot = view
        val room = view.lobby
        if (view.ended) return fail(view.status)
        if (view.hosting && room != null && published == null) {
            if (lookup.conflicts(room.instance)) return fail(COLLISION)
            advertise("ST-$code-${room.instance}-${room.epoch}", view.port)
        } else if (!view.hosting && room != null) {
            unpublish()
            stopSearch()
        }
        display(view)
    }

    private fun advertise(name: String, port: Int) {
        val info = NsdServiceInfo().apply {
            serviceType = TYPE
            serviceName = name
            this.port = port
            if (Build.VERSION.SDK_INT >= 33) this.network = this@WifiLobby.network
        }
        var confirmed = false
        val registration = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) = later {
                if (published === this) fail(DISCOVERY)
            }
            override fun onServiceRegistered(info: NsdServiceInfo) = later {
                confirmed = true
                if (published === this && info.serviceName != name) fail(COLLISION)
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
        }
        published = registration
        nsd?.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration)
        later(8000) { if (published === registration && !confirmed) fail(DISCOVERY) }
    }

    private fun unpublish() {
        published?.let { runCatching { nsd?.unregisterService(it) } }
        published = null
    }

    private fun stopSearch() {
        if (searching) runCatching { nsd?.stopServiceDiscovery(discovery) }
        searching = false
    }

    private fun fail(message: String) {
        if (!active) return
        close()
        display(RoomView(message))
    }

    fun close() {
        active = false
        session?.close()
        session = null
        handler.removeCallbacksAndMessages(null)
        unpublish()
        stopSearch()
        runCatching { connectivity.unregisterNetworkCallback(watcher) }
    }
}
