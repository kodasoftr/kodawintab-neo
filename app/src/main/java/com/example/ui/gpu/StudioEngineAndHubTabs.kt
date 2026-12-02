package com.example.ui.gpu

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.example.hub.CursorRenderMode
import com.example.hub.HubSlotId
import com.example.koda.engine.DualEngineMode
import com.example.nativebridge.KodaNativeBridge
import com.example.pendisplay.DEFAULT_PEN_DISPLAY_PRESETS
import com.example.ui.KodaViewModel
import com.example.usb.OtgPowerRole
import java.util.Locale

object StudioEngineAndHubTabs {

    fun drawEngineTab(
        ctx: StudioDrawContext,
        vm: KodaViewModel,
        onOpenModal: (StudioModal) -> Unit,
        yStart: Float
    ): Float {
        var y = yStart
        val pad = ctx.dp(16f)
        val w = ctx.width - pad * 2f
        val engine = vm.engineState.value
        val cur = vm.cursorSnapshot.value
        val batt = vm.batteryUnrestricted.value

        // 1. Dual-Mode Hero Card
        val dualColor = if (engine.isActive) StudioColors.EMERALD else if (engine.coreEngineActive) StudioColors.CYAN else StudioColors.AMBER
        ctx.drawCard(pad, y, w, ctx.dp(188f), dualColor)
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(28f), StudioIconType.ENGINE_CORE, dualColor, "Koda Core Engine", isH1 = true)
        ctx.drawStatusPillBadge(
            pad + w - ctx.dp(116f),
            y + ctx.dp(12f),
            if (engine.isActive) "SHELL ATIVO" else if (engine.coreEngineActive) "CORE ATIVA" else "STANDBY",
            dualColor,
            pulsing = true
        )

        ctx.monoPaint.color = dualColor
        ctx.monoPaint.textSize = ctx.sp(11f)
        ctx.canvas.drawText(engine.lastCheckMessage.take(46), pad + ctx.dp(14f), y + ctx.dp(50f), ctx.monoPaint)
        ctx.bodyPaint.color = StudioColors.TEXT_MUTED
        ctx.bodyPaint.textSize = ctx.sp(11f)
        ctx.canvas.drawText(
            "IPC: ${engine.ipcTransportLabel} · UID ${engine.serverUid} · ${KodaNativeBridge.engineVersionString.take(24)}",
            pad + ctx.dp(14f), y + ctx.dp(68f), ctx.bodyPaint
        )

        val btnW = (w - ctx.dp(36f)) * 0.5f
        val isOwn = engine.dualMode == DualEngineMode.OWN_ENGINE
        ctx.drawPillButton(
            pad + ctx.dp(14f), y + ctx.dp(86f), btnW, ctx.dp(54f),
            "Engine Própria",
            bgColor = if (isOwn) StudioColors.CYAN else StudioColors.BG_ELEVATED,
            textColor = if (isOwn) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
            borderColor = if (isOwn) StudioColors.CYAN else StudioColors.BORDER,
            icon = StudioIconType.SHIELD_CHECK,
            id = "mode_own"
        ) { vm.setDualEngineMode(DualEngineMode.OWN_ENGINE) }

        ctx.drawPillButton(
            pad + ctx.dp(22f) + btnW, y + ctx.dp(86f), btnW, ctx.dp(54f),
            "ADB Privilegiado",
            bgColor = if (!isOwn) StudioColors.VIOLET else StudioColors.BG_ELEVATED,
            textColor = if (!isOwn) Color.WHITE else StudioColors.TEXT_PRIMARY,
            borderColor = if (!isOwn) StudioColors.VIOLET else StudioColors.BORDER,
            icon = StudioIconType.TERMINAL_ADB,
            id = "mode_adb"
        ) { vm.setDualEngineMode(DualEngineMode.PRIVILEGED_ADB) }

        ctx.bodyPaint.color = StudioColors.TEXT_MUTED
        ctx.bodyPaint.textSize = ctx.sp(10.5f)
        ctx.canvas.drawText(
            if (isOwn) "Modo Play Store: USB OTG + Acessibilidade + Presentation out-of-the-box"
            else "Modo Daemon Shell: uinput direto + /dev/bus/usb + Display Hz/Desktop real",
            pad + ctx.dp(14f), y + ctx.dp(168f), ctx.bodyPaint
        )
        y += ctx.dp(200f)

