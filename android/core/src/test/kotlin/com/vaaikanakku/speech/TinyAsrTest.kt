package com.vaaikanakku.speech

import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.*

/**
 * Runs the real engine on a real recording. Needs SPEECH_TEST_DIR with ta.tzf, vad.onnx, and pairs of
 * NAME.f32 (16 kHz mono floats) and NAME.txt (words that must be heard, one per line). Skipped without it.
 */
class TinyAsrTest {
    private val dir = System.getenv("SPEECH_TEST_DIR")?.let(::File)

    private fun pcm(f: File) = f.readBytes().let { b ->
        FloatArray(b.size / 4).also { ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it) }
    }

    @Test fun `hears Tamil`() {
        assumeTrue(dir != null)
        TinyAsr("$dir/ta.tzf", "$dir/vad.onnx", 2).use { ears ->
            val clips = dir!!.listFiles { f -> f.extension == "f32" }!!.sorted()
            assertTrue(clips.isNotEmpty())
            for (c in clips) {
                val t0 = System.nanoTime()
                val text = ears.hear(pcm(c), List(60) { "சொல்$it" })
                println("${c.name} ${(System.nanoTime() - t0) / 1_000_000} ms: $text")
                for (w in File(dir, c.nameWithoutExtension + ".txt").readLines().filter { it.isNotBlank() }) assertContains(text, w)
            }
            assertEquals("", ears.hear(FloatArray(16_000)))
            assertEquals("", ears.hear(FloatArray(0)))
        }
    }

    /** As on the phone: a quarter second at a time, however long. Prints when each stretch became text. */
    @Test fun `listens for as long as it takes`() {
        assumeTrue(dir != null)
        val items = com.vaaikanakku.core.starterItems()
        val names = items.associateBy { it.id }
        val parser = com.vaaikanakku.core.OrderParser(com.vaaikanakku.core.ItemFinder(items))
        val expect = if (System.getenv("SPEECH_TEST_CLOVES") != null) items.take(59).map { it.ta } + "கிராம்பு" else SpeechToText.expected(items)
        TinyAsr("$dir/ta.tzf", "$dir/vad.onnx", 2).use { ears ->
            for (c in dir!!.listFiles { f -> f.extension == "f32" }!!.sorted()) ears.listen(expect).use { l ->
                val sound = pcm(c)
                val all = mutableListOf<String>()
                for (at in sound.indices step 4000) {
                    val got = l.feed(sound.copyOfRange(at, minOf(at + 4000, sound.size)))
                    if (got.isNotEmpty()) { all += got; println("  ${"%.1f".format(at / 16000f)} s: $got") }
                }
                l.finish().let { if (it.isNotEmpty()) { all += it; println("  end: $it") } }
                println("${c.name}: " + parser.parse(all.joinToString("\n")).joinToString(" | ") { h -> "${h.itemId?.let { names[it]?.ta } ?: ("?" + h.said)} ${h.qty?.div(1000.0) ?: ""} ${h.unit ?: ""}" })
                for (w in File(dir, c.nameWithoutExtension + ".txt").readLines().filter { it.isNotBlank() }) assertContains(all.joinToString(" "), w)
            }
        }
        ears2Closed()
    }

    /** Closing the engine during a list must not crash. */
    private fun ears2Closed() {
        val ears = TinyAsr("$dir/ta.tzf", "$dir/vad.onnx", 2)
        val l = ears.listen()
        ears.close()
        assertFailsWith<IllegalStateException> { l.feed(FloatArray(160)) }
        l.close()
    }

    @Test fun `a missing model is an error, not a crash`() {
        assumeTrue(dir != null)
        assertFailsWith<IllegalStateException> { TinyAsr("/nowhere", "/nowhere", 1) }
    }
}
