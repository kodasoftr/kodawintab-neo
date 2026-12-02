package com.example

import com.example.display.TargetDisplayInfo
import com.example.driver.HidDescriptorDecoder
import com.example.driver.KeyBindingCatalog
import com.example.driver.PressureLevelPreset
import com.example.hub.HubSlotId
import com.example.koda.engine.AdbTransportMode
import com.example.koda.engine.DualEngineMode
import com.example.koda.engine.KodaEngineClient
import com.example.koda.engine.KodaEngineProtocol
import com.example.nativebridge.KodaNativeBridge
import com.example.usb.OtgPowerRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleRobolectricTest {

    @Test
    fun `koda engine protocol defines unix domain socket and extended commands`() {
        assertEquals("koda_engine", KodaEngineProtocol.UNIX_SOCKET_NAME)
        assertEquals(47291, KodaEngineProtocol.SERVER_PORT)
        assertEquals(0x0F.toByte(), KodaEngineProtocol.CMD_SET_OTG_POWER_ROLE)
        assertEquals(0x10.toByte(), KodaEngineProtocol.CMD_FORCE_DISPLAY_MODE)
        assertEquals(0x11.toByte(), KodaEngineProtocol.CMD_SET_DESKTOP_MODE)
        assertEquals(0x12.toByte(), KodaEngineProtocol.CMD_GRANT_USBFS_ACCESS)
        assertEquals(0x13.toByte(), KodaEngineProtocol.CMD_DISPATCH_UINPUT)
    }

    @Test
    fun `pressure level presets cover 2048 up to 16384 pro levels`() {
        assertEquals(2047, PressureLevelPreset.LEVEL_2048.maxRaw)
        assertEquals(4095, PressureLevelPreset.LEVEL_4096.maxRaw)
        assertEquals(8191, PressureLevelPreset.LEVEL_8192.maxRaw)
        assertEquals(16383, PressureLevelPreset.LEVEL_16384.maxRaw)
        assertEquals(16384, PressureLevelPreset.LEVEL_16384.levels)
    }

    @Test
    fun `otg power roles dual modes and hub channels are consistent`() {
        assertTrue(OtgPowerRole.SIMULTANEOUS_PD in OtgPowerRole.entries)
        assertTrue(DualEngineMode.OWN_ENGINE in DualEngineMode.entries)
        assertTrue(DualEngineMode.PRIVILEGED_ADB in DualEngineMode.entries)
        assertEquals(1, HubSlotId.MOUSE_1.cursorChannel())
        assertEquals(1, HubSlotId.TABLET_1.cursorChannel())
        assertEquals(2, HubSlotId.MOUSE_2.cursorChannel())
        assertEquals(2, HubSlotId.TABLET_2.cursorChannel())
    }

    @Test
    fun `target display info tracks refresh rate fps and frame time sync fields`() {
        val info = TargetDisplayInfo(
            displayId = 2,
            name = "Kamvas 16 Gen 3",
            widthPx = 2560,
            heightPx = 1440,
            rotationDeg = 0,
            modeLabel = "Modo PC / Monitor Externo",
            refreshRateHz = 120f,
            supportedRefreshRates = listOf(60f, 120f),
            fps = 119.5f,
            frameTimeMs = 8.37f
        )
        assertEquals(120f, info.refreshRateHz, 0.01f)
        assertEquals(119.5f, info.fps, 0.01f)
        assertEquals(8.37f, info.frameTimeMs, 0.01f)
    }

    @Test
    fun `hid descriptor decoder and native rust daemon commands behave as expected`() {
        val desc = byteArrayOf(
            0x05, 0x0D, // Digitizer
            0x09, 0x3D, // X Tilt
            0x09, 0x3E, // Y Tilt
            0x09, 0x41  // Twist / Pen Rotation
        )
        val layout = HidDescriptorDecoder.decode(desc)
        assertTrue(layout.hasDigitizerUsagePage)
        assertTrue(layout.supportsTilt)
        assertTrue(layout.supportsRotation)

        val rustDaemonCmd = KodaEngineClient.buildNativeRustDaemonCommand(
            transportMode = AdbTransportMode.USB
        )
        assertTrue(rustDaemonCmd.contains("/data/local/tmp/koda_daemon"))
        assertTrue(rustDaemonCmd.contains("--uds koda_engine"))
        assertTrue(KeyBindingCatalog.quickPresets.isNotEmpty())
        assertTrue(KodaNativeBridge.engineVersionString.contains("Koda"))
    }
}