        // 2. Primary 1-Tap Activation + Wireless ADB / PC Daemon
        ctx.drawCard(pad, y, w, ctx.dp(158f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.POWER_BOLT, StudioColors.CYAN, "Ativação Autônoma & Daemon Shell")
        ctx.drawPillButton(
            pad + ctx.dp(14f), y + ctx.dp(40f), w - ctx.dp(28f), ctx.dp(50f),
            if (engine.coreEngineActive) "REVALIDAR MOTOR PRINCIPAL" else "ATIVAR MOTOR (1 TOQUE · SEM PC)",
            bgColor = if (engine.coreEngineActive) StudioColors.EMERALD else StudioColors.CYAN,
            textColor = StudioColors.BG_OBSIDIAN,
            borderColor = if (engine.coreEngineActive) StudioColors.EMERALD else StudioColors.CYAN,
            icon = StudioIconType.POWER_BOLT,
            id = "btn_activate_core"
        ) { vm.activateSingleEngine() }

        ctx.drawPillButton(
            pad + ctx.dp(14f), y + ctx.dp(98f), btnW, ctx.dp(48f),
            "Wireless ADB",
            bgColor = StudioColors.BG_ELEVATED,
            textColor = StudioColors.CYAN,
            borderColor = StudioColors.CYAN,
            icon = StudioIconType.WIRELESS_WIFI,
            id = "btn_wireless_adb"
        ) { onOpenModal(StudioModal.WirelessAdbModal) }

        ctx.drawPillButton(
            pad + ctx.dp(22f) + btnW, y + ctx.dp(98f), btnW, ctx.dp(48f),
            "Liberar USBFS",
            bgColor = StudioColors.BG_ELEVATED,
            textColor = StudioColors.TEXT_PRIMARY,
            icon = StudioIconType.USB_HUB,
            id = "btn_grant_usbfs"
        ) { vm.grantUsbfsAccess() }

        y += ctx.dp(170f)

        // 3. System Permissions Status Card
        ctx.drawCard(pad, y, w, ctx.dp(236f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.SHIELD_CHECK, StudioColors.EMERALD, "Permissões & Motor Global")
        var py = y + ctx.dp(40f)
        py = ctx.drawToggleRow(
            pad + ctx.dp(12f), py, w - ctx.dp(24f),
            "Cursor Global (.cur/.ani/.png)",
            if (cur.overlayPermissionGranted) "Ativa sobre todos os apps Android" else "Toque para conceder sobreposição",
            cur.overlayPermissionGranted,
            icon = StudioIconType.CURSOR_POINTER,
            id = "tgl_overlay"
        ) { vm.openOverlaySettings() }
        py = ctx.drawToggleRow(
            pad + ctx.dp(12f), py, w - ctx.dp(24f),
            "Acessibilidade WinTab",
            if (cur.accessibilityServiceEnabled) "Ativa · injeção direta de traço" else "Toque para habilitar serviço",
            cur.accessibilityServiceEnabled,
            icon = StudioIconType.STYLUS_PEN,
            id = "tgl_a11y"
        ) { vm.openAccessibilitySettings() }
        ctx.drawToggleRow(
            pad + ctx.dp(12f), py, w - ctx.dp(24f),
            "Bateria Irrestrita",
            if (batt) "Segundo plano sem cortes" else "Toque para liberar economia",
            batt,
            icon = StudioIconType.BATTERY_BOLT,
            id = "tgl_batt"
        ) { vm.openBatteryOptimizationSettings() }

        return y + ctx.dp(250f)
    }

    fun drawHubTab(
        ctx: StudioDrawContext,
        vm: KodaViewModel,
        onOpenModal: (StudioModal) -> Unit,
        onPickCursorFile: (HubSlotId) -> Unit,
        yStart: Float
    ): Float {
        var y = yStart
        val pad = ctx.dp(16f)
        val w = ctx.width - pad * 2f
        val otg = vm.otgPowerStatus.value
        val cur = vm.cursorSnapshot.value
        val multiUsb = vm.unrestrictedMultiDevice.value
        val mouseDpi = vm.mouseDpi.value
        val mouseHz = vm.mousePollingRateHz.value.toFloat()
        val kbCapture = vm.keyboardCaptureEnabled.value
        val slots = vm.hubSlots.value
        val usbCount = vm.usbDevices.value.size

        // 1. Unrestricted Multi-Device USB Hub + OTG Power Delivery Card
        ctx.drawCard(pad, y, w, ctx.dp(286f), if (multiUsb) StudioColors.CYAN else null)
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.USB_HUB, StudioColors.CYAN, "Hub USB Multi-Periféricos", isH1 = true)
        ctx.drawStatusPillBadge(pad + w - ctx.dp(92f), y + ctx.dp(10f), "$usbCount USB", if (usbCount > 0) StudioColors.EMERALD else StudioColors.TEXT_MUTED, pulsing = usbCount > 0)

        var cy = y + ctx.dp(40f)
        cy = ctx.drawToggleRow(
            pad + ctx.dp(12f), cy, w - ctx.dp(24f),
            "Multi-Dispositivo Irrestrito",
            "Pen Display + Mouse + Teclado juntos",
            multiUsb,
            icon = StudioIconType.SWAP_SLOTS,
            id = "tgl_multi_usb"
        ) { vm.setUnrestrictedMultiDevice(!multiUsb) }

        ctx.monoPaint.color = if (otg.isCharging) StudioColors.EMERALD else StudioColors.CYAN
        ctx.monoPaint.textSize = ctx.sp(10.8f)
        ctx.canvas.drawText("OTG PD · ${otg.summaryText.take(44)}", pad + ctx.dp(14f), cy + ctx.dp(14f), ctx.monoPaint)
        cy += ctx.dp(24f)

        val roleW = (w - ctx.dp(32f)) / 2f
        val roles = OtgPowerRole.entries
        for (idx in roles.indices) {
            val role = roles[idx]
            val rx = pad + ctx.dp(12f) + (idx % 2) * (roleW + ctx.dp(8f))
            val ry = cy + (idx / 2) * ctx.dp(54f)
            val sel = otg.role == role
            ctx.drawPillButton(
                rx, ry, roleW, ctx.dp(48f),
                role.label.take(18),
                bgColor = if (sel) StudioColors.EMERALD else StudioColors.BG_ELEVATED,
                textColor = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
                borderColor = if (sel) StudioColors.EMERALD else StudioColors.BORDER,
                icon = StudioIconType.BATTERY_BOLT,
                id = "otg_role_${role.name}"
            ) { vm.applyOtgPowerRole(role) }
        }
        y += ctx.dp(298f)

        // 2. Mouse DPI/Hz + Keyboard Macro Engine Card
        ctx.drawCard(pad, y, w, ctx.dp(190f))
        ctx.drawCardTitleWithIcon(
            pad + ctx.dp(14f), y + ctx.dp(26f),
            StudioIconType.MOUSE_DEVICE, StudioColors.CYAN,
            String.format(Locale.US, "Mouse (%d DPI · %.0f Hz) & Teclado", mouseDpi, mouseHz)
        )
        var my = y + ctx.dp(40f)
        my = ctx.drawProgressSlider(
            pad + ctx.dp(14f), my, w - ctx.dp(28f),
            "DPI / Sensibilidade do Mouse USB",
            "$mouseDpi DPI",
            ((mouseDpi - 200f) / 6200f),
            id = "sld_mouse_dpi"
        ) { norm ->
            val newDpi = (200 + (norm * 6200f)).toInt()
            vm.setMouseConfig(newDpi, vm.mouseSensitivity.value)
        }
        ctx.drawToggleRow(
            pad + ctx.dp(12f), my, w - ctx.dp(24f),
            "Macros HID do Teclado",
            "Último: ${vm.lastKeyboardShortcut.value.ifBlank { "Pass-through" }}",
            kbCapture,
            icon = StudioIconType.KEYBOARD_DEVICE,
            id = "tgl_kb_macro"
        ) { vm.setKeyboardCaptureEnabled(!kbCapture) }
        y += ctx.dp(202f)

        // 3. Global Cursor Engine (.cur / .ani / .png)
        ctx.drawCard(pad, y, w, ctx.dp(212f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.CURSOR_POINTER, StudioColors.VIOLET, "Cursor Global (.cur / .ani / .png)")
        val halfW = (w - ctx.dp(36f)) * 0.5f
        val isSim = cur.mode == CursorRenderMode.SIMULATED
        ctx.drawPillButton(
            pad + ctx.dp(14f), y + ctx.dp(40f), halfW, ctx.dp(48f),
            "Overlay Studio",
            bgColor = if (isSim) StudioColors.CYAN else StudioColors.BG_ELEVATED,
            textColor = if (isSim) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
            borderColor = if (isSim) StudioColors.CYAN else StudioColors.BORDER,
            icon = StudioIconType.CURSOR_POINTER,
            id = "cur_sim"
        ) { vm.setCursorRenderMode(CursorRenderMode.SIMULATED) }
        ctx.drawPillButton(
            pad + ctx.dp(22f) + halfW, y + ctx.dp(40f), halfW, ctx.dp(48f),
            "Nativo Sistema",
            bgColor = if (!isSim) StudioColors.CYAN else StudioColors.BG_ELEVATED,
            textColor = if (!isSim) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
            borderColor = if (!isSim) StudioColors.CYAN else StudioColors.BORDER,
            icon = StudioIconType.SHIELD_CHECK,
            id = "cur_native"
        ) { vm.setCursorRenderMode(CursorRenderMode.NATIVE) }

        ctx.drawProgressSlider(
            pad + ctx.dp(14f), y + ctx.dp(96f), w - ctx.dp(28f),
            "Escala do Cursor",
            String.format(Locale.US, "%.2fx", cur.cursorScale),
            ((cur.cursorScale - 0.5f) / 2.0f),
            id = "sld_cur_scale"
        ) { n -> vm.setCursorScale(0.5f + n * 2.0f) }

        ctx.drawPillButton(
            pad + ctx.dp(14f), y + ctx.dp(154f), w - ctx.dp(28f), ctx.dp(48f),
            "Importar .cur / .ani / .png",
            bgColor = StudioColors.BG_ELEVATED,
            borderColor = StudioColors.VIOLET,
            textColor = StudioColors.TEXT_PRIMARY,
            icon = StudioIconType.FOLDER_OPEN,
            id = "btn_import_cur"
        ) { onPickCursorFile(HubSlotId.TABLET_1) }
        y += ctx.dp(224f)

        // 4. 6-Slot Multi-Device Router
        for (slot in slots) {
            val slotIcon = when (slot.slotId) {
                HubSlotId.TABLET_1, HubSlotId.TABLET_2 -> StudioIconType.STYLUS_PEN
                HubSlotId.MOUSE_1, HubSlotId.MOUSE_2 -> StudioIconType.MOUSE_DEVICE
                HubSlotId.KEYBOARD_1, HubSlotId.KEYBOARD_2 -> StudioIconType.KEYBOARD_DEVICE
            }
            ctx.drawCard(pad, y, w, ctx.dp(122f))
            ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), slotIcon, StudioColors.CYAN, "${slot.slotId.label} → ${slot.targetAppLabel}")
            ctx.bodyPaint.color = StudioColors.TEXT_MUTED
            ctx.canvas.drawText("USB: ${slot.deviceSummaryLabel().take(42)}", pad + ctx.dp(14f), y + ctx.dp(46f), ctx.bodyPaint)

            val slotBtnW = (w - ctx.dp(44f)) / 3f
            ctx.drawPillButton(pad + ctx.dp(12f), y + ctx.dp(62f), slotBtnW, ctx.dp(48f), "USB", icon = StudioIconType.USB_HUB, id = "slot_usb_${slot.slotId.name}") {
                onOpenModal(StudioModal.HubDevicePicker(slot.slotId))
            }
            ctx.drawPillButton(pad + ctx.dp(22f) + slotBtnW, y + ctx.dp(62f), slotBtnW, ctx.dp(48f), "App", icon = StudioIconType.APP_WINDOW, id = "slot_app_${slot.slotId.name}") {
                onOpenModal(StudioModal.HubAppPicker(slot.slotId))
            }
            ctx.drawPillButton(pad + ctx.dp(32f) + slotBtnW * 2f, y + ctx.dp(62f), slotBtnW, ctx.dp(48f), "Cursor", icon = StudioIconType.CURSOR_POINTER, id = "slot_cur_${slot.slotId.name}") {
                onPickCursorFile(slot.slotId)
            }
            y += ctx.dp(132f)
        }

