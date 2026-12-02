package com.example.ui.gpu

import android.graphics.Color
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight 120Hz frame-accurate animation state manager for GPU Studio buttons,
 * sliding tab pills, toggle switches, ripples, and pulsing status indicators.
 */
class StudioAnimator {

    data class ButtonAnimState(
        var scale: Float = 1f,
        var pressGlow: Float = 0f,
        var rippleProgress: Float = 1f,
        var rippleOriginX: Float = 0.5f,
        var rippleOriginY: Float = 0.5f
    )

    private val buttonStates = HashMap<String, ButtonAnimState>(96)
    private val togglePositions = HashMap<String, Float>(32)

    var activeTabIndicatorIndex: Float = 0f
        private set
    var activeSubTabIndicatorIndex: Float = 0f
        private set
    var tabTransitionAlpha: Float = 1f
        private set
    var subTabTransitionAlpha: Float = 1f
        private set

    var timeSec: Float = 0f
        private set

    @Volatile var pressedRegionId: String? = null
    @Volatile var pressedNormX: Float = 0.5f
    @Volatile var pressedNormY: Float = 0.5f

    private var lastTabIdx = 0
    private var lastSubTabIdx = 0

    fun triggerRipple(regionId: String, nx: Float, ny: Float) {
        val st = buttonStates.getOrPut(regionId) { ButtonAnimState() }
        st.rippleProgress = 0f
        st.rippleOriginX = nx.coerceIn(0f, 1f)
        st.rippleOriginY = ny.coerceIn(0f, 1f)
        st.pressGlow = 1f
    }

    fun step(dtMs: Float, targetTabIdx: Int, targetSubTabIdx: Int) {
        val dt = (dtMs / 1000f).coerceIn(0.001f, 0.05f)
        timeSec += dt

        val fastRate = 1f - exp(-18f * dt)
        val medRate = 1f - exp(-13f * dt)

        if (targetTabIdx != lastTabIdx) {
            lastTabIdx = targetTabIdx
            tabTransitionAlpha = 0.35f
        }
        if (targetSubTabIdx != lastSubTabIdx) {
            lastSubTabIdx = targetSubTabIdx
            subTabTransitionAlpha = 0.45f
        }

        activeTabIndicatorIndex += (targetTabIdx - activeTabIndicatorIndex) * fastRate
        activeSubTabIndicatorIndex += (targetSubTabIdx - activeSubTabIndicatorIndex) * fastRate
        tabTransitionAlpha = (tabTransitionAlpha + dt * 4.5f).coerceAtMost(1f)
        subTabTransitionAlpha = (subTabTransitionAlpha + dt * 5.2f).coerceAtMost(1f)

        val currentPressed = pressedRegionId
        for ((id, st) in buttonStates) {
            val isPressed = (id == currentPressed)
            val targetScale = if (isPressed) 0.945f else 1f
            val targetGlow = if (isPressed) 1f else 0f
            st.scale += (targetScale - st.scale) * fastRate
            st.pressGlow += (targetGlow - st.pressGlow) * medRate
            if (st.rippleProgress < 1f) {
                st.rippleProgress = (st.rippleProgress + dt * 2.4f).coerceAtMost(1f)
            }
        }
    }

    fun getButtonState(id: String): ButtonAnimState {
        val st = buttonStates.getOrPut(id) { ButtonAnimState() }
        if (id == pressedRegionId && abs(st.scale - 1f) < 0.001f) {
            st.scale = 0.96f
            st.pressGlow = 0.85f
        }
        return st
    }

    fun animatedToggleProgress(id: String, checked: Boolean, dtMs: Float): Float {
        val dt = (dtMs / 1000f).coerceIn(0.001f, 0.05f)
        val rate = 1f - exp(-16f * dt)
        val target = if (checked) 1f else 0f
        val cur = togglePositions.getOrPut(id) { target }
        val next = cur + (target - cur) * rate
        togglePositions[id] = next
        return next.coerceIn(0f, 1f)
    }

    fun pulseFactor(speedHz: Float = 1.2f): Float {
        return 0.5f + 0.5f * sin(timeSec * speedHz * 6.2831855f)
    }

    companion object {
        fun lerpColor(from: Int, to: Int, t: Float): Int {
            val c = t.coerceIn(0f, 1f)
            val a = (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * c).toInt()
            val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * c).toInt()
            val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * c).toInt()
            val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * c).toInt()
            return Color.argb(a, r, g, b)
        }

        fun withAlpha(color: Int, alpha01: Float): Int {
            val a = (Color.alpha(color) * alpha01.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
            return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
        }
    }
}
