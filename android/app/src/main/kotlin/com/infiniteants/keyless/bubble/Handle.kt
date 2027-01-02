package com.infiniteants.keyless.bubble

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.infiniteants.keyless.data.Settings
import kotlin.math.abs
import kotlin.math.roundToInt

@SuppressLint("ClickableViewAccessibility")
class Handle(
    private val service: AccessibilityService,
    private val onTap: () -> Unit,
    private val onHold: () -> Boolean,
    private val onLetGo: (quick: Boolean) -> Unit,
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var attached = false
    private var touching = false
    private var holding = false
    private var dragging = false
    private var pulled = false
    private var wanted = false
    private var downX = 0f
    private var downY = 0f
    private var startY = 0
    private val hold = Runnable { if (touching) holding = onHold() }

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).roundToInt()

    private val bar = GradientDrawable().apply {
        setColor(GREY)
    }

    private val view = View(service).apply {
        contentDescription = "Dictate"
        setOnClickListener { onTap() }
        setOnTouchListener { _, e -> touch(e) }
        addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> v.systemGestureExclusionRects = listOf(Rect(0, 0, v.width, v.height)) }
    }

    private val params = WindowManager.LayoutParams(
        dp(WIDTH), dp(HEIGHT), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
    ).apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "Keyless handle"
        setFitInsetsTypes(0)
    }

    fun show(on: Boolean) {
        wanted = on
        if (on == attached || touching) return
        if (!on) return detach()
        place()
        try {
            wm.addView(view, params)
            attached = true
        } catch (e: Exception) {
            Log.e("Keyless", "cannot show the handle", e)
        }
    }

    fun reposition() {
        if (!attached || touching) return
        place()
        wm.updateViewLayout(view, params)
    }

    private fun place() {
        side(Settings.handleOnRight)
        params.y = onScreen(Settings.handleLift * service.resources.displayMetrics.density)
    }

    private fun side(right: Boolean) {
        params.gravity = Gravity.BOTTOM or if (right) Gravity.RIGHT else Gravity.LEFT
        val round = dp(BAR).toFloat()
        bar.cornerRadii = if (right) floatArrayOf(round, round, 0f, 0f, 0f, 0f, round, round) else floatArrayOf(0f, 0f, round, round, round, round, 0f, 0f)
        val free = dp(WIDTH - BAR)
        view.background = InsetDrawable(bar, if (right) free else 0, dp(12), if (right) 0 else free, dp(12))
    }

    private fun onScreen(y: Float): Int {
        val lowest = dp(24)
        return y.roundToInt().coerceIn(lowest, maxOf(lowest, wm.currentWindowMetrics.bounds.height() - dp(HEIGHT + 40)))
    }

    private fun drag(e: MotionEvent) {
        side(onRight(e))
        params.y = onScreen(startY - (e.rawY - downY))
        wm.updateViewLayout(view, params)
    }

    private fun onRight(e: MotionEvent) = e.rawX > wm.currentWindowMetrics.bounds.width() / 2

    private fun drop() {
        Settings.handleOnRight = params.gravity and Gravity.RIGHT == Gravity.RIGHT
        Settings.handleLift = params.y / service.resources.displayMetrics.density
    }

    fun close() {
        wanted = false
        release()
        detach()
    }

    private fun detach() {
        if (!attached) return
        attached = false
        try { wm.removeViewImmediate(view) } catch (e: IllegalArgumentException) { Log.w("Keyless", "handle was gone", e) }
    }

    private fun release() {
        view.removeCallbacks(hold)
        touching = false
        holding = false
        dragging = false
        pulled = false
        bar.setColor(GREY)
    }

    private fun touch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
                bar.setColor(Bubble.ACCENT)
                downX = e.rawX
                downY = e.rawY
                view.postDelayed(hold, HOLD_MS)
            }
            MotionEvent.ACTION_MOVE -> {
                val right = params.gravity and Gravity.RIGHT == Gravity.RIGHT
                val inward = if (right) downX - e.rawX else e.rawX - downX
                val along = abs(e.rawY - downY)
                if (!holding && !dragging && !pulled && inward > dp(MOVED) && inward > along) {
                    pulled = true
                    view.removeCallbacks(hold)
                    holding = onHold()
                } else if (!holding && !dragging && !pulled && along > dp(MOVED)) {
                    dragging = true
                    view.removeCallbacks(hold)
                    downY = e.rawY
                    startY = params.y
                }
                if (dragging) drag(e)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val held = holding
                val dragged = dragging
                val quick = pulled && e.eventTime - e.downTime < QUICK_MS
                val tapped = !held && !dragged && !pulled && e.actionMasked == MotionEvent.ACTION_UP && e.eventTime - e.downTime < HOLD_MS
                Log.i("Keyless", "handle: ${e.eventTime - e.downTime} ms, held $held, pulled $pulled, tapped $tapped, dragged $dragged, taken away ${e.actionMasked == MotionEvent.ACTION_CANCEL}")
                release()
                if (dragged) drop() else if (held) onLetGo(quick) else if (tapped) onTap()
                if (!wanted) detach()
            }
        }
        return true
    }

    companion object {
        private const val GREY = 0xFF8A8A8A.toInt()
        private const val HOLD_MS = 350L
        private const val QUICK_MS = 600L
        private const val MOVED = 20
        private const val WIDTH = 48
        private const val HEIGHT = 104
        private const val BAR = 8
    }
}
