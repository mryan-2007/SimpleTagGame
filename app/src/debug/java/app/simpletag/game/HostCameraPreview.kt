package app.simpletag.game

import android.content.Intent
import android.view.ViewGroup
import android.widget.Button

internal fun MainActivity.bindHostCameraPreview(nickname: String) {
    val hostControls = findViewById<ViewGroup>(R.id.host_controls)
    val lobby = hostControls.parent as ViewGroup
    val preview = Button(this, null, 0, R.style.TagButton).apply {
        id = R.id.camera_preview
        setText(R.string.camera_preview)
        setOnClickListener {
            startActivity(Intent(this@bindHostCameraPreview, CameraPreviewActivity::class.java)
                .putExtra(CameraPreviewActivity.NICKNAME, nickname))
        }
    }
    lobby.addView(preview, lobby.indexOfChild(hostControls) + 1,
        ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
}
