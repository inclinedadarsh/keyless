package com.infiniteants.keyless

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.ClipboardManager
import android.media.AudioManager
import android.media.MediaRecorder.AudioSource
import android.os.Looper
import com.infiniteants.keyless.bubble.KeylessService
import com.infiniteants.keyless.data.History
import com.infiniteants.keyless.data.Settings
import com.infiniteants.keyless.speech.Packs
import com.infiniteants.keyless.speech.Speech
import java.io.File
import kotlin.math.roundToInt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class AutoStopTest {
    private lateinit var service: KeylessService

    private object Microphone : ShadowAudioRecord.AudioRecordSource {
        @Volatile var speaking = true
        @Volatile var silence = 0f

        override fun readInShortArray(audioData: ShortArray, offsetInShorts: Int, sizeInShorts: Int, isBlocking: Boolean): Int {
            if (!isBlocking) return 0
            Thread.sleep(10)
            val sample = if (speaking) FakeEngine.voice("en") else 0f
            audioData.fill((sample * 32768).roundToInt().toShort(), offsetInShorts, offsetInShorts + sizeInShorts)
            silence = if (speaking) 0f else silence + sizeInShorts / FakeEngine.RATE.toFloat()
            return sizeInShorts
        }
    }

    @Before fun start() {
        FakeEngine.reset()
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        Microphone.speaking = true
        Microphone.silence = 0f
        ShadowAudioRecord.setSourceProvider { Microphone }
        Settings.init(app)
        History.init(app)
        Packs.init(app)
        Speech.init(app)
        Settings.set("languages", listOf("en"))
        service = Robolectric.buildService(KeylessService::class.java).create().get()
        ReflectionHelpers.callInstanceMethod<Unit>(service, "onServiceConnected")
    }

    @After fun stop() = service.onDestroy()

    private object Silence : ShadowAudioRecord.AudioRecordSource {
        override fun readInShortArray(audioData: ShortArray, offsetInShorts: Int, sizeInShorts: Int, isBlocking: Boolean): Int {
            if (!isBlocking) return 0
            Thread.sleep(10)
            audioData.fill(0, offsetInShorts, offsetInShorts + sizeInShorts)
            return sizeInShorts
        }
    }

    private fun onACallOnly(vararg heard: Int) {
        service.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_IN_COMMUNICATION
        ShadowAudioRecord.setSourceProvider { if (it.audioSource in heard) Microphone else Silence }
    }

    private fun written() = service.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()

    private fun liveWords() = overlays(service).flatMap { texts(it) }.map { it.text.toString() }.filter { it.startsWith("en") }

    private fun waitUntil(what: String, happens: () -> Boolean) {
        val end = System.nanoTime() + 30_000_000_000
        while (!happens()) {
            assertTrue("never happened: $what", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun sayAWordAndGoQuiet() {
        waitUntil("live words") { liveWords().size == 1 }
        Microphone.speaking = false
    }

    @Test fun aTappedTakeEndsAtAPauseAndIsWritten() {
        service.onStart(held = false)
        sayAWordAndGoQuiet()
        waitUntil("the text") { written() != null }
        assertTrue(written()!!.startsWith("en", ignoreCase = true))
        assertEquals("live words left on the card", emptyList<String>(), liveWords())
    }

    @Test fun theShortcutDictatesWithTheKeyboardClosedAndCopiesTheText() {
        service.onShortcut()
        sayAWordAndGoQuiet()
        waitUntil("the text") { written() != null }
        assertTrue(overlays(service).flatMap { texts(it) }.any { it.text.toString() == "Copied, paste it where you like" })
    }

    @Test fun aCallThatSilencesTheUsualMicrophoneIsHeardThroughAnother() {
        for (source in listOf(AudioSource.MIC, AudioSource.VOICE_COMMUNICATION)) {
            onACallOnly(source)
            Microphone.speaking = true
            service.onStart(held = true)
            waitUntil("live words from source $source") { liveWords().isNotEmpty() }
            service.onCancel()
        }
    }

    @Test fun aCallWithNoSoundAnywhereStillEnds() {
        onACallOnly()
        service.onStart(held = false)
        waitUntil("the notice") { overlays(service).flatMap { texts(it) }.any { it.text.toString() == "The microphone was silent" } }
    }

    @Test fun switchingKeylessOnBringsTheShortcut() {
        val flags = Regex("accessibilityFlags=\"([^\"]*)\"").find(File("src/main/res/xml/accessibility_service.xml").readText())!!.groupValues[1]
        assertTrue(flags.split('|').contains("flagRequestAccessibilityButton"))
    }

    @Test fun theShortcutUsedAgainEndsTheTake() {
        service.onShortcut()
        waitUntil("live words") { liveWords().size == 1 }
        service.onShortcut()
        waitUntil("the text") { written() != null }
        assertFalse(service.busy)
    }

    @Test fun theShortcutDoesNothingOnTheLockScreen() {
        shadowOf(service.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
        service.onShortcut()
        assertFalse(service.busy)
    }

    @Test fun aTappedTakeEndsWhenNothingIsSaid() {
        Microphone.speaking = false
        service.onStart(held = false)
        waitUntil("the notice") { overlays(service).flatMap { texts(it) }.any { it.text.toString() == "The microphone was silent" } }
        assertNull(written())
    }

    @Test fun aHeldTakeEndsWhenTheFingerLifts() {
        service.onStart(held = true)
        sayAWordAndGoQuiet()
        waitUntil("ten seconds of silence") { Microphone.silence >= 10 }
        assertNull(written())
        service.onDone()
        waitUntil("the text") { written() != null }
    }
}
