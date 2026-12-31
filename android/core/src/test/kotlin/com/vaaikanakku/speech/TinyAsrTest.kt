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

    @Test fun `a missing model is an error, not a crash`() {
        assumeTrue(dir != null)
        assertFailsWith<IllegalStateException> { TinyAsr("/nowhere", "/nowhere", 1) }
    }
}
