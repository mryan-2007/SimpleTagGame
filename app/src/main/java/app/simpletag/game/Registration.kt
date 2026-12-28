package app.simpletag.game

import android.Manifest
import android.app.Dialog
import android.content.pm.PackageManager
import android.graphics.*
import android.net.Uri
import android.view.*
import android.widget.*
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import app.simpletag.game.network.Player
import app.simpletag.game.network.RoomView
import app.simpletag.game.network.WifiLobby
import app.simpletag.game.vision.*
import java.nio.ByteBuffer
import java.util.concurrent.Executors

internal fun Sample.icon(): Bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.RGB_565).apply {
    copyPixelsFromBuffer(ByteBuffer.wrap(thumbnail))
}

internal class Registration(
    private val host: MainActivity,
    private val wifi: WifiLobby,
    private val player: Player
) {
    private val dialog = Dialog(host, R.style.Theme_SimpleTag)
    private val worker = Executors.newSingleThreadExecutor()
    private var generation = 0
    private var release: (() -> Unit)? = null
    private var draft = player.profile
    private var method = draft?.method ?: Method.PATCH
    private val body = LinearLayout(host)
    private var controls = LinearLayout(host)
    private fun dp(n: Int) = (n * host.resources.displayMetrics.density).toInt()

    fun open() {
        dialog.setContentView(body)
        dialog.setOnDismissListener {
            generation++
            release?.invoke()
            worker.shutdownNow()
            body.removeAllViews()
            host.registration = null
        }
        dialog.show()
        menu()
    }

    fun close() = dialog.dismiss()
    fun sync(view: RoomView) {
        if (!view.hosting || view.frozen || view.lobby?.players?.none { it.id == player.id } != false) close()
    }

    private fun layout(left: View? = null) {
        generation++
        release?.invoke()
        release = null
        body.removeAllViews()
        if (left != null) body.addView(left, LinearLayout.LayoutParams(0, -1, 1f))
        controls = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        body.addView(ScrollView(host).apply { addView(controls) }, if (left == null) -1 else dp(226), -1)
    }

    private fun label(value: String) = TextView(host, null, 0, R.style.TagBody).also {
        it.text = value
        it.gravity = Gravity.CENTER
        controls.addView(it)
    }

    private fun button(title: String, action: () -> Unit) = Button(host, null, 0, R.style.TagButton).also {
        it.text = title
        it.setOnClickListener { action() }
        controls.addView(it)
    }

    private fun menu(message: String = "") {
        layout()
        val samples = draft?.samples.orEmpty()
        label("${player.name}   ·   ${method.name}   ·   ${samples.size}/5").textSize = 22f
        if (message.isNotEmpty()) label(message).setTextColor(Color.RED)
        if (samples.isNotEmpty()) {
            label("Tap a sample to remove it")
            val row = LinearLayout(host).apply { gravity = Gravity.CENTER }
            controls.addView(row)
            samples.forEachIndexed { index, sample ->
                row.addView(ImageView(host).apply {
                    setImageBitmap(sample.icon())
                    contentDescription = "Remove sample ${index + 1}"
                    setPadding(4, 4, 4, 4)
                    setOnClickListener {
                        val remaining = samples.toMutableList().apply { removeAt(index) }
                        draft = if (remaining.isEmpty()) null else Profile(method, remaining)
                        menu()
                    }
                }, dp(52), dp(52))
            }
        } else {
            val other = if (method == Method.PATCH) Method.CLOTHING else Method.PATCH
            button("Use ${other.name.lowercase()}") { method = other; menu() }
        }
        if (samples.size < 5) {
            button("Camera") {
                if (host.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera()
                else host.requestCamera()
            }
            button("Choose photo") { runCatching { host.pickPhoto() }.onFailure { menu("Photo picker unavailable") } }
        }
        if (draft != null || player.profile != null) {
            button(if (draft == null) "Clear registration" else "Save registration") {
                wifi.register(player.id, draft)
                close()
            }
        }
        button("Cancel") { close() }
    }

    fun camera(granted: Boolean = true) {
        if (!granted) return menu("Allow camera access in Settings or choose a photo")
        val view = PreviewView(host).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
        layout(view)
        val current = generation
        val future = ProcessCameraProvider.getInstance(host)
        future.addListener({
            if (generation == current) runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(view.surfaceProvider)
                provider.bindToLifecycle(host, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                release = { provider.unbind(preview) }
            }.onFailure { menu("Camera unavailable. Try a photo.") }
        }, ContextCompat.getMainExecutor(host))
        button("Capture") {
            val bitmap = view.bitmap
            if (bitmap != null) crop(bitmap) else menu("No camera frame yet. Try again.")
        }
        button("Back") { menu() }
    }

    fun photo(uri: Uri) {
        layout()
        label("Opening photo…")
        val current = generation
        worker.execute {
            val bitmap = runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(host.contentResolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSampleSize((maxOf(info.size.width, info.size.height) + 1279) / 1280)
                }
            }.getOrNull()
            host.runOnUiThread {
                if (current == generation) {
                    if (bitmap == null) menu("Cannot read photo") else crop(bitmap)
                }
            }
        }
    }

    private fun crop(image: Bitmap) {
        val area = CropArea(host, image)
        layout(area)
        label("Drag a rectangle around only the ${method.name.lowercase()}")
        val preview = ImageView(host)
        controls.addView(preview, dp(82), dp(82))
        val palette = LinearLayout(host).apply { gravity = Gravity.CENTER }
        controls.addView(palette)
        val warning = label("")
        var candidate: Sample? = null
        val add = button("Add sample") {
            candidate?.let {
                draft = Profile(method, draft?.samples.orEmpty() + it)
                menu()
            }
        }
        button("Back") { menu() }
        area.changed = { rect ->
            val current = ++generation
            add.isEnabled = false
            worker.execute {
                val chip = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
                Canvas(chip).drawBitmap(image, rect, Rect(0, 0, 32, 32), Paint(Paint.FILTER_BITMAP_FLAG))
                val pixels = IntArray(1024)
                chip.getPixels(pixels, 0, 32, 0, 0, 32, 32)
                val features = FloatArray(32)
                Vision.extract(pixels, features)
                val icon = Bitmap.createScaledBitmap(chip, 16, 16, true).copy(Bitmap.Config.RGB_565, false)
                val bytes = ByteBuffer.allocate(512)
                icon.copyPixelsToBuffer(bytes)
                val sample = Sample(features, bytes.array())
                host.runOnUiThread {
                    if (generation != current) return@runOnUiThread
                    candidate = sample
                    preview.setImageBitmap(chip)
                    palette.removeAllViews()
                    for (i in (0..26).sortedByDescending { features[it] }.take(4)) {
                        if (features[i] < .05f) break
                        val color = when (i) {
                            24 -> Color.BLACK
                            25 -> Color.GRAY
                            26 -> Color.WHITE
                            else -> Color.HSVToColor(floatArrayOf(i * 15f, .9f, .95f))
                        }
                        palette.addView(View(host).apply { setBackgroundColor(color) }, dp(32), dp(20))
                    }
                    add.isEnabled = Profile.usable(method, features)
                    warning.text = if (add.isEnabled) "" else "Weak color or pattern. Adjust crop or lighting."
                }
            }
        }
        area.changed(Rect(area.selection))
    }
}

