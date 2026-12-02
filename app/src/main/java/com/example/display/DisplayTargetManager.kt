package com.example.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Display
import android.view.OrientationEventListener
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TargetDisplayInfo(
    val displayId: Int,
    val name: String,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDeg: Int,
    val modeLabel: String,
    val xdpi: Float = 420f,
    val ydpi: Float = 420f,
    val densityDpi: Int = 420,
    val refreshRateHz: Float = 60f,
    val supportedRefreshRates: List<Float> = listOf(60f),
    val fps: Float = 60f,
    val frameTimeMs: Float = 16.67f
)

/**
 * Tracks all Android displays via DisplayManager (Internal screen, Samsung DeX, Android PC/Desktop
 * mode, External Monitor / Virtual Pen Display) and synchronizes refresh rate (Hz), live FPS,
 * frame time (ms), rotation, and DPI across screens using Choreographer.
 */
class DisplayTargetManager(private val context: Context) {

    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _displays = MutableStateFlow<List<TargetDisplayInfo>>(emptyList())
    val displays: StateFlow<List<TargetDisplayInfo>> = _displays.asStateFlow()

    private val _currentRotationDeg = MutableStateFlow(0)
    val currentRotationDeg: StateFlow<Int> = _currentRotationDeg.asStateFlow()

    private val _liveUiFps = MutableStateFlow(60f)
    val liveUiFps: StateFlow<Float> = _liveUiFps.asStateFlow()

    private val _liveFrameTimeMs = MutableStateFlow(16.67f)
    val liveFrameTimeMs: StateFlow<Float> = _liveFrameTimeMs.asStateFlow()

