package com.example.ui.gpu

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.example.driver.DEFAULT_MANUAL_DPI_PRESETS
import com.example.driver.DpiNormalizationMode
import com.example.driver.OutputMode
import com.example.driver.PressureControlPoint
import com.example.driver.PressureLevelPreset
import com.example.driver.TabletSlotId
import com.example.ui.KodaViewModel
import java.util.Locale

object StudioMesaTab {

    fun drawMesaTab(
        ctx: StudioDrawContext,
        vm: KodaViewModel,
        uiState: StudioUiStateSnapshot,
        onUpdateUi: ((StudioUiStateSnapshot) -> StudioUiStateSnapshot) -> Unit,
        onOpenModal: (StudioModal) -> Unit,
        yStart: Float
    ): Float {
        var y = yStart
        val pad = ctx.dp(16f)
        val w = ctx.width - pad * 2f
        val slot = vm.selectedSlot.value
        val tel = if (slot == TabletSlotId.MESA_2) vm.telemetryMesa2.value else vm.telemetryMesa1.value

        // Animated Sliding Sub-Tab Ribbon with Vector Icons
        val subTabs = MesaSubTab.entries
        val ribbonR = RectF(pad, y, pad + w, y + ctx.dp(52f))
        ctx.fillPaint.color = StudioColors.BG_ELEVATED
        ctx.canvas.drawRoundRect(ribbonR, ctx.dp(14f), ctx.dp(14f), ctx.fillPaint)
        ctx.borderPaint.color = StudioColors.BORDER
        ctx.borderPaint.strokeWidth = ctx.dp(1f)
        ctx.canvas.drawRoundRect(ribbonR, ctx.dp(14f), ctx.dp(14f), ctx.borderPaint)

        val stW = w / subTabs.size
        val slideIdx = ctx.animator.activeSubTabIndicatorIndex.coerceIn(0f, (subTabs.size - 1).toFloat())
        val pillL = pad + ctx.dp(4f) + slideIdx * stW
        val pillR = RectF(pillL, y + ctx.dp(4f), pillL + stW - ctx.dp(8f), y + ctx.dp(48f))
        ctx.fillPaint.color = StudioColors.CYAN
        ctx.canvas.drawRoundRect(pillR, ctx.dp(11f), ctx.dp(11f), ctx.fillPaint)

        subTabs.forEachIndexed { idx, st ->
            val sel = uiState.mesaSubTab == st
            val bx = pad + idx * stW
            val br = RectF(bx, y, bx + stW, y + ctx.dp(52f))
            val fg = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_SECONDARY
            StudioIcons.draw(ctx.canvas, st.icon, br.centerX(), y + ctx.dp(17f), ctx.dp(15f), fg)
            ctx.chipPaint.color = fg
            ctx.chipPaint.textSize = ctx.sp(10f)
            ctx.chipPaint.textAlign = Paint.Align.CENTER
            ctx.canvas.drawText(st.label, br.centerX(), y + ctx.dp(40f), ctx.chipPaint)
            ctx.hitRegions.add(HitRegion("mesa_sub_${st.name}", br, onTap = {
                onUpdateUi { it.copy(mesaSubTab = st) }
            }))
        }
        y += ctx.dp(62f)

        // Header Telemetry Hero Banner (Universal badge + live pressure bar + PPS rate)
        val accent = if (tel.isUniversalFallbackActive) StudioColors.AMBER else StudioColors.CYAN
        ctx.drawCard(pad, y, w, ctx.dp(106f), accent)
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.STYLUS_PEN, accent, "${tel.activeProfileName} (${slot.label})")
        ctx.drawStatusPillBadge(
            pad + w - ctx.dp(92f),
            y + ctx.dp(10f),
            "${tel.pollingRateHz} Hz",
            accent,
            pulsing = tel.totalPackets > 0
        )

        ctx.monoPaint.color = StudioColors.TEXT_PRIMARY
        ctx.monoPaint.textSize = ctx.sp(11f)
        ctx.canvas.drawText(
            "${tel.maxNativePressure + 1} Níveis · Alvo ${tel.targetReportRateHz} PPS · Tilt (${tel.lastTiltX.toInt()}°,${tel.lastTiltY.toInt()}°) · Rot ${tel.lastPenRotationDeg.toInt()}°",
            pad + ctx.dp(14f), y + ctx.dp(48f), ctx.monoPaint
        )

