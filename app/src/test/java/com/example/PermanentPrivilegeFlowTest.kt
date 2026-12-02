package com.example

import com.example.driver.GenericHidDigitizerParser
import com.example.driver.HidDigitizerLayout
import com.example.driver.TabletConfig
import com.example.driver.TabletReport
import com.example.ui.gpu.KodaBootIntroRenderer
import com.example.ui.gpu.MesaSubTab
import com.example.ui.gpu.StudioModal
import com.example.ui.gpu.StudioOverlayMode
import com.example.ui.gpu.StudioTab
import com.example.ui.gpu.StudioUiStateSnapshot
import com.example.usb.MouseHidParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermanentPrivilegeFlowTest {

    @Test
    fun `generic hid universal driver upgrades dynamically to 16384 pressure levels and pen rotation`() {
        val parser = GenericHidDigitizerParser(
            HidDigitizerLayout(logicalMaxX = 65535, logicalMaxY = 65535, logicalMaxPressure = 8191)
        )
        val report = TabletReport()
        // 12-byte report: status 0x81 (hover+tip), X=32768, Y=16384, pressure=16383 (0x3FFF), tilt=(12,-8), rot=180 deg
        val pkt = byteArrayOf(
            0x02,
            0x81.toByte(),
            0x00, 0x80.toByte(),
            0x00, 0x40,
            0xFF.toByte(), 0x3F,
            12, (-8).toByte(),
            0xB4.toByte(), 0x00
        )
        assertTrue(parser.parse(pkt, pkt.size, report))
        assertTrue(report.isTipDown)
        assertEquals(16383, report.rawPressure)
        assertEquals(16383, report.maxPressure)
        assertEquals(12f, report.tiltXDeg, 0.01f)
        assertEquals(-8f, report.tiltYDeg, 0.01f)
        assertEquals(180f, report.penRotationDeg, 0.1f)
    }

    @Test
    fun `mouse hid parser scales velocity by configured mouse dpi and updates polling rate`() {
        val parser = MouseHidParser()
        val pkt = byteArrayOf(0x01, 10, 0, 0)
        // Base DPI = 800 -> 2400 DPI gives 3.0x scaling (10 * 3.0 = 30f)
        assertTrue(parser.parse(pkt, pkt.size, sensitivity = 1.0f, mouseDpi = 2400, nowNs = 10_000_000L))
        assertEquals(30f, parser.deltaX, 0.01f)
        assertTrue(parser.buttonLeft)

        // Next packet 2ms later -> 500 Hz polling rate
        assertTrue(parser.parse(pkt, pkt.size, sensitivity = 1.0f, mouseDpi = 2400, nowNs = 12_000_000L))
        assertEquals(500, parser.pollingRateHz)
    }

    @Test
    fun `gpu studio ui state snapshot and boot intro behave deterministically`() {
        val snap = StudioUiStateSnapshot()
        assertEquals(StudioTab.ENGINE, snap.activeTab)
        assertEquals(MesaSubTab.AREA, snap.mesaSubTab)
        assertEquals(StudioOverlayMode.NONE, snap.overlayMode)
        assertEquals(null, snap.modal)

        val modalSnap = snap.copy(activeTab = StudioTab.MESA, modal = StudioModal.ModelPicker)
        assertEquals(StudioTab.MESA, modalSnap.activeTab)
        assertTrue(modalSnap.modal is StudioModal.ModelPicker)

        var fakeNow = 1000L
        val intro = KodaBootIntroRenderer(durationMs = 3600L, clockMs = { fakeNow })
        assertTrue(intro.isActive())
        assertEquals(1, intro.currentStage())
        fakeNow = 3200L
        assertTrue(intro.isActive())
        assertEquals(2, intro.currentStage())
        fakeNow = 4700L
        assertFalse(intro.isActive())

        val introDismiss = KodaBootIntroRenderer(durationMs = 3600L, clockMs = { 0L })
        assertFalse(introDismiss.isDismissed)
        introDismiss.dismiss()
        assertTrue(introDismiss.isDismissed)
        assertFalse(introDismiss.isActive())

        val cfg = TabletConfig()
        assertTrue(cfg.autoRotation)
    }
}
