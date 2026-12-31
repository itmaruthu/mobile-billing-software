package com.vaaikanakku.speech

import com.vaaikanakku.core.*

/** Turns speech into text. The app depends on this and not on one engine, so the engine can be replaced. */
interface SpeechToText : AutoCloseable {
    /** Starts listening. [expect]: words likely to come up; the engine uses at most [MAX_EXPECTED]. */
    fun listen(expect: List<String> = emptyList()): Listening

    /** A whole recording at once. */
    fun hear(pcm: FloatArray, expect: List<String> = emptyList()): String =
        listen(expect).use { l -> listOf(l.feed(pcm), l.finish()).filter { it.isNotEmpty() }.joinToString("\n") }

    /** One spoken list, as long as it takes. */
    interface Listening : AutoCloseable {
        /** [pcm]: the next sound, 16 kHz mono, -1..1. Gives back what became clear by now, one line for each stretch, or "". */
        fun feed(pcm: FloatArray): String
        /** The rest, once the speaker is done. */
        fun finish(): String
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val MAX_EXPECTED = 60

        /**
         * What to listen for: units, then the best sellers. A name that sounds like a unit or a number is left out,
         * because expecting "கிராம்பு" turns every "கிராம்" into it.
         */
        fun expected(items: Collection<Item>): List<String> = listOf("கிராம்", "கிலோ", "லிட்டர்") +
            items.sortedWith(compareByDescending<Item> { it.sold }.thenBy { it.id }).map { it.ta }.filterNot(::likeUnitOrNumber).take(MAX_EXPECTED - 3)
    }
}

/** TinyASR's Tamil model. Works offline; nothing leaves the phone. */
class TinyAsr(asrFile: String, vadFile: String, threads: Int) : SpeechToText {
    private var model = open(asrFile, vadFile, threads)
    private val open = mutableSetOf<Session>()

    override fun listen(expect: List<String>): SpeechToText.Listening = synchronized(this) {
        check(model != 0L) { "closed" }
        Session(start(model, expect.take(SpeechToText.MAX_EXPECTED).toTypedArray())).also { open += it }
    }

    private inner class Session(private var at: Long) : SpeechToText.Listening {
        override fun feed(pcm: FloatArray) = take(pcm, false)
        override fun finish() = take(FloatArray(0), true)
        private fun take(pcm: FloatArray, last: Boolean) = synchronized(this@TinyAsr) {
            check(at != 0L) { "closed" }
            feed(at, pcm, last)
        }
        override fun close() = synchronized(this@TinyAsr) {
            if (at != 0L) stop(at)
            at = 0
            open -= this
        }
    }

    /** The sessions borrow the model, so they go first. */
    override fun close() = synchronized(this) {
        open.toList().forEach { it.close() }
        if (model != 0L) close(model)
        model = 0
    }

    private companion object {
        init { System.loadLibrary("vaaispeech") }
        @JvmStatic external fun open(asr: String, vad: String, threads: Int): Long
        @JvmStatic external fun start(model: Long, words: Array<String>): Long
        @JvmStatic external fun feed(session: Long, pcm: FloatArray, last: Boolean): String
        @JvmStatic external fun stop(session: Long)
        @JvmStatic external fun close(model: Long)
    }
}
