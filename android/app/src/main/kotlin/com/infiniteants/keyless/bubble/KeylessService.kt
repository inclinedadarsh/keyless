package com.infiniteants.keyless.bubble

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.InputMethod
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.EditorInfo
import androidx.annotation.RequiresApi
import com.infiniteants.keyless.MainActivity
import com.infiniteants.keyless.data.Bus
import com.infiniteants.keyless.data.History
import com.infiniteants.keyless.data.Settings
import com.infiniteants.keyless.speech.Corrections
import com.infiniteants.keyless.speech.Recorder
import com.infiniteants.keyless.speech.Speech
import java.util.concurrent.Executors

/**
 * Watches for the keyboard, shows the bubble above it, and runs a dictation from tap to text.
 *
 * It is an accessibility service because that is what lets an app see other apps' keyboard, draw over them, and type
 * into them. It looks only at the keyboard's window, at the kind of field being typed in, and at edits to the text it
 * just typed.
 */
class KeylessService : AccessibilityService(), Bubble.Listener {
    private enum class State { IDLE, LISTENING, WORKING, NOTICE }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var bubble: Bubble
    private lateinit var handle: Handle
    private lateinit var inserter: Inserter
    private lateinit var learner: Learner
    private var state = State.IDLE

    /** In the middle of a dictation, which an update would cut off. */
    val busy get() = state == State.LISTENING || state == State.WORKING

    /** The field being typed in, on Android 13+; null when there is none or it isn't known. */
    private var editor: EditorInfo? = null

    private var recorder: Recorder? = null
    private var take: Speech.Take? = null
    private var startedAt = 0L
    private var startedIn: String? = null
    private var silenced = false
    private var held = false
    private val seeing = Executors.newSingleThreadExecutor()
    private var box: AccessibilityNodeInfo? = null
    private var loudest = 0f

