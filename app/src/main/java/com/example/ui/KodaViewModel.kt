package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppErrorReport
import com.example.KodaWintabApp
import com.example.display.TargetDisplayInfo
import com.example.driver.DriverTelemetry
import com.example.driver.HidHexFrame
import com.example.driver.PressureControlPoint
import com.example.driver.PressureLevelPreset
import com.example.driver.TabletConfig
import com.example.driver.TabletProfileJson
import com.example.driver.TabletSlotId
import com.example.hub.CoopBannerEvent
import com.example.hub.CursorDecoder
import com.example.hub.CursorOverlaySnapshot
import com.example.hub.CursorRenderMode
import com.example.hub.HubSlotAssignment
import com.example.hub.HubSlotId
import com.example.hub.InstalledAppEntry
import com.example.koda.engine.AdbTransportMode
import com.example.koda.engine.DualEngineMode
import com.example.koda.engine.KodaEngineState
import com.example.koda.engine.WirelessAdbState
import com.example.pendisplay.KodaStreamTelemetry
import com.example.pendisplay.PenDisplayPreset
import com.example.pendisplay.PenDisplayState
import com.example.pendisplay.PenDisplayTaskEntry
import com.example.service.KodaHubForegroundService
import com.example.usb.ConnectedUsbDeviceInfo
import com.example.usb.OtgPowerRole
import com.example.usb.OtgPowerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class KodaViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KodaWintabApp
    private val engineClient = app.engineClient
    private val profileRepo = app.profileRepository
    private val pipeline1 = app.pipelineMesa1
    private val pipeline2 = app.pipelineMesa2
    private val usbCoordinator = app.usbCoordinator
    private val displayManager = app.displayManager
    private val hubManager = app.hubManager
    private val cursorOverlayManager = app.cursorOverlayManager
    private val penDisplayManager = app.penDisplayManager
    private val otgPowerController = app.otgPowerController
    private val wirelessAdbController = app.wirelessAdbController

    val engineState: StateFlow<KodaEngineState> = engineClient.state
    val wirelessAdbState: StateFlow<WirelessAdbState> = wirelessAdbController.state
    val usbDevices: StateFlow<List<ConnectedUsbDeviceInfo>> = usbCoordinator.devices
    val usbEventLog: StateFlow<String> = usbCoordinator.lastUsbEventLog
    val displays: StateFlow<List<TargetDisplayInfo>> = displayManager.displays
    val displayRotationDeg: StateFlow<Int> = displayManager.currentRotationDeg
    val liveUiFps: StateFlow<Float> = displayManager.liveUiFps
    val liveFrameTimeMs: StateFlow<Float> = displayManager.liveFrameTimeMs
    val hubSlots: StateFlow<List<HubSlotAssignment>> = hubManager.slots
    val installedApps: StateFlow<List<InstalledAppEntry>> = hubManager.installedApps
    val coopEvent: StateFlow<CoopBannerEvent?> = hubManager.coopEvent
    val simulatedClosedPackages: StateFlow<Set<String>> = hubManager.simulatedClosedPackages
    val cursorSnapshot: StateFlow<CursorOverlaySnapshot> = cursorOverlayManager.snapshot
    val penDisplayState: StateFlow<PenDisplayState> = penDisplayManager.state
    val streamTelemetry: StateFlow<KodaStreamTelemetry> = penDisplayManager.streamEngine.telemetry
    val boundPenDisplayPackages: StateFlow<Set<String>> = penDisplayManager.appRouter.boundPackages
    val activePenDisplayTasks: StateFlow<List<PenDisplayTaskEntry>> = penDisplayManager.appRouter.activeTasks
    val otgPowerStatus: StateFlow<OtgPowerStatus> = otgPowerController.status
    val unrestrictedMultiDevice: StateFlow<Boolean> = usbCoordinator.unrestrictedMultiDeviceMode
    val mousePollingRateHz: StateFlow<Int> = usbCoordinator.mousePollingRateHz
    val lastKeyboardShortcut: StateFlow<String> = usbCoordinator.lastKeyboardShortcut

    private val _mouseDpi = MutableStateFlow(1200)
    val mouseDpi: StateFlow<Int> = _mouseDpi.asStateFlow()
    private val _mouseSensitivity = MutableStateFlow(1.0f)
    val mouseSensitivity: StateFlow<Float> = _mouseSensitivity.asStateFlow()
    private val _keyboardCaptureEnabled = MutableStateFlow(false)
    val keyboardCaptureEnabled: StateFlow<Boolean> = _keyboardCaptureEnabled.asStateFlow()

    private val _selectedSlot = MutableStateFlow(TabletSlotId.GLOBAL)
    val selectedSlot: StateFlow<TabletSlotId> = _selectedSlot.asStateFlow()

    private val _tabletConfig = MutableStateFlow(TabletConfig())
    val tabletConfig: StateFlow<TabletConfig> = _tabletConfig.asStateFlow()

    private val _availableProfiles = MutableStateFlow<List<TabletProfileJson>>(emptyList())
    val availableProfiles: StateFlow<List<TabletProfileJson>> = _availableProfiles.asStateFlow()

    val telemetryMesa1: StateFlow<DriverTelemetry> = pipeline1.telemetry
    val telemetryMesa2: StateFlow<DriverTelemetry> = pipeline2.telemetry
    val hexFrames: StateFlow<List<HidHexFrame>> = pipeline1.hexFrames
    val hexFramesMesa2: StateFlow<List<HidHexFrame>> = pipeline2.hexFrames

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _errorPopup = MutableStateFlow<AppErrorReport?>(null)
    val errorPopup: StateFlow<AppErrorReport?> = _errorPopup.asStateFlow()

    private val _batteryUnrestricted = MutableStateFlow(checkBatteryIgnoringOptimizations())
    val batteryUnrestricted: StateFlow<Boolean> = _batteryUnrestricted.asStateFlow()

    private val saveConfigJobs = mutableMapOf<TabletSlotId, Job>()
    private var selectSlotJob: Job? = null

    init {
        engineClient.syncPermanentActivationFromPrefs()
        _availableProfiles.value = runCatching { profileRepo.getAllProfiles() }.getOrDefault(emptyList())
        app.onDisplayMetricsChanged = { disp ->
            applyPipelineConfig(_tabletConfig.value, disp.rotationDeg)
        }
        viewModelScope.launch {
            app.startupError.collect { err ->
                if (err != null) _errorPopup.value = err
            }
        }
        viewModelScope.launch {
            runCatching {
                val loaded = profileRepo.loadConfig(TabletSlotId.GLOBAL)
                _tabletConfig.value = loaded
                applyPipelineConfig(loaded, displayRotationDeg.value)
            }
            withContext(Dispatchers.IO) {
                runCatching { hubManager.loadLaunchableApps() }
            }
            runCatching { usbCoordinator.registerReceiver() }
            runCatching { hubManager.startCoopMonitor(app.coopMonitorScope) }
            if (engineClient.isPermanentlyActivated()) {
                app.ensureBackgroundDriverActive()
            }
            val connState = engineClient.verifyConnection()
            if (connState.isActive) {
                cursorOverlayManager.setPaused(false)
                startHubServiceSafely()
            }
            cursorOverlayManager.refreshOverlayPermission()
            refreshBatteryOptimizationState()
            otgPowerController.refreshTelemetry()
        }
    }

    fun isPermanentlyActivated(): Boolean = engineClient.isPermanentlyActivated()

    fun setCalibrationCursorSuppressed(suppressed: Boolean) {
        cursorOverlayManager.setCalibrationSuppressed(suppressed)
    }

    fun onNewUsbIntent(intent: android.content.Intent?) {
        usbCoordinator.onNewUsbIntent(intent)
    }

    fun updateLiveUiMetrics(fps: Float, frameTimeMs: Float) {
        displayManager.updateLiveUiMetrics(fps, frameTimeMs)
        val disp = displayManager.getDisplayOrDefault(penDisplayManager.state.value.virtualDisplayId.coerceAtLeast(0))
        penDisplayManager.syncSecondMonitorMetrics(disp.refreshRateHz, fps, frameTimeMs)
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        _statusToast.value = "$label copiado para a área de transferência!"
    }

    fun setDualEngineMode(mode: DualEngineMode) {
        engineClient.setDualMode(mode)
        if (mode == DualEngineMode.PRIVILEGED_ADB && !engineState.value.isActive) {
            verifyEngineConnection(showErrorPopupOnFail = false)
        }
    }

    fun startWirelessAdbDiscovery() = wirelessAdbController.startDiscovery()
    fun stopWirelessAdbDiscovery() = wirelessAdbController.stopDiscovery()
    fun updateWirelessPairingFields(pairingPort: String, pairingCode: String, connectPort: String) {
        wirelessAdbController.updatePairingFields(pairingPort, pairingCode, connectPort)
    }

    fun buildWirelessAdbCommand(): String =
        wirelessAdbController.buildWirelessShellCommand(engineState.value.apkPath, app.packageName)

    fun setUnrestrictedMultiDevice(enabled: Boolean) {
        usbCoordinator.setUnrestrictedMultiDeviceMode(enabled)
        _statusToast.value = if (enabled) {
            "Modo Multi-Dispositivo USB Irrestrito ativado (Pen Display + Mouse + Teclado)"
        } else {
            "Modo Multi-Dispositivo restrito"
        }
    }

    fun setMouseConfig(dpi: Int, sensitivity: Float) {
        val safeDpi = dpi.coerceIn(200, 6400)
        val safeSens = sensitivity.coerceIn(0.2f, 4.0f)
        _mouseDpi.value = safeDpi
        _mouseSensitivity.value = safeSens
        usbCoordinator.setMouseDpiConfig(safeDpi, safeSens)
    }

    fun setKeyboardCaptureEnabled(enabled: Boolean) {
        _keyboardCaptureEnabled.value = enabled
        usbCoordinator.setKeyboardCaptureEnabled(enabled)
        _statusToast.value = if (enabled) "Captura direta de macros HID ativada" else "Teclado em pass-through do sistema"
    }

    fun applyOtgPowerRole(role: OtgPowerRole) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = otgPowerController.applyPowerRole(role)
            _statusToast.value = if (ok) {
                "USB PD Role aplicado: ${role.label}"
            } else {
                "Role '${role.label}' configurado no monitor (sysfs completo requer Daemon ADB)"
            }
        }
    }

    fun refreshOtgTelemetry() {
        otgPowerController.refreshTelemetry()
    }

    fun grantUsbfsAccess() {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = engineClient.grantUsbfsAccess()
            _statusToast.value = if (ok) "Acesso direto /dev/bus/usb liberado!" else "Ative o Daemon Shell ADB para chmod em /dev/bus/usb"
        }
    }

    fun verifyEngineConnection(showErrorPopupOnFail: Boolean = true) {
        viewModelScope.launch {
            val res = engineClient.verifyConnection()
            if (res.isActive) {
                startHubServiceSafely()
                _errorPopup.value = null
                _statusToast.value = "Daemon Shell conectado (${res.ipcTransportLabel})"
            } else if (showErrorPopupOnFail) {
                _errorPopup.value = AppErrorReport(
                    errorName = res.lastErrorName ?: "KodaPrivilegeNotActiveException",
                    reason = res.lastErrorReason
                        ?: "Daemon Shell inativo. Use Engine Própria (1 toque) ou ative via Wireless ADB / PC.",
                    detail = "Pacote: ${app.packageName}\nStatus: ${res.lastCheckMessage}"
                )
            }
        }
    }

    fun silentPollEngineConnection() {
        viewModelScope.launch {
            val res = engineClient.verifyConnection()
            if (res.isActive) startHubServiceSafely()
        }
    }

    fun dismissErrorPopup() {
        _errorPopup.value = null
        app.dismissStartupError()
    }

    fun startHubServiceSafely() {
        runCatching { KodaHubForegroundService.start(app) }
            .onFailure { t ->
                _errorPopup.value = AppErrorReport(
                    errorName = t.javaClass.simpleName,
                    reason = "Não foi possível iniciar o serviço em primeiro plano: ${t.message}",
                    detail = t.stackTraceToString().take(400)
                )
            }
    }

    fun setAdbTransportMode(mode: AdbTransportMode) = engineClient.setTransportMode(mode)
    fun setWifiPort(port: String) = engineClient.setWifiPort(port)
    fun setKeepTerminalOpenMode(enabled: Boolean) = engineClient.setKeepTerminalOpenMode(enabled)
    fun refreshLocalNetworkIp() = engineClient.refreshLocalNetworkIp()

    fun activateSingleEngine() {
        engineClient.activateSingleEngine()
        app.ensureBackgroundDriverActive()
        startHubServiceSafely()
        displayManager.refreshDisplays()
        refreshBatteryOptimizationState()
        _statusToast.value = "Koda Core Engine ativada em 1 toque (sem PC / sem Modo Desenvolvedor)!"
        viewModelScope.launch {
            val probed = engineClient.activateStandaloneWithAutoProbe()
            if (probed.isActive) {
                cursorOverlayManager.refreshOverlayPermission()
                _statusToast.value = "Motor Autônomo + Daemon Shell ativos (UID ${probed.serverUid})!"
            }
        }
    }

    private fun checkBatteryIgnoringOptimizations(): Boolean {
        val pm = app.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(app.packageName) }.getOrDefault(false)
    }

    fun refreshBatteryOptimizationState() {
        _batteryUnrestricted.value = checkBatteryIgnoringOptimizations()
    }

    fun openBatteryOptimizationSettings() {
        runCatching {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${app.packageName}")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(intent)
        }.onFailure {
            runCatching {
                val fallback = android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(fallback)
            }
        }
    }

    fun openAccessibilitySettings() {
        runCatching {
            val intent = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(intent)
        }
    }

    fun openOverlaySettings() {
        runCatching {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${app.packageName}")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(intent)
        }
    }

    fun togglePenDisplayConnected(enabled: Boolean) {
        penDisplayManager.setPenDisplayConnectedManual(enabled)
        _statusToast.value = if (enabled) "Mesa com Tela ativada · Display Virtual Kodasoftr iniciado" else "Mesa com Tela encerrada"
    }

    fun selectPenDisplayPreset(preset: PenDisplayPreset) {
        penDisplayManager.selectPreset(preset)
        _statusToast.value = "Resolução da Pen Display: ${preset.widthPx}×${preset.heightPx} · ${preset.dpi} DPI"
    }

    fun forcePenDisplayMode(preset: PenDisplayPreset, hz: Float, desktopMode: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val dispId = penDisplayManager.state.value.virtualDisplayId.takeIf { it > 0 } ?: 0
            val ok = penDisplayManager.forceExternalDisplaySettings(dispId, preset, hz, desktopMode)
            _statusToast.value = if (ok) {
                "Modo ADB aplicado: ${preset.widthPx}×${preset.heightPx} @ ${hz.toInt()}Hz · Desktop=${if (desktopMode) "ON" else "OFF"}"
            } else {
                "Configuração salva · forçar wm size/Desktop Mode requer Daemon ADB"
            }
        }
    }

    fun startPenDisplayVirtualDesktop() {
        val ok = penDisplayManager.startPenDisplaySession()
        _statusToast.value = if (ok) "Área de trabalho Kodasoftr projetada!" else "Não foi possível iniciar Display Virtual"
    }

    fun stopPenDisplayVirtualDesktop() {
        penDisplayManager.stopPenDisplaySession()
        _statusToast.value = "Display Virtual Kodasoftr parado"
    }

    fun toggleBoundPenDisplayApp(packageName: String) = penDisplayManager.toggleBoundApp(packageName)

    fun launchAppOnPenDisplay(entry: InstalledAppEntry) {
        val ok = penDisplayManager.launchAppOnPenDisplay(entry)
        _statusToast.value = if (ok) "${entry.label} redirecionado para Pen Display!" else "Falha ao abrir ${entry.label}"
    }

    fun removePenDisplayTask(packageName: String) = penDisplayManager.appRouter.removeTaskEntry(packageName)

    fun selectTabletSlot(slotId: TabletSlotId) {
        _selectedSlot.value = slotId
        selectSlotJob?.cancel()
        selectSlotJob = viewModelScope.launch {
            val loaded = profileRepo.loadConfig(slotId)
            if (_selectedSlot.value == slotId) {
                _tabletConfig.value = loaded
                applyPipelineConfig(loaded, displayRotationDeg.value)
            }
        }
    }

    fun updateTabletConfig(transform: (TabletConfig) -> TabletConfig) {
        val updated = transform(_tabletConfig.value)
        _tabletConfig.value = updated
        applyPipelineConfig(updated, displayRotationDeg.value)
        saveConfigJobs[updated.slotId]?.cancel()
        saveConfigJobs[updated.slotId] = viewModelScope.launch(Dispatchers.IO) {
            delay(180L)
            profileRepo.saveConfig(updated)
        }
    }

    fun selectProfile(profileId: String) = updateTabletConfig { it.copy(profileId = profileId) }

    fun setPressureLevelPreset(preset: PressureLevelPreset) {
        updateTabletConfig { it.copy(pressureLevelPreset = preset) }
        _statusToast.value = "Níveis de pressão: ${preset.label}"
    }

    fun applyPressureCurvePreset(points: List<PressureControlPoint>, label: String) {
        updateTabletConfig { it.copy(pressureCurve = points) }
        _statusToast.value = "Curva aplicada: $label"
    }

    fun updatePressurePoint(index: Int, inputNorm: Float, outputNorm: Float) {
        updateTabletConfig { cfg ->
            val mutable = cfg.pressureCurve.sortedBy { it.inputNorm }.toMutableList()
            if (index in mutable.indices) {
                val clampedX = when (index) {
                    0 -> 0f
                    mutable.lastIndex -> 1f
                    else -> {
                        val minX = mutable[index - 1].inputNorm + 0.04f
                        val maxX = (mutable[index + 1].inputNorm - 0.04f).coerceAtLeast(minX)
                        inputNorm.coerceIn(minX, maxX)
                    }
                }
                mutable[index] = PressureControlPoint(clampedX, outputNorm.coerceIn(0f, 1f))
                mutable.sortBy { it.inputNorm }
            }
            cfg.copy(pressureCurve = mutable)
        }
    }

    fun resetPressureCurve() {
        updateTabletConfig {
            it.copy(
                pressureCurve = listOf(
                    PressureControlPoint(0f, 0f),
                    PressureControlPoint(0.25f, 0.25f),
                    PressureControlPoint(0.50f, 0.50f),
                    PressureControlPoint(0.75f, 0.75f),
                    PressureControlPoint(1.0f, 1.0f)
                )
            )
        }
    }

    fun feedSimulatedUgeePacket(normX: Float, normY: Float, normPressure: Float, isTipDown: Boolean, tiltX: Int = 6, tiltY: Int = -4) {
        val profile = profileRepo.getProfileById(_tabletConfig.value.profileId)
        val rawX = (normX.coerceIn(0f, 1f) * profile.maxX).toInt()
        val rawY = (normY.coerceIn(0f, 1f) * profile.maxY).toInt()
        val maxP = _tabletConfig.value.pressureLevelPreset.takeIf { it != PressureLevelPreset.AUTO }?.maxRaw ?: profile.maxPressure
        val rawP = if (isTipDown) (normPressure.coerceIn(0f, 1f) * maxP).toInt() else 0
        val status = if (isTipDown) 0xA1 else 0xA0

        val pkt = ByteArray(10)
        pkt[0] = 0x02
        pkt[1] = status.toByte()
        pkt[2] = (rawX and 0xFF).toByte()
        pkt[3] = ((rawX ushr 8) and 0xFF).toByte()
        pkt[4] = (rawY and 0xFF).toByte()
        pkt[5] = ((rawY ushr 8) and 0xFF).toByte()
        pkt[6] = (rawP and 0xFF).toByte()
        pkt[7] = ((rawP ushr 8) and 0xFF).toByte()
        pkt[8] = tiltX.toByte()
        pkt[9] = tiltY.toByte()

        val targetPipeline = if (_selectedSlot.value == TabletSlotId.MESA_2) pipeline2 else pipeline1
        targetPipeline.start()
        targetPipeline.feedPacketFromDiagnostic(pkt, pkt.size)
    }

    fun applyFourCornerCalibration(minX: Int, maxX: Int, minY: Int, maxY: Int) {
        val profile = profileRepo.getProfileById(_tabletConfig.value.profileId)
        val left = (minX.toFloat() / profile.maxX).coerceIn(0f, 0.45f)
        val top = (minY.toFloat() / profile.maxY).coerceIn(0f, 0.45f)
        val right = (maxX.toFloat() / profile.maxX).coerceIn(left + 0.1f, 1f)
        val bottom = (maxY.toFloat() / profile.maxY).coerceIn(top + 0.1f, 1f)
        updateTabletConfig {
            it.copy(activeArea = it.activeArea.copy(leftNorm = left, topNorm = top, widthNorm = (right - left).coerceIn(0.1f, 1f), heightNorm = (bottom - top).coerceIn(0.1f, 1f)))
        }
        _statusToast.value = "Calibração 5 pontos salva com precisão!"
    }

    fun resetTabletTab() = updateTabletConfig {
        it.copy(activeArea = com.example.driver.ActiveAreaRect(), screenArea = com.example.driver.ActiveAreaRect(), autoRotation = true, rotateTabletAxesWithScreen = false, manualRotationDeg = 0, invertX = false, invertY = false, lockAspectRatio = true)
    }

    fun resetFiltersTab() = updateTabletConfig { it.copy(filters = com.example.driver.FilterSettings()) }

    fun activateAutoDpi() {
        displayManager.refreshDisplays()
        val disp = displayManager.getDisplayOrDefault(_tabletConfig.value.targetDisplayId)
        updateTabletConfig {
            it.copy(dpiMode = com.example.driver.DpiNormalizationMode.AUTO, manualDpiX = disp.xdpi.toInt().coerceIn(72, 1200), manualDpiY = disp.ydpi.toInt().coerceIn(72, 1200))
        }
        _statusToast.value = "DPI Automática ativada (${disp.xdpi.toInt()} DPI)"
    }

    fun refreshUsbAndDisplays() {
        usbCoordinator.refreshConnectedDevices()
        displayManager.refreshDisplays()
        cursorOverlayManager.refreshOverlayPermission()
        otgPowerController.refreshTelemetry()
        viewModelScope.launch(Dispatchers.IO) { runCatching { hubManager.loadLaunchableApps() } }
    }

    fun requestUsbPermission(deviceKey: String) {
        runCatching { usbCoordinator.requestPermissionByKey(deviceKey, _selectedSlot.value) }
    }

    fun assignHubDevice(slotId: HubSlotId, deviceKey: String?, deviceName: String) =
        hubManager.assignPhysicalDevice(slotId, deviceKey, deviceName)

    fun assignHubCombinedDevices(slotId: HubSlotId, primaryKey: String?, primaryName: String, secondaryKey: String?, secondaryName: String?) =
        hubManager.assignCombinedDevices(slotId, primaryKey, primaryName, secondaryKey, secondaryName)

    fun assignHubTargetApp(slotId: HubSlotId, appEntry: InstalledAppEntry?) =
        hubManager.assignTargetApp(slotId, appEntry)

    fun importCustomCursor(context: Context, slotId: HubSlotId, uri: Uri) {
        viewModelScope.launch {
            val fileName = resolveFileName(context, uri)
            val result = withContext(Dispatchers.IO) {
                runCatching { CursorDecoder.decodeFromUriWithBytes(context, uri, fileName) }.getOrNull()
            }
            if (result != null) {
                val (decoded, rawBytes) = result
                hubManager.assignCustomCursor(slotId, decoded, rawBytes)
                if (engineState.value.isActive) {
                    withContext(Dispatchers.IO) {
                        if (cursorSnapshot.value.mode == CursorRenderMode.NATIVE) {
                            val ok = engineClient.sendCustomPointerIcon(decoded.bitmap, decoded.hotspotX, decoded.hotspotY)
                            cursorOverlayManager.setNativeHookApplied(ok)
                        } else {
                            engineClient.hideNativePointer(true)
                        }
                    }
                }
                _statusToast.value = "Cursor ${decoded.sourceFormat} aplicado em ${slotId.label}"
            } else {
                _errorPopup.value = AppErrorReport("CursorDecodeException", "Não foi possível decodificar '$fileName'. Selecione .cur, .ani ou .png válido.")
            }
        }
    }

    fun clearCustomCursor(slotId: HubSlotId) = hubManager.assignCustomCursor(slotId, null, null)
    fun updateSlotCursorHotspot(slotId: HubSlotId, hotspotX: Float, hotspotY: Float) =
        hubManager.updateSlotCursorHotspot(slotId, hotspotX, hotspotY)
    fun setCursorRenderMode(mode: CursorRenderMode) = cursorOverlayManager.setRenderMode(mode)
    fun setCursorScale(scale: Float) = cursorOverlayManager.setCursorScale(scale)
    fun refreshOverlayPermission() = cursorOverlayManager.refreshOverlayPermission()

    fun grantOverlayViaAdb() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { engineClient.grantOverlayPermissionViaAdb() }
            cursorOverlayManager.refreshOverlayPermission()
        }
    }

    fun clearToast() { _statusToast.value = null }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) return c.getString(idx)
        }
        return uri.lastPathSegment ?: "cursor.png"
    }

    private fun applyPipelineConfig(cfg: TabletConfig, rotDeg: Int) {
        val profile = profileRepo.getProfileById(cfg.profileId)
        val parser = profileRepo.createParserFor(profile)
        val disp = displayManager.getDisplayOrDefault(cfg.targetDisplayId)
        val effectiveRot = if (disp.rotationDeg != 0 || rotDeg == 0) disp.rotationDeg else rotDeg
        val effectiveDisp = disp.copy(rotationDeg = effectiveRot)
        usbCoordinator.updateMouseDisplayBounds(effectiveDisp.widthPx.toFloat(), effectiveDisp.heightPx.toFloat())
        if (cfg.slotId != TabletSlotId.MESA_2) cursorOverlayManager.syncTabletMatrixConfig(cfg, profile, effectiveDisp)
        val pipeline = if (cfg.slotId == TabletSlotId.MESA_2) pipeline2 else pipeline1
        pipeline.updateConfiguration(cfg, profile, parser, effectiveDisp.widthPx.toFloat(), effectiveDisp.heightPx.toFloat(), effectiveRot, effectiveDisp.xdpi, effectiveDisp.ydpi)
    }

    override fun onCleared() {
        app.onDisplayMetricsChanged = null
        super.onCleared()
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = KodaViewModel(application) as T
            }
    }
}
