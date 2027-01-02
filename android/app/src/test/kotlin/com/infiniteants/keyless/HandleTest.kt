package com.infiniteants.keyless

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.ClipboardManager
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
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
        later(1000)
    }

    @After fun stop() = service.onDestroy()

    private fun later(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun handle(): View? = overlays(service).firstOrNull { it.contentDescription == "Dictate" }

    private fun touch(view: View, action: Int, x: Float = 5f) {
        val now = SystemClock.uptimeMillis()
        MotionEvent.obtain(now, now, action, x, 50f, 0).let { view.dispatchTouchEvent(it); it.recycle() }
    }

    private fun waitUntil(what: String, happens: () -> Boolean) {
        val end = System.nanoTime() + 30_000_000_000
        while (!happens()) {
            assertTrue("never happened: $what", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun written() = service.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()

    private fun liveWords() = overlays(service).flatMap { texts(it) }.any { it.text.startsWith("en") }

    private fun look() {
        ReflectionHelpers.callInstanceMethod<Unit>(service, "lookSoon")
        later(1000)
    }

    private fun setKeyboard(open: Boolean) {
        val windows = if (!open) emptyList() else listOf(AccessibilityWindowInfo.obtain().also {
            shadowOf(it).setType(AccessibilityWindowInfo.TYPE_INPUT_METHOD)
            shadowOf(it).setBoundsInScreen(android.graphics.Rect(0, 400, 320, 800))
        })
        shadowOf(service).setWindows(windows)
        look()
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

    @Test fun aTapOnTheHandleStartsNothing() {
        touch(handle()!!, MotionEvent.ACTION_DOWN)
        later(100)
        touch(handle()!!, MotionEvent.ACTION_UP)
        later(1000)
        assertFalse(service.busy)
    }

    @Test fun aSwipeFromTheEdgeStartsNothing() {
        val h = handle()!!
        touch(h, MotionEvent.ACTION_DOWN)
        touch(h, MotionEvent.ACTION_MOVE, x = -200f)
        later(1000)
        assertFalse(service.busy)
        touch(h, MotionEvent.ACTION_CANCEL)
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
