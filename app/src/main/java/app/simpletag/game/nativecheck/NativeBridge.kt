package app.simpletag.game.nativecheck

object NativeBridge {
    init {
        System.loadLibrary("simpletag")
    }

    external fun selfCheck(challenge: Int): Int
}
