package app.simpletag.game.hud

data class CameraDisplay(val brightness: Int = 50, val contrast: Int = 50)

enum class Reticle { PLUS, DOT, THREE_LINE, CIRCLED_DOT }

data class ControlPlacement(val x: Float, val y: Float, val size: Int = 100)

enum class Control(val placement: ControlPlacement, val diameter: Int) {
    MENU(ControlPlacement(0f, 0f), 48),
    TORCH(ControlPlacement(0f, 0.54f), 48),
    SCOPE(ControlPlacement(0.12f, 1f), 56),
    RELOAD(ControlPlacement(1f, 0.57f), 54),
    FIRE(ControlPlacement(1f, 1f), 68)
}
