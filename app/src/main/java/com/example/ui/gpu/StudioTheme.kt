package com.example.ui.gpu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.hub.HubSlotId

enum class StudioTab(val label: String, val icon: StudioIconType) {
    ENGINE("ENGINE", StudioIconType.ENGINE_CORE),
    MESA("MESA", StudioIconType.STYLUS_PEN),
    HUB("HUB", StudioIconType.USB_HUB),
    PEN_DISPLAY("DISPLAY", StudioIconType.PEN_DISPLAY)
}

enum class MesaSubTab(val label: String, val icon: StudioIconType) {
    AREA("Área/Rot", StudioIconType.CROP_AREA),
    PEN("Caneta", StudioIconType.CURVE_PEN),
    KEYS("Teclas", StudioIconType.EXPRESS_KEYS),
    FILTERS("Filtros", StudioIconType.FILTER_SLIDERS),
    OUTPUT("Saída", StudioIconType.DPI_RULER)
}

sealed interface StudioModal {
    data object ModelPicker : StudioModal
    data class KeyBindingPicker(val title: String, val isBarrel1: Boolean = false, val isBarrel2: Boolean = false, val expressIdx: Int = -1) : StudioModal
    data class HubDevicePicker(val slotId: HubSlotId) : StudioModal
    data class HubAppPicker(val slotId: HubSlotId) : StudioModal
    data object WirelessAdbModal : StudioModal
}

enum class StudioOverlayMode {
    NONE,
    CALIBRATION_5PT,
    BLANK_SHEET_TEST
}

data class HitRegion(
    val id: String,
    val rect: RectF,
    val onTap: (() -> Unit)? = null,
    val onDrag: ((nx: Float, ny: Float, isDown: Boolean, isUp: Boolean) -> Unit)? = null
)

/**
 * Pure ARGB Studio Color Palette (safe for both Android runtime and pure JVM unit tests).
 */
object StudioColors {
    const val BG_OBSIDIAN: Int = 0xFF07090E.toInt()
    const val BG_ELEVATED: Int = 0xFF0C101A.toInt()
    const val SURFACE: Int = 0xFF111726.toInt()
    const val SURFACE_ALT: Int = 0xFF182034.toInt()
    const val SURFACE_GLASS: Int = 0xD912192A.toInt()
    const val BORDER: Int = 0xFF242F46.toInt()
    const val BORDER_HIGHLIGHT: Int = 0x33FFFFFF
    const val CYAN: Int = 0xFF00E5FF.toInt()
    const val CYAN_SOFT: Int = 0x2600E5FF
    const val EMERALD: Int = 0xFF00E676.toInt()
    const val EMERALD_SOFT: Int = 0x2600E676
    const val VIOLET: Int = 0xFF8B5CF6.toInt()
    const val VIOLET_SOFT: Int = 0x298B5CF6
    const val AMBER: Int = 0xFFFFB300.toInt()
    const val CRIMSON: Int = 0xFFFF4567.toInt()
    const val TEXT_PRIMARY: Int = 0xFFF3F6FC.toInt()
    const val TEXT_SECONDARY: Int = 0xFFA2AEC8.toInt()
    const val TEXT_MUTED: Int = 0xFF667391.toInt()
}

/**
 * Cached studio typefaces & app logo bitmap loaded from res/font & res/drawable.
 */
class StudioAssetCache(context: Context?) {
    val displayFont: Typeface
    val bodyFont: Typeface
    val monoFont: Typeface
    val appLogoBitmap: Bitmap?

    init {
        val loadedDisplay = context?.let { runCatching { ResourcesCompat.getFont(it, R.font.space_grotesk) }.getOrNull() }
        val loadedBody = context?.let { runCatching { ResourcesCompat.getFont(it, R.font.inter) }.getOrNull() }
        val loadedMono = context?.let { runCatching { ResourcesCompat.getFont(it, R.font.jetbrains_mono) }.getOrNull() }

        displayFont = loadedDisplay ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        bodyFont = loadedBody ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        monoFont = loadedMono ?: Typeface.MONOSPACE

        appLogoBitmap = context?.let {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeResource(it.resources, R.drawable.wintab_app_icon, opts)
                    ?: BitmapFactory.decodeResource(it.resources, R.drawable.koda_launcher_icon, opts)
            }.getOrNull()
        }
    }
}

