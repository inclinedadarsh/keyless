package com.infiniteants.keyless.bubble

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.hypot
import kotlin.math.roundToInt

@SuppressLint("ClickableViewAccessibility")
class Handle(private val service: AccessibilityService, private val onStart: (held: Boolean) -> Boolean, private val onDone: () -> Unit) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val slop = ViewConfiguration.get(service).scaledTouchSlop
    private var attached = false
    private var touching = false
    private var holding = false
    private var wanted = false
    private var downX = 0f
    private var downY = 0f
    private val hold = Runnable { if (touching) holding = onStart(true) }

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).roundToInt()

    private val view = View(service).apply {
        contentDescription = "Dictate"
        val bar = GradientDrawable().apply {
            setColor(Bubble.INK)
            cornerRadius = dp(3).toFloat()
            setStroke(dp(1), 0x80FFFFFF.toInt())
        }
        background = InsetDrawable(bar, dp(WIDTH - 7), dp(12), dp(2), dp(12))
        alpha = .6f
        setOnClickListener { onStart(false) }
        setOnTouchListener { _, e -> touch(e) }
    }

    private val params = WindowManager.LayoutParams(
        dp(WIDTH), dp(HEIGHT), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.BOTTOM or Gravity.RIGHT
        y = dp(ABOVE_BOTTOM)
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "Keyless handle"
        setFitInsetsTypes(0)
    }

    fun show(on: Boolean) {
        wanted = on
        if (on == attached || touching) return
        if (!on) return detach()
        try {
            wm.addView(view, params)
            attached = true
        } catch (e: Exception) {
            Log.e("Keyless", "cannot show the handle", e)
        }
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
    }

    private fun touch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
                downX = e.rawX
                downY = e.rawY
                view.postDelayed(hold, HOLD_MS)
            }
            MotionEvent.ACTION_MOVE -> if (!holding && hypot(e.rawX - downX, e.rawY - downY) > slop) view.removeCallbacks(hold)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val held = holding
                release()
                if (held) onDone()
                if (!wanted) detach()
            }
        }
        return true
    }

    companion object {
        private const val HOLD_MS = 350L
        private const val WIDTH = 20
        private const val HEIGHT = 120
        private const val ABOVE_BOTTOM = 96
    }
}
