package com.example.ui.gpu

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.view.MotionEvent
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.hub.HubSlotId
import com.example.ui.KodaViewModel
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.exp

/**
 * Hardware-accelerated OpenGL ES 3.0 Studio SurfaceView driving:
 *  - Dual-stage Boot Intro ("kodasoft® / brasil" -> App Logo + "kodawintab neo")
 *  - Spring-animated buttons, ripples, sliding tab indicator, and inertial scrolling
 *  - Safe-area WindowInsets for notches and bottom gesture bars
 */
class KodaStudioSurfaceView(
    context: Context,
    private val viewModel: KodaViewModel,
    private val onPickCursorFile: (HubSlotId) -> Unit
) : GLSurfaceView(context) {

    private val renderer: StudioGlRenderer
    private val assets = StudioAssetCache(context)
    private val animator = StudioAnimator()
    private val bootIntro = KodaBootIntroRenderer().apply { attachAssets(assets) }

    @Volatile var uiState: StudioUiStateSnapshot = StudioUiStateSnapshot()
        private set

    @Volatile private var safeTopPx: Float = 0f
    @Volatile private var safeBottomPx: Float = 0f

    private val hitLock = Any()
    private val currentHitRegions = ArrayList<HitRegion>(80)
    private var maxContentScroll = 0f

    private var touchStartY = 0f
    private var lastTouchY = 0f
    private var lastMoveTimeNs = 0L
    private var scrollVelocityPxPerSec = 0f
    private var isDraggingHit: HitRegion? = null
    private var pressedTapHit: HitRegion? = null
    private var movedBeyondTap = false

    private val logoClipPath = Path()
    private var cachedBgW = -1f
    private val bgAmbientPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val logoBmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    init {
        setEGLContextClientVersion(3)
        renderer = StudioGlRenderer()
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        isFocusable = true
        isFocusableInTouchMode = true

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            safeTopPx = bars.top.toFloat()
            safeBottomPx = bars.bottom.toFloat()
            insets
        }
    }

    fun updateUiState(transform: (StudioUiStateSnapshot) -> StudioUiStateSnapshot) {
        uiState = transform(uiState)
    }

    fun handleBackPress(): Boolean {
        val cur = uiState
        if (cur.modal != null) {
            updateUiState { it.copy(modal = null) }
            return true
        }
        if (cur.overlayMode != StudioOverlayMode.NONE) {
            if (cur.overlayMode == StudioOverlayMode.CALIBRATION_5PT) {
                viewModel.setCalibrationCursorSuppressed(false)
                StudioOverlaysAndModals.calibStepIdx = 0
            }
            updateUiState { it.copy(overlayMode = StudioOverlayMode.NONE) }
            return true
        }
        if (cur.activeTab != StudioTab.ENGINE) {
            updateUiState { it.copy(activeTab = StudioTab.ENGINE) }
            return true
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bootIntro.isActive()) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) bootIntro.dismiss()
            return true
        }

        val x = event.x
        val y = event.y
        val density = resources.displayMetrics.density
        val slopPx = 10f * density
        val nowNs = System.nanoTime()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartY = y
                lastTouchY = y
                lastMoveTimeNs = nowNs
                scrollVelocityPxPerSec = 0f
                movedBeyondTap = false

                isDraggingHit = synchronized(hitLock) {
                    currentHitRegions.lastOrNull { it.onDrag != null && it.rect.contains(x, y) }
                }
                pressedTapHit = if (isDraggingHit == null) {
                    synchronized(hitLock) {
                        currentHitRegions.lastOrNull { it.onTap != null && it.rect.contains(x, y) }
                    }
                } else null

                pressedTapHit?.let { hr ->
                    animator.pressedRegionId = hr.id
                    val nx = ((x - hr.rect.left) / hr.rect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val ny = ((y - hr.rect.top) / hr.rect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    animator.pressedNormX = nx
                    animator.pressedNormY = ny
                }

                isDraggingHit?.let { hr ->
                    val nx = ((x - hr.rect.left) / hr.rect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val ny = ((y - hr.rect.top) / hr.rect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    hr.onDrag?.invoke(nx, ny, true, false)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dragTarget = isDraggingHit
                if (dragTarget != null) {
                    val nx = ((x - dragTarget.rect.left) / dragTarget.rect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val ny = ((y - dragTarget.rect.top) / dragTarget.rect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    dragTarget.onDrag?.invoke(nx, ny, false, false)
                    return true
                }
                val totalDy = abs(y - touchStartY)
                if (totalDy > slopPx) {
                    movedBeyondTap = true
                    animator.pressedRegionId = null
                    pressedTapHit = null
                }
                if (movedBeyondTap && uiState.overlayMode == StudioOverlayMode.NONE && uiState.modal == null) {
                    val dy = lastTouchY - y
                    val dtSec = ((nowNs - lastMoveTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.1f)
                    scrollVelocityPxPerSec = (dy / dtSec).coerceIn(-6000f, 6000f)
                    lastTouchY = y
                    lastMoveTimeNs = nowNs

                    val curTab = uiState.activeTab
                    val oldScroll = uiState.scrollOffsets[curTab] ?: 0f
                    val nextScroll = (oldScroll + dy).coerceIn(0f, maxContentScroll.coerceAtLeast(0f))
                    updateUiState { s -> s.copy(scrollOffsets = s.scrollOffsets + (curTab to nextScroll)) }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dragTarget = isDraggingHit
                isDraggingHit = null
                if (dragTarget != null) {
                    val nx = ((x - dragTarget.rect.left) / dragTarget.rect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val ny = ((y - dragTarget.rect.top) / dragTarget.rect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    dragTarget.onDrag?.invoke(nx, ny, false, true)
                }

                val wasTap = !movedBeyondTap && event.actionMasked == MotionEvent.ACTION_UP
                if (wasTap) {
                    val hit = pressedTapHit ?: synchronized(hitLock) {
                        currentHitRegions.lastOrNull { it.onTap != null && it.rect.contains(x, y) }
                    }
                    if (hit != null) {
                        val nx = ((x - hit.rect.left) / hit.rect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val ny = ((y - hit.rect.top) / hit.rect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        animator.triggerRipple(hit.id, nx, ny)
                        hit.onTap?.invoke()
                    }
                }
                animator.pressedRegionId = null
                pressedTapHit = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private inner class StudioGlRenderer : Renderer {
        private var programId = 0
        private var textureId = 0
        private var offscreenBitmap: android.graphics.Bitmap? = null
        private var offscreenCanvas: Canvas? = null
        private var surfW = 1080
        private var surfH = 1920
        private var lastFrameNs = System.nanoTime()
        private var fpsEma = 60f
        private var fpsPublishTick = 0

        private val quadVertices = floatArrayOf(
            -1f, -1f, 0f, 1f,
             1f, -1f, 1f, 1f,
            -1f,  1f, 0f, 0f,
             1f,  1f, 1f, 0f
        )
        private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(quadVertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(quadVertices)
            .apply { position(0) }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            val vs = compileShader(
                GLES30.GL_VERTEX_SHADER,
                """
                #version 300 es
                layout(location = 0) in vec2 aPos;
                layout(location = 1) in vec2 aUv;
                out vec2 vUv;
                void main() {
                    vUv = aUv;
                    gl_Position = vec4(aPos, 0.0, 1.0);
                }
                """.trimIndent()
            )
            val fs = compileShader(
                GLES30.GL_FRAGMENT_SHADER,
                """
                #version 300 es
                precision mediump float;
                in vec2 vUv;
                uniform sampler2D uTex;
                out vec4 fragColor;
                void main() {
                    fragColor = texture(uTex, vUv);
                }
                """.trimIndent()
            )
            programId = GLES30.glCreateProgram().also { p ->
                GLES30.glAttachShader(p, vs)
                GLES30.glAttachShader(p, fs)
                GLES30.glLinkProgram(p)
            }
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            textureId = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            surfW = width.coerceAtLeast(320)
            surfH = height.coerceAtLeast(320)
            GLES30.glViewport(0, 0, surfW, surfH)
            offscreenBitmap?.recycle()
            offscreenBitmap = android.graphics.Bitmap.createBitmap(surfW, surfH, android.graphics.Bitmap.Config.ARGB_8888)
            offscreenCanvas = Canvas(offscreenBitmap!!)
        }

        override fun onDrawFrame(gl: GL10?) {
            val nowNs = System.nanoTime()
            val dtMs = ((nowNs - lastFrameNs) / 1_000_000f).coerceIn(2f, 60f)
            lastFrameNs = nowNs
            val instFps = (1000f / dtMs).coerceIn(1f, 240f)
            fpsEma = fpsEma * 0.9f + instFps * 0.1f
            fpsPublishTick++
            if (fpsPublishTick >= 18) {
                fpsPublishTick = 0
                viewModel.updateLiveUiMetrics(fpsEma, 1000f / fpsEma)
            }

            val bmp = offscreenBitmap ?: return
            val canvas = offscreenCanvas ?: return
            drawStudioFrame(canvas, surfW.toFloat(), surfH.toFloat(), dtMs)

            GLES30.glClearColor(0.027f, 0.035f, 0.055f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            GLES30.glUseProgram(programId)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)

            vertexBuffer.position(0)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, vertexBuffer)
            vertexBuffer.position(2)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, vertexBuffer)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }

        private fun compileShader(type: Int, src: String): Int {
            return GLES30.glCreateShader(type).also { s ->
                GLES30.glShaderSource(s, src)
                GLES30.glCompileShader(s)
            }
        }
    }

    private fun drawStudioFrame(canvas: Canvas, w: Float, h: Float, dtMs: Float) {
        val density = resources.displayMetrics.density.coerceIn(1f, 4f)
        if (bootIntro.isActive()) {
            bootIntro.render(canvas, w, h, density)
            return
        }

        val snap = uiState
        animator.step(dtMs, snap.activeTab.ordinal, snap.mesaSubTab.ordinal)

        // Inertial scroll decay when finger is lifted
        if (pressedTapHit == null && isDraggingHit == null && abs(scrollVelocityPxPerSec) > 12f) {
            val dtSec = dtMs / 1000f
            val curTab = snap.activeTab
            val oldScroll = snap.scrollOffsets[curTab] ?: 0f
            val nextScroll = (oldScroll + scrollVelocityPxPerSec * dtSec).coerceIn(0f, maxContentScroll.coerceAtLeast(0f))
            if (nextScroll != oldScroll) {
                updateUiState { s -> s.copy(scrollOffsets = s.scrollOffsets + (curTab to nextScroll)) }
            } else {
                scrollVelocityPxPerSec = 0f
            }
            scrollVelocityPxPerSec *= exp(-7.5f * dtSec)
        }

        val regions = ArrayList<HitRegion>(80)
        val ctx = StudioDrawContext(canvas, w, h, density, regions, animator, assets, dtMs)

        // Atmospheric studio background
        canvas.drawColor(StudioColors.BG_OBSIDIAN)
        if (cachedBgW != w || bgAmbientPaint.shader == null) {
            cachedBgW = w
            bgAmbientPaint.shader = RadialGradient(
                w * 0.5f, h * 0.12f, maxOf(w, h) * 0.72f,
                intArrayOf(0x1C00E5FF, 0x0F8B5CF6, 0x0007090E),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgAmbientPaint)

        if (snap.overlayMode != StudioOverlayMode.NONE) {
            StudioOverlaysAndModals.drawFullscreenOverlay(ctx, viewModel, snap.overlayMode) {
                updateUiState { it.copy(overlayMode = StudioOverlayMode.NONE) }
            }
            synchronized(hitLock) { currentHitRegions.clear(); currentHitRegions.addAll(regions) }
            return
        }

        val topInset = maxOf(safeTopPx, ctx.dp(24f))
        val bottomInset = maxOf(safeBottomPx, ctx.dp(10f))
        val brandBarH = ctx.dp(54f)
        val navBarH = ctx.dp(66f)
        val headerTotalH = topInset + brandBarH
        val navTopY = h - bottomInset - navBarH - ctx.dp(10f)
        val scroll = snap.scrollOffsets[snap.activeTab] ?: 0f

        // Scrollable content body with cross-fade transition
        canvas.save()
        canvas.clipRect(0f, headerTotalH, w, navTopY)
        canvas.translate(0f, -scroll)
        val contentStart = headerTotalH + ctx.dp(10f)
        val contentBottom = when (snap.activeTab) {
            StudioTab.ENGINE -> StudioEngineAndHubTabs.drawEngineTab(ctx, viewModel, { m -> updateUiState { it.copy(modal = m) } }, contentStart)
            StudioTab.MESA -> StudioMesaTab.drawMesaTab(ctx, viewModel, snap, ::updateUiState, { m -> updateUiState { it.copy(modal = m) } }, contentStart)
            StudioTab.HUB -> StudioEngineAndHubTabs.drawHubTab(ctx, viewModel, { m -> updateUiState { it.copy(modal = m) } }, onPickCursorFile, contentStart)
            StudioTab.PEN_DISPLAY -> StudioEngineAndHubTabs.drawPenDisplayTab(ctx, viewModel, snap, ::updateUiState, contentStart)
        }
        canvas.restore()
        maxContentScroll = (contentBottom - navTopY + ctx.dp(28f)).coerceAtLeast(0f)

        // Translate recorded body hitRegions by -scroll & clip to visible viewport between header & bottom nav
        val scrolledRegions = ArrayList<HitRegion>(regions.size + 12)
        for (hr in regions) {
            val adj = RectF(hr.rect.left, hr.rect.top - scroll, hr.rect.right, hr.rect.bottom - scroll)
            if (adj.bottom > headerTotalH && adj.top < navTopY) {
                scrolledRegions.add(hr.copy(rect = adj))
            }
        }

        // Fixed Top Studio Brand Header
        val barCtx = StudioDrawContext(canvas, w, h, density, scrolledRegions, animator, assets, dtMs)
        barCtx.fillPaint.shader = LinearGradient(0f, 0f, 0f, headerTotalH + ctx.dp(8f), 0xF507090E.toInt(), 0xCC07090E.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, headerTotalH, barCtx.fillPaint)
        barCtx.fillPaint.shader = null
        barCtx.strokePaint.color = StudioColors.BORDER
        barCtx.strokePaint.strokeWidth = ctx.dp(0.8f)
        canvas.drawLine(0f, headerTotalH, w, headerTotalH, barCtx.strokePaint)

        // Mini rounded app logo + "kodawintab neo" title + live engine/fps badge
        val logoSize = ctx.dp(30f)
        val logoX = ctx.dp(16f)
        val logoY = topInset + (brandBarH - logoSize) * 0.5f
        val logoRect = RectF(logoX, logoY, logoX + logoSize, logoY + logoSize)
        assets.appLogoBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
            canvas.save()
            logoClipPath.reset()
            logoClipPath.addRoundRect(logoRect, ctx.dp(8f), ctx.dp(8f), Path.Direction.CW)
            canvas.clipPath(logoClipPath)
            canvas.drawBitmap(bmp, null, logoRect, logoBmpPaint)
            canvas.restore()
            barCtx.borderPaint.color = StudioColors.CYAN_SOFT
            barCtx.borderPaint.strokeWidth = ctx.dp(1.2f)
            canvas.drawRoundRect(logoRect, ctx.dp(8f), ctx.dp(8f), barCtx.borderPaint)
        } ?: StudioIcons.draw(canvas, StudioIconType.STYLUS_PEN, logoRect.centerX(), logoRect.centerY(), ctx.dp(20f), StudioColors.CYAN)

        val titleBase = topInset + brandBarH * 0.5f + ctx.dp(5f)
        barCtx.h2Paint.textSize = ctx.sp(15.5f)
        barCtx.h2Paint.color = StudioColors.TEXT_PRIMARY
        barCtx.h2Paint.textAlign = Paint.Align.LEFT
        val leftBrand = "kodawintab "
        val leftW = barCtx.h2Paint.measureText(leftBrand)
        canvas.drawText(leftBrand, logoRect.right + ctx.dp(10f), titleBase, barCtx.h2Paint)
        barCtx.h2Paint.color = StudioColors.CYAN
        canvas.drawText("neo", logoRect.right + ctx.dp(10f) + leftW, titleBase, barCtx.h2Paint)

        val es = viewModel.engineState.value
        val pillColor = if (es.isActive) StudioColors.EMERALD else if (es.coreEngineActive) StudioColors.CYAN else StudioColors.AMBER
        val pillLabel = String.format(Locale.US, "%s · %.0f FPS", if (es.isActive) "ADB" else "CORE", viewModel.liveUiFps.value)
        barCtx.drawStatusPillBadge(w - ctx.dp(118f), topInset + (brandBarH - ctx.dp(22f)) * 0.5f, pillLabel, pillColor, pulsing = true)

        // Floating Bottom Studio Navigation Bar with sliding glowing pill & spring icons
        val navPad = ctx.dp(12f)
        val navRect = RectF(navPad, navTopY, w - navPad, navTopY + navBarH)
        barCtx.fillPaint.color = 0xEA0E1422.toInt()
        canvas.drawRoundRect(navRect, ctx.dp(20f), ctx.dp(20f), barCtx.fillPaint)
        barCtx.borderPaint.color = StudioColors.BORDER
        barCtx.borderPaint.strokeWidth = ctx.dp(1.1f)
        canvas.drawRoundRect(navRect, ctx.dp(20f), ctx.dp(20f), barCtx.borderPaint)

        val tabs = StudioTab.entries
        val tabW = navRect.width() / tabs.size
        val slideIdx = animator.activeTabIndicatorIndex.coerceIn(0f, (tabs.size - 1).toFloat())
        val activePill = RectF(
            navRect.left + ctx.dp(5f) + slideIdx * tabW,
            navRect.top + ctx.dp(5f),
            navRect.left + (slideIdx + 1f) * tabW - ctx.dp(5f),
            navRect.bottom - ctx.dp(5f)
        )
        barCtx.fillPaint.color = StudioColors.CYAN
        canvas.drawRoundRect(activePill, ctx.dp(15f), ctx.dp(15f), barCtx.fillPaint)

        tabs.forEachIndexed { idx, tab ->
            val sel = snap.activeTab == tab
            val tx = navRect.left + idx * tabW
            val tr = RectF(tx, navRect.top, tx + tabW, navRect.bottom)
            val id = "nav_tab_${tab.name}"
            val anim = animator.getButtonState(id)
            val fg = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_SECONDARY

            canvas.save()
            if (anim.scale != 1f) {
                canvas.scale(anim.scale, anim.scale, tr.centerX(), tr.centerY())
            }
            StudioIcons.draw(canvas, tab.icon, tr.centerX(), tr.top + ctx.dp(24f), ctx.dp(18f), fg)
            barCtx.chipPaint.color = fg
            barCtx.chipPaint.textSize = ctx.sp(10f)
            barCtx.chipPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(tab.label, tr.centerX(), tr.bottom - ctx.dp(12f), barCtx.chipPaint)
            canvas.restore()

            scrolledRegions.add(HitRegion(id, tr, onTap = {
                scrollVelocityPxPerSec = 0f
                updateUiState { it.copy(activeTab = tab) }
            }))
        }

        // Toast or Error Banner floating neatly above the bottom nav bar
        val toastMsg = viewModel.statusToast.value
        val err = viewModel.errorPopup.value
        if (toastMsg != null) {
            val toastRect = RectF(ctx.dp(16f), navTopY - ctx.dp(54f), w - ctx.dp(16f), navTopY - ctx.dp(8f))
            barCtx.fillPaint.color = StudioColors.SURFACE_ALT
            canvas.drawRoundRect(toastRect, ctx.dp(12f), ctx.dp(12f), barCtx.fillPaint)
            barCtx.borderPaint.color = StudioColors.EMERALD
            canvas.drawRoundRect(toastRect, ctx.dp(12f), ctx.dp(12f), barCtx.borderPaint)
            StudioIcons.draw(canvas, StudioIconType.CHECK_CIRCLE, toastRect.left + ctx.dp(20f), toastRect.centerY(), ctx.dp(16f), StudioColors.EMERALD)
            barCtx.monoPaint.color = StudioColors.EMERALD
            barCtx.monoPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(toastMsg.take(40), toastRect.left + ctx.dp(36f), toastRect.centerY() + ctx.dp(4f), barCtx.monoPaint)
            scrolledRegions.add(HitRegion("toast_dismiss", toastRect, onTap = { viewModel.clearToast() }))
        } else if (err != null) {
            val errRect = RectF(ctx.dp(16f), navTopY - ctx.dp(60f), w - ctx.dp(16f), navTopY - ctx.dp(8f))
            barCtx.fillPaint.color = 0xFF2B121A.toInt()
            canvas.drawRoundRect(errRect, ctx.dp(12f), ctx.dp(12f), barCtx.fillPaint)
            barCtx.borderPaint.color = StudioColors.CRIMSON
            canvas.drawRoundRect(errRect, ctx.dp(12f), ctx.dp(12f), barCtx.borderPaint)
            StudioIcons.draw(canvas, StudioIconType.CLOSE_X, errRect.left + ctx.dp(20f), errRect.centerY(), ctx.dp(15f), StudioColors.CRIMSON)
            barCtx.h2Paint.color = StudioColors.CRIMSON
            barCtx.h2Paint.textAlign = Paint.Align.LEFT
            canvas.drawText("${err.errorName}: ${err.reason.take(32)}", errRect.left + ctx.dp(36f), errRect.centerY() + ctx.dp(4f), barCtx.h2Paint)
            scrolledRegions.add(HitRegion("err_dismiss", errRect, onTap = { viewModel.dismissErrorPopup() }))
        }

        // Modal Overlay if active
        snap.modal?.let { modal ->
            val modalRegions = ArrayList<HitRegion>(32)
            val modalCtx = StudioDrawContext(canvas, w, h, density, modalRegions, animator, assets, dtMs)
            StudioOverlaysAndModals.drawModal(modalCtx, viewModel, modal) {
                updateUiState { it.copy(modal = null) }
            }
            scrolledRegions.clear()
            scrolledRegions.addAll(modalRegions)
        }

        synchronized(hitLock) {
            currentHitRegions.clear()
            currentHitRegions.addAll(scrolledRegions)
        }
    }
}
