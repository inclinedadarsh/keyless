package com.infiniteants.keyless

import android.app.Application
import android.os.Looper
import com.infiniteants.keyless.data.Settings
import com.infiniteants.keyless.speech.Packs
import com.infiniteants.keyless.speech.Speech
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [FakeEngine::class], instrumentedPackages = ["com.infiniteants.keyless.speech"])
abstract class DictationTest {
    protected val shown = mutableListOf<String>()
    protected var pauses = 0
    private var busy = false

    @Before fun start() {
        FakeEngine.reset()
        val app = RuntimeEnvironment.getApplication()
        Settings.init(app)
        Packs.init(app)
        Speech.init(app)
        lastDictationWasIn("en")
    }

    protected fun lastDictationWasIn(lang: String) {
        val t = take(lang, if (lang == "uk") "en" else "uk")
        t.say(lang, 5)
        t.end()
        FakeEngine.reset()
        shown.clear()
    }

    protected fun take(vararg languages: String): Speech.Take {
        Settings.set("languages", languages.toList())
        return Speech.Take(emptyList(), { shown += it }, { pauses++ }).also { Speech.begin(it) }
    }

    protected fun Speech.Take.say(lang: String, seconds: Number) = record(FakeEngine.voice(lang), seconds)

    protected fun Speech.Take.saySoftly(lang: String, seconds: Number) = record(FakeEngine.softVoice(lang), seconds)

    protected fun Speech.Take.pause(seconds: Number) = record(0f, seconds)

    protected fun Speech.Take.end(): String? {
        var text: String? = null
        Speech.end(this) { text = it?.clean(false) }
        settle()
        assertEquals("dictations left open", 0, FakeEngine.running)
        return text
    }

    protected fun words(lang: String, n: Int) = List(n) { FakeEngine.WORDS.getValue(lang) }.joinToString(" ")

    protected fun whileThePhoneIsBusy(record: () -> Unit) {
        busy = true
        speechThreads().forEach { shadowOf(it).pause() }
        record()
        speechThreads().forEach { shadowOf(it).unPause() }
        busy = false
        settle()
    }

    protected fun settle() = repeat(3) {
        speechThreads().forEach { shadowOf(it).idle() }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun Speech.Take.record(sample: Float, seconds: Number) {
        var left = (seconds.toDouble() * FakeEngine.RATE).toInt()
        while (left > 0) {
            val n = minOf(left, FakeEngine.RATE / 20)
            Speech.feed(this, FloatArray(n) { sample })
            left -= n
        }
        if (!busy) settle()
    }

    private fun speechThreads() = ShadowLooper.getAllLoopers().filter { it.thread.name == "keyless-speech" && it.thread.isAlive }
}
