package com.vaaikanakku.app.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.vaaikanakku.speech.SpeechToText.Companion.SAMPLE_RATE
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Hands over sound as it comes, for as long as the owner speaks. Nothing is stored. */
open class Recorder {
    private var last: Thread? = null

    /**
     * Opens the microphone and hands over sound until the returned function is called. All callbacks come from the
     * recording thread, because opening can take a while on a slow phone. [onReady]: speech is heard from now on.
     * [onEnd]: no more sound follows; false if the microphone was busy, for example during a phone call.
     */
    open fun start(onReady: () -> Unit, onSound: (FloatArray) -> Unit, onEnd: (Boolean) -> Unit): () -> Unit {
        val on = AtomicBoolean(true)
        val before = last
        last = thread(name = "mic") {
            before?.join()
            val mic = open()
            if (mic != null) try {
                onReady()
                val part = ShortArray(SAMPLE_RATE / 10)
                while (on.get()) {
                    val n = mic.read(part, 0, part.size)
                    if (n < 0) break
                    if (n > 0) onSound(FloatArray(n) { part[it] / 32768f })
                }
                mic.stop()
            } finally { mic.release() }
            onEnd(mic != null)
        }
        return { on.set(false) }
    }

    @SuppressLint("MissingPermission") // the screen asks before calling
    private fun open(): AudioRecord? {
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return null
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SAMPLE_RATE * 2))
        val works = mic.state == AudioRecord.STATE_INITIALIZED && try { mic.startRecording(); true } catch (e: IllegalStateException) { false }
        if (!works) mic.release()
        return if (works) mic else null
    }
}
