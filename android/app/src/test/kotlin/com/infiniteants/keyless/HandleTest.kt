package com.infiniteants.keyless

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.app.KeyguardManager
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.infiniteants.keyless.bubble.KeylessService
import com.infiniteants.keyless.data.History
import com.infiniteants.keyless.data.Settings
import com.infiniteants.keyless.speech.Packs
import com.infiniteants.keyless.speech.Speech
import java.io.File
import java.time.Duration
import kotlin.math.roundToInt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioRecord
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [FakeEngine::class], instrumentedPackages = ["com.infiniteants.keyless.speech"])
class HandleTest {
    private lateinit var service: KeylessService

    private object Microphone : ShadowAudioRecord.AudioRecordSource {
        override fun readInShortArray(audioData: ShortArray, offsetInShorts: Int, sizeInShorts: Int, isBlocking: Boolean): Int {
            if (!isBlocking) return 0
            Thread.sleep(10)
            audioData.fill((FakeEngine.voice("en") * 32768).roundToInt().toShort(), offsetInShorts, offsetInShorts + sizeInShorts)
            return sizeInShorts
        }
    }

    @Before fun start() {
        FakeEngine.reset()
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowAudioRecord.setSourceProvider { Microphone }
        Settings.init(app)
        History.init(app)
        Packs.init(app)
        Speech.init(app)
        Settings.set("languages", listOf("en"))
        service = Robolectric.buildService(KeylessService::class.java).create().get()
        ReflectionHelpers.callInstanceMethod<Unit>(service, "onServiceConnected")
        setBox(textBox())
    }

    @After fun stop() = service.onDestroy()

    private fun later(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun handle(): View? = overlays(service).firstOrNull { it.contentDescription == "Dictate" }

    private fun touch(view: View, action: Int, x: Float = 5f, y: Float = 50f, after: Long = 0) {
        val now = SystemClock.uptimeMillis()
        MotionEvent.obtain(now, now + after, action, x, y, 0).let { view.dispatchTouchEvent(it); it.recycle() }
    }

    private fun waitUntil(what: String, happens: () -> Boolean) {
        val end = System.nanoTime() + 30_000_000_000
        while (!happens()) {
            assertTrue("never happened: $what", System.nanoTime() < end)
            later(5)
            Thread.sleep(5)
        }
    }

    private fun written() = service.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()

    private fun liveWords() = overlays(service).flatMap { texts(it) }.any { it.text.startsWith("en") }

    private fun look() {
        ReflectionHelpers.callInstanceMethod<Unit>(service, "lookSoon")
        later(1000)
    }

    private var keyboard = false
    private var box: AccessibilityNodeInfo? = null

    private fun textBox(type: Int = InputType.TYPE_CLASS_TEXT) = AccessibilityNodeInfo.obtain().apply {
        isEditable = true
        isVisibleToUser = true
        inputType = type
    }

    private fun screen() {
        val root = AccessibilityNodeInfo.obtain().apply { isVisibleToUser = true }
        val row = AccessibilityNodeInfo.obtain().apply { isVisibleToUser = true }
        box?.let { shadowOf(row).addChild(it) }
        shadowOf(root).addChild(row)
        val app = AccessibilityWindowInfo.obtain().also {
            shadowOf(it).setType(AccessibilityWindowInfo.TYPE_APPLICATION)
            shadowOf(it).setActive(true)
            shadowOf(it).setRoot(root)
        }
        val keys = AccessibilityWindowInfo.obtain().also {
            shadowOf(it).setType(AccessibilityWindowInfo.TYPE_INPUT_METHOD)
            shadowOf(it).setBoundsInScreen(Rect(0, 400, 320, 800))
        }
        shadowOf(service as AccessibilityService).setWindows(if (keyboard) listOf(keys, app) else listOf(app))
        repeat(3) {
            look()
            Thread.sleep(50)
        }
        later(10)
    }

    private fun setKeyboard(open: Boolean) {
        keyboard = open
        screen()
    }

    private fun setBox(node: AccessibilityNodeInfo?) {
        box = node
        screen()
    }

    @Test fun thereIsNoHandleWithoutATextBox() {
        setBox(null)
        assertNull(handle())
        setBox(textBox())
        assertNotNull(handle())
    }

    @Test fun thereIsNoHandleForPasswordsNumbersAndHiddenBoxes() {
        for (type in listOf(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_CLASS_NUMBER)) {
            setBox(textBox(type))
            assertNull("type $type", handle())
        }
        setBox(textBox().apply { isVisibleToUser = false })
        assertNull(handle())
    }

    @Test fun pullingTheHandleInwardDictatesUntilTheFingerLifts() {
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN, x = 300f)
        touch(h, MotionEvent.ACTION_MOVE, x = 270f)
        assertTrue(service.busy)
        waitUntil("live words") { liveWords() }
        touch(h, MotionEvent.ACTION_MOVE, x = 200f, y = 200f)
        touch(h, MotionEvent.ACTION_UP, x = 200f, y = 200f, after = 2000)
        waitUntil("the end") { !service.busy }
    }

