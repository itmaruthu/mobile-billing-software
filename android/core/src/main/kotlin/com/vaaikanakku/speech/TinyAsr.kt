package com.vaaikanakku.speech

/** Turns recorded speech into text. The app depends on this and not on one engine, so the engine can be replaced. */
interface SpeechToText : AutoCloseable {
    /** [pcm]: 16 kHz mono, -1..1. [expect]: words likely to come up; the engine uses at most [MAX_EXPECTED]. */
    fun hear(pcm: FloatArray, expect: List<String> = emptyList()): String

    companion object {
        const val SAMPLE_RATE = 16_000
        const val MAX_EXPECTED = 60
    }
}

/** TinyASR's Tamil model. Works offline; nothing leaves the phone. */
class TinyAsr(asrFile: String, vadFile: String, threads: Int) : SpeechToText {
    private var model = open(asrFile, vadFile, threads)

    @Synchronized override fun hear(pcm: FloatArray, expect: List<String>): String {
        check(model != 0L) { "closed" }
        return hear(model, pcm, expect.take(SpeechToText.MAX_EXPECTED).toTypedArray())
    }

    @Synchronized override fun close() {
        if (model != 0L) close(model)
        model = 0
    }

    private companion object {
        init { System.loadLibrary("vaaispeech") }
        @JvmStatic external fun open(asr: String, vad: String, threads: Int): Long
        @JvmStatic external fun hear(model: Long, pcm: FloatArray, words: Array<String>): String
        @JvmStatic external fun close(model: Long)
    }
}
