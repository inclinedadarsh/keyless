package com.infiniteants.keyless.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder.AudioSource
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** The microphone: 16 kHz mono in pieces of 1/20 s, with how loud each is. */
class Recorder(
    private val context: Context,
    private val onAudio: (FloatArray) -> Unit, // on the recorder's thread
    private val onLevel: (Float) -> Unit, // 0..1, on the main thread
    private val onSilenced: (Boolean) -> Unit, // another app holds the microphone; main thread
    private val onError: () -> Unit, // main thread
) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val watch = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            configs.firstOrNull { it.clientAudioSessionId == session }?.let { onSilenced(it.isClientSilenced) }
        }
    }
    @Volatile private var session = 0
    @Volatile private var on = false
    private var loop: Thread? = null
    private var clip: ShortArray? = null
    private var heard = 0
    private var loud = -38.0

    /** Needs RECORD_AUDIO. False when the microphone can't be opened. */
    fun start(): Boolean {
        var source = 0
        var r = open(SOURCES[source]) ?: return false
        on = true
        loop = thread(name = "keyless-mic") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val buf = ShortArray(PIECE)
            clip = TestMic.clip(context)
            var failed = false
            var silentFor = 0
            var peak = 0
            while (on) {
                val n = r.read(buf, 0, PIECE)
                if (n < 0) {
                    failed = on
                    break
                }
                for (i in 0 until n) peak = maxOf(peak, abs(buf[i].toInt()))
                piece(buf, n)
                silentFor += n
                if (peak >= SOUND || silentFor < SILENT_FOR || source == SOURCES.lastIndex || !onACall()) continue
                Log.i("Keyless", "silent on a call: source ${SOURCES[source]}, peak $peak")
                close(r)
                r.release()
                silentFor = 0
                peak = 0
                val next = (source + 1..SOURCES.lastIndex).firstNotNullOfOrNull { i -> open(SOURCES[i])?.let { i to it } }
                if (next == null) {
                    main.post(onError)
                    return@thread
                }
                source = next.first
                r = next.second
            }
            close(r)
            // What was already recorded when the person tapped done: usually the end of the last word.
            while (!failed) {
                val n = r.read(buf, 0, PIECE, AudioRecord.READ_NON_BLOCKING)
                if (n <= 0) break
                piece(buf, n)
            }
            r.release()
            Log.i("Keyless", "microphone: source ${SOURCES[source]}, peak $peak, mode ${audio.mode}, muted ${audio.isMicrophoneMute}")
            if (failed) main.post(onError)
        }
        return true
    }

    private fun onACall() = audio.mode == AudioManager.MODE_IN_COMMUNICATION || audio.mode == AudioManager.MODE_IN_CALL

    @SuppressLint("MissingPermission")
    private fun open(source: Int): AudioRecord? {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val format = AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val r = try {
            AudioRecord.Builder().setAudioSource(source).setAudioFormat(format).setBufferSizeInBytes(maxOf(min, RATE * 2)).setPrivacySensitive(false).build()
        } catch (e: Exception) {
            Log.e("Keyless", "no microphone", e)
            return null
        }
        try {
            check(r.state == AudioRecord.STATE_INITIALIZED)
            r.startRecording()
            check(r.recordingState == AudioRecord.RECORDSTATE_RECORDING)
        } catch (e: Exception) {
            Log.e("Keyless", "the microphone did not start", e)
            r.release()
            return null
        }
        session = r.audioSessionId
        r.registerAudioRecordingCallback(main::post, watch)
        return r
    }

    private fun close(r: AudioRecord) {
        r.unregisterAudioRecordingCallback(watch)
        try { r.stop() } catch (_: IllegalStateException) {}
    }

    private fun piece(buf: ShortArray, n: Int) {
        if (n == 0) return
        clip?.let { c ->
            for (i in 0 until n) buf[i] = c.getOrElse(heard + i) { 0 }
            heard += n
        }
        val f = FloatArray(n)
        var sum = 0.0
        for (i in 0 until n) {
            f[i] = buf[i] / 32768f
            sum += f[i] * f[i]
        }
        onAudio(f)
        // Phones record at very different volumes, so the bars are drawn against the loudest of the last seconds.
        val db = 20 * log10(sqrt(sum / n) + 1e-7)
        loud = maxOf(loud - .15, db, -38.0)
        val level = ((db - loud + RANGE_DB) / RANGE_DB).coerceIn(0.0, 1.0).toFloat()
        main.post { if (on) onLevel(level) }
    }

    /** Stops, and returns once every sample has been handed over. */
    fun stop() {
        on = false
        loop?.join(500)
        loop = null
    }

    companion object {
        const val RATE = 16_000
        private const val PIECE = RATE / 20
        private const val RANGE_DB = 32
        private const val SOUND = 16
        private const val SILENT_FOR = RATE / 2
        private val SOURCES = intArrayOf(AudioSource.VOICE_RECOGNITION, AudioSource.MIC, AudioSource.VOICE_COMMUNICATION)
    }
}