    @Test fun theBoxOnScreenIsEnteredBeforeTheWordsAreWritten() {
        val asked = mutableListOf<Int>()
        shadowOf(box!!).setOnPerformActionListener { action, _ -> asked.add(action) }
        shadowOf(box!!).setRefreshReturnValue(true)
        ReflectionHelpers.setField(service, "box", box)
        touch(handle()!!, MotionEvent.ACTION_DOWN)
        touch(handle()!!, MotionEvent.ACTION_UP)
        waitUntil("live words") { liveWords() }
        service.onDone()
        waitUntil("the end") { !service.busy }
        assertEquals(listOf(AccessibilityNodeInfo.ACTION_FOCUS), asked)
    }

    @Test fun aQuickPullGoesOnWithoutTheFinger() {
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN, x = 300f)
        touch(h, MotionEvent.ACTION_MOVE, x = 260f)
        touch(h, MotionEvent.ACTION_UP, x = 260f, after = 150)
        waitUntil("live words") { liveWords() }
        assertTrue(service.busy)
        service.onCancel()
    }

    @Test fun holdingTheHandleDictatesUntilTheFingerLifts() {
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN)
        later(400)
        assertTrue(service.busy)
        waitUntil("live words") { liveWords() }
        assertNull(written())
        touch(h, MotionEvent.ACTION_UP)
        waitUntil("the text") { written() != null }
        assertFalse(service.busy)
    }

    @Test fun aThumbThatRollsALittleStillDictates() {
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN, x = 15f)
        later(100)
        touch(h, MotionEvent.ACTION_MOVE, x = -5f)
        later(400)
        assertTrue(service.busy)
        touch(h, MotionEvent.ACTION_MOVE, x = -100f)
        assertTrue(service.busy)
        touch(h, MotionEvent.ACTION_UP)
        waitUntil("the end") { !service.busy }
    }

    @Test fun aTapOnTheHandleStartsATakeThatGoesOnWithoutTheFinger() {
        touch(handle()!!, MotionEvent.ACTION_DOWN)
        later(100)
        touch(handle()!!, MotionEvent.ACTION_UP)
        waitUntil("live words") { liveWords() }
        assertTrue(service.busy)
        service.onCancel()
    }

    private fun place() = (handle()!!.layoutParams as WindowManager.LayoutParams).let { Triple(it.gravity and Gravity.RIGHT == Gravity.RIGHT, it.x, it.y) }

    private fun slide(toX: Float, toY: Float) {
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN, x = 300f, y = 300f)
        for (i in 1..20) touch(h, MotionEvent.ACTION_MOVE, x = 300f, y = 300f + (toY - 300f) * i / 20)
        for (i in 1..20) touch(h, MotionEvent.ACTION_MOVE, x = 300f + (toX - 300f) * i / 20, y = toY)
        touch(h, MotionEvent.ACTION_UP, x = toX, y = toY)
    }

    @Test fun theHandleStaysWhereItIsPutDown() {
        val (right, x, y) = place()
        slide(toX = 300f, toY = 150f)
        val put = place()
        assertTrue("it went to ${put.third} from $y", put.third > y + 100)
        assertEquals(right to x, put.first to put.second)
        assertFalse(service.busy)
        setKeyboard(open = true)
        setKeyboard(open = false)
        assertEquals(put, place())
        service.onDestroy()
        service = Robolectric.buildService(KeylessService::class.java).create().get()
        ReflectionHelpers.callInstanceMethod<Unit>(service, "onServiceConnected")
        screen()
        assertEquals(put, place())
    }

    @Test fun theHandleGoesToTheNearerSide() {
        val x = place().second
        slide(toX = 20f, toY = 200f)
        assertEquals(false to x, place().first to place().second)
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN, x = 20f)
        for (i in 1..20) touch(h, MotionEvent.ACTION_MOVE, x = 20f, y = 50f + 5f * i)
        for (i in 1..20) touch(h, MotionEvent.ACTION_MOVE, x = 20f + 14f * i, y = 150f)
        touch(h, MotionEvent.ACTION_UP, x = 300f, y = 150f)
        assertEquals(true to x, place().first to place().second)
    }

    private fun assertOnTheEdge(right: Boolean) {
        val h = handle()!!
        val gap = Rect().also { h.background.getPadding(it) }
        assertEquals(right to 0, place().first to place().second)
        assertEquals("gap to the edge", 0, if (right) gap.right else gap.left)
    }

    @Test fun theHandleStaysOnTheEdgeWhileItMoves() {
        assertOnTheEdge(right = true)
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN, x = 300f, y = 300f)
        touch(h, MotionEvent.ACTION_MOVE, x = 290f, y = 250f)
        touch(h, MotionEvent.ACTION_MOVE, x = 220f, y = 200f)
        assertOnTheEdge(right = true)
        touch(h, MotionEvent.ACTION_MOVE, x = 30f, y = 200f)
        assertOnTheEdge(right = false)
        touch(h, MotionEvent.ACTION_UP, x = 30f, y = 200f)
        assertOnTheEdge(right = false)
    }

    @Test fun theHandleCannotLeaveTheScreen() {
        val height = service.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.height()
        slide(toX = 300f, toY = -5000f)
        assertTrue(place().third < height - 100)
        slide(toX = 300f, toY = 5000f)
        assertTrue(place().third > 0)
    }

    @Test fun aSecondTapEndsTheTake() {
        for (i in 1..2) {
            touch(handle()!!, MotionEvent.ACTION_DOWN)
            touch(handle()!!, MotionEvent.ACTION_UP)
            if (i == 1) waitUntil("live words") { liveWords() }
        }
        waitUntil("the text") { written() != null }
    }

    @Test fun theBackSwipeLeavesTheHandleAlone() {
        val h = handle()!!
        h.layout(0, 0, 20, 120)
        assertEquals(listOf(android.graphics.Rect(0, 0, 20, 120)), h.systemGestureExclusionRects)
    }

    @Test fun theHandleStandsOutOnLightAndDarkScreens() {
        val h = handle()!!
        val bar = ((h.background as InsetDrawable).drawable as GradientDrawable).color!!.defaultColor
        for (screen in listOf(Color.WHITE, 0xFFF2F2F2.toInt(), 0xFF1A1A1A.toInt(), Color.BLACK)) {
            fun mix(c: (Int) -> Int) = c(bar) / 255f * h.alpha + c(screen) / 255f * (1 - h.alpha)
            val seen = Color.luminance(Color.rgb(mix(Color::red), mix(Color::green), mix(Color::blue)))
            val behind = Color.luminance(screen)
            val contrast = (maxOf(seen, behind) + .05f) / (minOf(seen, behind) + .05f)
            assertTrue("contrast $contrast on ${Integer.toHexString(screen)}", contrast >= 3f)
        }
    }

    @Test fun theHandleMakesRoomForTheKeyboard() {
        setKeyboard(open = true)
        assertNull(handle())
        setKeyboard(open = false)
        assertNotNull(handle())
    }

    @Test fun theHandleStaysUnderAFingerThatHoldsIt() {
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN)
        later(400)
        setKeyboard(open = true)
        assertNotNull(handle())
        touch(h, MotionEvent.ACTION_UP)
        assertNull(handle())
    }

    @Test fun theHandleIsGoneOnTheLockScreen() {
        shadowOf(service.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
        look()
        assertNull(handle())
    }

    @Test fun theHandleIsGoneWhenKeylessIsSwitchedOff() {
        service.onDestroy()
        assertNull(handle())
    }

    @Test fun noAccessibilityButtonIsAskedFor() =
        assertFalse(File("src/main/res/xml/accessibility_service.xml").readText().contains("flagRequestAccessibilityButton"))
}
