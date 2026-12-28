package app.simpletag.game.preferences

import android.content.Context

class LocalSettings(context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var volume: Int
        get() = preferences.getInt("volume", 70)
        set(value) = preferences.edit().putInt("volume", value).apply()

    var haptics: Boolean
        get() = preferences.getBoolean("haptics", true)
        set(value) = preferences.edit().putBoolean("haptics", value).apply()
}
