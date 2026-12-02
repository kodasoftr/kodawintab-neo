package com.example.ui.gpu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock

/**
 * Dual-stage GPU Boot Intro:
 *   Stage 1 (0%..46%): Centered "kodasoft®" + "brasil" brand bumper.
 *   Stage 2 (46%..100%): App logo squircle with animated halo ring + "kodawintab neo" title.
 */
class KodaBootIntroRenderer(
    private val durationMs: Long = 3600L,
    private val clockMs: () -> Long = { SystemClock.uptimeMillis() }
) {

    private var startMs: Long = clockMs()
    @Volatile var isDismissed: Boolean = false
        private set

    private var cachedAssets: StudioAssetCache? = null
    private var lastGlowW = -1f

    private val bgPaint by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = StudioColors.BG_OBSIDIAN } }
    private val glowPaint by lazy { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val brandPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = StudioColors.TEXT_PRIMARY
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    private val subPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = StudioColors.CYAN
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
    }
    private val barPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = StudioColors.CYAN
            strokeCap = Paint.Cap.ROUND
        }
    }
    private val ringPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }
    private val bitmapPaint by lazy { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    private val neoBadgePaint by lazy { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val clipPath = Path()
    private val sweepMatrix = Matrix()

    fun attachAssets(assets: StudioAssetCache) {
        if (cachedAssets === assets) return
        cachedAssets = assets
        brandPaint.typeface = Typeface.create(assets.displayFont, Typeface.BOLD)
        subPaint.typeface = assets.bodyFont
    }

    fun restart() {
        startMs = clockMs()
        isDismissed = false
    }

    fun isActive(): Boolean {
        if (isDismissed) return false
        return (clockMs() - startMs) < durationMs
    }

    fun currentStage(): Int {
        val elapsed = (clockMs() - startMs).coerceAtLeast(0L)
        val t = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        return if (t < 0.46f) 1 else 2
    }

    fun dismiss() {
        isDismissed = true
    }

    fun render(canvas: Canvas, width: Float, height: Float, density: Float) {
        val elapsed = (clockMs() - startMs).coerceAtLeast(0L)
        val t = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val cx = width * 0.5f
        val cy = height * 0.48f

        // Ambient radial spotlight
        if (lastGlowW != width || glowPaint.shader == null) {
            lastGlowW = width
            glowPaint.shader = RadialGradient(
                cx, cy, maxOf(width, height) * 0.42f,
                intArrayOf(0x2800E5FF, 0x128B5CF6, 0x0007090E),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width, height, glowPaint)

        // Stage 1: kodasoft® / brasil (0.00 -> 0.48)
        if (t < 0.48f) {
            val s1 = (t / 0.48f).coerceIn(0f, 1f)
            val fadeIn = (s1 / 0.20f).coerceIn(0f, 1f)
            val fadeOut = if (s1 > 0.78f) ((1f - s1) / 0.22f).coerceIn(0f, 1f) else 1f
            val alpha = (255 * fadeIn * fadeOut).toInt().coerceIn(0, 255)
            val ease = 1f - (1f - s1) * (1f - s1)
            val scale = 0.94f + 0.06f * ease

            canvas.save()
            canvas.scale(scale, scale, cx, cy)
            brandPaint.color = StudioColors.TEXT_PRIMARY
            brandPaint.textSize = 38f * density
            brandPaint.alpha = alpha
            canvas.drawText("kodasoft®", cx, cy, brandPaint)

            subPaint.color = StudioColors.CYAN
            subPaint.textSize = 14f * density
            subPaint.letterSpacing = 0.28f
            subPaint.alpha = (alpha * 0.92f).toInt()
            canvas.drawText("brasil", cx, cy + 28f * density, subPaint)

            val halfBar = 76f * density * ease
            barPaint.color = StudioColors.CYAN
            barPaint.strokeWidth = 2.4f * density
            barPaint.alpha = (alpha * 0.85f).toInt()
            canvas.drawLine(cx - halfBar, cy + 48f * density, cx + halfBar, cy + 48f * density, barPaint)
            canvas.restore()
            return
        }

        // Stage 2: App Logo + "kodawintab neo" (0.44 -> 1.00)
        val s2 = ((t - 0.44f) / 0.56f).coerceIn(0f, 1f)
        val fadeIn = (s2 / 0.22f).coerceIn(0f, 1f)
        val fadeOut = if (s2 > 0.82f) ((1f - s2) / 0.18f).coerceIn(0f, 1f) else 1f
        val masterAlpha = (255 * fadeIn * fadeOut).toInt().coerceIn(0, 255)
        val popScale = 0.88f + 0.12f * (1f - (1f - fadeIn) * (1f - fadeIn))

        val logoCenterY = cy - 36f * density
        val iconSize = 86f * density
        val halfIcon = iconSize * 0.5f
        val corner = 22f * density

        canvas.save()
        canvas.scale(popScale, popScale, cx, logoCenterY)

        // Rotating luminous halo ring around app logo
        val haloRadius = halfIcon + 10f * density
        val sweep = SweepGradient(
            cx, logoCenterY,
            intArrayOf(StudioColors.CYAN, StudioColors.VIOLET, StudioColors.EMERALD, StudioColors.CYAN),
            floatArrayOf(0f, 0.35f, 0.7f, 1f)
        )
        sweepMatrix.setRotate(s2 * 300f, cx, logoCenterY)
        sweep.setLocalMatrix(sweepMatrix)
        ringPaint.shader = sweep
        ringPaint.strokeWidth = 3f * density
        ringPaint.alpha = masterAlpha
        canvas.drawCircle(cx, logoCenterY, haloRadius, ringPaint)
        ringPaint.shader = null

        // Outer soft rim glow
        ringPaint.color = StudioColors.CYAN
        ringPaint.strokeWidth = 1.2f * density
        ringPaint.alpha = (masterAlpha * 0.35f).toInt()
        canvas.drawRoundRect(
            RectF(cx - halfIcon - 3f * density, logoCenterY - halfIcon - 3f * density, cx + halfIcon + 3f * density, logoCenterY + halfIcon + 3f * density),
            corner + 3f * density, corner + 3f * density,
            ringPaint
        )

        // Clipped squircle app logo
        val logoRect = RectF(cx - halfIcon, logoCenterY - halfIcon, cx + halfIcon, logoCenterY + halfIcon)
        clipPath.reset()
        clipPath.addRoundRect(logoRect, corner, corner, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)
        val bmp: Bitmap? = cachedAssets?.appLogoBitmap
        if (bmp != null && !bmp.isRecycled) {
            bitmapPaint.alpha = masterAlpha
            canvas.drawBitmap(bmp, null, logoRect, bitmapPaint)
        } else {
            neoBadgePaint.color = StudioColors.SURFACE_ALT
            neoBadgePaint.alpha = masterAlpha
            canvas.drawRect(logoRect, neoBadgePaint)
            StudioIcons.draw(canvas, StudioIconType.STYLUS_PEN, cx, logoCenterY, iconSize * 0.56f, StudioAnimator.withAlpha(StudioColors.CYAN, fadeIn * fadeOut))
        }
        canvas.restore()
        canvas.restore()

        // App name: "kodawintab neo"
        val titleY = logoCenterY + halfIcon + 48f * density
        brandPaint.textSize = 27f * density
        brandPaint.color = StudioColors.TEXT_PRIMARY
        brandPaint.textAlign = Paint.Align.LEFT
        brandPaint.alpha = masterAlpha

        val leftWord = "kodawintab "
        val rightWord = "neo"
        val wLeft = brandPaint.measureText(leftWord)
        val wRight = brandPaint.measureText(rightWord)
        val startTextX = cx - (wLeft + wRight) * 0.5f

        canvas.drawText(leftWord, startTextX, titleY, brandPaint)
        brandPaint.color = StudioColors.CYAN
        brandPaint.alpha = masterAlpha
        canvas.drawText(rightWord, startTextX + wLeft, titleY, brandPaint)
        brandPaint.textAlign = Paint.Align.CENTER

        // Subtitle & subtle capsule progress track
        subPaint.color = StudioColors.TEXT_SECONDARY
        subPaint.textSize = 10.5f * density
        subPaint.letterSpacing = 0.18f
        subPaint.alpha = (masterAlpha * 0.80f).toInt()
        canvas.drawText("STUDIO DIGITIZER & PEN DISPLAY", cx, titleY + 22f * density, subPaint)
        subPaint.letterSpacing = 0f

        val trackW = 148f * density
        val trackY = titleY + 42f * density
        barPaint.color = StudioColors.BORDER
        barPaint.strokeWidth = 3f * density
        barPaint.alpha = (masterAlpha * 0.6f).toInt()
        canvas.drawLine(cx - trackW * 0.5f, trackY, cx + trackW * 0.5f, trackY, barPaint)

        barPaint.color = StudioColors.CYAN
        barPaint.alpha = masterAlpha
        canvas.drawLine(cx - trackW * 0.5f, trackY, cx - trackW * 0.5f + trackW * s2, trackY, barPaint)
    }
}
