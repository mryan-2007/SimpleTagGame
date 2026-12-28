package app.simpletag.game.camera

import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Size
import android.view.View
import android.view.ViewTreeObserver
import android.view.TextureView
import app.simpletag.game.vision.Matcher
import app.simpletag.game.vision.PreviewSession
import androidx.activity.ComponentActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import app.simpletag.game.hud.CameraDisplay
import java.util.concurrent.Executors

class CameraXFrameSource(private val owner: ComponentActivity) : FrameSource {
    override val view = PreviewView(owner).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FILL_CENTER
    }
    private val main = ContextCompat.getMainExecutor(owner)
    private val worker = Executors.newSingleThreadExecutor()
    private val displays = owner.getSystemService(DisplayManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var analysis: ImageAnalysis? = null
    private var callback: ((CameraStatus) -> Unit)? = null
    private var generation = 0
    private var rotation = -1
    private var allowStabilization = true
    private var usingStabilization = false
    private var zoom = 1

    private data class Geometry(val sensorToView: Matrix, val bounds: Bounds, val zoom: Int)
    @Volatile private var samplingEpoch = Any()
    @Volatile private var geometry: Geometry? = null


    // Keep a short history since preview and analysis may arrive in either order.
    private class Slot {
        val matcher = Matcher()
        var geometry: Geometry? = null
        var sensorTime = 0L
    }
    private val history = Array(6) { Slot() }
    private var cursor = 0
    private val field = IntArray(1024)
    private val core = IntArray(1024)
    private val inverse = Matrix()
    private val mapping = Matrix()
    private val a = FloatArray(9)

    override fun identify(shot: Boolean): String? {
        val active = geometry ?: return null
        val texture = view.getChildAt(0) as? TextureView ?: return null
        val displayed = texture.surfaceTexture?.timestamp ?: return null
        val now = System.nanoTime()
        synchronized(history) {
            var best: Slot? = null
            for (slot in history) {
                if (slot.geometry !== active || displayed - slot.sensorTime !in 0L..50_000_000L) continue
                if (best == null || slot.sensorTime > best.sensorTime) best = slot
            }
            val selected = best ?: return null
            return selected.matcher.identify(now, PreviewSession.targets, shot)
        }
    }

    private val layout = View.OnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
        if (r - l != oldR - oldL || b - t != oldB - oldT) bind()
    }
    private val draw = ViewTreeObserver.OnPreDrawListener {
        val matrix = if (view.previewStreamState.value == PreviewView.StreamState.STREAMING) {
            view.sensorToViewTransform
        } else null
        if (matrix == null || view.width == 0 || view.height == 0) {
            geometry = null
        } else {
            val bounds = Bounds(0, 0, view.width, view.height)
            val previous = geometry
            if (previous == null || previous.sensorToView != matrix || previous.bounds != bounds || previous.zoom != zoom) {
                geometry = Geometry(matrix, bounds, zoom)
            }
        }
        true
    }
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            val display = view.display ?: return
            if (display.displayId == displayId && display.rotation != rotation) bind()
        }
    }
    private val timeout = Runnable {
        if (usingStabilization) {
            allowStabilization = false
            bind()
        } else {
            fail()
        }
    }

    override fun start(onState: (CameraStatus) -> Unit) {
        stop()
        callback = onState
        allowStabilization = true
        onState(CameraStatus.Starting)
        handler.postDelayed(timeout, 6_000)
        view.addOnLayoutChangeListener(layout)
        view.viewTreeObserver.addOnPreDrawListener(draw)
        displays.registerDisplayListener(displayListener, handler)
        view.previewStreamState.observe(owner) { stream ->
            if (stream == PreviewView.StreamState.STREAMING) {
                handler.removeCallbacks(timeout)
                publishReady()
            } else if (camera != null) {
                geometry = null
                callback?.invoke(CameraStatus.Starting)
                handler.removeCallbacks(timeout)
                handler.postDelayed(timeout, 6_000)
            }
        }
        val attempt = generation
        val request = ProcessCameraProvider.getInstance(owner)
        request.addListener({
            if (attempt == generation && callback != null) {
                try {
                    provider = request.get()
                    bind()
                } catch (error: Exception) {
                    android.util.Log.w("SimpleTagCamera", "Camera initialization failed", error)
                    fail()
                }
            }
        }, main)
    }

    private fun bind() {
        val provider = provider ?: return
        if (callback == null) return
        val display = view.display ?: return
        val targetRotation = display.rotation
        val viewport = view.getViewPort(targetRotation) ?: return
        rotation = targetRotation
        unbind()
        callback?.invoke(CameraStatus.Starting)
        handler.postDelayed(timeout, 6_000)
        try {
            val selector = CameraSelector.DEFAULT_BACK_CAMERA
            val info = selector.filter(provider.availableCameraInfos).first()
            usingStabilization = allowStabilization && Preview.getPreviewCapabilities(info).isStabilizationSupported
            val resolution = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 720),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .build()
            val previewUseCase = Preview.Builder().setResolutionSelector(resolution)
                .setTargetRotation(targetRotation).setPreviewStabilizationEnabled(usingStabilization).build()
            val analysisUseCase = ImageAnalysis.Builder().setResolutionSelector(resolution)
                .setTargetRotation(targetRotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            preview = previewUseCase
            analysis = analysisUseCase
            val epoch = samplingEpoch
            analysisUseCase.setAnalyzer(worker) { image ->
                try {
                    if (samplingEpoch === epoch) readSample(image, epoch)
                } finally {
                    image.close()
                }
            }
            val group = UseCaseGroup.Builder().setViewPort(viewport)
                .addUseCase(previewUseCase).addUseCase(analysisUseCase).build()
            previewUseCase.setSurfaceProvider(view.surfaceProvider)
            val bound = provider.bindToLifecycle(owner, selector, group)
            camera = bound
            bound.cameraInfo.torchState.observe(owner) { publishReady() }
            bound.cameraInfo.cameraState.observe(owner) { state ->
                if (state.error != null && camera === bound) {
                    geometry = null
                    callback?.invoke(CameraStatus.Starting)
                    handler.removeCallbacks(timeout)
                    handler.postDelayed(timeout, 6_000)
                }
            }
        } catch (error: Exception) {
            android.util.Log.w("SimpleTagCamera", "Camera stream binding failed", error)
            if (usingStabilization) {
                allowStabilization = false
                bind()
            } else {
                fail()
            }
        }
    }

    private fun publishReady() {
        val info = camera?.cameraInfo ?: return
        if (view.previewStreamState.value == PreviewView.StreamState.STREAMING && info.cameraState.value?.error == null) {
            handler.removeCallbacks(timeout)
            callback?.invoke(CameraStatus.Ready(info.hasFlashUnit(), info.torchState.value == TorchState.ON))
        }
    }

    override fun display(zoom: Int, display: CameraDisplay) {
        if (this.zoom != zoom) {
            this.zoom = zoom
            geometry = null
        }
        view.scaleX = zoom.toFloat()
        view.scaleY = zoom.toFloat()
        val contrast = 0.5f + display.contrast / 100f
        val offset = 128f * (1f - contrast) + (display.brightness - 50) * 2f
        view.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply {
            colorFilter = ColorMatrixColorFilter(floatArrayOf(
                contrast, 0f, 0f, 0f, offset,
                0f, contrast, 0f, 0f, offset,
                0f, 0f, contrast, 0f, offset,
                0f, 0f, 0f, 1f, 0f
            ))
        })
        view.invalidate()
    }

    override fun torch(enabled: Boolean) {
        val bound = camera ?: return
        if (!bound.cameraInfo.hasFlashUnit()) return
        val request = bound.cameraControl.enableTorch(enabled)
        request.addListener({
            if (camera === bound) {
                try {
                    request.get()
                } catch (error: Exception) {
                    android.util.Log.w("SimpleTagCamera", "Torch request failed", error)
                    callback?.invoke(CameraStatus.Ready(false, false))
                }
            }
        }, main)
    }

    private fun readSample(image: ImageProxy, epoch: Any) {
        val frameGeometry = geometry ?: return
        val received = System.nanoTime()
        if (!frameGeometry.sensorToView.invert(inverse)) return
        mapping.setConcat(image.imageInfo.sensorToBufferTransformMatrix, inverse)
        mapping.getValues(a)
        val crop = image.cropRect
        val bounds = frameGeometry.bounds
        val cx = bounds.width * .5f
        val cy = bounds.height * .5f
        val radius = owner.resources.displayMetrics.density * 16f / frameGeometry.zoom
        val planes = image.planes
        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val yr = yPlane.rowStride
        val ur = uPlane.rowStride
        val vr = vPlane.rowStride
        val yp = yPlane.pixelStride
        val up = uPlane.pixelStride
        val vp = vPlane.pixelStride
        for (i in field.indices) {
            val sx = cx + (i % 32 - 15.5f) * radius / 16
            val sy = cy + (i / 32 - 15.5f) * radius / 16
            val x = (a[0] * sx + a[1] * sy + a[2]).toInt()
            val y = (a[3] * sx + a[4] * sy + a[5]).toInt()
            if (!crop.contains(x, y)) return
            val yi = y * yr + x * yp
            val ui = (y shr 1) * ur + (x shr 1) * up
            val vi = (y shr 1) * vr + (x shr 1) * vp
            if (yi !in 0 until yBuffer.limit() || ui !in 0 until uBuffer.limit() || vi !in 0 until vBuffer.limit()) return
            val luma = ((yBuffer.get(yi).toInt() and 255) - 16) * 298
            val u = (uBuffer.get(ui).toInt() and 255) - 128
            val v = (vBuffer.get(vi).toInt() and 255) - 128
            val r = ((luma + 409 * v + 128) shr 8).coerceIn(0, 255)
            val g = ((luma - 100 * u - 208 * v + 128) shr 8).coerceIn(0, 255)
            val b = ((luma + 516 * u + 128) shr 8).coerceIn(0, 255)
            field[i] = android.graphics.Color.rgb(r, g, b)
        }
        // The inner 8x8 cells span a circular 4dp radius at every zoom.
        for (i in core.indices) core[i] = field[(12 + i / 128) * 32 + 12 + (i % 32) / 4]
        val slot = history[cursor]
        synchronized(history) { slot.geometry = null }
        slot.matcher.update(received, field, core)
        if (samplingEpoch === epoch && geometry === frameGeometry) synchronized(history) {
            slot.sensorTime = image.imageInfo.timestamp
            slot.geometry = frameGeometry
            cursor = (cursor + 1) % history.size
        }
    }

    private fun fail() {
        val report = callback
        stop()
        report?.invoke(CameraStatus.Unavailable)
    }

    private fun unbind() {
        handler.removeCallbacks(timeout)
        val bound = camera
        camera = null
        bound?.cameraInfo?.torchState?.removeObservers(owner)
        bound?.cameraInfo?.cameraState?.removeObservers(owner)
        samplingEpoch = Any()
        geometry = null
        synchronized(history) { history.forEach { it.geometry = null } }
        analysis?.clearAnalyzer()
        val useCases = listOfNotNull(preview, analysis)
        if (useCases.isNotEmpty()) provider?.unbind(*useCases.toTypedArray())
        preview = null
        analysis = null
        usingStabilization = false
    }

    override fun stop() {
        generation++
        if (callback != null) {
            callback = null
            view.removeOnLayoutChangeListener(layout)
            view.viewTreeObserver.removeOnPreDrawListener(draw)
            view.previewStreamState.removeObservers(owner)
            displays.unregisterDisplayListener(displayListener)
        }
        unbind()
    }

    override fun close() {
        stop()
        worker.shutdown()
    }
}
