package app.simpletag.game.preferences

import android.content.Context
import app.simpletag.game.hud.CameraDisplay
import app.simpletag.game.hud.Control
import app.simpletag.game.hud.ControlPlacement
import app.simpletag.game.hud.Reticle

class LocalSettings(context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var volume: Int
        get() = preferences.getInt("volume", 70)
        set(value) = preferences.edit().putInt("volume", value).apply()

    var haptics: Boolean
        get() = preferences.getBoolean("haptics", true)
        set(value) = preferences.edit().putBoolean("haptics", value).apply()

    var cameraDisplay: CameraDisplay
        get() = CameraDisplay(percent("brightness", 50), percent("contrast", 50))
        set(value) = preferences.edit().putInt("brightness", value.brightness)
            .putInt("contrast", value.contrast).apply()

    var opacity: Int
        get() = percent("hud_opacity", 78).coerceAtLeast(25)
        set(value) = preferences.edit().putInt("hud_opacity", value).apply()

    var reticle: Reticle
        get() = Reticle.entries.getOrElse(preferences.getInt("reticle", 0)) { Reticle.PLUS }
        set(value) = preferences.edit().putInt("reticle", value.ordinal).apply()

    fun placement(control: Control): ControlPlacement {
        val key = control.name
        val default = control.placement
        return ControlPlacement(
            fraction("${key}_x", default.x),
            fraction("${key}_y", default.y),
            preferences.getInt("${key}_size", default.size).coerceIn(70, 150)
        )
    }

    fun place(control: Control, value: ControlPlacement) {
        val key = control.name
        preferences.edit().putFloat("${key}_x", value.x).putFloat("${key}_y", value.y)
            .putInt("${key}_size", value.size).apply()
    }

    fun resetControls() {
        preferences.edit().apply {
            Control.entries.forEach {
                remove("${it.name}_x")
                remove("${it.name}_y")
                remove("${it.name}_size")
            }
        }.apply()
    }

    private fun fraction(key: String, default: Float) =
        preferences.getFloat(key, default).takeIf { it in 0f..1f } ?: default

    private fun percent(key: String, default: Int) = preferences.getInt(key, default).coerceIn(0, 100)
}
