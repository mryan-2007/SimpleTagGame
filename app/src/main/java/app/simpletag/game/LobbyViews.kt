package app.simpletag.game

import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import app.simpletag.game.network.Room.Action
import app.simpletag.game.network.RoomView
import app.simpletag.game.network.WifiLobby

internal fun MainActivity.renderLobby(view: RoomView, wifi: WifiLobby) {
    val room = view.lobby
    val host = view.hosting
    val enabled = room != null && !view.frozen
    findViewById<TextView>(R.id.network_status).text = view.status
    if (room != null) {
        findViewById<TextView>(R.id.title).setText(if (host) R.string.host_lobby else R.string.join_lobby)
        findViewById<TextView>(R.id.entered_code).text = getString(R.string.room, room.code)
    }
    findViewById<View>(R.id.host_controls).visibility = if (host) View.VISIBLE else View.GONE
    findViewById<Button>(R.id.lock).apply {
        setText(if (room?.locked == true) R.string.unlock else R.string.lock_lobby)
        isEnabled = host && enabled
        setOnClickListener { wifi.manage(Action.LOCK) }
    }
    findViewById<View>(R.id.start_match).isEnabled = host && enabled && room?.canStart == true
    findViewById<View>(R.id.start_match).setOnClickListener { wifi.manage(Action.START) }
    val readyNow = room?.players?.find { it.id == view.me }?.ready == true
    findViewById<Button>(R.id.ready).apply {
        isEnabled = enabled
        setText(if (readyNow) R.string.unready else R.string.ready)
        setOnClickListener { markReady(!readyNow) }
    }

    fun column(id: Int) = findViewById<LinearLayout>(id).apply { removeAllViews() }
    fun LinearLayout.label(value: String, heading: Boolean = false) {
        addView(TextView(context, null, 0, if (heading) R.style.TagHeading else R.style.TagBody).apply {
            text = value
            textSize = if (heading) 21f else 16f
        }, LinearLayout.LayoutParams(0, -2, 1f))
    }
    fun LinearLayout.row() = LinearLayout(context).also {
        it.gravity = android.view.Gravity.CENTER_VERTICAL
        addView(it)
    }
    fun LinearLayout.control(title: Int, action: Action, id: String) {
        addView(Button(context, null, 0, R.style.TagButton).apply {
            setText(title)
            isEnabled = enabled
            setOnClickListener { wifi.manage(action, id) }
        })
    }

    val requests = column(R.id.requests)
    if (host) for (request in view.requests) with(requests.row()) {
        label(request.name, true)
        control(R.string.approve, Action.APPROVE, request.id)
        control(R.string.decline, Action.REJECT, request.id)
    }
    for (bravo in listOf(false, true)) {
        val team = getString(if (bravo) R.string.bravo_team else R.string.alpha_team)
        val column = column(if (bravo) R.id.bravo else R.id.alpha)
        column.row().label(team, true)
        val players = room?.players.orEmpty().filter { it.bravo == bravo }
        if (players.isEmpty()) column.row().label(getString(R.string.empty_team))
        for (player in players) {
            fun LinearLayout.card() {
                if (host && enabled) setOnClickListener {
                    registration = Registration(this@renderLobby, wifi, player).also { it.open() }
                }
            }
            val leader = player.id == room?.host
            with(column.row()) {
                card()
                label(if (leader) getString(R.string.host_name, player.name) else player.name, true)
                if (host) control(R.string.change_team, Action.SWITCH, player.id)
            }
            val status = getString(if (player.ready) R.string.ready else R.string.not_ready)
            with(column.row()) {
                card()
                val profile = player.profile
                if (profile == null) {
                    label(getString(if (host) R.string.pending else R.string.awaiting, team, status))
                } else {
                    val size = (44 * resources.displayMetrics.density).toInt()
                    addView(android.widget.ImageView(context).apply {
                        setImageBitmap(profile.samples.first().icon())
                    }, size, size)
                    label("$team · ${profile.method.name} ×${profile.samples.size} · $status")
                }
            }
            if (host && !leader) with(column.row()) {
                control(R.string.kick, Action.KICK, player.id)
                control(R.string.transfer, Action.TRANSFER, player.id)
            }
        }
    }
}
