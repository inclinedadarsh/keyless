package com.infiniteants.keyless.speech

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.infiniteants.keyless.data.Settings
import java.lang.Character.UnicodeScript

/**
 * Turns microphone audio into text. All of it happens on one thread of its own, in the order it was asked for, so
 * audio can come in while the model is still loading. Answers come back on the main thread.
 */
object Speech {
    private const val TAG = "Keyless"
    private const val RATE = 16_000
    private const val BEAM = 4

    /**
     * Seconds of speech at which the language is asked. Of 23 synthetic recordings in 22 languages, .75 s told 18 apart
     * from all others and 2.5 s all; of 200 English and Hindi recordings, 4 s told all apart and 3 s all but 5.
     */
    private val ASK_AT = floatArrayOf(.75f, 1f, 1.5f, 2f, 2.5f, 3f, 4f, 5f, 6f, 7f, 8f)
    private const val SURE_AFTER = 4f
    private const val SURE = .8f
    private const val SHARE_MATTERS_UNTIL = 2.5f
    private const val ENOUGH_SHARE = .8f
    private const val ENOUGH_SHARE_FOR_A_WORD = .9f
    private const val ENOUGH_LATIN_LETTERS = 8
    private const val NEARLY_ALL = .8f
    private val WRITE_ENGLISH_WORDS_IN_LATIN = setOf("hi", "mr")
    private const val SILENCE_KEPT = 2 * RATE
    private const val LONGEST_KEPT = 20 * RATE
    private const val PAUSE_SECONDS = 3f
    private const val NO_NEW_WORDS_SECONDS = 1.5f
    private const val BACKLOG = RATE / 4
    private const val BREAK_SECONDS = .4f
    private const val HEARD_SECONDS = .2f

    /** The model takes ~120 MB; it goes once nobody has dictated for this long. */
    private const val IDLE_MS = 5 * 60_000L

    class Part(val text: String, val lang: String, val heard: String = text)

    class Result(val parts: List<Part>, val seconds: Float) {
        val lang get() = parts.first().lang

        fun heard(removeFillers: Boolean) = Polish.join(parts.map { Polish.clean(it.heard, it.lang, removeFillers) to it.lang })

        fun clean(removeFillers: Boolean) = Polish.join(parts.map { Polish.clean(it.text, it.lang, removeFillers) to it.lang })
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var work: Handler
    private var threads = 1

    // Only touched on the work thread.
    private var engine = 0L
    private var engineId: String? = null
    private var detector = 0L
    private var take: Take? = null
    private var lastSpoken: String? = null

