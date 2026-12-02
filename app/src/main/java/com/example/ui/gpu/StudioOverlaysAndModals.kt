package com.example.ui.gpu

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.example.driver.KeyBindingCatalog
import com.example.ui.KodaViewModel

data class BlankSheetStroke(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val pressure: Float
)

object StudioOverlaysAndModals {

    private val calibrationSteps = listOf(
        Pair(0.08f, 0.14f) to "1/5 · Toque com a caneta no canto SUPERIOR ESQUERDO",
        Pair(0.92f, 0.14f) to "2/5 · Toque com a caneta no canto SUPERIOR DIREITO",
        Pair(0.08f, 0.86f) to "3/5 · Toque com a caneta no canto INFERIOR ESQUERDO",
        Pair(0.92f, 0.86f) to "4/5 · Toque com a caneta no canto INFERIOR DIREITO",
        Pair(0.50f, 0.50f) to "5/5 · Toque no CENTRO para finalizar calibração"
    )

    var calibStepIdx = 0
    private val calibRawX = IntArray(5)
    private val calibRawY = IntArray(5)

    val blankSheetStrokes = ArrayList<BlankSheetStroke>(512)
    var prevStrokeX = -1f
    var prevStrokeY = -1f

    fun drawFullscreenOverlay(
        ctx: StudioDrawContext,
        vm: KodaViewModel,
        overlay: StudioOverlayMode,
        onClose: () -> Unit
    ) {
        ctx.fillPaint.color = StudioColors.BG_OBSIDIAN
        ctx.canvas.drawRect(0f, 0f, ctx.width, ctx.height, ctx.fillPaint)

        when (overlay) {
            StudioOverlayMode.CALIBRATION_5PT -> {
                val (normPt, prompt) = calibrationSteps[calibStepIdx.coerceIn(0, 4)]
                val tx = normPt.first * ctx.width
                val ty = normPt.second * ctx.height

                ctx.drawCardTitleWithIcon(ctx.dp(20f), ctx.dp(56f), StudioIconType.CALIBRATE_TARGET, StudioColors.CYAN, "Calibração 5 Pontos", isH1 = true)
                ctx.bodyPaint.color = StudioColors.TEXT_SECONDARY
                ctx.bodyPaint.textAlign = Paint.Align.CENTER
                ctx.canvas.drawText(prompt, ctx.width * 0.5f, ctx.dp(88f), ctx.bodyPaint)
                ctx.bodyPaint.textAlign = Paint.Align.LEFT

                // Progress dots 1..5
                for (i in 0 until 5) {
                    ctx.fillPaint.color = when {
                        i < calibStepIdx -> StudioColors.EMERALD
                        i == calibStepIdx -> StudioColors.CYAN
                        else -> StudioColors.BORDER
                    }
                    ctx.canvas.drawCircle(ctx.width * 0.5f + (i - 2) * ctx.dp(16f), ctx.dp(108f), ctx.dp(4f), ctx.fillPaint)
                }

                // Pulsing target ring
                val pulse = ctx.animator.pulseFactor(1.6f)
                ctx.strokePaint.color = StudioAnimator.withAlpha(StudioColors.CYAN, 0.35f + 0.45f * pulse)
                ctx.strokePaint.strokeWidth = ctx.dp(2f)
                ctx.canvas.drawCircle(tx, ty, ctx.dp(24f + pulse * 8f), ctx.strokePaint)

                ctx.strokePaint.color = StudioColors.CYAN
                ctx.strokePaint.strokeWidth = ctx.dp(2.5f)
                ctx.canvas.drawCircle(tx, ty, ctx.dp(16f), ctx.strokePaint)
                ctx.fillPaint.color = StudioColors.EMERALD
                ctx.canvas.drawCircle(tx, ty, ctx.dp(5.5f), ctx.fillPaint)

                val fullRect = RectF(0f, ctx.dp(120f), ctx.width, ctx.height - ctx.dp(96f))
                ctx.hitRegions.add(
                    HitRegion("calib_tap", fullRect, onTap = {
                        val tel = vm.telemetryMesa1.value
                        calibRawX[calibStepIdx] = if (tel.lastRawX > 0) tel.lastRawX else (normPt.first * 32767f).toInt()
                        calibRawY[calibStepIdx] = if (tel.lastRawY > 0) tel.lastRawY else (normPt.second * 32767f).toInt()
                        if (calibStepIdx < 4) {
                            calibStepIdx++
                        } else {
                            val minX = calibRawX.minOrNull() ?: 0
                            val maxX = calibRawX.maxOrNull() ?: 32767
                            val minY = calibRawY.minOrNull() ?: 0
                            val maxY = calibRawY.maxOrNull() ?: 32767
                            vm.applyFourCornerCalibration(minX, maxX, minY, maxY)
                            calibStepIdx = 0
                            vm.setCalibrationCursorSuppressed(false)
                            onClose()
                        }
                    })
                )

                ctx.drawPillButton(ctx.width * 0.5f - ctx.dp(95f), ctx.height - ctx.dp(82f), ctx.dp(190f), ctx.dp(48f), "Cancelar", icon = StudioIconType.CLOSE_X, id = "btn_calib_cancel") {
                    calibStepIdx = 0
                    vm.setCalibrationCursorSuppressed(false)
                    onClose()
                }
            }

            StudioOverlayMode.BLANK_SHEET_TEST -> {
                val sheet = RectF(ctx.dp(14f), ctx.dp(94f), ctx.width - ctx.dp(14f), ctx.height - ctx.dp(92f))
                ctx.fillPaint.color = 0xFF0E1320.toInt()
                ctx.canvas.drawRoundRect(sheet, ctx.dp(16f), ctx.dp(16f), ctx.fillPaint)
                ctx.borderPaint.color = StudioColors.CYAN
                ctx.borderPaint.strokeWidth = ctx.dp(1.2f)
                ctx.canvas.drawRoundRect(sheet, ctx.dp(16f), ctx.dp(16f), ctx.borderPaint)

                // Subtle studio dot/line grid on sheet
                ctx.strokePaint.color = 0x10FFFFFF
                ctx.strokePaint.strokeWidth = ctx.dp(0.8f)
                val step = ctx.dp(32f)
                var gx = sheet.left + step
                while (gx < sheet.right) { ctx.canvas.drawLine(gx, sheet.top, gx, sheet.bottom, ctx.strokePaint); gx += step }
                var gy = sheet.top + step
                while (gy < sheet.bottom) { ctx.canvas.drawLine(sheet.left, gy, sheet.right, gy, ctx.strokePaint); gy += step }

                val tel = vm.telemetryMesa1.value
                ctx.drawCardTitleWithIcon(ctx.dp(18f), ctx.dp(56f), StudioIconType.BRUSH_SHEET, StudioColors.EMERALD, "Folha Branca · Teste de Traço")
                ctx.monoPaint.color = StudioColors.CYAN
                ctx.canvas.drawText(
                    "Pressão: ${tel.lastRawPressure}/${tel.maxNativePressure} (${(tel.lastCurvedPressure * 100).toInt()}%) · Tilt (${tel.lastTiltX.toInt()}°,${tel.lastTiltY.toInt()}°)",
                    ctx.dp(18f), ctx.dp(78f), ctx.monoPaint
                )

                val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = StudioColors.TEXT_PRIMARY
                    strokeCap = Paint.Cap.ROUND
                }
                for (s in blankSheetStrokes) {
                    strokeP.strokeWidth = (2f + s.pressure * 18f) * ctx.density
                    ctx.canvas.drawLine(s.x0, s.y0, s.x1, s.y1, strokeP)
                }

                ctx.hitRegions.add(
                    HitRegion("sheet_draw", sheet, onDrag = { nx, ny, isDown, isUp ->
                        val px = sheet.left + nx * sheet.width()
                        val py = sheet.top + ny * sheet.height()
                        val p = vm.telemetryMesa1.value.lastCurvedPressure.takeIf { it > 0.01f } ?: 0.55f
                        if (isDown || prevStrokeX < 0f) {
                            prevStrokeX = px
                            prevStrokeY = py
                        } else {
                            if (blankSheetStrokes.size > 1200) blankSheetStrokes.removeAt(0)
                            blankSheetStrokes.add(BlankSheetStroke(prevStrokeX, prevStrokeY, px, py, p))
                            prevStrokeX = px
                            prevStrokeY = py
                        }
                        if (isUp) {
                            prevStrokeX = -1f
                            prevStrokeY = -1f
                        }
                    })
                )

                val bw = (ctx.width - ctx.dp(40f)) * 0.5f
                ctx.drawPillButton(ctx.dp(14f), ctx.height - ctx.dp(78f), bw, ctx.dp(48f), "Limpar", icon = StudioIconType.BRUSH_SHEET, id = "btn_sheet_clear") {
                    blankSheetStrokes.clear()
                }
                ctx.drawPillButton(ctx.dp(26f) + bw, ctx.height - ctx.dp(78f), bw, ctx.dp(48f), "Fechar", bgColor = StudioColors.CYAN, textColor = StudioColors.BG_OBSIDIAN, borderColor = StudioColors.CYAN, icon = StudioIconType.CLOSE_X, id = "btn_sheet_close") {
                    onClose()
                }
            }

            StudioOverlayMode.NONE -> Unit
        }
    }

    fun drawModal(
        ctx: StudioDrawContext,
        vm: KodaViewModel,
        modal: StudioModal,
        onClose: () -> Unit
    ) {
        ctx.fillPaint.color = 0xD605070B.toInt()
        ctx.canvas.drawRect(0f, 0f, ctx.width, ctx.height, ctx.fillPaint)

        val pad = ctx.dp(16f)
        val mw = ctx.width - pad * 2f
        val mh = ctx.height - ctx.dp(120f)
        val top = ctx.dp(56f)
        ctx.drawCard(pad, top, mw, mh, StudioColors.CYAN)

        // Top-right close icon button
        val closeSize = ctx.dp(48f)
        val closeRect = RectF(pad + mw - closeSize - ctx.dp(6f), top + ctx.dp(6f), pad + mw - ctx.dp(6f), top + closeSize + ctx.dp(6f))
        StudioIcons.draw(ctx.canvas, StudioIconType.CLOSE_X, closeRect.centerX(), closeRect.centerY(), ctx.dp(18f), StudioColors.TEXT_SECONDARY)
        ctx.hitRegions.add(HitRegion("modal_close_x", closeRect, onTap = onClose))

        when (modal) {
            is StudioModal.ModelPicker -> {
                ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), top + ctx.dp(30f), StudioIconType.STYLUS_PEN, StudioColors.CYAN, "Modelos (${vm.availableProfiles.value.size} perfis)", isH1 = true)
                val profiles = vm.availableProfiles.value.take(12)
                var iy = top + ctx.dp(48f)
                for (p in profiles) {
                    if (iy + ctx.dp(52f) > top + mh - ctx.dp(64f)) break
                    val sel = vm.tabletConfig.value.profileId == p.id
                    ctx.drawPillButton(
                        pad + ctx.dp(12f), iy, mw - ctx.dp(24f), ctx.dp(48f),
                        "${p.brand}: ${p.name} (${p.maxPressure + 1}L)",
                        bgColor = if (sel) StudioColors.CYAN else StudioColors.BG_ELEVATED,
                        textColor = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
                        borderColor = if (sel) StudioColors.CYAN else StudioColors.BORDER,
                        icon = if (sel) StudioIconType.CHECK_CIRCLE else null,
                        id = "mdl_${p.id}"
                    ) {
                        vm.selectProfile(p.id)
                        onClose()
                    }
                    iy += ctx.dp(54f)
                }
            }

            is StudioModal.KeyBindingPicker -> {
                ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), top + ctx.dp(30f), StudioIconType.EXPRESS_KEYS, StudioColors.VIOLET, "Atalho · ${modal.title}", isH1 = true)
                val iy = top + ctx.dp(48f)
                val half = (mw - ctx.dp(32f)) * 0.5f
                KeyBindingCatalog.quickPresets.take(14).forEachIndexed { idx, action ->
                    val bx = pad + ctx.dp(12f) + (idx % 2) * (half + ctx.dp(8f))
                    val by = iy + (idx / 2) * ctx.dp(54f)
                    if (by + ctx.dp(48f) < top + mh - ctx.dp(64f)) {
                        ctx.drawPillButton(bx, by, half, ctx.dp(48f), action.take(19), id = "kb_pick_$idx") {
                            vm.updateTabletConfig { c ->
                                val b = c.bindings
                                val nextB = when {
                                    modal.isBarrel1 -> b.copy(button1Action = action)
                                    modal.isBarrel2 -> b.copy(button2Action = action)
                                    else -> b.copy(expressKeyActions = b.expressKeyActions + (modal.expressIdx to action))
                                }
                                c.copy(bindings = nextB)
                            }
                            onClose()
                        }
                    }
                }
            }

            is StudioModal.HubDevicePicker -> {
                ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), top + ctx.dp(30f), StudioIconType.USB_HUB, StudioColors.CYAN, "USB → ${modal.slotId.label}", isH1 = true)
                var iy = top + ctx.dp(50f)
                val devs = vm.usbDevices.value
                if (devs.isEmpty()) {
                    ctx.bodyPaint.color = StudioColors.TEXT_MUTED
                    ctx.canvas.drawText("Nenhum dispositivo USB OTG conectado no momento.", pad + ctx.dp(14f), iy + ctx.dp(20f), ctx.bodyPaint)
                } else {
                    for (d in devs.take(8)) {
                        ctx.drawPillButton(pad + ctx.dp(12f), iy, mw - ctx.dp(24f), ctx.dp(48f), "${d.productName} (${d.kind.label})", icon = StudioIconType.USB_HUB, id = "usb_pick_${d.deviceKey}") {
                            vm.assignHubDevice(modal.slotId, d.deviceKey, d.productName)
                            if (!d.hasPermission) vm.requestUsbPermission(d.deviceKey)
                            onClose()
                        }
                        iy += ctx.dp(54f)
                    }
                }
            }

            is StudioModal.HubAppPicker -> {
                ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), top + ctx.dp(30f), StudioIconType.APP_WINDOW, StudioColors.CYAN, "App → ${modal.slotId.label}", isH1 = true)
                var iy = top + ctx.dp(50f)
                ctx.drawPillButton(pad + ctx.dp(12f), iy, mw - ctx.dp(24f), ctx.dp(48f), "Global (Sistema Android)", borderColor = StudioColors.CYAN, icon = StudioIconType.SHIELD_CHECK, id = "app_pick_global") {
                    vm.assignHubTargetApp(modal.slotId, null)
                    onClose()
                }
                iy += ctx.dp(54f)
                for (app in vm.installedApps.value.take(7)) {
                    ctx.drawPillButton(pad + ctx.dp(12f), iy, mw - ctx.dp(24f), ctx.dp(48f), app.label.take(26), icon = StudioIconType.APP_WINDOW, id = "app_pick_${app.packageName}") {
                        vm.assignHubTargetApp(modal.slotId, app)
                        onClose()
                    }
                    iy += ctx.dp(54f)
                }
            }

            is StudioModal.WirelessAdbModal -> {
                val es = vm.engineState.value
                val wa = vm.wirelessAdbState.value
                ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), top + ctx.dp(30f), StudioIconType.TERMINAL_ADB, StudioColors.VIOLET, "Daemon Shell & Wireless ADB", isH1 = true)
                ctx.bodyPaint.color = StudioColors.TEXT_SECONDARY
                ctx.canvas.drawText(wa.statusMessage.take(48), pad + ctx.dp(14f), top + ctx.dp(54f), ctx.bodyPaint)
                ctx.monoPaint.color = StudioColors.CYAN
                ctx.canvas.drawText("IP: ${wa.discoveredHost} · Pair: ${wa.pairingPort.ifBlank { "-" }} · Port: ${wa.connectPort}", pad + ctx.dp(14f), top + ctx.dp(76f), ctx.monoPaint)

                var iy = top + ctx.dp(94f)
                ctx.drawPillButton(pad + ctx.dp(12f), iy, mw - ctx.dp(24f), ctx.dp(48f), if (wa.isDiscovering) "Parar Busca mDNS" else "Buscar Depuração Sem Fio (mDNS)", icon = StudioIconType.WIRELESS_WIFI, id = "adb_mdns") {
                    if (wa.isDiscovering) vm.stopWirelessAdbDiscovery() else vm.startWirelessAdbDiscovery()
                }
                iy += ctx.dp(58f)
                ctx.drawPillButton(pad + ctx.dp(12f), iy, mw - ctx.dp(24f), ctx.dp(48f), "Copiar Comando app_process (PC / Shell)", icon = StudioIconType.COPY_CLIPBOARD, id = "adb_copy_appproc") {
                    vm.copyToClipboard("Comando ADB Koda", es.adbCommand)
                }
                iy += ctx.dp(58f)
                ctx.drawPillButton(pad + ctx.dp(12f), iy, mw - ctx.dp(24f), ctx.dp(48f), "Copiar Binário Rust (koda_daemon)", icon = StudioIconType.COPY_CLIPBOARD, id = "adb_copy_rust") {
                    vm.copyToClipboard("Comando koda_daemon", es.nativeDaemonCommand)
                }
                iy += ctx.dp(58f)
                ctx.drawPillButton(pad + ctx.dp(12f), iy, mw - ctx.dp(24f), ctx.dp(48f), "Testar IPC (@koda_engine / TCP)", bgColor = StudioColors.EMERALD, textColor = StudioColors.BG_OBSIDIAN, borderColor = StudioColors.EMERALD, icon = StudioIconType.CHECK_CIRCLE, id = "adb_test_ipc") {
                    vm.verifyEngineConnection(showErrorPopupOnFail = true)
                    onClose()
                }
            }
        }

        ctx.drawPillButton(pad + ctx.dp(12f), top + mh - ctx.dp(58f), mw - ctx.dp(24f), ctx.dp(48f), "Fechar", bgColor = StudioColors.BG_ELEVATED, textColor = StudioColors.CYAN, icon = StudioIconType.CLOSE_X, id = "modal_close_bottom") {
            onClose()
        }
    }
}