    private val look = Runnable { look(ended = false) }
    private val lookAtEnd = Runnable { look(ended = true) }
    private val lookForBox = Runnable { findBox() }
    private var movingSince = 0L
    private val keyboardHeights = HashMap<Pair<String?, Int>, Int>()
    private val tick = object : Runnable {
        override fun run() {
            if (state != State.LISTENING) return
            val s = (SystemClock.elapsedRealtime() - startedAt) / 1000
            bubble.setTime(s.toInt(), MAX_SECONDS - s <= 30)
            if (s >= MAX_SECONDS) onDone() else main.postDelayed(this, 250)
        }
    }
    private val changed: (String, Any?) -> Unit = { what, _ -> if (what == "settings" && state == State.IDLE) lookSoon() }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            // Nobody can see a recording go on behind a dark screen.
            if (i.action == Intent.ACTION_SCREEN_OFF && state == State.LISTENING) onDone()
            lookSoon()
        }
    }

    override fun onServiceConnected() {
        bubble = Bubble(this, this)
        handle = Handle(this, { if (state == State.LISTENING) onDone() else startAnywhere(held = false) }, { startAnywhere(held = true) }, { quick -> if (quick) held = false else onDone() })
        inserter = Inserter(this)
        learner = Learner(::hearEdits)
        running = this
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        Bus.add(changed)
        Bus.send("service")
        lookSoon()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        close()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        close()
        super.onDestroy()
    }

    private fun close() {
        if (running !== this) return
        running = null
        abandon()
        main.removeCallbacksAndMessages(null)
        bubble.close()
        handle.close()
        seeing.shutdown()
        inserter.close()
        learner.close()
        Bus.remove(changed)
        unregisterReceiver(screen)
        Bus.send("service")
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return lookSoon()
        if (!learner.watching || event.isPassword) return
        val field = event.source ?: return
        learner.saw(field, if (field.isShowingHintText) "" else event.text.joinToString(""))
    }

    private fun hearEdits(on: Boolean) {
        val edits = AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        serviceInfo = serviceInfo?.apply { eventTypes = if (on) eventTypes or edits else eventTypes and edits.inv() } ?: return
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (running === this) {
            bubble.reposition()
            handle.reposition()
            lookSoon()
        }
    }

    // ---- When to show ----

    /** Looks now-ish, and again once the keyboard's slide has ended. */
    private fun lookSoon() {
        if (!main.hasCallbacks(look)) main.postDelayed(look, 60)
        val now = SystemClock.uptimeMillis()
        if (!main.hasCallbacks(lookAtEnd)) movingSince = now
        main.removeCallbacks(lookAtEnd)
        main.postAtTime(lookAtEnd, minOf(now + 350, movingSince + 1000))
        main.removeCallbacks(lookForBox)
        main.postDelayed(lookForBox, 1500)
    }

    private fun look(ended: Boolean) {
        if (running !== this) return
        val topNow = keyboardTop()
        if (learner.watching && (topNow == null || !mayType())) learner.finish()
        val top = topNow?.let { finalTop(it, ended) }
        val seen = unlocked()
        if (ended) findBox()
        showHandle(topNow == null && seen)
        val show = top != null && Settings.enabled && seen && mayType()
        if (state == State.IDLE && !show) {
            if (seen) bubble.hide() else bubble.close()
        }
        if (topNow == null || top != null) bubble.keyboardTop = top
        if (state != State.IDLE || !show) return
        if (!bubble.showing) Speech.warm()
        bubble.idle()
    }

    private fun showHandle(free: Boolean = keyboardTop() == null && unlocked()) = handle.show(free && Settings.enabled && box != null)

    private fun findBox() {
        if (running !== this || busy) return
        if (!Settings.enabled || !unlocked() || keyboardTop() != null) return
        val root = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive }?.root
        seeing.execute {
            val found = try { root?.let(::textBoxIn) } catch (e: Exception) { null }
            main.post {
                if (running !== this || busy) return@post
                box = found
                showHandle()
            }
        }
    }

    private fun textBoxIn(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val left = ArrayDeque(listOf(root))
        var seen = 0
        while (left.isNotEmpty() && seen++ < MAX_NODES) {
            val n = left.removeFirst()
            if (!n.isVisibleToUser) continue
            if (n.isEditable && !n.isPassword && Fields.takesProse(n.inputType)) return n
            for (i in 0 until n.childCount) n.getChild(i)?.let(left::add)
        }
        return null
    }

    private fun unlocked() =
        getSystemService(PowerManager::class.java).isInteractive && !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun finalTop(top: Int, ended: Boolean): Int? {
        val screen = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.height()
        val place = appInFront() to screen
        if (ended) keyboardHeights[place] = screen - top
        return keyboardHeights[place]?.let { screen - it } ?: bubble.keyboardTop.takeIf { bubble.showing }
    }

    /** The top edge of an open on-screen keyboard. */
    private fun keyboardTop(): Int? {
        val region = Region()
        val r = Rect()
        for (w in windows) {
            if (w.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue
            w.getRegionInScreen(region)
            if (!region.getBounds(r) || r.isEmpty) w.getBoundsInScreen(r)
            // The strip some keyboards leave while a real keyboard is attached is not a keyboard.
            if (r.height() >= MIN_KEYBOARD_DP * resources.displayMetrics.density) return r.top
        }
        return null
    }

    /** Whether the field takes prose: no passwords, numbers, phone numbers or dates. */
    private fun mayType(): Boolean {
        if (Build.VERSION.SDK_INT >= 33) editor?.let { return Fields.takesProse(it.inputType) }
        val n = findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return true
        return !n.isPassword && Fields.takesProse(n.inputType)
    }

    @RequiresApi(33)
    override fun onCreateInputMethod(): InputMethod = Editors(this)

    @RequiresApi(33)
    private class Editors(private val s: KeylessService) : InputMethod(s) {
        override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
            s.editor = attribute
            s.lookSoon()
        }

        override fun onFinishInput() {
            s.editor = null
            s.lookSoon()
        }
    }

    private fun inTextBox(): Boolean =
        keyboardTop() != null || findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.isEditable == true || (editor?.inputType ?: 0) != 0

    /** The app in front, for the history and to notice that the person went elsewhere. */
    private fun appInFront(): String? =
        (if (Build.VERSION.SDK_INT >= 33) editor?.packageName else null)
            ?: findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.packageName?.toString()

    private fun nameOf(pkg: String?): String = try {
        packageManager.run { getApplicationLabel(getApplicationInfo(pkg!!, 0)).toString() }
    } catch (_: Exception) {
        ""
    }

    // ---- A dictation ----

    override fun onStart(held: Boolean): Boolean {
        if (state == State.NOTICE) settle()
        if (state != State.IDLE) return false
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            notice("Keyless needs the microphone", "Allow") { openApp() }
            return false
        }
        this.held = held
        learner.finish()
        val fixes = Settings.fixes
        val active = Corrections.active(fixes)
        val t = Speech.Take(
            (Settings.words + fixes.filter { it.isLikely }.map { it.meant }).distinct(),
            onPreview = { if (state == State.LISTENING) bubble.setPreview(Corrections.apply(it, active)) },
            onPause = { if (!this.held) onDone() },
        )
        val r = Recorder(
            this,
            onAudio = { Speech.feed(t, it) },
            onLevel = {
                loudest = maxOf(loudest, it)
                bubble.setLevel(it)
            },
            onSilenced = {
                silenced = it
                if (state == State.LISTENING) bubble.setPreview(if (it) "Another app is using the microphone" else "")
            },
            onError = { if (take === t) onDone() },
        )
        silenced = false
        loudest = 0f
        if (!r.start()) {
            notice("The microphone is not available")
            return false
        }
        Speech.begin(t)
        take = t
        recorder = r
        startedAt = SystemClock.elapsedRealtime()
        startedIn = appInFront()
        state = State.LISTENING
        bubble.listening()
        main.post(tick)
        return true
    }

    private fun startAnywhere(held: Boolean): Boolean {
        if (busy || !unlocked()) return false
        if (mayType()) return onStart(held)
        notice("Keyless stays away from this field")
        return false
    }

    override fun onCancel() {
        if (state != State.LISTENING) return
        abandon()
        settle()
    }

    private fun abandon() {
        recorder?.stop()
        recorder = null
        take?.let { Speech.cancel(it) }
        take = null
    }

    override fun onDone() {
        if (state != State.LISTENING) return
        val t = take ?: return
        state = State.WORKING
        bubble.working()
        recorder?.stop()
        recorder = null
        take = null
        Speech.end(t) { r ->
            if (running !== this) return@end
            if (r == null) return@end notice("Something went wrong. Try again.")
            val said = r.clean(Settings.removeFillers)
            val text = Corrections.apply(said, Corrections.active(Settings.fixes))
            if (text.isEmpty()) {
                return@end notice(if (silenced) "Another app was using the microphone" else if (loudest == 0f) "The microphone was silent" else "Didn't catch that")
            }
            val now = appInFront()
            if (Settings.keepHistory) History.add(text, nameOf(startedIn ?: now), r.lang, r.seconds)
            val moved = startedIn != null && now != null && now != startedIn
            bubble.setPreview("")
            if (!moved && !inTextBox() && enterBox()) {
                main.postDelayed({ if (running === this) write(text, r, moved = false) }, FOCUS_MS)
            } else {
                write(text, r, moved)
            }
        }
    }

    private fun enterBox(): Boolean {
        val b = box?.takeIf { it.refresh() && it.isVisibleToUser } ?: return false
        return b.performAction(AccessibilityNodeInfo.ACTION_FOCUS) || b.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun write(text: String, r: Speech.Result, moved: Boolean) {
        if (moved || !mayType() || !inTextBox()) {
            inserter.copy(text)
            return notice("Copied, paste it where you like")
        }
        learner.expect(r.heard(Settings.removeFillers))
        inserter.insert(text, r.lang, editor) { typed ->
            if (running !== this) return@insert
            if (typed != null) {
                learner.typed(typed)
                bubble.typed()
                settle()
            } else {
                learner.finish()
                inserter.copy(text)
                notice("Copied, long-press to paste")
            }
        }
    }

    private fun settle() {
        state = State.IDLE
        bubble.settle()
        look(ended = false)
    }

    private fun notice(text: String, action: String? = null, run: () -> Unit = {}) {
        state = State.NOTICE
        val shownAt = SystemClock.elapsedRealtime()
        noticeAt = shownAt
        bubble.notice(text, action) {
            settle()
            run()
        }
        main.postDelayed({ if (state == State.NOTICE && noticeAt == shownAt) settle() }, if (action == null) 2600 else 6000)
    }

    private var noticeAt = 0L

    private fun openApp() {
        try {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w("Keyless", "cannot open the app", e)
        }
    }

    companion object {
        private const val MAX_SECONDS = 10 * 60L
        private const val MIN_KEYBOARD_DP = 100
        private const val MAX_NODES = 1500
        private const val FOCUS_MS = 300L

        var running: KeylessService? = null
            private set
    }
}
