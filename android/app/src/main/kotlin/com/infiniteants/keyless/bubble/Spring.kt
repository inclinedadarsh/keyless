package com.infiniteants.keyless.bubble

import android.view.Choreographer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp

class Spring(private val rest: Float, private val onMove: (Float) -> Unit) : Choreographer.FrameCallback {
    private var value = 0f
    private var target = 0f
    private var speed = 0f
    private var running = false
    private var last = 0L

    fun to(v: Float, from: Float = value) {
        target = v
        if (running) return
        value = from
        running = true
        last = 0
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun jump(v: Float) {
        stop()
        value = v
        target = v
        onMove(v)
    }

    fun stop() {
        Choreographer.getInstance().removeFrameCallback(this)
        running = false
        speed = 0f
    }

    override fun doFrame(now: Long) {
        val seconds = if (last == 0L) FIRST_FRAME else minOf((now - last) / 1e9f, LONGEST_FRAME)
        last = now
        val distance = value - target
        val pull = speed + STIFFNESS * distance
        val left = exp(-STIFFNESS * seconds)
        value = target + (distance + pull * seconds) * left
        speed = (speed - STIFFNESS * pull * seconds) * left
        if (abs(value - target) < rest && abs(speed) < rest * STIFFNESS) return jump(target)
        Choreographer.getInstance().postFrameCallback(this)
        onMove(value)
    }

    companion object {
        private const val RESPONSE = .3f
        private const val STIFFNESS = (2 * PI).toFloat() / RESPONSE
        private const val FIRST_FRAME = 1 / 120f
        private const val LONGEST_FRAME = 1 / 30f
    }
}