        return y + ctx.dp(20f)
    }

    fun drawPenDisplayTab(
        ctx: StudioDrawContext,
        vm: KodaViewModel,
        uiState: StudioUiStateSnapshot,
        onUpdateUi: ((StudioUiStateSnapshot) -> StudioUiStateSnapshot) -> Unit,
        yStart: Float
    ): Float {
        var y = yStart
        val pad = ctx.dp(16f)
        val w = ctx.width - pad * 2f
        val pd = vm.penDisplayState.value
        val stream = vm.streamTelemetry.value
        val dispList = vm.displays.value
        val fps = vm.liveUiFps.value
        val ft = vm.liveFrameTimeMs.value
        val bound = vm.boundPenDisplayPackages.value
        val apps = vm.installedApps.value

        // 1. 2nd Monitor Sync Telemetry + Toggle Card
        val syncAccent = if (pd.isVirtualDisplayActive) StudioColors.EMERALD else StudioColors.CYAN
        ctx.drawCard(pad, y, w, ctx.dp(204f), syncAccent)
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(28f), StudioIconType.PEN_DISPLAY, syncAccent, "Pen Display & 2º Monitor Sync", isH1 = true)
        ctx.monoPaint.color = StudioColors.CYAN
        ctx.canvas.drawText(
            String.format(Locale.US, "Sync %.0fHz · %.1f FPS · %.2f ms · Display #%d", pd.targetHz, fps, ft, pd.virtualDisplayId),
            pad + ctx.dp(14f), y + ctx.dp(50f), ctx.monoPaint
        )
        ctx.bodyPaint.color = StudioColors.TEXT_SECONDARY
        ctx.canvas.drawText(
            "KodaStream: ${stream.codecLabel} · ${stream.encodedFrames} frames · ${String.format(Locale.US, "%.1f Mbps", stream.targetBitrateMbps)}",
            pad + ctx.dp(14f), y + ctx.dp(70f), ctx.bodyPaint
        )

        var py = y + ctx.dp(82f)
        py = ctx.drawToggleRow(
            pad + ctx.dp(12f), py, w - ctx.dp(24f),
            "Mesa com Tela Conectada",
            pd.autoDetectedHardwareName ?: "Projeta Display Virtual + Intro kodawintab neo",
            pd.isVirtualDisplayActive,
            icon = StudioIconType.PEN_DISPLAY,
            id = "tgl_pd_virtual"
        ) {
            if (pd.isVirtualDisplayActive) vm.stopPenDisplayVirtualDesktop() else vm.togglePenDisplayConnected(true)
        }
        ctx.drawToggleRow(
            pad + ctx.dp(12f), py, w - ctx.dp(24f),
            "Modo Desktop Real (ADB)",
            "Janelas livres + resolução e Hz personalizados",
            uiState.desktopModeWanted,
            icon = StudioIconType.APP_WINDOW,
            id = "tgl_pd_desktop"
        ) {
            val next = !uiState.desktopModeWanted
            onUpdateUi { it.copy(desktopModeWanted = next) }
            vm.forcePenDisplayMode(pd.selectedPreset, uiState.targetHz, next)
        }
        y += ctx.dp(216f)

        // 2. Resolution + Refresh Rate Selector
        ctx.drawCard(pad, y, w, ctx.dp(216f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.DPI_RULER, StudioColors.CYAN, "Resolução & Taxa de Atualização")
        val pBtnW = (w - ctx.dp(32f)) / 2f
        DEFAULT_PEN_DISPLAY_PRESETS.forEachIndexed { idx, preset ->
            val px = pad + ctx.dp(12f) + (idx % 2) * (pBtnW + ctx.dp(8f))
            val prY = y + ctx.dp(40f) + (idx / 2) * ctx.dp(54f)
            val sel = pd.selectedPreset.id == preset.id
            ctx.drawPillButton(
                px, prY, pBtnW, ctx.dp(48f),
                "${preset.widthPx}×${preset.heightPx} (${preset.dpi})",
                bgColor = if (sel) StudioColors.CYAN else StudioColors.BG_ELEVATED,
                textColor = if (sel) StudioColors.BG_OBSIDIAN else StudioColors.TEXT_PRIMARY,
                borderColor = if (sel) StudioColors.CYAN else StudioColors.BORDER,
                id = "pd_res_${preset.id}"
            ) { vm.selectPenDisplayPreset(preset) }
        }
        val hzOpts = listOf(60f, 90f, 120f)
        val hzW = (w - ctx.dp(40f)) / 3f
        hzOpts.forEachIndexed { idx, hz ->
            val sel = uiState.targetHz == hz
            ctx.drawPillButton(
                pad + ctx.dp(12f) + idx * (hzW + ctx.dp(8f)),
                y + ctx.dp(152f),
                hzW,
                ctx.dp(48f),
                "${hz.toInt()} Hz",
                bgColor = if (sel) StudioColors.VIOLET else StudioColors.BG_ELEVATED,
                textColor = Color.WHITE,
                borderColor = if (sel) StudioColors.VIOLET else StudioColors.BORDER,
                id = "pd_hz_${hz.toInt()}"
            ) {
                onUpdateUi { it.copy(targetHz = hz) }
                vm.forcePenDisplayMode(pd.selectedPreset, hz, uiState.desktopModeWanted)
            }
        }
        y += ctx.dp(228f)

        // 3. Connected Displays Snapshot
        ctx.drawCard(pad, y, w, ctx.dp(48f + dispList.size * 34f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.PEN_DISPLAY, StudioColors.EMERALD, "Monitores Ativos Detectados")
        dispList.forEachIndexed { i, d ->
            ctx.monoPaint.color = StudioColors.TEXT_SECONDARY
            ctx.canvas.drawText(
                String.format(Locale.US, "#%d %s · %dx%d @ %.0fHz (%.1f FPS)", d.displayId, d.name.take(14), d.widthPx, d.heightPx, d.refreshRateHz, d.fps),
                pad + ctx.dp(14f), y + ctx.dp(50f + i * 28f), ctx.monoPaint
            )
        }
        y += ctx.dp(60f + dispList.size * 34f)

        // 4. App Router Checklist (first 8 apps)
        val shownApps = apps.take(8)
        ctx.drawCard(pad, y, w, ctx.dp(54f + shownApps.size * 58f))
        ctx.drawCardTitleWithIcon(pad + ctx.dp(14f), y + ctx.dp(26f), StudioIconType.APP_WINDOW, StudioColors.CYAN, "Koda App Router (Pen Display)")
        var ay = y + ctx.dp(40f)
        for (entry in shownApps) {
            val isBound = entry.packageName in bound
            ctx.drawPillButton(
                pad + ctx.dp(12f), ay, w - ctx.dp(122f), ctx.dp(48f),
                entry.label.take(22),
                bgColor = if (isBound) 0xFF152536.toInt() else StudioColors.BG_ELEVATED,
                borderColor = if (isBound) StudioColors.EMERALD else StudioColors.BORDER,
                icon = if (isBound) StudioIconType.CHECK_CIRCLE else StudioIconType.APP_WINDOW,
                id = "bind_${entry.packageName}"
            ) { vm.toggleBoundPenDisplayApp(entry.packageName) }
            ctx.drawPillButton(
                pad + w - ctx.dp(102f), ay, ctx.dp(90f), ctx.dp(48f),
                "Abrir",
                bgColor = StudioColors.CYAN,
                textColor = StudioColors.BG_OBSIDIAN,
                borderColor = StudioColors.CYAN,
                id = "open_${entry.packageName}"
            ) { vm.launchAppOnPenDisplay(entry) }
            ay += ctx.dp(56f)
        }

        return y + ctx.dp(68f + shownApps.size * 58f)
    }
}