        // Live Pressure Bar inside telemetry banner
        val barRect = RectF(pad + ctx.dp(14f), y + ctx.dp(58f), pad + w - ctx.dp(14f), y + ctx.dp(65f))
        ctx.fillPaint.color = 0xFF1E263A.toInt()
        ctx.canvas.drawRoundRect(barRect, ctx.dp(3.5f), ctx.dp(3.5f), ctx.fillPaint)
        val pFrac = tel.lastCurvedPressure.coerceIn(0f, 1f)
        if (pFrac > 0.01f) {
            ctx.fillPaint.color = StudioColors.EMERALD
            ctx.canvas.drawRoundRect(RectF(barRect.left, barRect.top, barRect.left + barRect.width() * pFrac, barRect.bottom), ctx.dp(3.5f), ctx.dp(3.5f), ctx.fillPaint)
        }

        ctx.bodyPaint.color = StudioColors.TEXT_MUTED
        ctx.bodyPaint.textSize = ctx.sp(10.8f)
        ctx.canvas.drawText(
            if (tel.isUniversalFallbackActive) "Fallback HID: Koda Drive Mesa Universal ativo · Toque em Trocar Modelo"
            else "Driver Nativo ${tel.brand.displayName} · Latência ${String.format(Locale.US, "%.2f ms", tel.totalLatencyMs)}",
            pad + ctx.dp(14f), y + ctx.dp(88f), ctx.bodyPaint
        )
        y += ctx.dp(118f)

