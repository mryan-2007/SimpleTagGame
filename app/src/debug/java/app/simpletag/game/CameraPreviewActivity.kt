package app.simpletag.game

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Rect
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import app.simpletag.game.vision.PreviewSession
import app.simpletag.game.camera.CameraStatus
import app.simpletag.game.camera.CameraXFrameSource
import app.simpletag.game.camera.FrameSource
import app.simpletag.game.hud.CameraHud
import app.simpletag.game.hud.Control
import app.simpletag.game.hud.PreviewWeapon
import app.simpletag.game.hud.Reticle
import app.simpletag.game.hud.label
import app.simpletag.game.navigation.enterImmersiveMode
import app.simpletag.game.preferences.LocalSettings

class CameraPreviewActivity : ComponentActivity() {
    private enum class Panel { CAMERA, PAUSE, SETTINGS, SCOREBOARD, EDIT }

    private lateinit var root: FrameLayout
    private lateinit var settings: LocalSettings
    private lateinit var source: FrameSource
    private lateinit var hud: CameraHud
    private val weapon = PreviewWeapon()
    private val safe = Rect()
    private var overlay: View? = null
    private var status: CameraStatus = CameraStatus.Starting
    private var panel = Panel.CAMERA
    private var zoom = 1
    private var selected = Control.FIRE
    private var sizeSlider: SeekBar? = null
    private var tone: ToneGenerator? = null
    private var started = false
    private var fake = false

    private lateinit var target: TextView
    private val recognition = object : Runnable {
        override fun run() {
            showTarget(false)
            if (started) target.postDelayed(this, 67)
        }
    }

