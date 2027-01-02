package com.infiniteants.keyless

import com.infiniteants.keyless.speech.Native
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@Implements(value = Native::class, isInAndroidSdk = false)
class FakeEngine {
    private class Dictation(val lang: String) {
        @Volatile var audio = FloatArray(0)

        fun words(seconds: Float = Float.MAX_VALUE): String {
            val out = mutableListOf<String>()
            var last = 0f
            var run = 0
            for (i in 0 until minOf(audio.size, (seconds * RATE).roundToInt())) {
                val sample = audio[i]
                run = if (sample == last) run + 1 else 1
                last = sample
                if (sample != 0f && run % RATE == 1) out += word(languageOf(sample))
            }
            return out.joinToString(" ")
        }

        private fun word(spoken: String) = if (spoken == lang) WORDS.getValue(lang) else englishInOthers?.takeIf { spoken == "en" } ?: "?"
    }

    companion object {
        const val RATE = 16_000
        private val LANGUAGES = listOf("en", "ru", "uk", "hi")

        val WORDS = mapOf("en" to "en", "ru" to "да", "uk" to "так", "hi" to "हाँ")

        fun voice(lang: String) = (LANGUAGES.indexOf(lang) + 1) / 100f
        fun softVoice(lang: String) = -voice(lang)
        private fun languageOf(sample: Float) = LANGUAGES[(abs(sample) * 100).roundToInt() - 1]

        var missingPack: String? = null
        var allPacksMissing = false
        var detectorFails = false
        var grammarFails = false
        @Volatile var slowness = 0L
        val late = java.util.Collections.synchronizedList(mutableListOf<Boolean>())
        var grammarFix: Pair<String, String>? = null
        var englishInOthers: String? = null
        var certainty = 1f
        var lead = 1f
        val misheardAs = ArrayDeque<String>()

        val askedAfter = mutableListOf<Float>()
        val started = mutableListOf<String>()
        private val open = ConcurrentHashMap<Long, Dictation>()
        val running get() = open.size

        fun reset() {
            missingPack = null
            allPacksMissing = false
            detectorFails = false
            grammarFails = false
            slowness = 0L
            late.clear()
            grammarFix = null
            englishInOthers = null
            certainty = 1f
            lead = 1f
            misheardAs.clear()
            askedAfter.clear()
            started.clear()
            open.clear()
        }

        @JvmStatic @Implementation fun __staticInitializer__() = Unit
        @JvmStatic @Implementation fun pinThread() = 1
        @JvmStatic @Implementation fun load(asr: String, vad: String, para: String?, threads: Int) = 1L
        @JvmStatic @Implementation fun free(engine: Long) = Unit
        @JvmStatic @Implementation fun grammar(text: String): String {
            check(!grammarFails) { "no grammar" }
            return grammarFix?.let { text.replace(it.first, it.second) } ?: text
        }

        @JvmStatic @Implementation fun loadDetector(model: String, vad: String, threads: Int) = 2L
        @JvmStatic @Implementation fun freeDetector(detector: Long) = Unit

        @JvmStatic @Implementation fun start(engine: Long, lang: String, words: Array<String>, beam: Int, live: Boolean): Long {
            started += lang
            check(lang != missingPack && !allPacksMissing) { "no pack" }
            open[started.size.toLong()] = Dictation(lang)
            return started.size.toLong()
        }

        @JvmStatic @Implementation fun push(dictation: Long, pcm: FloatArray, n: Int, behind: Boolean): String {
            late += behind
            if (!behind) Thread.sleep(slowness)
            val d = open.getValue(dictation)
            d.audio += pcm
            return d.words()
        }

        @JvmStatic @Implementation fun quiet(dictation: Long): Float {
            val audio = open.getValue(dictation).audio
            val lastWord = audio.indexOfLast { it > 0 }
            return (audio.size - 1 - lastWord) / RATE.toFloat()
        }

        @JvmStatic @Implementation fun spoken(dictation: Long) = open.getValue(dictation).audio.count { it > 0 } / RATE.toFloat()
        @JvmStatic @Implementation fun finish(dictation: Long) = open.remove(dictation)!!.words()
        @JvmStatic @Implementation fun finishAt(dictation: Long, seconds: Float) = open.remove(dictation)!!.words(seconds)
        @JvmStatic @Implementation fun cancel(dictation: Long) { open.remove(dictation)!! }

        @JvmStatic @Implementation fun detect(detector: Long, pcm: FloatArray, n: Int, candidates: Array<String>, current: String, p: FloatArray): String? {
            check(!detectorFails) { "no detector" }
            askedAfter += n / RATE.toFloat()
            p[0] = certainty
            p[1] = lead
            val heard = misheardAs.removeFirstOrNull() ?: languageOf(pcm.last { it != 0f })
            return listOf(heard, current).firstOrNull { it in candidates } ?: candidates.first()
        }
    }
}