        ctx.canvas.saveLayerAlpha(null, (255 * ctx.animator.subTabTransitionAlpha).toInt().coerceIn(80, 255))
        y = when (uiState.mesaSubTab) {
            MesaSubTab.AREA -> drawAreaAndRotation(ctx, vm, onUpdateUi, onOpenModal, y, pad, w)
            MesaSubTab.PEN -> drawPenAndCurve(ctx, vm, y, pad, w)
            MesaSubTab.KEYS -> drawKeysAndBindings(ctx, vm, onOpenModal, y, pad, w)
            MesaSubTab.FILTERS -> drawDspFilters(ctx, vm, y, pad, w)
            MesaSubTab.OUTPUT -> drawOutputAndDpi(ctx, vm, y, pad, w)
        }
        ctx.canvas.restore()
        return y + ctx.dp(20f)
    }

    private fun drawAreaAndRotation(
        ctx: StudioDrawContext,
        vm: KodaViewModel,
        onUpdateUi: ((StudioUiStateSnapshot) -> StudioUiStateSnapshot) -> Unit,
        onOpenModal: (StudioModal) -> Unit,
        yStart: Float,
        pad: Float,
        w: Float
    ): Float {
        var y = yStart
        val cfg = vm.tabletConfig.value
        val curSlot = vm.selectedSlot.value

        val half = (w - ctx.dp(10f)) * 0.5f
        ctx.drawPillButton(pad, y, half, ctx.dp(48f), "Modelos (28+)", icon = StudioIconType.STYLUS_PEN, borderColor = StudioColors.CYAN, id = "btn_pick_model") {
            onOpenModal(StudioModal.ModelPicker)
        }
        val nextSlot = if (curSlot == TabletSlotId.MESA_2) TabletSlotId.MESA_1 else TabletSlotId.MESA_2
        ctx.drawPillButton(pad + half + ctx.dp(10f), y, half, ctx.dp(48f), "Slot: ${curSlot.label}", icon = StudioIconType.SWAP_SLOTS, id = "btn_swap_slot") {
            vm.selectTabletSlot(nextSlot)
        }
        y += ctx.dp(58f)

        // Interactive Active Area Card
        ctx.drawCard(pad, y, w, ctx.dp(204f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.CROP_AREA, StudioColors.CYAN, "Área Ativa da Mesa")

        val areaRect = RectF(pad + ctx.dp(14f), y + ctx.dp(40f), pad + w - ctx.dp(14f), y + ctx.dp(162f))
        ctx.fillPaint.color = 0xFF0A0E17.toInt()
        ctx.canvas.drawRoundRect(areaRect, ctx.dp(10f), ctx.dp(10f), ctx.fillPaint)

        // Crisp subtle studio grid inside active area box
        ctx.strokePaint.color = 0x16FFFFFF
        ctx.strokePaint.strokeWidth = ctx.dp(0.8f)
        for (i in 1..3) {
            val gx = areaRect.left + areaRect.width() * (i / 4f)
            val gy = areaRect.top + areaRect.height() * (i / 4f)
            ctx.canvas.drawLine(gx, areaRect.top, gx, areaRect.bottom, ctx.strokePaint)
            ctx.canvas.drawLine(areaRect.left, gy, areaRect.right, gy, ctx.strokePaint)
        }

        ctx.borderPaint.color = StudioColors.BORDER
        ctx.borderPaint.strokeWidth = ctx.dp(1f)
        ctx.canvas.drawRoundRect(areaRect, ctx.dp(10f), ctx.dp(10f), ctx.borderPaint)

        val activeL = areaRect.left + cfg.activeArea.leftNorm * areaRect.width()
        val activeT = areaRect.top + cfg.activeArea.topNorm * areaRect.height()
        val activeR = (activeL + cfg.activeArea.widthNorm * areaRect.width()).coerceAtMost(areaRect.right)
        val activeB = (activeT + cfg.activeArea.heightNorm * areaRect.height()).coerceAtMost(areaRect.bottom)
        val subRect = RectF(activeL, activeT, activeR, activeB)
        ctx.fillPaint.color = StudioColors.CYAN_SOFT
        ctx.canvas.drawRect(subRect, ctx.fillPaint)
        ctx.strokePaint.color = StudioColors.CYAN
        ctx.strokePaint.strokeWidth = ctx.dp(2f)
        ctx.canvas.drawRect(subRect, ctx.strokePaint)
        // Corner handles
        ctx.fillPaint.color = StudioColors.EMERALD
        ctx.canvas.drawCircle(subRect.left, subRect.top, ctx.dp(4.5f), ctx.fillPaint)
        ctx.canvas.drawCircle(subRect.right, subRect.bottom, ctx.dp(4.5f), ctx.fillPaint)

        ctx.hitRegions.add(
            HitRegion(
                id = "area_drag",
                rect = areaRect,
                onDrag = { nx, ny, _, _ ->
                    val wN = (1f - nx.coerceIn(0f, 0.7f)).coerceIn(0.25f, 1f)
                    val hN = (1f - ny.coerceIn(0f, 0.7f)).coerceIn(0.25f, 1f)
                    vm.updateTabletConfig { c -> c.copy(activeArea = c.activeArea.copy(leftNorm = nx * 0.5f, topNorm = ny * 0.5f, widthNorm = wN, heightNorm = hN)) }
                }
            )
        )

        ctx.monoPaint.color = StudioColors.TEXT_SECONDARY
        ctx.canvas.drawText(
            "X=${(cfg.activeArea.leftNorm * 100).toInt()}% Y=${(cfg.activeArea.topNorm * 100).toInt()}% · W=${(cfg.activeArea.widthNorm * 100).toInt()}% H=${(cfg.activeArea.heightNorm * 100).toInt()}%",
            pad + ctx.dp(14f), y + ctx.dp(186f), ctx.monoPaint
        )
        y += ctx.dp(216f)

        // Rotation & Inversion Controls
        ctx.drawCard(pad, y, w, ctx.dp(250f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.ROTATION_SYNC, StudioColors.CYAN, "Orientação & Eixos")
        var ry = y + ctx.dp(40f)
        ry = ctx.drawToggleRow(
            pad + ctx.dp(12f), ry, w - ctx.dp(24f),
            "Rotação Automática",
            "Corrige orientação ao girar tela",
            cfg.autoRotation,
            icon = StudioIconType.ROTATION_SYNC,
            id = "tgl_autorot"
        ) { vm.updateTabletConfig { it.copy(autoRotation = !it.autoRotation) } }
        ry = ctx.drawToggleRow(
            pad + ctx.dp(12f), ry, w - ctx.dp(24f),
            "Inverter Eixo X / Y",
            "X=${cfg.invertX} · Y=${cfg.invertY}",
            cfg.invertX || cfg.invertY,
            icon = StudioIconType.SWAP_SLOTS,
            id = "tgl_invert_xy"
        ) { vm.updateTabletConfig { it.copy(invertX = !it.invertX) } }

        val degs = listOf(0, 90, 180, 270)
        val dw = (w - ctx.dp(42f)) / 4f
        degs.forEachIndexed { idx, deg ->
            val sel = cfg.manualRotationDeg == deg
            ctx.drawPillButton(
                pad + ctx.dp(12f) + idx * (dw + ctx.dp(6f)), ry, dw, ctx.dp(48f),
                "${deg}°",
                bgColor = if (sel) StudioColors.CYAN else StudioColors.BG_ELEVATED,
                textColor = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
                borderColor = if (sel) StudioColors.CYAN else StudioColors.BORDER,
                id = "rot_$deg"
            ) { vm.updateTabletConfig { it.copy(manualRotationDeg = deg) } }
        }
        y += ctx.dp(262f)

        ctx.drawPillButton(
            pad, y, half, ctx.dp(50f),
            "Calibrar 5 Pontos",
            bgColor = StudioColors.VIOLET,
            textColor = Color.WHITE,
            borderColor = StudioColors.VIOLET,
            icon = StudioIconType.CALIBRATE_TARGET,
            id = "btn_calib"
        ) {
            vm.setCalibrationCursorSuppressed(true)
            onUpdateUi { it.copy(overlayMode = StudioOverlayMode.CALIBRATION_5PT) }
        }
        ctx.drawPillButton(
            pad + half + ctx.dp(10f), y, half, ctx.dp(50f),
            "Folha de Traço",
            bgColor = StudioColors.EMERALD,
            textColor = StudioColors.BG_OBSIDIAN,
            borderColor = StudioColors.EMERALD,
            icon = StudioIconType.BRUSH_SHEET,
            id = "btn_blank_sheet"
        ) {
            onUpdateUi { it.copy(overlayMode = StudioOverlayMode.BLANK_SHEET_TEST) }
        }
        return y + ctx.dp(64f)
    }

    private fun drawPenAndCurve(ctx: StudioDrawContext, vm: KodaViewModel, yStart: Float, pad: Float, w: Float): Float {
        var y = yStart
        val cfg = vm.tabletConfig.value
        val tel = if (vm.selectedSlot.value == TabletSlotId.MESA_2) vm.telemetryMesa2.value else vm.telemetryMesa1.value

        ctx.drawCard(pad, y, w, ctx.dp(116f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.STYLUS_PEN, StudioColors.CYAN, "Níveis de Pressão (Até 16.384 Pro)")
        val presets = PressureLevelPreset.entries
        val pw = (w - ctx.dp(48f)) / presets.size
        presets.forEachIndexed { idx, p ->
            val sel = cfg.pressureLevelPreset == p
            val shortLabel = if (p == PressureLevelPreset.AUTO) "Auto" else "${p.levels / 1024}K"
            ctx.drawPillButton(
                pad + ctx.dp(12f) + idx * (pw + ctx.dp(6f)), y + ctx.dp(42f), pw, ctx.dp(48f),
                shortLabel,
                bgColor = if (sel) StudioColors.CYAN else StudioColors.BG_ELEVATED,
                textColor = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
                borderColor = if (sel) StudioColors.CYAN else StudioColors.BORDER,
                id = "plevel_${p.name}"
            ) { vm.setPressureLevelPreset(p) }
        }
        y += ctx.dp(128f)

        // Interactive 5-Point Pressure Curve Graph with filled gradient area
        ctx.drawCard(pad, y, w, ctx.dp(270f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.CURVE_PEN, StudioColors.EMERALD, "Curva de Pressão Interativa")

        val graphRect = RectF(pad + ctx.dp(16f), y + ctx.dp(40f), pad + w - ctx.dp(16f), y + ctx.dp(198f))
        ctx.fillPaint.color = 0xFF090D16.toInt()
        ctx.canvas.drawRoundRect(graphRect, ctx.dp(10f), ctx.dp(10f), ctx.fillPaint)

        // Grid inside graph
        ctx.strokePaint.color = 0x16FFFFFF
        ctx.strokePaint.strokeWidth = ctx.dp(0.8f)
        for (i in 1..3) {
            val gx = graphRect.left + graphRect.width() * (i / 4f)
            val gy = graphRect.top + graphRect.height() * (i / 4f)
            ctx.canvas.drawLine(gx, graphRect.top, gx, graphRect.bottom, ctx.strokePaint)
            ctx.canvas.drawLine(graphRect.left, gy, graphRect.right, gy, ctx.strokePaint)
        }

        val linePath = Path()
        val areaPath = Path()
        val pts = cfg.pressureCurve.sortedBy { it.inputNorm }
        pts.forEachIndexed { i, pt ->
            val gx = graphRect.left + pt.inputNorm * graphRect.width()
            val gy = graphRect.bottom - pt.outputNorm * graphRect.height()
            if (i == 0) {
                linePath.moveTo(gx, gy)
                areaPath.moveTo(gx, graphRect.bottom)
                areaPath.lineTo(gx, gy)
            } else {
                linePath.lineTo(gx, gy)
                areaPath.lineTo(gx, gy)
            }
        }
        if (pts.isNotEmpty()) {
            areaPath.lineTo(graphRect.left + pts.last().inputNorm * graphRect.width(), graphRect.bottom)
            areaPath.close()
            ctx.fillPaint.shader = LinearGradient(0f, graphRect.top, 0f, graphRect.bottom, 0x4400E5FF, 0x0500E5FF, Shader.TileMode.CLAMP)
            ctx.canvas.drawPath(areaPath, ctx.fillPaint)
            ctx.fillPaint.shader = null
        }

        ctx.strokePaint.color = StudioColors.CYAN
        ctx.strokePaint.strokeWidth = ctx.dp(2.6f)
        ctx.canvas.drawPath(linePath, ctx.strokePaint)

        pts.forEach { pt ->
            val gx = graphRect.left + pt.inputNorm * graphRect.width()
            val gy = graphRect.bottom - pt.outputNorm * graphRect.height()
            ctx.fillPaint.color = StudioAnimator.withAlpha(StudioColors.EMERALD, 0.28f)
            ctx.canvas.drawCircle(gx, gy, ctx.dp(11f), ctx.fillPaint)
            ctx.fillPaint.color = StudioColors.EMERALD
            ctx.canvas.drawCircle(gx, gy, ctx.dp(6f), ctx.fillPaint)
        }

        ctx.hitRegions.add(
            HitRegion(
                id = "curve_drag",
                rect = graphRect,
                onDrag = { nx, ny, _, _ ->
                    val targetOut = (1f - ny).coerceIn(0f, 1f)
                    val nearest = pts.indices.minByOrNull { kotlin.math.abs(pts[it].inputNorm - nx) } ?: 2
                    vm.updatePressurePoint(nearest, nx, targetOut)
                }
            )
        )

        val bw = (w - ctx.dp(40f)) / 3f
        ctx.drawPillButton(pad + ctx.dp(12f), y + ctx.dp(208f), bw, ctx.dp(48f), "Suave", id = "curve_soft") {
            vm.applyPressureCurvePreset(
                listOf(PressureControlPoint(0f, 0f), PressureControlPoint(0.25f, 0.40f), PressureControlPoint(0.5f, 0.68f), PressureControlPoint(0.75f, 0.88f), PressureControlPoint(1f, 1f)),
                "Suave"
            )
        }
        ctx.drawPillButton(pad + ctx.dp(20f) + bw, y + ctx.dp(208f), bw, ctx.dp(48f), "Firme", id = "curve_firm") {
            vm.applyPressureCurvePreset(
                listOf(PressureControlPoint(0f, 0f), PressureControlPoint(0.25f, 0.10f), PressureControlPoint(0.5f, 0.28f), PressureControlPoint(0.75f, 0.62f), PressureControlPoint(1f, 1f)),
                "Firme"
            )
        }
        ctx.drawPillButton(pad + ctx.dp(28f) + bw * 2f, y + ctx.dp(208f), bw, ctx.dp(48f), "Linear", id = "curve_linear") {
            vm.resetPressureCurve()
        }
        y += ctx.dp(282f)

        val frames = vm.hexFrames.value.take(5)
        ctx.drawCard(pad, y, w, ctx.dp(56f + maxOf(1, frames.size) * 20f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.TERMINAL_ADB, StudioColors.CYAN, "Monitor HID (${tel.totalPackets} pkts)")
        if (frames.isEmpty()) {
            ctx.monoPaint.color = StudioColors.TEXT_MUTED
            ctx.canvas.drawText("Aguardando pacotes da caneta USB OTG...", pad + ctx.dp(14f), y + ctx.dp(48f), ctx.monoPaint)
        } else {
            frames.forEachIndexed { idx, fr ->
                ctx.monoPaint.color = StudioColors.EMERALD
                ctx.canvas.drawText("[${fr.length}B] ${fr.hexString}", pad + ctx.dp(14f), y + ctx.dp(48f + idx * 18f), ctx.monoPaint)
            }
        }
        return y + ctx.dp(66f + maxOf(1, frames.size) * 20f)
    }

    private fun drawKeysAndBindings(
        ctx: StudioDrawContext,
        vm: KodaViewModel,
        onOpenModal: (StudioModal) -> Unit,
        yStart: Float,
        pad: Float,
        w: Float
    ): Float {
        var y = yStart
        val b = vm.tabletConfig.value.bindings
        ctx.drawCard(pad, y, w, ctx.dp(148f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.STYLUS_PEN, StudioColors.CYAN, "Botões da Caneta")
        ctx.drawPillButton(pad + ctx.dp(12f), y + ctx.dp(38f), w - ctx.dp(24f), ctx.dp(48f), "Botão 1: ${b.button1Action}", icon = StudioIconType.EXPRESS_KEYS, id = "btn_barrel1") {
            onOpenModal(StudioModal.KeyBindingPicker("Botão Lateral 1", isBarrel1 = true))
        }
        ctx.drawPillButton(pad + ctx.dp(12f), y + ctx.dp(92f), w - ctx.dp(24f), ctx.dp(48f), "Botão 2: ${b.button2Action}", icon = StudioIconType.EXPRESS_KEYS, id = "btn_barrel2") {
            onOpenModal(StudioModal.KeyBindingPicker("Botão Lateral 2", isBarrel2 = true))
        }
        y += ctx.dp(160f)

        ctx.drawCard(pad, y, w, ctx.dp(270f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.EXPRESS_KEYS, StudioColors.VIOLET, "Express Keys da Mesa")
        val kw = (w - ctx.dp(32f)) * 0.5f
        for (idx in 0 until 8) {
            val kx = pad + ctx.dp(12f) + (idx % 2) * (kw + ctx.dp(8f))
            val ky = y + ctx.dp(40f) + (idx / 2) * ctx.dp(54f)
            val act = b.expressKeyActions[idx] ?: "Desativado"
            ctx.drawPillButton(kx, ky, kw, ctx.dp(48f), "K${idx + 1}: ${act.take(15)}", id = "exp_key_$idx") {
                onOpenModal(StudioModal.KeyBindingPicker("Express Key ${idx + 1}", expressIdx = idx))
            }
        }
        return y + ctx.dp(284f)
    }

    private fun drawDspFilters(ctx: StudioDrawContext, vm: KodaViewModel, yStart: Float, pad: Float, w: Float): Float {
        val y = yStart
        val f = vm.tabletConfig.value.filters
        ctx.drawCard(pad, y, w, ctx.dp(366f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.FILTER_SLIDERS, StudioColors.CYAN, "Filtros DSP Zero-Alloc")
        var fy = y + ctx.dp(40f)
        fy = ctx.drawToggleRow(pad + ctx.dp(12f), fy, w - ctx.dp(24f), "Filtro 1€ Adaptativo", "Suaviza lento, zero atraso rápido", f.oneEuroEnabled, icon = StudioIconType.FILTER_SLIDERS, id = "tgl_oneeuro") {
            vm.updateTabletConfig { c -> c.copy(filters = c.filters.copy(oneEuroEnabled = !f.oneEuroEnabled)) }
        }
        fy = ctx.drawToggleRow(pad + ctx.dp(12f), fy, w - ctx.dp(24f), "Anti-Jitter Estático", "Raio ${f.antiJitterRadius} raw", f.antiJitterEnabled, icon = StudioIconType.CALIBRATE_TARGET, id = "tgl_antijitter") {
            vm.updateTabletConfig { c -> c.copy(filters = c.filters.copy(antiJitterEnabled = !f.antiJitterEnabled)) }
        }
        fy = ctx.drawToggleRow(pad + ctx.dp(12f), fy, w - ctx.dp(24f), "Smoothing EMA", "Alpha ${f.smoothingAlpha}", f.smoothingEnabled, icon = StudioIconType.CURVE_PEN, id = "tgl_ema") {
            vm.updateTabletConfig { c -> c.copy(filters = c.filters.copy(smoothingEnabled = !f.smoothingEnabled)) }
        }
        fy = ctx.drawToggleRow(pad + ctx.dp(12f), fy, w - ctx.dp(24f), "Tilt & Predição", "Tilt=${f.tiltCompensationEnabled} · Lead=${f.predictionEnabled}", f.tiltCompensationEnabled || f.predictionEnabled, icon = StudioIconType.STYLUS_PEN, id = "tgl_tiltpred") {
            vm.updateTabletConfig { c -> c.copy(filters = c.filters.copy(tiltCompensationEnabled = !f.tiltCompensationEnabled, predictionEnabled = !f.predictionEnabled)) }
        }
        ctx.drawPillButton(pad + ctx.dp(12f), fy, w - ctx.dp(24f), ctx.dp(48f), "Modo Raw PC (0ms · Limpar Filtros)", icon = StudioIconType.POWER_BOLT, id = "btn_raw_pc") {
            vm.resetFiltersTab()
        }
        return y + ctx.dp(380f)
    }

    private fun drawOutputAndDpi(ctx: StudioDrawContext, vm: KodaViewModel, yStart: Float, pad: Float, w: Float): Float {
        val y = yStart
        val cfg = vm.tabletConfig.value
        ctx.drawCard(pad, y, w, ctx.dp(266f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.DPI_RULER, StudioColors.CYAN, "Normalização DPI (${cfg.manualDpiX} DPI)")

        val mw = (w - ctx.dp(36f)) / 3f
        DpiNormalizationMode.entries.forEachIndexed { idx, mode ->
            val sel = cfg.dpiMode == mode
            ctx.drawPillButton(
                pad + ctx.dp(12f) + idx * (mw + ctx.dp(6f)), y + ctx.dp(40f), mw, ctx.dp(48f),
                mode.name,
                bgColor = if (sel) StudioColors.CYAN else StudioColors.BG_ELEVATED,
                textColor = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
                borderColor = if (sel) StudioColors.CYAN else StudioColors.BORDER,
                id = "dpim_${mode.name}"
            ) {
                if (mode == DpiNormalizationMode.AUTO) vm.activateAutoDpi()
                else vm.updateTabletConfig { it.copy(dpiMode = mode) }
            }
        }

        val pw = (w - ctx.dp(36f)) / 3f
        DEFAULT_MANUAL_DPI_PRESETS.take(6).forEachIndexed { idx, p ->
            val sel = cfg.manualDpiX == p.dpiX && cfg.dpiMode == DpiNormalizationMode.MANUAL
            ctx.drawPillButton(
                pad + ctx.dp(12f) + (idx % 3) * (pw + ctx.dp(6f)),
                y + ctx.dp(98f) + (idx / 3) * ctx.dp(54f),
                pw,
                ctx.dp(48f),
                "${p.dpiX} DPI",
                bgColor = if (sel) StudioColors.EMERALD else StudioColors.BG_ELEVATED,
                textColor = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
                borderColor = if (sel) StudioColors.EMERALD else StudioColors.BORDER,
                id = "dpip_${p.dpiX}"
            ) {
                vm.updateTabletConfig { it.copy(dpiMode = DpiNormalizationMode.MANUAL, manualDpiX = p.dpiX, manualDpiY = p.dpiY) }
            }
        }

        val outHalf = (w - ctx.dp(32f)) * 0.5f
        val isAbs = cfg.outputMode == OutputMode.ABSOLUTE
        ctx.drawPillButton(pad + ctx.dp(12f), y + ctx.dp(208f), outHalf, ctx.dp(48f), "Modo Absoluto", bgColor = if (isAbs) StudioColors.CYAN else StudioColors.BG_ELEVATED, textColor = if (isAbs) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY, borderColor = if (isAbs) StudioColors.CYAN else StudioColors.BORDER, icon = StudioIconType.STYLUS_PEN, id = "out_abs") {
            vm.updateTabletConfig { it.copy(outputMode = OutputMode.ABSOLUTE) }
        }
        ctx.drawPillButton(pad + ctx.dp(20f) + outHalf, y + ctx.dp(208f), outHalf, ctx.dp(48f), "Modo Relativo", bgColor = if (!isAbs) StudioColors.CYAN else StudioColors.BG_ELEVATED, textColor = if (!isAbs) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY, borderColor = if (!isAbs) StudioColors.CYAN else StudioColors.BORDER, icon = StudioIconType.MOUSE_DEVICE, id = "out_rel") {
            vm.updateTabletConfig { it.copy(outputMode = OutputMode.RELATIVE) }
        }
        return y + ctx.dp(280f)
    }
}