    private fun showTarget(shot: Boolean) {
        val name = if (panel == Panel.CAMERA && status is CameraStatus.Ready) source.identify(shot) else null
        if (target.text != name.orEmpty()) target.text = name.orEmpty()
    }

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) startCamera() else renderCameraStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = LocalSettings(this)
        val fakeFactory = testSourceFactory
        fake = fakeFactory != null
        source = fakeFactory?.invoke(this) ?: CameraXFrameSource(this)
        zoom = (savedInstanceState?.getInt("zoom", 1) ?: 1).coerceIn(1, 3)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        hud = CameraHud(this, settings, weapon, ::control, ::select)
        root.addView(source.view, FrameLayout.LayoutParams(-1, -1))
        root.addView(hud, FrameLayout.LayoutParams(-1, -1))
        target = TextView(this).apply {
            setTextColor(Color.WHITE)
            setShadowLayer(5f, 1f, 1f, Color.BLACK)
            textSize = 22f
        }
        root.addView(target, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        root.setOnApplyWindowInsetsListener { _, insets ->
            val cutout = insets.displayCutout
            safe.set(cutout?.safeInsetLeft ?: 0, cutout?.safeInsetTop ?: 0,
                cutout?.safeInsetRight ?: 0, cutout?.safeInsetBottom ?: 0)
            target.setPadding(0, safe.top + dp(6), 0, 0)
            hud.insets(safe.left, safe.top, safe.right, safe.bottom)
            insetOverlay()
            insets
        }
        setContentView(root)
        enterImmersiveMode()
        hud.scope(zoom)
        source.display(zoom, settings.cameraDisplay)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = back()
        })
    }

    override fun onStart() {
        super.onStart()
        if (hasPermission()) startCamera() else renderCameraStatus()
    }

    override fun onStop() {
        if (!isFinishing && !isChangingConfigurations) PreviewSession.disconnect?.invoke()
        target.removeCallbacks(recognition)
        target.text = ""
        started = false
        source.stop()
        status = CameraStatus.Starting
        tone?.release()
        tone = null
        super.onStop()
    }

    override fun onDestroy() {
        source.close()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("zoom", zoom)
        super.onSaveInstanceState(outState)
    }

    private fun hasPermission() = fake ||
        checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        if (started || !hasPermission()) return
        started = true
        target.removeCallbacks(recognition)
        target.post(recognition)
        source.start { state ->
            status = state
            val ready = state as? CameraStatus.Ready
            hud.torch(ready?.hasTorch == true, ready?.torchOn == true)
            if (state == CameraStatus.Unavailable) started = false
            if (panel == Panel.CAMERA) renderCameraStatus()
        }
    }

    private fun renderCameraStatus() {
        clearOverlay()
        if (hasPermission() && status is CameraStatus.Ready) {
            hud.visibility = View.VISIBLE
            return
        }
        hud.visibility = View.INVISIBLE
        val content = fullPanel()
        if (!hasPermission()) {
            val preferences = getPreferences(MODE_PRIVATE)
            val previouslyRequested = preferences.getBoolean("camera_permission_requested", false)
            val canRequest = !previouslyRequested || shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            content.addView(label(R.string.camera_permission))
            if (canRequest) {
                content.addView(button(R.string.allow_camera) {
                    preferences.edit().putBoolean("camera_permission_requested", true).apply()
                    permission.launch(Manifest.permission.CAMERA)
                })
            }
            content.addView(button(R.string.camera_settings) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)))
            })
        } else if (status == CameraStatus.Unavailable) {
            content.addView(label(R.string.camera_failed))
            content.addView(button(R.string.retry_camera, ::startCamera))
        } else {
            content.addView(label(R.string.camera_starting))
        }
        content.addView(button(R.string.hud_exit, ::finish))
        content.id = R.id.preview_status
    }

    private fun control(control: Control) {
        when (control) {
            Control.MENU -> open(Panel.PAUSE)
            Control.TORCH -> {
                val camera = status as? CameraStatus.Ready ?: return
                if (camera.hasTorch) source.torch(!camera.torchOn)
            }
            Control.SCOPE -> {
                zoom = zoom % 3 + 1
                source.display(zoom, settings.cameraDisplay)
                hud.scope(zoom)
                play(ToneGenerator.TONE_PROP_ACK, 35)
            }
            Control.RELOAD -> {
                if (weapon.reload(SystemClock.uptimeMillis())) hud.refresh()
            }
            Control.FIRE -> {
                val now = SystemClock.uptimeMillis()
                if (weapon.fire(now)) {
                    showTarget(true)
                    play(ToneGenerator.TONE_PROP_BEEP2, 75)
                    hud.refresh()
                }
            }
        }
    }

    private fun play(effect: Int, duration: Int) {
        if (settings.volume == 0 || fake) return
        if (tone == null) {
            tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, settings.volume) }.getOrNull()
        }
        tone?.startTone(effect, duration)
    }

    private fun back() {
        when (panel) {
            Panel.CAMERA -> if (status is CameraStatus.Ready) open(Panel.PAUSE) else finish()
            Panel.PAUSE -> open(Panel.CAMERA)
            Panel.SETTINGS, Panel.SCOREBOARD -> open(Panel.PAUSE)
            Panel.EDIT -> open(Panel.SETTINGS)
        }
    }

    private fun open(destination: Panel) {
        panel = destination
        clearOverlay()
        hud.edit(destination == Panel.EDIT, selected)
        hud.visibility = if (destination == Panel.EDIT) View.VISIBLE else View.INVISIBLE
        when (destination) {
            Panel.CAMERA -> renderCameraStatus()
            Panel.PAUSE -> fullPanel().apply {
                addView(button(R.string.hud_resume) { open(Panel.CAMERA) })
                addView(button(R.string.settings) { open(Panel.SETTINGS) })
                addView(button(R.string.hud_scoreboard) { open(Panel.SCOREBOARD) })
                addView(button(R.string.hud_exit, ::finish))
            }
            Panel.SETTINGS -> showSettings()
            Panel.SCOREBOARD -> fullPanel().apply {
                addView(label(R.string.hud_scoreboard))
                addView(TextView(this@CameraPreviewActivity).apply {
                    text = getString(R.string.hud_preview_scoreboard, intent.getStringExtra(NICKNAME).orEmpty())
                    textSize = 20f
                    setTextColor(Color.WHITE)
                })
                addView(button(R.string.back, ::back))
            }
            Panel.EDIT -> showControlEditor()
        }
    }

    private fun showSettings() {
        val content = fullPanel()
        content.addView(label(R.string.settings))
        val reticles = Spinner(this).apply {
            adapter = ArrayAdapter.createFromResource(this@CameraPreviewActivity, R.array.hud_reticles,
                android.R.layout.simple_spinner_dropdown_item)
            setSelection(settings.reticle.ordinal)
            minimumHeight = dp(48)
            contentDescription = getString(R.string.hud_reticle)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    settings.reticle = Reticle.entries[position]
                    hud.refresh()
                }
            }
        }
        content.addView(label(R.string.hud_reticle))
        content.addView(reticles)
        slider(content, R.string.hud_opacity, 25, 100, settings.opacity) { settings.opacity = it }
        slider(content, R.string.hud_brightness, 0, 100, settings.cameraDisplay.brightness) {
            settings.cameraDisplay = settings.cameraDisplay.copy(brightness = it)
            source.display(zoom, settings.cameraDisplay)
        }
        slider(content, R.string.hud_contrast, 0, 100, settings.cameraDisplay.contrast) {
            settings.cameraDisplay = settings.cameraDisplay.copy(contrast = it)
            source.display(zoom, settings.cameraDisplay)
        }
        content.addView(button(R.string.hud_controls) { open(Panel.EDIT) })
        content.addView(button(R.string.back, ::back))
    }

    private fun select(control: Control) {
        selected = control
        hud.edit(true, control)
        sizeSlider?.progress = settings.placement(control).size
        sizeSlider?.contentDescription = getString(R.string.hud_size) + " · " +
            if (control == Control.SCOPE) getString(R.string.hud_scope, zoom) else getString(control.label())
    }

    private fun showControlEditor() {
        val area = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setBackgroundColor(0xE6000000.toInt())
        }
        area.addView(label(R.string.hud_control_help))
        sizeSlider = slider(area, R.string.hud_size, 70, 150, settings.placement(selected).size, hud::resizeSelected)
        select(selected)
        area.addView(LinearLayout(this).apply {
            addView(button(R.string.hud_reset) {
                hud.resetControls()
                select(selected)
            })
            addView(button(R.string.hud_done, ::back))
        })
        overlay = area
        root.addView(area, FrameLayout.LayoutParams(dp(300), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        insetOverlay()
    }

    private fun clearOverlay() {
        overlay?.let(root::removeView)
        overlay = null
        sizeSlider = null
    }

    private fun insetOverlay() {
        val view = overlay ?: return
        if (panel == Panel.EDIT) {
            val params = view.layoutParams as FrameLayout.LayoutParams
            if (params.topMargin != safe.top + dp(8)) {
                params.topMargin = safe.top + dp(8)
                view.layoutParams = params
            }
        } else {
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
        }
    }

    private fun fullPanel(): LinearLayout {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(12), dp(24), dp(12))
        }
        scroll.addView(content)
        overlay = scroll
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        insetOverlay()
        return content
    }

    private fun slider(content: LinearLayout, title: Int, low: Int, high: Int, value: Int,
                       update: (Int) -> Unit): SeekBar {
        val titleView = label(title)
        content.addView(titleView)
        return SeekBar(this).apply {
            id = View.generateViewId()
            min = low
            max = high
            progress = value
            minimumHeight = dp(44)
            contentDescription = getString(title)
            layoutParams = LinearLayout.LayoutParams(dp(260), ViewGroup.LayoutParams.WRAP_CONTENT)
            titleView.labelFor = id
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) update(progress)
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
            content.addView(this)
        }
    }

    private fun label(textId: Int) = TextView(this).apply {
        setText(textId)
        setTextColor(Color.WHITE)
        textSize = 16f
    }

    private fun button(textId: Int, action: () -> Unit) = Button(this, null, 0, R.style.TagButton).apply {
        setText(textId)
        setOnClickListener { action() }
    }

    private fun dp(dp: Int) = (dp * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        const val NICKNAME = "nickname"
        @Volatile var testSourceFactory: ((ComponentActivity) -> FrameSource)? = null
    }
}
