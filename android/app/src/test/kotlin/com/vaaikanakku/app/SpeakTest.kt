package com.vaaikanakku.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class, qualifiers = "w360dp-h720dp-xhdpi")
class SpeakTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val desk get() = ViewModelProvider(ui.activity)[Desk::class.java]

    /** The microphone gives silence; the words come from TestApp. */
    @Test fun `one tap listens to the whole list`() {
        val app = ui.activity.application as TestApp
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        ui.runOnUiThread { desk.settings.shopName = "x"; desk.signedIn("9876543210") }
        ui.waitUntil(10_000) { desk.items?.isNotEmpty() == true && desk.mic == Mic.READY }
        val w = desk.words
        fun rows() = desk.slip.lines.map { desk.item(it.itemId!!)!!.en to it.qty }
        fun hear(t: String) = app.speech.add(t)
        fun until(vararg what: Pair<String, Long>) = ui.waitUntil(5000) { rows() == what.toList() }

        ui.onNodeWithText(w.speak).performClick()
        ui.waitUntil(5000) { desk.mic == Mic.LISTENING }
        hear("சர்க்கரை"); until("Sugar" to 1000L)
        hear("ரெண்டு கிலோ"); until("Sugar" to 2000L)                       // the amount came after a pause
        hear("துவரம் பருப்பு அரை கிலோ"); ui.waitUntil(5000) { desk.slip.lines.size == 2 }
        assertEquals(Mic.LISTENING, desk.mic)

        ui.runOnUiThread { desk.change(desk.slip.lines[0].copy(qty = 5000)) } // a change by hand stays
        hear("முட்டை பத்து"); ui.waitUntil(5000) { desk.slip.lines.size == 3 }
        assertEquals(5000, desk.slip.lines[0].qty)
        assertEquals(Mic.LISTENING, desk.mic)
        ui.onNodeWithText(w.tapWhenDone).performClick()
        ui.waitUntil(5000) { desk.mic == Mic.READY }

        ui.onNodeWithText(w.speak).performClick()
        hear("கடுகு 100 கிராம்பு. அவ்வளவுதான்."); ui.waitUntil(5000) { desk.mic == Mic.READY && desk.slip.lines.size == 4 } // "that is all"
        assertEquals("Mustard" to 100_000L, rows().last())
        ui.runOnUiThread { desk.undo(desk.message!!.undo!!) }; assertEquals(3, desk.slip.lines.size)

        app.busy = true // a phone call has the microphone
        ui.onNodeWithText(w.speak).performClick()
        ui.waitUntil(5000) { desk.message?.text == w.micBusy && desk.mic == Mic.READY }
    }
}
