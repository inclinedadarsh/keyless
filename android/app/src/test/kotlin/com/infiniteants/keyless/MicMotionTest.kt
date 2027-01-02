package com.infiniteants.keyless

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.app.Application
import android.graphics.Rect
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import com.infiniteants.keyless.bubble.KeylessService
import com.infiniteants.keyless.data.History
import com.infiniteants.keyless.data.Settings
import com.infiniteants.keyless.speech.Packs
import com.infiniteants.keyless.speech.Speech
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h900dp", application = Application::class, shadows = [FakeEngine::class], instrumentedPackages = ["com.infiniteants.keyless.speech"])
class MicMotionTest {
    private lateinit var service: KeylessService

    @Before fun start() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME))
        FakeEngine.reset()
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        Settings.init(app)
        History.init(app)
        Packs.init(app)
        Speech.init(app)
        service = Robolectric.buildService(KeylessService::class.java).create().get()
        ReflectionHelpers.callInstanceMethod<Unit>(service, "onServiceConnected")
    }

    @After fun stop() = service.onDestroy()

    private class Frame(val alpha: Float, val scale: Float, val height: Int, val touchable: Boolean)

    private fun bubbles() = overlays(service).filter { (it.layoutParams as WindowManager.LayoutParams).title == "Keyless" }

    private fun mic(): Frame? = bubbles().lastOrNull()?.let {
        val p = it.layoutParams as WindowManager.LayoutParams
        Frame(it.alpha, it.scaleX, p.y, p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0)
    }

    private fun keyboard(height: Int) {
        val shown = if (height == 0) emptyList() else listOf(
            AccessibilityWindowInfo.obtain().also {
                shadowOf(it).setType(AccessibilityWindowInfo.TYPE_INPUT_METHOD)
                val screen = service.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
                shadowOf(it).setBoundsInScreen(Rect(0, screen.height() - height, screen.width(), screen.height()))
            },
        )
        shadowOf(service as AccessibilityService).setWindows(shown)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "lookSoon")
    }

    private fun touch(action: Int) {
        val now = SystemClock.uptimeMillis()
        bubbles().last().dispatchTouchEvent(MotionEvent.obtain(now, now, action, 30f, 30f, 0))
    }

    private fun images(v: View): List<ImageView> = when (v) {
        is ImageView -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { images(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun micSize() = images(bubbles().last()).first { it.contentDescription == "Dictate" }.scaleX

    private fun frames(ms: Long) = List((ms / FRAME).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME))
        mic()
    }

    private fun biggestStep(values: List<Float>) = values.zipWithNext { a, b -> kotlin.math.abs(b - a) }.max()

    @Test fun theMicGrowsInWithTheKeyboard() {
        keyboard(300)
        val seen = frames(900).filterNotNull()
        assertTrue(seen.first().alpha < .3f)
        assertTrue(biggestStep(seen.map { it.alpha }) < .25f)
        assertEquals(1f, seen.last().alpha)
        assertEquals(1f, seen.last().scale)
    }

    private fun framesWithWindowEvents(ms: Long) = (1..ms / 48).flatMap {
        ReflectionHelpers.callInstanceMethod<Unit>(service, "lookSoon")
        frames(48)
    }

    @Test fun theMicKeepsUpWithAKeyboardOpenedAndClosedFast() {
        keyboard(300)
        val height = frames(900).last()!!.height
        repeat(5) {
            keyboard(0)
            framesWithWindowEvents(250)
            keyboard(300)
            val seen = framesWithWindowEvents(250)
            assertTrue("no mic", seen.last().let { it != null && it.alpha > .5f && it.height == height })
        }
        keyboard(0)
        assertEquals("the mic stayed", null, framesWithWindowEvents(700).last())
    }

    @Test fun theMicComesEvenWhileWindowsKeepChanging() {
        keyboard(300)
        assertTrue("no mic", framesWithWindowEvents(1500).last() != null)
    }

    @Test fun theMicStaysWhenTheAppChangesUnderAnOpenKeyboard() {
        openSlowly(360)
        service.onCreateInputMethod().onStartInput(EditorInfo().apply { packageName = "another app" }, false)
        assertTrue("the mic blinked", frames(900).all { it != null && it.alpha == 1f })
    }

    @Test fun theMicDoesNotFollowAKeyboardThatClosesWithItsApp() {
        val height = openSlowly(360).last()
        service.onCreateInputMethod().onStartInput(EditorInfo().apply { packageName = "launcher" }, false)
        val seen = listOf(300, 200, 100, 0).flatMap { keyboard(it); frames(80) } + frames(600)
        assertEquals("it moved", setOf(height), seen.filterNotNull().map { it.height }.toSet())
        assertEquals(null, seen.last())
    }

    private fun openSlowly(height: Int): List<Int> {
        keyboard(height / 3)
        val seen = frames(80).toMutableList()
        keyboard(height * 8 / 9)
        seen += frames(200)
        keyboard(height)
        seen += frames(900)
        return seen.filterNotNull().map { it.height }
    }

    @Test fun theMicAppearsWhereTheKeyboardWillEnd() {
        val first = openSlowly(360).toSet()
        assertEquals("it moved the first time", 1, first.size)
        keyboard(0)
        frames(600)
        assertEquals("it moved the second time", first, openSlowly(360).toSet())
    }

    @Test fun eachAppHasItsOwnKeyboardHeight() {
        for (repeat in 1..2) for ((app, height) in listOf("chat" to 360, "notes" to 450)) {
            service.onCreateInputMethod().onStartInput(EditorInfo().apply { packageName = app }, false)
            assertEquals("$app, time $repeat", 1, openSlowly(height).toSet().size)
            keyboard(0)
            frames(600)
        }
    }

    @Test fun theMicStillFindsAKeyboardOfAnotherHeight() {
        val usual = openSlowly(360).last()
        keyboard(0)
        frames(600)
        assertEquals(usual + 90, openSlowly(450).last())
    }

    @Test fun theMicShrinksAwayWhereItIs() {
        keyboard(300)
        val height = frames(900).last()!!.height
        keyboard(0)
        val seen = frames(600)
        val leaving = seen.filterNotNull().filter { it.alpha < 1f }
        assertTrue("it vanished", leaving.size >= 8)
        assertTrue(biggestStep(leaving.map { it.alpha }) < .25f)
        assertTrue("it moved", leaving.all { it.height == height })
        assertTrue("it blocks taps", leaving.none { it.touchable })
        assertEquals("the window stays behind", null, seen.last())
    }

    @Test fun aKeyboardThatComesRightBackKeepsTheMic() {
        keyboard(300)
        frames(900)
        keyboard(0)
        val left = frames(140).last()!!.alpha
        assertTrue("it was not leaving yet", left < 1f)
        keyboard(300)
        val seen = frames(600)
        assertTrue("it started again", seen.all { it != null })
        assertTrue(biggestStep(listOf(left) + seen.map { it!!.alpha }) < .25f)
        assertEquals(1f, seen.last()!!.alpha)
        assertTrue(seen.last()!!.touchable)
    }

    @Test fun theMicGlidesWhenTheKeyboardChangesHeight() {
        keyboard(200)
        val from = frames(900).last()!!.height
        keyboard(300)
        val seen = listOf(from) + frames(800).map { it!!.height }
        assertEquals(from + 100, seen.last())
        assertTrue(biggestStep(seen.map { it.toFloat() }) < 25)
        assertEquals("it must not overshoot", seen.sorted(), seen)
    }

    @Test fun aGlideThatIsCutShortEndsAtTheNewHeight() {
        keyboard(200)
        val low = frames(900).last()!!.height
        keyboard(300)
        val now = frames(480).last()!!.height
        assertTrue("it was not gliding", now in low + 1 until low + 100)
        keyboard(200 + now - low)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "look", ClassParameter.from(Boolean::class.java, true))
        assertEquals(now, frames(900).last()!!.height)
    }

    @Test fun aCancelledTouchLetsTheGlideFinish() {
        keyboard(200)
        val low = frames(900).last()!!.height
        keyboard(300)
        frames(480)
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_CANCEL)
        assertEquals(low + 100, frames(900).last()!!.height)
    }

    @Test fun aLeavingMicCannotBePressed() {
        keyboard(300)
        frames(900)
        keyboard(0)
        frames(140)
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_UP)
        assertEquals("a dictation started without a keyboard", null, frames(1200).last())
    }

    @Test fun aPressCutOffByTheScreenLeavesNoTrace() {
        keyboard(300)
        frames(900)
        touch(MotionEvent.ACTION_DOWN)
        frames(160)
        shadowOf(service.getSystemService(PowerManager::class.java)).turnScreenOn(false)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "lookSoon")
        assertEquals(null, frames(600).last())
        shadowOf(service.getSystemService(PowerManager::class.java)).turnScreenOn(true)
        keyboard(300)
        frames(900)
        assertEquals(1f, micSize())
    }

    @Test fun theMicIsGoneAtOnceWhenTheScreenTurnsOff() {
        keyboard(300)
        frames(900)
        shadowOf(service.getSystemService(PowerManager::class.java)).turnScreenOn(false)
        ReflectionHelpers.callInstanceMethod<Unit>(service, "lookSoon")
        assertEquals(null, frames(80).last())
    }

    @Test fun nothingGrowsOrTravelsWhenAnimationsAreOff() {
        ReflectionHelpers.callStaticMethod<Unit>(ValueAnimator::class.java, "setDurationScale", ClassParameter.from(Float::class.java, 0f))
        keyboard(200)
        assertTrue(frames(900).filterNotNull().all { it.scale == 1f })
        val from = mic()!!.height
        keyboard(300)
        assertEquals(setOf(from, from + 100), frames(600).map { it!!.height }.toSet())
    }

    private companion object {
        const val FRAME = 16L
    }
}
