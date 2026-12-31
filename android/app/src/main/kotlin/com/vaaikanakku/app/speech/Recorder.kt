package com.vaaikanakku.app.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.vaaikanakku.speech.SpeechToText.Companion.SAMPLE_RATE
import kotlin.concurrent.thread

/** Hands over sound as it comes, for as long as the owner speaks. Nothing is stored. */
open class Recorder {
    @Volatile private var on = false
    private var worker: Thread? = null

    /** [onSound] is called from the recording thread. False if the microphone is busy, for example during a phone call. */
    @SuppressLint("MissingPermission") // the screen asks before calling
    open fun start(onSound: (FloatArray) -> Unit): Boolean {
        if (on) return true
        worker?.join()
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SAMPLE_RATE * 2))
        if (mic.state != AudioRecord.STATE_INITIALIZED) { mic.release(); return false }
        try { mic.startRecording() } catch (e: IllegalStateException) { mic.release(); return false }
        on = true
        worker = thread(name = "mic") {
            val part = ShortArray(SAMPLE_RATE / 10)
            while (on) {
                val n = mic.read(part, 0, part.size)
                if (n < 0) break
                if (n > 0) onSound(FloatArray(n) { part[it] / 32768f })
            }
            mic.stop()
            mic.release()
        }
        return true
    }

    /** Waits for the last few milliseconds, so every sound has been handed over when this returns. */
    open fun stop() {
        on = false
        worker?.join()
        worker = null
    }
}