class StudioDrawContext(
    val canvas: Canvas,
    val width: Float,
    val height: Float,
    val density: Float,
    val hitRegions: MutableList<HitRegion>,
    val animator: StudioAnimator,
    val assets: StudioAssetCache,
    val dtMs: Float = 16.67f
) {
    fun dp(v: Float): Float = v * density
    fun sp(v: Float): Float = v * density

    private var regionCounter = 0
    private fun nextId(prefix: String): String = "$prefix#${regionCounter++}"

    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1f) }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    val h1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = StudioColors.TEXT_PRIMARY
        textSize = sp(17.5f)
        typeface = Typeface.create(assets.displayFont, Typeface.BOLD)
    }
    val h2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = StudioColors.TEXT_PRIMARY
        textSize = sp(14f)
        typeface = Typeface.create(assets.displayFont, Typeface.BOLD)
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = StudioColors.TEXT_SECONDARY
        textSize = sp(12f)
        typeface = assets.bodyFont
    }
    val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = StudioColors.CYAN
        textSize = sp(11f)
        typeface = assets.monoFont
    }
    val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = StudioColors.TEXT_PRIMARY
        textSize = sp(12f)
        typeface = Typeface.create(assets.displayFont, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    /**
     * Layered glass-obsidian card with subtle vertical sheen, accent glow border, and specular top rim.
     */
    fun drawCard(x: Float, y: Float, w: Float, h: Float, accentColor: Int? = null): Float {
        val r = RectF(x, y, x + w, y + h)
        val radius = dp(16f)

        // Subtle drop shadow
        fillPaint.color = 0x55000000
        canvas.drawRoundRect(RectF(x, y + dp(3f), x + w, y + h + dp(4f)), radius, radius, fillPaint)

        // Gradient obsidian surface
        cardPaint.shader = LinearGradient(
            x, y, x, y + h,
            StudioColors.SURFACE_ALT,
            StudioColors.SURFACE,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(r, radius, radius, cardPaint)
        cardPaint.shader = null

        // Outer accent glow if requested
        if (accentColor != null) {
            borderPaint.color = StudioAnimator.withAlpha(accentColor, 0.22f)
            borderPaint.strokeWidth = dp(4f)
            canvas.drawRoundRect(r, radius, radius, borderPaint)
        }

        // Crisp rim border
        borderPaint.color = accentColor ?: StudioColors.BORDER
        borderPaint.strokeWidth = if (accentColor != null) dp(1.3f) else dp(1f)
        canvas.drawRoundRect(r, radius, radius, borderPaint)

        // Top specular rim highlight
        strokePaint.color = StudioColors.BORDER_HIGHLIGHT
        strokePaint.strokeWidth = dp(1f)
        canvas.drawLine(x + radius, y + dp(1f), x + w - radius, y + dp(1f), strokePaint)

        return y + h + dp(12f)
    }

    fun drawCardTitleWithIcon(x: Float, y: Float, icon: StudioIconType, iconColor: Int, title: String, isH1: Boolean = false) {
        val iconSize = dp(18f)
        StudioIcons.draw(canvas, icon, x + iconSize * 0.5f, y - dp(5f), iconSize, iconColor)
        val p = if (isH1) h1Paint else h2Paint
        p.color = StudioColors.TEXT_PRIMARY
        p.textAlign = Paint.Align.LEFT
        canvas.drawText(title, x + iconSize + dp(8f), y, p)
    }

    fun drawStatusPillBadge(x: Float, y: Float, text: String, color: Int, pulsing: Boolean = false) {
        monoPaint.textSize = sp(10.5f)
        val tw = monoPaint.measureText(text)
        val pillW = tw + dp(22f)
        val pillH = dp(22f)
        val r = RectF(x, y, x + pillW, y + pillH)
        fillPaint.color = StudioAnimator.withAlpha(color, 0.14f)
        canvas.drawRoundRect(r, pillH * 0.5f, pillH * 0.5f, fillPaint)
        borderPaint.color = StudioAnimator.withAlpha(color, 0.55f)
        borderPaint.strokeWidth = dp(1f)
        canvas.drawRoundRect(r, pillH * 0.5f, pillH * 0.5f, borderPaint)

        val dotAlpha = if (pulsing) 0.45f + 0.55f * animator.pulseFactor(1.4f) else 1f
        fillPaint.color = StudioAnimator.withAlpha(color, dotAlpha)
        canvas.drawCircle(x + dp(10f), r.centerY(), dp(3.2f), fillPaint)

        monoPaint.color = color
        monoPaint.textAlign = Paint.Align.LEFT
        val base = r.centerY() - (monoPaint.descent() + monoPaint.ascent()) * 0.5f
        canvas.drawText(text, x + dp(16f), base, monoPaint)
    }

    /**
     * Spring-animated tactile Studio button with optional vector icon, press squish, and radial ripple.
     */
    fun drawPillButton(
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        label: String,
        bgColor: Int = StudioColors.SURFACE_ALT,
        textColor: Int = StudioColors.TEXT_PRIMARY,
        borderColor: Int? = StudioColors.BORDER,
        icon: StudioIconType? = null,
        id: String = nextId("btn"),
        onClick: () -> Unit
    ) {
        val safeH = maxOf(h, dp(48f))
        val r = RectF(x, y, x + w, y + safeH)
        val anim = animator.getButtonState(id)
        val radius = dp(12f)

        canvas.save()
        if (anim.scale != 1f) {
            canvas.scale(anim.scale, anim.scale, r.centerX(), r.centerY())
        }

        // Glow halo on press or strong accent fill
        if (anim.pressGlow > 0.02f) {
            fillPaint.color = StudioAnimator.withAlpha(borderColor ?: StudioColors.CYAN, 0.20f * anim.pressGlow)
            canvas.drawRoundRect(RectF(r.left - dp(2f), r.top - dp(2f), r.right + dp(2f), r.bottom + dp(2f)), radius + dp(2f), radius + dp(2f), fillPaint)
        }

        fillPaint.color = bgColor
        canvas.drawRoundRect(r, radius, radius, fillPaint)

        // Expanding tap ripple inside rounded bounds
        if (anim.rippleProgress < 0.99f) {
            canvas.save()
            val clipPath = android.graphics.Path().apply { addRoundRect(r, radius, radius, android.graphics.Path.Direction.CW) }
            canvas.clipPath(clipPath)
            val rx = r.left + anim.rippleOriginX * r.width()
            val ry = r.top + anim.rippleOriginY * r.height()
            val maxRad = kotlin.math.hypot(r.width().toDouble(), r.height().toDouble()).toFloat() * 0.85f
            fillPaint.color = StudioAnimator.withAlpha(textColor, (1f - anim.rippleProgress) * 0.22f)
            canvas.drawCircle(rx, ry, maxRad * anim.rippleProgress, fillPaint)
            canvas.restore()
        }

        if (borderColor != null) {
            borderPaint.color = borderColor
            borderPaint.strokeWidth = dp(1.1f)
            canvas.drawRoundRect(r, radius, radius, borderPaint)
        }

        // Specular highlight line on button top
        strokePaint.color = 0x1FFFFFFF
        strokePaint.strokeWidth = dp(1f)
        canvas.drawLine(r.left + radius, r.top + dp(1f), r.right - radius, r.top + dp(1f), strokePaint)

        chipPaint.color = textColor
        chipPaint.textSize = sp(11.8f)
        val textW = chipPaint.measureText(label)
        val iconSize = if (icon != null) dp(15.5f) else 0f
        val gap = if (icon != null) dp(6f) else 0f
        val totalW = iconSize + gap + textW
        val startX = r.centerX() - totalW * 0.5f
        val baseline = r.centerY() - (chipPaint.descent() + chipPaint.ascent()) * 0.5f

        if (icon != null) {
            StudioIcons.draw(canvas, icon, startX + iconSize * 0.5f, r.centerY(), iconSize, textColor)
            chipPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(label, startX + iconSize + gap, baseline, chipPaint)
            chipPaint.textAlign = Paint.Align.CENTER
        } else {
            chipPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(label, r.centerX(), baseline, chipPaint)
        }
        canvas.restore()

        hitRegions.add(HitRegion(id, r, onTap = onClick))
    }

    fun drawToggleRow(
        x: Float,
        y: Float,
        w: Float,
        title: String,
        subtitle: String,
        checked: Boolean,
        icon: StudioIconType? = null,
        id: String = nextId("tgl"),
        onToggle: () -> Unit
    ): Float {
        val rowH = dp(56f)
        val r = RectF(x, y, x + w, y + rowH)
        val anim = animator.getButtonState(id)
        val swProgress = animator.animatedToggleProgress(id, checked, dtMs)
        val radius = dp(12f)

        canvas.save()
        if (anim.scale != 1f) {
            canvas.scale(anim.scale, anim.scale, r.centerX(), r.centerY())
        }

        fillPaint.color = StudioAnimator.lerpColor(StudioColors.BG_ELEVATED, 0xFF152236.toInt(), swProgress * 0.55f)
        canvas.drawRoundRect(r, radius, radius, fillPaint)
        borderPaint.color = StudioAnimator.lerpColor(StudioColors.BORDER, StudioAnimator.withAlpha(StudioColors.CYAN, 0.55f), swProgress)
        borderPaint.strokeWidth = dp(1f)
        canvas.drawRoundRect(r, radius, radius, borderPaint)

        var textStartX = x + dp(12f)
        if (icon != null) {
            val iconBg = StudioAnimator.lerpColor(StudioColors.SURFACE_ALT, StudioColors.CYAN_SOFT, swProgress)
            val iconCol = StudioAnimator.lerpColor(StudioColors.TEXT_SECONDARY, StudioColors.CYAN, swProgress)
            fillPaint.color = iconBg
            canvas.drawRoundRect(RectF(x + dp(10f), y + dp(12f), x + dp(42f), y + dp(44f)), dp(9f), dp(9f), fillPaint)
            StudioIcons.draw(canvas, icon, x + dp(26f), y + dp(28f), dp(17f), iconCol)
            textStartX = x + dp(50f)
        }

        h2Paint.textSize = sp(12.8f)
        h2Paint.color = StudioColors.TEXT_PRIMARY
        h2Paint.textAlign = Paint.Align.LEFT
        canvas.drawText(title, textStartX, y + dp(24f), h2Paint)
        bodyPaint.textSize = sp(10.8f)
        bodyPaint.color = StudioColors.TEXT_MUTED
        canvas.drawText(subtitle.take(42), textStartX, y + dp(42f), bodyPaint)

        // Smooth animated switch
        val swW = dp(46f)
        val swH = dp(26f)
        val swX = x + w - swW - dp(12f)
        val swY = y + (rowH - swH) * 0.5f
        val trackCol = StudioAnimator.lerpColor(0xFF28324B.toInt(), StudioColors.CYAN, swProgress)
        if (swProgress > 0.2f) {
            fillPaint.color = StudioAnimator.withAlpha(StudioColors.CYAN, 0.22f * swProgress)
            canvas.drawRoundRect(RectF(swX - dp(2f), swY - dp(2f), swX + swW + dp(2f), swY + swH + dp(2f)), swH * 0.6f, swH * 0.6f, fillPaint)
        }
        fillPaint.color = trackCol
        canvas.drawRoundRect(RectF(swX, swY, swX + swW, swY + swH), swH * 0.5f, swH * 0.5f, fillPaint)

        val knobMinX = swX + swH * 0.5f
        val knobMaxX = swX + swW - swH * 0.5f
        val knobCx = knobMinX + (knobMaxX - knobMinX) * swProgress
        fillPaint.color = StudioAnimator.lerpColor(StudioColors.TEXT_PRIMARY, StudioColors.BG_OBSIDIAN, swProgress)
        canvas.drawCircle(knobCx, swY + swH * 0.5f, dp(9f), fillPaint)
        canvas.restore()

        hitRegions.add(HitRegion(id, r, onTap = onToggle))
        return y + rowH + dp(8f)
    }

    fun drawProgressSlider(
        x: Float,
        y: Float,
        w: Float,
        label: String,
        valueText: String,
        normValue: Float,
        id: String = nextId("sld"),
        onScrub: (Float) -> Unit
    ): Float {
        val h = dp(54f)
        val r = RectF(x, y, x + w, y + h)
        bodyPaint.color = StudioColors.TEXT_SECONDARY
        bodyPaint.textSize = sp(12f)
        canvas.drawText(label, x, y + dp(16f), bodyPaint)
        monoPaint.color = StudioColors.CYAN
        monoPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(valueText, x + w, y + dp(16f), monoPaint)
        monoPaint.textAlign = Paint.Align.LEFT

        val trackY = y + dp(35f)
        val trackH = dp(7f)
        fillPaint.color = 0xFF20293D.toInt()
        canvas.drawRoundRect(RectF(x, trackY, x + w, trackY + trackH), trackH * 0.5f, trackH * 0.5f, fillPaint)
        val clamped = normValue.coerceIn(0f, 1f)
        val knobX = x + w * clamped
        fillPaint.color = StudioColors.CYAN
        canvas.drawRoundRect(RectF(x, trackY, knobX, trackY + trackH), trackH * 0.5f, trackH * 0.5f, fillPaint)

        // Subtle thumb halo + crisp center dot
        fillPaint.color = StudioAnimator.withAlpha(StudioColors.CYAN, 0.28f)
        canvas.drawCircle(knobX, trackY + trackH * 0.5f, dp(13f), fillPaint)
        fillPaint.color = StudioColors.TEXT_PRIMARY
        canvas.drawCircle(knobX, trackY + trackH * 0.5f, dp(7f), fillPaint)

        hitRegions.add(
            HitRegion(
                id = id,
                rect = r,
                onTap = { /* scrub handles tap via drag down/up */ },
                onDrag = { nx, _, _, _ -> onScrub(nx.coerceIn(0f, 1f)) }
            )
        )
        return y + h + dp(6f)
    }
}

data class StudioUiStateSnapshot(
    val activeTab: StudioTab = StudioTab.ENGINE,
    val mesaSubTab: MesaSubTab = MesaSubTab.AREA,
    val overlayMode: StudioOverlayMode = StudioOverlayMode.NONE,
    val modal: StudioModal? = null,
    val scrollOffsets: Map<StudioTab, Float> = emptyMap(),
    val targetHz: Float = 60f,
    val desktopModeWanted: Boolean = false
)
