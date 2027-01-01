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

class TestApp : App() {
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

/** A shopkeeper's first day, through the real screens and the real database. Pictures go to build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "w360dp-h720dp-xhdpi")
class JourneyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val desk get() = ViewModelProvider(ui.activity)[Desk::class.java]

    private fun picture(name: String) {
        ui.waitForIdle()
        val v = ui.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        ui.runOnUiThread { v.draw(Canvas(b)) }
        File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        assertEquals(0, px.count { p -> val r = p shr 16 and 255; val g = p shr 8 and 255; val bl = p and 255; r > 130 && r > g + 70 && r > bl + 70 }, "red on $name")
    }
    private fun tap(t: String) { ui.onNode(hasText(t) and hasClickAction()).performScrollToIfNeeded().performClick(); ui.waitForIdle() }
    private fun SemanticsNodeInteraction.performScrollToIfNeeded() = apply { runCatching { performScrollTo() } }
    private fun see(t: String) = ui.waitUntil(5000) { ui.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun type(field: String, t: String) { ui.onNode(hasSetTextAction() and hasContentDescription(field)).performTextReplacement(t); ui.waitForIdle() }
    private fun say(t: String) {
        ui.waitUntil(5000) { desk.items?.isNotEmpty() == true }
        val before = desk.slip
        ui.runOnUiThread { MainScope().launch { desk.write(t) } }
        ui.waitUntil(5000) { desk.slip != before }
        ui.waitForIdle()
    }
    private fun total() = desk.total / 100

    @Test fun `first day`() {
        val w = desk.words
        picture("01-sign-in")
        type(w.yourNumber, "12345"); tap(w.sendOtp); see(w.badNumber)
        type(w.yourNumber, "9876543210"); tap(w.sendOtp); see(w.otpTest)
        type(w.enterOtp, "000000"); see(w.wrongOtp); picture("02-wrong-otp")
        type(w.enterOtp, "123456"); see(w.yourShop)
        tap(w.startBilling); see(w.needName)
        type(w.shopName, "முருகன் ஸ்டோர்ஸ்"); type(w.place, "மதுரை"); type(w.upiId, "murugan@okaxis"); picture("03-shop")
        tap(w.startBilling); see("பேசுங்க"); picture("04-empty-slip")

        say("சர்க்கரை ரெண்டு கிலோ எண்ணெய் ஒரு லிட்டர் அப்பளம் ரெண்டு பாக்கெட் நாற்பது ரூபாய்")
        see(w.priceAsk); picture("05-questions"); assertEquals(0, total())
        tap(w.fixYellow); see(w.done); type("விலை / கிலோ", "46"); picture("06-row"); tap(w.done)
        assertEquals(92, total())
        tap(desk.nameOf(desk.item(desk.slip.lines[1].options.first())!!)); tap(w.priceAsk); type("விலை / லிட்டர்", "160"); tap(w.done)
        tap(w.forAll("₹40")); assertEquals(292, total())
        say("சர்க்கரை அரை கிலோ இருபத்தஞ்சு ரூபாய்"); say("உப்பு ரெண்டு பாக்கெட்")
        tap(w.priceAsk); type("விலை / ஒன்று", "25"); tap(w.done)
        assertEquals(367, total()); picture("07-slip")

        ui.onNodeWithContentDescription(w.typeItem).performClick(); picture("08-find")
        type(w.find, "முட்டை")
        val egg = hasText("முட்டை") and hasClickAction() and !hasSetTextAction()
        ui.waitUntil(5000) { ui.onAllNodes(egg).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(egg).onFirst().performClick(); ui.waitForIdle()
        tap(w.fixYellow); type("விலை / ஒன்று", "7"); tap("1 டஜன்"); tap(w.done); assertEquals(451, total())
        tap(w.makeBill); picture("09-pay")

        ui.onNode(hasText(w.cash) and hasClickAction()).performClick()
        type(w.received, "500"); see("₹49"); picture("10-change")
        type(w.received, "200"); see("₹251"); picture("11-rest")
        tap(w.credit); see(w.customerName); type(w.customerName, "செல்வி"); tap(w.save); see(w.addTo("செல்வி")); picture("12-credit")
        tap(w.addTo("செல்வி")); see(w.nextBill); picture("13-receipt")
        tap(w.nextBill); assertEquals(0, desk.slip.lines.size)

        say("சர்க்கரை ஒரு கிலோ"); assertEquals(46, total())
        tap(w.makeBill); tap(w.upi); picture("14-upi"); tap(w.upiDone); see(w.nextBill); tap(w.nextBill)
        say("சர்க்கரை ஒரு கிலோ"); tap(w.makeBill); tap(w.card); picture("15-card"); tap(w.cardDone); see(w.nextBill); tap(w.nextBill)

        ui.onNodeWithContentDescription(w.book).performClick(); see("₹543"); picture("16-book")
        tap("செல்வி"); see(w.toCollect); type(w.received, "100"); picture("17-account")
        tap(w.cash); see("₹151"); ui.runOnUiThread { desk.back() }
        tap(w.prices); picture("18-prices")
        ui.onAllNodes(hasText("சர்க்கரை") and hasClickAction()).onFirst().performClick(); picture("19-item"); ui.runOnUiThread { desk.back(); desk.back(); desk.back() }
        ui.runOnUiThread { desk.sheet = Sheet.Find(Finding.ForBarcode("8901234")) }; picture("20-new-barcode"); ui.runOnUiThread { desk.back() }

        // a packet the app knows by its barcode: the name is there, the owner gives the price once
        ui.runOnUiThread { desk.scanned("8901063139329") }; see(w.haveIt); picture("22-known-packet")
        type("விலை / ஒன்று", "10"); tap(w.save); ui.waitUntil(5000) { total() == 10L }
        ui.runOnUiThread { desk.scanned("8901063139329") }; ui.waitUntil(5000) { total() == 20L }
        ui.runOnUiThread { desk.scanned("8901719128462") }; see("Parle-G 100g"); picture("25-parle-g")
        type("விலை / ஒன்று", "10"); tap(w.save); ui.waitUntil(5000) { total() == 30L }
        ui.runOnUiThread { desk.scanned("8901719128462") }; ui.waitUntil(5000) { total() == 40L }; picture("26-scanned")
        say("மிளகு 50"); picture("27-grams-or-kilos"); tap("50 கிராம்"); ui.runOnUiThread { desk.remove(desk.slip.lines.last()) }
        // Tamil in English letters
        ui.onNodeWithContentDescription(w.typeItem).performClick(); type(w.find, "sakkarai"); see("Country sugar"); picture("23-tanglish")
        type(w.find, "maggi"); see(w.packets); picture("24-packets"); ui.runOnUiThread { desk.back() }
        ui.runOnUiThread { desk.sheet = Sheet.Licences }; see("TinyASR by dkaraush"); ui.runOnUiThread { desk.back() }
        ui.runOnUiThread { desk.switchLanguage() }; say("சர்க்கரை ரெண்டு கிலோ மஞ்சள் தூள் நூறு கிராம்"); see("Sugar"); picture("21-english")
    }
}