    private var onDisplayChangedCallback: ((TargetDisplayInfo) -> Unit)? = null
    private var orientationListener: OrientationEventListener? = null
    private var isListening = false
    private var choreographerRunning = false
    private var lastFrameNs = 0L
    private var smoothedFrameMs = 16.67f
    private var frameCounter = 0

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!choreographerRunning) return
            if (lastFrameNs > 0L && frameTimeNanos > lastFrameNs) {
                val deltaMs = ((frameTimeNanos - lastFrameNs) / 1_000_000f).coerceIn(2f, 100f)
                smoothedFrameMs = smoothedFrameMs * 0.85f + deltaMs * 0.15f
                frameCounter++
                if (frameCounter >= 12) {
                    frameCounter = 0
                    val fps = (1000f / smoothedFrameMs.coerceAtLeast(1f)).coerceIn(1f, 240f)
                    _liveFrameTimeMs.value = smoothedFrameMs
                    _liveUiFps.value = fps
                }
            }
            lastFrameNs = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplays()
        override fun onDisplayRemoved(displayId: Int) = refreshDisplays()
        override fun onDisplayChanged(displayId: Int) = refreshDisplays()
    }

    fun startListening(onDisplayChanged: (TargetDisplayInfo) -> Unit) {
        onDisplayChangedCallback = onDisplayChanged
        if (!isListening) {
            isListening = true
            runCatching { displayManager?.registerDisplayListener(displayListener, mainHandler) }
            runCatching {
                val listener = object : OrientationEventListener(context) {
                    private var lastPostedAt = 0L
                    override fun onOrientationChanged(orientation: Int) {
                        val now = android.os.SystemClock.uptimeMillis()
                        if (now - lastPostedAt >= 80L) {
                            lastPostedAt = now
                            refreshDisplays()
                        }
                    }
                }
                if (listener.canDetectOrientation()) {
                    listener.enable()
                }
                orientationListener = listener
            }
            startChoreographerSync()
        }
        refreshDisplays()
    }

    private fun startChoreographerSync() {
        if (choreographerRunning) return
        choreographerRunning = true
        mainHandler.post {
            runCatching {
                lastFrameNs = 0L
                Choreographer.getInstance().postFrameCallback(frameCallback)
            }
        }
    }

    fun updateCallback(onDisplayChanged: (TargetDisplayInfo) -> Unit) {
        onDisplayChangedCallback = onDisplayChanged
    }

    fun stopListening() {
        isListening = false
        choreographerRunning = false
        mainHandler.post {
            runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
        }
        runCatching { displayManager?.unregisterDisplayListener(displayListener) }
        runCatching { orientationListener?.disable() }
        orientationListener = null
        onDisplayChangedCallback = null
    }

    fun updateLiveUiMetrics(fps: Float, frameTimeMs: Float) {
        val clampedFps = fps.coerceIn(1f, 240f)
        val clampedFt = frameTimeMs.coerceIn(1f, 100f)
        _liveUiFps.value = clampedFps
        _liveFrameTimeMs.value = clampedFt
    }

    @Suppress("DEPRECATION")
    fun refreshDisplays() {
        val prevDefault = _displays.value.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY }
        val mgr = displayManager
        val uiFps = _liveUiFps.value
        val uiFt = _liveFrameTimeMs.value
        val list = if (mgr != null) {
            runCatching {
                mgr.displays.map { d ->
                    val metrics = DisplayMetrics()
                    d.getRealMetrics(metrics)
                    val rotDeg = when (d.rotation) {
                        Surface.ROTATION_90 -> 90
                        Surface.ROTATION_180 -> 180
                        Surface.ROTATION_270 -> 270
                        else -> 0
                    }
                    val modeLabel = when {
                        d.displayId == Display.DEFAULT_DISPLAY -> "Tela Interna"
                        d.name.contains("DeX", ignoreCase = true) -> "Samsung DeX"
                        (d.flags and Display.FLAG_PRESENTATION) != 0 -> "Modo PC / Monitor Externo"
                        else -> "Display Secundário"
                    }
                    val safeDpi = metrics.densityDpi.coerceIn(120, 960)
                    val xdpi = metrics.xdpi.takeIf { it in 72f..1200f } ?: safeDpi.toFloat()
                    val ydpi = metrics.ydpi.takeIf { it in 72f..1200f } ?: safeDpi.toFloat()
                    val modeHz = runCatching { d.mode?.refreshRate }.getOrNull() ?: d.refreshRate
                    val supportedHz = runCatching {
                        d.supportedModes.map { it.refreshRate }.filter { it >= 24f }.distinct().sorted()
                    }.getOrDefault(listOf(modeHz)).ifEmpty { listOf(modeHz) }
                    val effectiveHz = modeHz.coerceIn(24f, 240f)
                    val syncedFps = if (d.displayId == Display.DEFAULT_DISPLAY) uiFps else minOf(uiFps, effectiveHz)
                    val syncedFt = if (syncedFps > 0f) 1000f / syncedFps else uiFt

                    TargetDisplayInfo(
                        displayId = d.displayId,
                        name = d.name.ifBlank { "Display ${d.displayId}" },
                        widthPx = metrics.widthPixels.coerceAtLeast(320),
                        heightPx = metrics.heightPixels.coerceAtLeast(320),
                        rotationDeg = rotDeg,
                        modeLabel = modeLabel,
                        xdpi = xdpi,
                        ydpi = ydpi,
                        densityDpi = safeDpi,
                        refreshRateHz = effectiveHz,
                        supportedRefreshRates = supportedHz,
                        fps = syncedFps,
                        frameTimeMs = syncedFt
                    )
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val finalList = list.ifEmpty {
            listOf(TargetDisplayInfo(0, "Tela Interna", 1080, 1920, 0, "Tela Interna"))
        }
        _displays.value = finalList

        val curDefault = finalList.firstOrNull { it.displayId == Display.DEFAULT_DISPLAY } ?: finalList.first()
        _currentRotationDeg.value = curDefault.rotationDeg

        val changed = prevDefault == null ||
            prevDefault.rotationDeg != curDefault.rotationDeg ||
            prevDefault.widthPx != curDefault.widthPx ||
            prevDefault.heightPx != curDefault.heightPx ||
            prevDefault.densityDpi != curDefault.densityDpi
        if (changed) {
            onDisplayChangedCallback?.invoke(curDefault)
        }
    }

    fun getDisplayOrDefault(displayId: Int): TargetDisplayInfo {
        val list = _displays.value
        return list.firstOrNull { it.displayId == displayId }
            ?: list.firstOrNull()
            ?: TargetDisplayInfo(0, "Tela Interna", 1080, 1920, 0, "Tela Interna")
    }
}
