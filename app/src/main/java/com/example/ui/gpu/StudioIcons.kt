package com.example.ui.gpu

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

enum class StudioIconType {
    ENGINE_CORE,
    STYLUS_PEN,
    USB_HUB,
    PEN_DISPLAY,
    CROP_AREA,
    CURVE_PEN,
    EXPRESS_KEYS,
    FILTER_SLIDERS,
    DPI_RULER,
    POWER_BOLT,
    TERMINAL_ADB,
    WIRELESS_WIFI,
    SHIELD_CHECK,
    BATTERY_BOLT,
    MOUSE_DEVICE,
    KEYBOARD_DEVICE,
    CURSOR_POINTER,
    CALIBRATE_TARGET,
    BRUSH_SHEET,
    APP_WINDOW,
    ROTATION_SYNC,
    CHECK_CIRCLE,
    CLOSE_X,
    COPY_CLIPBOARD,
    SWAP_SLOTS,
    FOLDER_OPEN
}

/**
 * Crisp procedural vector icons rendered directly onto GPU Canvas at any DPI.
 */
object StudioIcons {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val path = Path()

    fun draw(canvas: Canvas, icon: StudioIconType, cx: Float, cy: Float, size: Float, color: Int) {
        val r = size * 0.42f
        strokePaint.color = color
        strokePaint.strokeWidth = (size * 0.088f).coerceAtLeast(1.5f)
        fillPaint.color = color

        when (icon) {
            StudioIconType.ENGINE_CORE -> {
                canvas.drawRoundRect(RectF(cx - r * 0.62f, cy - r * 0.62f, cx + r * 0.62f, cy + r * 0.62f), r * 0.2f, r * 0.2f, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.2f, fillPaint)
                val pinOut = r * 0.98f
                val pinIn = r * 0.66f
                for (d in listOf(-r * 0.28f, r * 0.28f)) {
                    canvas.drawLine(cx + d, cy - pinOut, cx + d, cy - pinIn, strokePaint)
                    canvas.drawLine(cx + d, cy + pinIn, cx + d, cy + pinOut, strokePaint)
                    canvas.drawLine(cx - pinOut, cy + d, cx - pinIn, cy + d, strokePaint)
                    canvas.drawLine(cx + pinIn, cy + d, cx + pinOut, cy + d, strokePaint)
                }
            }

            StudioIconType.STYLUS_PEN, StudioIconType.CURVE_PEN -> {
                path.reset()
                path.moveTo(cx - r * 0.78f, cy + r * 0.78f)
                path.lineTo(cx - r * 0.60f, cy + r * 0.16f)
                path.lineTo(cx + r * 0.38f, cy - r * 0.82f)
                path.lineTo(cx + r * 0.82f, cy - r * 0.38f)
                path.lineTo(cx - r * 0.16f, cy + r * 0.60f)
                path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx + r * 0.12f, cy - r * 0.56f, cx + r * 0.56f, cy - r * 0.12f, strokePaint)
            }

            StudioIconType.USB_HUB -> {
                canvas.drawLine(cx, cy + r * 0.85f, cx, cy - r * 0.65f, strokePaint)
                canvas.drawCircle(cx, cy + r * 0.75f, r * 0.22f, fillPaint)
                // Arrowhead top
                path.reset()
                path.moveTo(cx - r * 0.22f, cy - r * 0.50f)
                path.lineTo(cx, cy - r * 0.88f)
                path.lineTo(cx + r * 0.22f, cy - r * 0.50f)
                canvas.drawPath(path, strokePaint)
                // Left branch
                path.reset()
                path.moveTo(cx, cy + r * 0.25f)
                path.lineTo(cx - r * 0.58f, cy - r * 0.18f)
                path.lineTo(cx - r * 0.58f, cy - r * 0.48f)
                canvas.drawPath(path, strokePaint)
                canvas.drawCircle(cx - r * 0.58f, cy - r * 0.52f, r * 0.16f, fillPaint)
                // Right branch
                path.reset()
                path.moveTo(cx, cy + r * 0.05f)
                path.lineTo(cx + r * 0.58f, cy - r * 0.28f)
                path.lineTo(cx + r * 0.58f, cy - r * 0.45f)
                canvas.drawPath(path, strokePaint)
                canvas.drawRect(RectF(cx + r * 0.42f, cy - r * 0.68f, cx + r * 0.74f, cy - r * 0.36f), fillPaint)
            }

            StudioIconType.PEN_DISPLAY -> {
                canvas.drawRoundRect(RectF(cx - r * 0.92f, cy - r * 0.68f, cx + r * 0.92f, cy + r * 0.46f), r * 0.2f, r * 0.2f, strokePaint)
                canvas.drawLine(cx - r * 0.38f, cy + r * 0.78f, cx + r * 0.38f, cy + r * 0.78f, strokePaint)
                canvas.drawLine(cx, cy + r * 0.48f, cx, cy + r * 0.78f, strokePaint)
                // Diagonal stylus stroke inside display
                canvas.drawLine(cx - r * 0.45f, cy + r * 0.16f, cx + r * 0.45f, cy - r * 0.34f, strokePaint)
            }

            StudioIconType.CROP_AREA -> {
                val c = r * 0.80f
                val l = r * 0.42f
                // Top-left & bottom-right corners
                path.reset()
                path.moveTo(cx - c, cy - c + l); path.lineTo(cx - c, cy - c); path.lineTo(cx - c + l, cy - c)
                path.moveTo(cx + c - l, cy - c); path.lineTo(cx + c, cy - c); path.lineTo(cx + c, cy - c + l)
                path.moveTo(cx - c, cy + c - l); path.lineTo(cx - c, cy + c); path.lineTo(cx - c + l, cy + c)
                path.moveTo(cx + c - l, cy + c); path.lineTo(cx + c, cy + c); path.lineTo(cx + c, cy + c - l)
                canvas.drawPath(path, strokePaint)
                canvas.drawRect(RectF(cx - r * 0.34f, cy - r * 0.26f, cx + r * 0.34f, cy + r * 0.26f), strokePaint)
            }

            StudioIconType.EXPRESS_KEYS -> {
                val box = r * 0.32f
                val gap = r * 0.42f
                for (gx in listOf(-gap, gap)) {
                    for (gy in listOf(-gap, gap)) {
                        canvas.drawRoundRect(RectF(cx + gx - box, cy + gy - box, cx + gx + box, cy + gy + box), r * 0.12f, r * 0.12f, strokePaint)
                    }
                }
            }

            StudioIconType.FILTER_SLIDERS -> {
                for ((idx, knobOffset) in listOf(-0.35f, 0.32f, -0.10f).withIndex()) {
                    val ly = cy + (idx - 1) * r * 0.56f
                    canvas.drawLine(cx - r * 0.86f, ly, cx + r * 0.86f, ly, strokePaint)
                    canvas.drawCircle(cx + knobOffset * r, ly, r * 0.20f, fillPaint)
                }
            }

            StudioIconType.DPI_RULER -> {
                canvas.drawRoundRect(RectF(cx - r * 0.86f, cy - r * 0.42f, cx + r * 0.86f, cy + r * 0.42f), r * 0.15f, r * 0.15f, strokePaint)
                for (i in -2..2) {
                    val tx = cx + i * r * 0.30f
                    val h = if (i % 2 == 0) r * 0.38f else r * 0.22f
                    canvas.drawLine(tx, cy - r * 0.42f, tx, cy - r * 0.42f + h, strokePaint)
                }
            }

            StudioIconType.POWER_BOLT, StudioIconType.BATTERY_BOLT -> {
                path.reset()
                path.moveTo(cx + r * 0.14f, cy - r * 0.90f)
                path.lineTo(cx - r * 0.52f, cy + r * 0.06f)
                path.lineTo(cx + r * 0.04f, cy + r * 0.06f)
                path.lineTo(cx - r * 0.16f, cy + r * 0.90f)
                path.lineTo(cx + r * 0.52f, cy - r * 0.08f)
                path.lineTo(cx - r * 0.04f, cy - r * 0.08f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            StudioIconType.TERMINAL_ADB -> {
                canvas.drawRoundRect(RectF(cx - r * 0.88f, cy - r * 0.68f, cx + r * 0.88f, cy + r * 0.68f), r * 0.2f, r * 0.2f, strokePaint)
                path.reset()
                path.moveTo(cx - r * 0.50f, cy - r * 0.26f)
                path.lineTo(cx - r * 0.14f, cy)
                path.lineTo(cx - r * 0.50f, cy + r * 0.26f)
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx + r * 0.06f, cy + r * 0.26f, cx + r * 0.50f, cy + r * 0.26f, strokePaint)
            }

            StudioIconType.WIRELESS_WIFI -> {
                canvas.drawCircle(cx, cy + r * 0.58f, r * 0.15f, fillPaint)
                canvas.drawArc(RectF(cx - r * 0.48f, cy - r * 0.06f, cx + r * 0.48f, cy + r * 0.90f), -135f, 90f, false, strokePaint)
                canvas.drawArc(RectF(cx - r * 0.88f, cy - r * 0.46f, cx + r * 0.88f, cy + r * 1.30f), -135f, 90f, false, strokePaint)
            }

            StudioIconType.SHIELD_CHECK -> {
                path.reset()
                path.moveTo(cx, cy - r * 0.88f)
                path.lineTo(cx + r * 0.74f, cy - r * 0.56f)
                path.lineTo(cx + r * 0.74f, cy + r * 0.08f)
                path.quadTo(cx + r * 0.68f, cy + r * 0.66f, cx, cy + r * 0.92f)
                path.quadTo(cx - r * 0.68f, cy + r * 0.66f, cx - r * 0.74f, cy + r * 0.08f)
                path.lineTo(cx - r * 0.74f, cy - r * 0.56f)
                path.close()
                canvas.drawPath(path, strokePaint)
                path.reset()
                path.moveTo(cx - r * 0.30f, cy + r * 0.02f)
                path.lineTo(cx - r * 0.06f, cy + r * 0.28f)
                path.lineTo(cx + r * 0.36f, cy - r * 0.22f)
                canvas.drawPath(path, strokePaint)
            }

            StudioIconType.MOUSE_DEVICE -> {
                canvas.drawRoundRect(RectF(cx - r * 0.56f, cy - r * 0.84f, cx + r * 0.56f, cy + r * 0.84f), r * 0.52f, r * 0.52f, strokePaint)
                canvas.drawLine(cx, cy - r * 0.56f, cx, cy - r * 0.18f, strokePaint)
            }

            StudioIconType.KEYBOARD_DEVICE -> {
                canvas.drawRoundRect(RectF(cx - r * 0.92f, cy - r * 0.56f, cx + r * 0.92f, cy + r * 0.56f), r * 0.18f, r * 0.18f, strokePaint)
                for (i in -2..2) {
                    canvas.drawCircle(cx + i * r * 0.30f, cy - r * 0.18f, r * 0.07f, fillPaint)
                }
                canvas.drawLine(cx - r * 0.46f, cy + r * 0.22f, cx + r * 0.46f, cy + r * 0.22f, strokePaint)
            }

            StudioIconType.CURSOR_POINTER -> {
                path.reset()
                path.moveTo(cx - r * 0.52f, cy - r * 0.82f)
                path.lineTo(cx - r * 0.52f, cy + r * 0.68f)
                path.lineTo(cx - r * 0.10f, cy + r * 0.28f)
                path.lineTo(cx + r * 0.22f, cy + r * 0.84f)
                path.lineTo(cx + r * 0.44f, cy + r * 0.72f)
                path.lineTo(cx + r * 0.14f, cy + r * 0.18f)
                path.lineTo(cx + r * 0.62f, cy + r * 0.12f)
                path.close()
                canvas.drawPath(path, strokePaint)
            }

            StudioIconType.CALIBRATE_TARGET -> {
                canvas.drawCircle(cx, cy, r * 0.66f, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.16f, fillPaint)
                canvas.drawLine(cx - r * 0.95f, cy, cx - r * 0.42f, cy, strokePaint)
                canvas.drawLine(cx + r * 0.42f, cy, cx + r * 0.95f, cy, strokePaint)
                canvas.drawLine(cx, cy - r * 0.95f, cx, cy - r * 0.42f, strokePaint)
                canvas.drawLine(cx, cy + r * 0.42f, cx, cy + r * 0.95f, strokePaint)
            }

            StudioIconType.BRUSH_SHEET -> {
                canvas.drawRoundRect(RectF(cx - r * 0.74f, cy - r * 0.84f, cx + r * 0.74f, cy + r * 0.84f), r * 0.18f, r * 0.18f, strokePaint)
                path.reset()
                path.moveTo(cx - r * 0.36f, cy + r * 0.30f)
                path.quadTo(cx, cy - r * 0.38f, cx + r * 0.42f, cy + r * 0.16f)
                canvas.drawPath(path, strokePaint)
            }

            StudioIconType.APP_WINDOW -> {
                canvas.drawRoundRect(RectF(cx - r * 0.82f, cy - r * 0.72f, cx + r * 0.82f, cy + r * 0.72f), r * 0.18f, r * 0.18f, strokePaint)
                canvas.drawLine(cx - r * 0.82f, cy - r * 0.24f, cx + r * 0.82f, cy - r * 0.24f, strokePaint)
            }

            StudioIconType.ROTATION_SYNC -> {
                canvas.drawArc(RectF(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.72f), -45f, 250f, false, strokePaint)
                path.reset()
                path.moveTo(cx + r * 0.30f, cy - r * 0.78f)
                path.lineTo(cx + r * 0.68f, cy - r * 0.56f)
                path.lineTo(cx + r * 0.36f, cy - r * 0.30f)
                canvas.drawPath(path, strokePaint)
            }

            StudioIconType.CHECK_CIRCLE -> {
                canvas.drawCircle(cx, cy, r * 0.78f, strokePaint)
                path.reset()
                path.moveTo(cx - r * 0.34f, cy + r * 0.04f)
                path.lineTo(cx - r * 0.08f, cy + r * 0.30f)
                path.lineTo(cx + r * 0.38f, cy - r * 0.24f)
                canvas.drawPath(path, strokePaint)
            }

            StudioIconType.CLOSE_X -> {
                canvas.drawLine(cx - r * 0.58f, cy - r * 0.58f, cx + r * 0.58f, cy + r * 0.58f, strokePaint)
                canvas.drawLine(cx + r * 0.58f, cy - r * 0.58f, cx - r * 0.58f, cy + r * 0.58f, strokePaint)
            }

            StudioIconType.COPY_CLIPBOARD -> {
                canvas.drawRoundRect(RectF(cx - r * 0.24f, cy - r * 0.52f, cx + r * 0.72f, cy + r * 0.76f), r * 0.14f, r * 0.14f, strokePaint)
                path.reset()
                path.moveTo(cx - r * 0.28f, cy + r * 0.36f)
                path.lineTo(cx - r * 0.64f, cy + r * 0.36f)
                path.lineTo(cx - r * 0.64f, cy - r * 0.78f)
                path.lineTo(cx + r * 0.28f, cy - r * 0.78f)
                path.lineTo(cx + r * 0.28f, cy - r * 0.56f)
                canvas.drawPath(path, strokePaint)
            }

            StudioIconType.SWAP_SLOTS -> {
                canvas.drawLine(cx - r * 0.74f, cy - r * 0.28f, cx + r * 0.74f, cy - r * 0.28f, strokePaint)
                path.reset()
                path.moveTo(cx + r * 0.40f, cy - r * 0.60f)
                path.lineTo(cx + r * 0.74f, cy - r * 0.28f)
                path.lineTo(cx + r * 0.40f, cy + r * 0.04f)
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(cx + r * 0.74f, cy + r * 0.32f, cx - r * 0.74f, cy + r * 0.32f, strokePaint)
                path.reset()
                path.moveTo(cx - r * 0.40f, cy)
                path.lineTo(cx - r * 0.74f, cy + r * 0.32f)
                path.lineTo(cx - r * 0.40f, cy + r * 0.64f)
                canvas.drawPath(path, strokePaint)
            }

            StudioIconType.FOLDER_OPEN -> {
                path.reset()
                path.moveTo(cx - r * 0.84f, cy - r * 0.54f)
                path.lineTo(cx - r * 0.22f, cy - r * 0.54f)
                path.lineTo(cx, cy - r * 0.32f)
                path.lineTo(cx + r * 0.84f, cy - r * 0.32f)
                path.lineTo(cx + r * 0.84f, cy + r * 0.62f)
                path.lineTo(cx - r * 0.84f, cy + r * 0.62f)
                path.close()
                canvas.drawPath(path, strokePaint)
            }
        }
    }
}
