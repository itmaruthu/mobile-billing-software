package com.vaaikanakku.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.vaaikanakku.speech.SpeechToText
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals

open class TestApp : App() {
    /** What the engine will hear next, one entry for each stretch of speech. */
    val speech = java.util.concurrent.ConcurrentLinkedQueue<String>()
    @Volatile var busy = false
    /** Silence at the pace of a real microphone. */
    override fun recorder() = object : com.vaaikanakku.app.speech.Recorder() {
        override fun start(onReady: () -> Unit, onSound: (FloatArray) -> Unit, onEnd: (Boolean) -> Unit): () -> Unit {
            val on = java.util.concurrent.atomic.AtomicBoolean(true)
            kotlin.concurrent.thread {
                if (!busy) { onReady(); while (on.get()) { onSound(FloatArray(1600)); Thread.sleep(20) } }
                onEnd(!busy)
            }
            return { on.set(false) }
        }
    }
    override suspend fun ears() = object : SpeechToText {
        override fun listen(expect: List<String>) = object : SpeechToText.Listening {
            override fun feed(pcm: FloatArray) = speech.poll().orEmpty()
            override fun finish() = ""
            override fun close() {}
        }
        override fun close() {}
    }
}

/** The real screens over the real database. Pictures go to build/screens. Each class runs in a process of its own. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "w360dp-h720dp-xhdpi")
abstract class Screens {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    protected val desk get() = ViewModelProvider(ui.activity)[Desk::class.java]

    protected fun picture(name: String) {
        ui.waitForIdle()
        val v = ui.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        ui.runOnUiThread { v.draw(Canvas(b)) }
        File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        assertEquals(0, px.count { p -> val r = p shr 16 and 255; val g = p shr 8 and 255; val bl = p and 255; r > 130 && r > g + 70 && r > bl + 70 }, "red on $name")
    }
    protected fun tap(t: String) { ui.onNode(hasText(t) and hasClickAction()).performScrollToIfNeeded().performClick(); ui.waitForIdle() }
    protected fun SemanticsNodeInteraction.performScrollToIfNeeded() = apply { runCatching { performScrollTo() } }
    protected fun see(t: String) = ui.waitUntil(5000) { ui.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    protected fun type(field: String, t: String) { ui.onNode(hasSetTextAction() and hasContentDescription(field)).performTextReplacement(t); ui.waitForIdle() }
    protected fun say(t: String) {
        ui.waitUntil(5000) { desk.items?.isNotEmpty() == true }
        val before = desk.slip
        ui.runOnUiThread { MainScope().launch { desk.write(t) } }
        ui.waitUntil(5000) { desk.slip != before }
        ui.waitForIdle()
    }
    protected fun total() = desk.total / 100
}