private class CropArea(host: MainActivity, private val image: Bitmap) : View(host) {
    val selection = Rect(image.width / 4, image.height / 4, image.width * 3 / 4, image.height * 3 / 4)
    lateinit var changed: (Rect) -> Unit
    private val border = Paint().apply { color = Color.RED; style = Paint.Style.STROKE; strokeWidth = 4f }
    private val frame = RectF()
    private var x0 = 0
    private var y0 = 0

    override fun onDraw(canvas: Canvas) {
        val scale = minOf(width.toFloat() / image.width, height.toFloat() / image.height)
        val dx = (width - image.width * scale) / 2
        val dy = (height - image.height * scale) / 2
        frame.set(dx, dy, width - dx, height - dy)
        canvas.drawBitmap(image, null, frame, null)
        canvas.drawRect(dx + selection.left * scale, dy + selection.top * scale,
            dx + selection.right * scale, dy + selection.bottom * scale, border)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = ((event.x - frame.left) * image.width / frame.width()).toInt().coerceIn(0, image.width)
        val y = ((event.y - frame.top) * image.height / frame.height()).toInt().coerceIn(0, image.height)
        if (event.action == MotionEvent.ACTION_DOWN) {
            x0 = x
            y0 = y
        } else if (event.action == MotionEvent.ACTION_MOVE || event.action == MotionEvent.ACTION_UP) {
            if (kotlin.math.abs(x - x0) >= 8 && kotlin.math.abs(y - y0) >= 8) {
                selection.set(minOf(x0, x), minOf(y0, y), maxOf(x0, x), maxOf(y0, y))
                invalidate()
            }
            if (event.action == MotionEvent.ACTION_UP) {
                changed(Rect(selection))
                performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
