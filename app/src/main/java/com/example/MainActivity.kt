package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.MotionEvent
import android.view.PointerIcon
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.example.hub.HubSlotId
import com.example.service.KodaHubForegroundService
import com.example.ui.KodaViewModel
import com.example.ui.gpu.KodaStudioSurfaceView

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: KodaViewModel
    private lateinit var studioSurfaceView: KodaStudioSurfaceView
    private var terminateReceiver: BroadcastReceiver? = null
    private var pendingCursorSlot: HubSlotId = HubSlotId.TABLET_1

    private val cursorPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.importCustomCursor(this, pendingCursorSlot, uri)
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        KodaHubForegroundService.setUserTerminatedFlag(this, false)

        viewModel = ViewModelProvider(this, KodaViewModel.factory(application))[KodaViewModel::class.java]

        studioSurfaceView = KodaStudioSurfaceView(
            context = this,
            viewModel = viewModel,
            onPickCursorFile = { slot ->
                pendingCursorSlot = slot
                cursorPickerLauncher.launch(arrayOf("*/*"))
            }
        )
        setContentView(studioSurfaceView)

        val nullPointer = runCatching { PointerIcon.getSystemIcon(this, PointerIcon.TYPE_NULL) }.getOrNull()
        if (nullPointer != null) {
            studioSurfaceView.pointerIcon = nullPointer
        }

        terminateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == KodaHubForegroundService.ACTION_APP_TERMINATED) {
                    finishAndRemoveTask()
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            terminateReceiver,
            IntentFilter(KodaHubForegroundService.ACTION_APP_TERMINATED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        (application as? KodaWintabApp)?.usbCoordinator?.onNewUsbIntent(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!studioSurfaceView.handleBackPress()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        studioSurfaceView.onResume()
        viewModel.refreshOverlayPermission()
        viewModel.refreshUsbAndDisplays()
        viewModel.refreshBatteryOptimizationState()
        viewModel.refreshOtgTelemetry()
    }

    override fun onPause() {
        studioSurfaceView.onPause()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        (application as? KodaWintabApp)?.usbCoordinator?.onNewUsbIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val app = application as? KodaWintabApp ?: return
        app.displayManager.refreshDisplays()
        app.syncDisplayStateEverywhere(app.displayManager.getDisplayOrDefault(0))
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        forwardPointerToCursorOverlay(ev)
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        forwardPointerToCursorOverlay(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun forwardPointerToCursorOverlay(ev: MotionEvent) {
        if (ev.deviceId <= 0 || ev.device?.isVirtual == true) return
        val tool = if (ev.pointerCount > 0) ev.getToolType(0) else MotionEvent.TOOL_TYPE_UNKNOWN
        val isStylus = tool == MotionEvent.TOOL_TYPE_STYLUS ||
            tool == MotionEvent.TOOL_TYPE_ERASER ||
            (ev.source and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS
        val isMouse = tool == MotionEvent.TOOL_TYPE_MOUSE ||
            (ev.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
        if (isStylus || isMouse) {
            val app = application as? KodaWintabApp ?: return
            if (isStylus && app.usbCoordinator.hasActiveTabletSession()) return
            if (isMouse && app.usbCoordinator.hasActiveMouseSession()) return
            val rx = ev.rawX
            val ry = ev.rawY
            if (!rx.isFinite() || !ry.isFinite()) return
            val visible = ev.actionMasked != MotionEvent.ACTION_CANCEL
            app.cursorOverlayManager.updateCursorPosition(
                x = rx,
                y = ry,
                visible = visible,
                fromTablet = isStylus,
                channel = 1,
                directSource = true
            )
        }
    }

    override fun onDestroy() {
        terminateReceiver?.let { runCatching { unregisterReceiver(it) } }
        terminateReceiver = null
        super.onDestroy()
    }
}
