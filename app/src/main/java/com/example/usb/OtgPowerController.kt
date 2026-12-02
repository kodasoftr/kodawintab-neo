package com.example.usb

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.example.koda.engine.KodaEngineClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OtgPowerRole(val label: String) {
    AUTO("Automático (Sistema)"),
    SIMULTANEOUS_PD("OTG + Carga Simultânea (PD)"),
    HOST_POWER("Fornecer Energia OTG (Host)"),
    SINK_CHARGE("Priorizar Carga Externa (Sink)")
}

data class OtgPowerStatus(
    val voltageMv: Int = 0,
    val currentMa: Int = 0,
    val powerWatts: Float = 0f,
    val batteryLevelPct: Int = 0,
    val temperatureC: Float = 0f,
    val isCharging: Boolean = false,
    val isUsbConnected: Boolean = false,
    val isAcConnected: Boolean = false,
    val role: OtgPowerRole = OtgPowerRole.AUTO,
    val shellPdApplied: Boolean = false,
    val summaryText: String = "Monitoramento USB OTG PD pronto"
)

/**
 * Monitors live battery/USB PD telemetry via Android BatteryManager and controls USB Type-C / OTG
 * simultaneous charging sysfs power roles through KodaShellServer when Privileged ADB Mode is active.
 */
class OtgPowerController(
    private val context: Context,
    private val engineClient: KodaEngineClient? = null
) {
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val _status = MutableStateFlow(OtgPowerStatus())
    val status: StateFlow<OtgPowerStatus> = _status.asStateFlow()

    @Volatile private var selectedRole: OtgPowerRole = OtgPowerRole.AUTO
    @Volatile private var lastShellPdApplied: Boolean = false

    fun refreshTelemetry(): OtgPowerStatus {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10f
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val statusCode = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val isCharging = statusCode == BatteryManager.BATTERY_STATUS_CHARGING ||
            statusCode == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0

        val rawMicroAmps = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        }.getOrDefault(0)
        // Android devices report BATTERY_PROPERTY_CURRENT_NOW either in µA (typical) or mA (some OEMs)
        val currentMa = if (kotlin.math.abs(rawMicroAmps) > 20_000) rawMicroAmps / 1000 else rawMicroAmps
        val watts = (voltageMv / 1000f) * (kotlin.math.abs(currentMa) / 1000f)

        val usbConn = (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0
        val acConn = (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0
        val pdLabel = buildString {
            append("${voltageMv}mV · ${currentMa}mA (${String.format("%.1f", watts)}W)")
            if (isCharging) append(" · Carregando")
            if (selectedRole == OtgPowerRole.SIMULTANEOUS_PD) {
                append(if (lastShellPdApplied) " · PD Sysfs Ativo" else " · PD Hub Ativo")
            }
        }

        val updated = OtgPowerStatus(
            voltageMv = voltageMv,
            currentMa = currentMa,
            powerWatts = watts,
            batteryLevelPct = pct,
            temperatureC = tempC,
            isCharging = isCharging,
            isUsbConnected = usbConn,
            isAcConnected = acConn,
            role = selectedRole,
            shellPdApplied = lastShellPdApplied,
            summaryText = pdLabel
        )
        _status.value = updated
        return updated
    }

    fun applyPowerRole(role: OtgPowerRole): Boolean {
        selectedRole = role
        val ok = engineClient?.setOtgPowerRole(role.name) == true
        lastShellPdApplied = ok && role != OtgPowerRole.AUTO
        refreshTelemetry()
        return ok
    }
}
