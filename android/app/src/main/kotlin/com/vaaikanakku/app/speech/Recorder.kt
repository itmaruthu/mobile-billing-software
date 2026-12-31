package com.vaaikanakku.app.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.vaaikanakku.speech.SpeechToText.Companion.SAMPLE_RATE
import kotlin.concurrent.thread

/** Records while the button is held. The sound stays in memory and is dropped once it is text. */
class Recorder {
    @Volatile private var on = false
    private var worker: Thread? = null
    private val sound = FloatArray(SAMPLE_RATE * MAX_SECONDS)
    @Volatile private var size = 0

    /** False if the microphone is busy, for example during a phone call. */
    @SuppressLint("MissingPermission") // the screen asks before calling
    fun start(onFull: () -> Unit): Boolean {
        if (on) return true
        worker?.join()
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SAMPLE_RATE / 2))
        if (mic.state != AudioRecord.STATE_INITIALIZED) { mic.release(); return false }
        try { mic.startRecording() } catch (e: IllegalStateException) { mic.release(); return false }
        size = 0
        on = true
        worker = thread(name = "mic") {
            val part = ShortArray(SAMPLE_RATE / 20)
            while (on) {
                val n = mic.read(part, 0, part.size)
                if (n < 0) break
                val room = minOf(n, sound.size - size)
                for (i in 0 until room) sound[size + i] = part[i] / 32768f
                size += room
                if (size == sound.size) { onFull(); break }
            }
            mic.stop()
            mic.release()
        }
        return true
    }

    /** Stops and gives back what was said. Waits for the last few milliseconds. */
    fun stop(): FloatArray {
        on = false
        worker?.join()
        worker = null
        return sound.copyOf(size)
    }

    private companion object { const val MAX_SECONDS = 20 }
}
