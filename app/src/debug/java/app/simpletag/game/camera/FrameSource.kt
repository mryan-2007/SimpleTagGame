package app.simpletag.game.camera

import android.view.View
import app.simpletag.game.hud.CameraDisplay

interface FrameSource {
    val view: View
    val latestSample: AimSample?
    fun start(onState: (CameraStatus) -> Unit)
    fun stop()
    fun close() = stop()
    fun display(zoom: Int, display: CameraDisplay)
    fun torch(enabled: Boolean)
}

sealed interface CameraStatus {
    data object Starting : CameraStatus
    data object Unavailable : CameraStatus
    data class Ready(val hasTorch: Boolean, val torchOn: Boolean) : CameraStatus
}

data class AimSample(val timestamp: Long, val x: Int, val y: Int, val yuv: IntArray)
