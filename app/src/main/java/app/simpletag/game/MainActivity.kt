package app.simpletag.game

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import app.simpletag.game.vision.PreviewSession
import app.simpletag.game.vision.Target
import android.content.Context
import android.content.Intent
import app.simpletag.game.network.RoomLifetime
import app.simpletag.game.network.RoomView
import app.simpletag.game.network.WifiLobby
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import app.simpletag.game.nativecheck.NativeBridge
import app.simpletag.game.navigation.EntryValidation
import app.simpletag.game.navigation.enterImmersiveMode
import app.simpletag.game.preferences.LocalSettings

class MainActivity : ComponentActivity() {
    private enum class Screen { LOGO, HOME, ENTRY, SETTINGS, LOBBY }

    private lateinit var container: FrameLayout
    private lateinit var settings: LocalSettings
    private var screen = Screen.LOGO
    private var wifi: WifiLobby? = null
    private val lifetime = RoomLifetime()
    internal var registration: Registration? = null
    private var previewing = false
    private var recovery: String? = null
    private val readyPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) wifi?.ready(true)
        else android.widget.Toast.makeText(this, R.string.camera_permission, android.widget.Toast.LENGTH_LONG).show()
    }

    internal fun markReady(value: Boolean) {
        if (value && checkSelfPermission(android.Manifest.permission.CAMERA) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            readyPermission.launch(android.Manifest.permission.CAMERA)
        } else wifi?.ready(value)
    }

    private val camera = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        registration?.camera(it)
    }
    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        lifetime.pickerReturned()
        if (it != null) registration?.photo(it)
    }
    private val preview = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        previewing = false
        PreviewSession.disconnect = null
    }

    internal fun launchPreview(intent: Intent) {
        previewing = true
        PreviewSession.disconnect = ::leaveRoom
        preview.launch(intent)
    }

    internal fun requestCamera() = camera.launch(android.Manifest.permission.CAMERA)
    internal fun pickPhoto() {
        lifetime.pickerOpened()
        try {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (failure: RuntimeException) {
            lifetime.pickerReturned()
            throw failure
        }
    }
    private var joining = false
    private var nickname = ""
    private var roomCode = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
        check(NativeBridge.selfCheck(0x1234) == 0x4173) { "SimpleTag JNI verification failed" }
        settings = LocalSettings(this)
        setContentView(R.layout.activity_main)
        container = findViewById(R.id.screen)
        enterImmersiveMode()
        applyInsets()

        if (savedInstanceState != null) {
            joining = savedInstanceState.getBoolean("joining")
            nickname = savedInstanceState.getString("nickname").orEmpty()
            roomCode = savedInstanceState.getString("roomCode").orEmpty()
            val restored = savedInstanceState.getString("screen")?.let(Screen::valueOf)
            show(if (restored == null || restored == Screen.LOGO) Screen.HOME else if (restored == Screen.LOBBY) Screen.ENTRY else restored)
        } else {
            show(Screen.LOGO)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    @Suppress("DEPRECATION")
    private fun applyInsets() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            container.setOnApplyWindowInsetsListener { view, insets ->
                val safe = insets.getInsets(WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                insets
            }
        } else {
            container.setOnApplyWindowInsetsListener { view, insets ->
                val cutout = insets.displayCutout
                val keyboard = (insets.systemWindowInsetBottom - insets.stableInsetBottom)
                    .coerceAtLeast(0)
                view.setPadding(
                    cutout?.safeInsetLeft ?: 0, cutout?.safeInsetTop ?: 0,
                    cutout?.safeInsetRight ?: 0, maxOf(cutout?.safeInsetBottom ?: 0, keyboard)
                )
                insets
            }
        }
    }

    private fun show(destination: Screen) {
        registration?.close()
        PreviewSession.clear()
        wifi?.close()
        wifi = null
        recovery = null
        screen = destination
        container.removeAllViews()
        val layout = when (screen) {
            Screen.LOGO -> R.layout.screen_logo
            Screen.HOME -> R.layout.screen_home
            Screen.ENTRY -> R.layout.screen_entry
            Screen.SETTINGS -> R.layout.screen_settings
            Screen.LOBBY -> R.layout.screen_lobby
        }
        val content = layoutInflater.inflate(layout, container, false)
        container.addView(content)

        when (screen) {
            Screen.LOGO -> content.animate().alpha(0f).setStartDelay(400).setDuration(170)
                .withEndAction { if (screen == Screen.LOGO && !isFinishing && !isDestroyed) show(Screen.HOME) }
                .start()
            Screen.HOME -> {
                action(R.id.host_game) { openEntry(join = false) }
                action(R.id.join_game) { openEntry(join = true) }
                action(R.id.settings) { show(Screen.SETTINGS) }
            }
            Screen.ENTRY -> bindEntry()
            Screen.SETTINGS -> bindSettings()
            Screen.LOBBY -> bindLobby()
        }
        if (screen != Screen.LOGO && screen != Screen.HOME) {
            action(R.id.back) { goBack() }
        }
    }

    private fun openEntry(join: Boolean) {
        joining = join
        nickname = ""
        roomCode = ""
        show(Screen.ENTRY)
    }

    private fun bindEntry() {
        findViewById<TextView>(R.id.title).setText(if (joining) R.string.join_game else R.string.host_game)
        val name = findViewById<EditText>(R.id.nickname)
        val code = findViewById<EditText>(R.id.room_code)
        name.setText(nickname)
        code.setText(roomCode)
        code.visibility = if (joining) View.VISIBLE else View.GONE
        if (!joining) name.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        val doneInput = if (joining) code else name
        doneInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                findViewById<View>(R.id.open_lobby).performClick()
            } else {
                false
            }
        }
        action(R.id.open_lobby) {
            val validName = EntryValidation.nickname(name.text.toString())
            val validCode = if (joining) EntryValidation.roomCode(code.text.toString()) else ""
            name.error = if (validName == null) getString(R.string.invalid_nickname) else null
            code.error = if (validCode == null) getString(R.string.invalid_room_code) else null
            when {
                validName == null -> name.requestFocus()
                validCode == null -> code.requestFocus()
                else -> {
                    nickname = validName
                    roomCode = validCode
                    hideKeyboard()
                    show(Screen.LOBBY)
                }
            }
        }
    }

    private fun bindLobby() {
        findViewById<TextView>(R.id.title).setText(if (joining) R.string.join_lobby else R.string.host_lobby)
        findViewById<TextView>(R.id.player_name).text = nickname
        if (joining) findViewById<TextView>(R.id.entered_code).text = getString(R.string.entered_code, roomCode)
        connect()
    }

    private fun connect() {
        wifi?.close()
        wifi = WifiLobby(this, nickname, roomCode, recovery) { view ->
            val link = wifi ?: return@WifiLobby
            val room = view.lobby
            if (view.fight != null && room != null) {
                recovery = view.credential
                roomCode = room.code
                registration?.close()
                PreviewSession.wifi = link
                PreviewSession.targets = room.players.mapNotNull { p ->
                    p.profile?.let { profile -> Target(p.name, profile) }
                }
                PreviewSession.publish(view)
                if (!previewing) launchPreview(Intent(this, CameraPreviewActivity::class.java))
            } else {
                if (room != null) recovery = null
                PreviewSession.publish(null)
                registration?.sync(view)
                renderLobby(view, link)
                if (room == null) offerRecovery()
            }
        }
        wifi?.start()
    }

    private fun offerRecovery() {
        if (recovery == null) return
        findViewById<android.widget.Button>(R.id.ready).apply {
            setText(R.string.reconnect)
            isEnabled = true
            setOnClickListener { connect() }
        }
    }

    private fun leaveRoom() {
        registration?.close()
        PreviewSession.clear()
        wifi?.let {
            it.close()
            renderLobby(RoomView(getString(R.string.left_room)), it)
            wifi = null
            offerRecovery()
        }
    }

    override fun onStop() {
        if (!previewing && lifetime.disconnectOnStop()) leaveRoom()
        super.onStop()
    }

    override fun onDestroy() {
        registration?.close()
        PreviewSession.clear()
        wifi?.close()
        wifi = null
        super.onDestroy()
    }

    private fun bindSettings() {
        val volume = findViewById<SeekBar>(R.id.volume)
        val value = findViewById<TextView>(R.id.volume_value)
        volume.progress = settings.volume
        value.text = getString(R.string.volume_percent, volume.progress)
        volume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                value.text = getString(R.string.volume_percent, progress)
                if (fromUser) settings.volume = progress
            }

            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = Unit
        })
        findViewById<Switch>(R.id.haptics).apply {
            isChecked = settings.haptics
            setOnCheckedChangeListener { button, checked ->
                settings.haptics = checked
                if (checked) button.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            }
        }
    }

    private fun action(id: Int, navigate: () -> Unit) {
        findViewById<View>(id).setOnClickListener { button ->
            if (screen != Screen.LOBBY && settings.volume > 0) {
                getSystemService(AudioManager::class.java)
                    .playSoundEffect(AudioManager.FX_KEY_CLICK, settings.volume / 100f)
            }
            if (settings.haptics) button.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            navigate()
        }
    }

    private fun hideKeyboard() {
        val keyboard = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        keyboard.hideSoftInputFromWindow(container.windowToken, 0)
    }

    private fun goBack() {
        when (screen) {
            Screen.LOGO, Screen.HOME -> finish()
            Screen.ENTRY, Screen.SETTINGS -> {
                hideKeyboard()
                nickname = ""
                roomCode = ""
                show(Screen.HOME)
            }
            Screen.LOBBY -> show(Screen.ENTRY)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("screen", screen.name)
        outState.putBoolean("joining", joining)
        if (screen == Screen.ENTRY) {
            outState.putString("nickname", findViewById<EditText>(R.id.nickname).text.toString())
            outState.putString("roomCode", findViewById<EditText>(R.id.room_code).text.toString())
        } else {
            outState.putString("nickname", nickname)
            outState.putString("roomCode", roomCode)
        }
    }
}