    fun init(c: Context) {
        val t = HandlerThread("keyless-speech", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
        work = Handler(t.looper)
        work.post { threads = Native.pinThread().coerceIn(1, 4) }
    }

    /** One recording, from the first tap to its text. Call from the main thread. */
    class Take(val words: List<String>, val onPreview: (String) -> Unit, val onPause: () -> Unit) {
        internal var candidates = Packs.usable()
        internal val live = Settings.livePreview
        internal var lang = candidates.first()
        internal val choosing = candidates.size > 1
        internal var sure = !choosing
        internal val parts = mutableListOf<Part>()
        internal var handle = 0L
        internal var sentence = FloatArray(0)
        internal var samplesHeard = 0
        internal var speechBefore = 0f
        internal var quiet = false
        internal var known = sure
        internal var asked = 0
        internal var answer: String? = null
        internal var run = 0
        internal var sureness = 0f
        internal var share = 0f
        internal var samples = 0L
        @Volatile internal var recorded = 0L
        internal var latestWords = ""
        internal var checkedWords = ""
        internal var fixedWords = ""
        internal var lettersBefore = 0
        internal var ruledOut = emptySet<String>()
        internal var wrongLetters = false
        internal var wordsAt = 0L
        internal var error: Throwable? = null
        internal var busyMs = 0L
        internal var shown = ""
        @Volatile internal var over = false
    }

    private val unload = Runnable {
        if (take == null) drop()
    }

    private fun drop() {
        if (engine != 0L) Native.free(engine)
        if (detector != 0L) Native.freeDetector(detector)
        engine = 0
        engineId = null
        detector = 0
    }

    /** Loads the likely model ahead of the first word. */
    fun warm() {
        work.post {
            try {
                if (take == null) {
                    val lang = guess(Packs.usable())
                    engineFor(lang)
                    grammar("Ready to go.", lang)
                }
            } catch (e: Throwable) {
                Log.e(TAG, "cannot load the model", e)
            }
            rest()
        }
    }

    private fun guess(candidates: List<String>) = lastSpoken?.takeIf { it in candidates } ?: candidates.first()

    private fun rest() {
        work.removeCallbacks(unload)
        work.postDelayed(unload, IDLE_MS)
    }

    /** Lets go of a pack that is about to be deleted. */
    fun forget(pack: String) {
        work.post { if (take == null && engineId == pack) drop() }
    }

    private fun engineFor(lang: String): Long {
        val p = Packs.of(lang)
        if (engine != 0L && engineId == p.id) return engine
        val t = SystemClock.elapsedRealtime()
        if (engine != 0L) Native.free(engine)
        engine = 0
        engine = Native.load(Packs.model(p).path, Packs.asset("silero_vad.onnx").path, Packs.asset("tinypar.tpar").path, threads)
        engineId = p.id
        Log.i(TAG, "loaded ${p.id} in ${SystemClock.elapsedRealtime() - t} ms, $threads threads")
        return engine
    }

    fun begin(t: Take) {
        work.removeCallbacks(unload)
        work.post {
            take = t
            attempt(t) {
                t.known = t.sure || lastSpoken in t.candidates
                val first = guess(t.candidates)
                openFirst(t, listOf(first) + (t.candidates - first))
                if (!t.sure && detector == 0L) detector = loadDetector()
            }
        }
    }

    private fun loadDetector(): Long = try {
        Native.loadDetector(Packs.asset("tinylid.bin").path, Packs.asset("silero_vad.onnx").path, threads)
    } catch (e: Throwable) {
        Log.e(TAG, "cannot load the language detector", e)
        0
    }

    private fun openFirst(t: Take, langs: List<String>) {
        for (l in langs) {
            try {
                return open(t, l)
            } catch (e: Throwable) {
                if (l == langs.last()) throw e
                Log.e(TAG, "cannot open $l", e)
                t.candidates -= l
            }
        }
    }

    private fun open(t: Take, lang: String) {
        t.lang = lang
        t.speechBefore = 0f
        t.samplesHeard = 0
        t.lettersBefore = 0
        t.latestWords = ""
        t.handle = Native.start(engineFor(lang), lang, t.words.toTypedArray(), BEAM, t.live)
    }

    private inline fun attempt(t: Take, f: () -> Unit) {
        if (t.error != null) return
        try {
            f()
        } catch (e: Throwable) {
            Log.e(TAG, "dictation failed", e)
            t.error = e
        }
    }

    /** More audio. `pcm` belongs to the take from now on. */
    fun feed(t: Take, pcm: FloatArray) {
        if (t.over) return
        t.recorded += pcm.size
        work.post {
            if (take !== t) return@post
            t.samples += pcm.size
            attempt(t) {
                hear(t, pcm)
                if (t.choosing) follow(t, pcm)
            }
        }
    }

    private fun hear(t: Take, pcm: FloatArray) {
        push(t, pcm)
        show(t)
        if (paused(t)) main.post { if (!t.over) t.onPause() }
    }

    private fun push(t: Take, pcm: FloatArray) {
        val at = SystemClock.elapsedRealtime()
        val s = Native.push(t.handle, pcm, pcm.size, t.over || t.recorded - t.samples > BACKLOG)
        t.busyMs += SystemClock.elapsedRealtime() - at
        t.samplesHeard += pcm.size
        if (s != t.latestWords) {
            t.latestWords = s
            t.wordsAt = t.samples
        }
    }

    private fun show(t: Take) {
        val all = Polish.join(t.parts.map { it.text to it.lang } + (liveWords(t) to t.lang))
        if (!t.known || all == t.shown) return
        t.shown = all
        main.post { if (!t.over) t.onPreview(all) }
    }

    private fun liveWords(t: Take): String {
        if (t.latestWords != t.checkedWords) {
            t.checkedWords = t.latestWords
            t.fixedWords = grammar(t.latestWords, t.lang)
        }
        return t.fixedWords
    }

    private fun grammar(text: String, lang: String) = try {
        if (lang == "en") Native.grammar(text) else text
    } catch (e: Throwable) {
        Log.e(TAG, "cannot check the grammar", e)
        text
    }

    private fun paused(t: Take): Boolean {
        val upToDate = t.recorded - t.samples < BACKLOG
        val noNewWords = t.samples - t.wordsAt >= NO_NEW_WORDS_SECONDS * RATE
        return upToDate && noNewWords && Native.quiet(t.handle) >= PAUSE_SECONDS
    }

    private fun spoken(t: Take) = Native.spoken(t.handle) - t.speechBefore

    private fun follow(t: Take, pcm: FloatArray) {
        if (!t.sure) t.sentence += pcm
        val quiet = Native.quiet(t.handle) >= BREAK_SECONDS
        val ended = quiet && !t.quiet && spoken(t) >= ASK_AT[0]
        t.quiet = quiet
        if (!t.sure) ask(t, spoken(t), ended)
        if (ended) nextSentence(t)
    }

    private fun nextSentence(t: Take) {
        t.speechBefore = Native.spoken(t.handle)
        t.lettersBefore = t.latestWords.length
        t.ruledOut = emptySet()
        t.sentence = FloatArray(0)
        t.asked = 0
        t.answer = null
        t.run = 0
        t.sure = false
    }

    private fun ask(t: Take, spoken: Float, ended: Boolean) {
        if (spoken < HEARD_SECONDS) {
            if (t.sentence.size > SILENCE_KEPT) t.sentence = t.sentence.copyOfRange(t.sentence.size - SILENCE_KEPT, t.sentence.size)
            return
        }
        val full = t.sentence.size >= LONGEST_KEPT
        if (spoken < ASK_AT[t.asked] && !full && !ended) return
        t.asked++
        val answer = identify(t)
        val sure = full || ended || t.asked == ASK_AT.size || (spoken >= SURE_AFTER && t.sureness >= SURE)
        val enough = if (t.known && !t.wrongLetters && (!sure || spoken < ASK_AT[0])) 2 else 1
        t.known = true
        if (answer != null) {
            t.run = if (answer == t.answer) t.run + 1 else 1
            t.answer = answer
            if (answer != t.lang && t.run >= enough) switch(t, answer)
        }
        if (sure) settle(t)
        if (full && spoken < ASK_AT[0]) nextSentence(t)
    }

    private fun identify(t: Take): String? = try {
        val p = FloatArray(2)
        t.wrongLetters = writesInLatinLetters(t)
        val candidates = if (t.wrongLetters) t.candidates.filter(Packs::isInLatinLetters) else t.candidates - t.ruledOut
        val answer = Native.detect(detector, t.sentence, t.sentence.size, candidates.toTypedArray(), t.lang, p)
        t.sureness = p[0]
        t.share = p[1]
        Log.i(TAG, "heard $answer (${p[0]}, ${p[1]} against ${t.lang})")
        answer.takeIf { !t.known || t.wrongLetters || p[1] >= ENOUGH_SHARE || spoken(t) >= SHARE_MATTERS_UNTIL }
    } catch (e: Throwable) {
        t.sureness = 0f
        Log.e(TAG, "cannot tell the language", e)
        null
    }

    private fun writesInLatinLetters(t: Take): Boolean {
        val expected = Packs.isInLatinLetters(t.lang) || t.lang in WRITE_ENGLISH_WORDS_IN_LATIN
        if (!t.live || expected || t.candidates.none(Packs::isInLatinLetters)) return false
        val letters = t.latestWords.drop(t.lettersBefore).filter { it.isLetter() || Character.isAlphabetic(it.code) }
        val latin = letters.count { UnicodeScript.of(it.code) == UnicodeScript.LATIN }
        return latin >= ENOUGH_LATIN_LETTERS && latin > letters.length * NEARLY_ALL
    }

    private fun switch(t: Take, lang: String) {
        val before = t.lang
        val h = t.handle
        val startsAt = t.samplesHeard - t.sentence.size
        t.handle = 0
        if (t.speechBefore > 0f) keep(t, Native.finishAt(h, startsAt.toFloat() / RATE)) else Native.cancel(h)
        openFirst(t, listOf(lang, before))
        push(t, t.sentence)
        if (Packs.isInLatinLetters(before) && writesInLatinLetters(t)) {
            t.ruledOut += t.lang
            Native.cancel(t.handle)
            t.handle = 0
            openFirst(t, listOf(before, t.lang))
            push(t, t.sentence)
        }
        show(t)
    }

    private fun keep(t: Take, text: String) {
        if (text.isNotBlank()) t.parts += Part(grammar(text, t.lang), t.lang, text)
    }

    private fun settle(t: Take) {
        t.known = true
        t.sure = true
        t.sentence = FloatArray(0)
        lastSpoken = t.lang
    }

    /** Ends the take. `done` gets its text (empty: nothing was said), or null when the engine failed. */
    fun end(t: Take, done: (Result?) -> Unit) {
        t.over = true
        val stopped = SystemClock.elapsedRealtime()
        work.post {
            val at = SystemClock.elapsedRealtime()
            attempt(t) {
                if (!t.sure && spoken(t) >= HEARD_SECONDS) {
                    val answer = identify(t)
                    if (answer != null) {
                        val trusted = !t.known || spoken(t) >= ASK_AT[0] || t.share >= ENOUGH_SHARE_FOR_A_WORD
                        if (answer != t.lang && trusted) switch(t, answer)
                        settle(t)
                    }
                }
                if (t.handle != 0L) {
                    val h = t.handle
                    t.handle = 0 // freed by finish, also when it throws
                    keep(t, Native.finish(h))
                }
            }
            close(t)
            val s = t.samples.toFloat() / RATE
            Log.i(TAG, "%.1f s of audio: %d ms while listening, %d ms at the end, %d ms after stopping".format(s, t.busyMs, SystemClock.elapsedRealtime() - at, SystemClock.elapsedRealtime() - stopped))
            val r = if (t.error == null || t.parts.isNotEmpty()) Result(t.parts.ifEmpty { listOf(Part("", t.lang)) }, s) else null
            main.post { done(r) }
        }
    }

    fun cancel(t: Take) {
        t.over = true
        work.post { close(t) }
    }

    private fun close(t: Take) {
        if (t.handle != 0L) Native.cancel(t.handle)
        t.handle = 0
        t.sentence = FloatArray(0)
        if (take === t) take = null
        rest()
    }
}
