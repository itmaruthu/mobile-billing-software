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

    /** Robolectric's microphone gives silence at once, so only the button and the hand-over are tested here. */
    @Test fun `holding the button writes one row`() {
        val app = ui.activity.application as TestApp
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        ui.runOnUiThread { desk.settings.shopName = "x"; desk.signedIn("9876543210") }
        ui.waitUntil(5000) { desk.items?.isNotEmpty() == true && desk.mic == Mic.READY }
        repeat(2) { n ->
            ui.onNodeWithText(desk.words.speak).performTouchInput { down(center) }
            Thread.sleep(400)
            ui.onNode(hasClickAction() and (hasText(desk.words.listening) or hasText(desk.words.speak))).performTouchInput { up() }
            ui.waitUntil(5000) { app.heard == n + 1 && desk.mic == Mic.READY && desk.slip.lines.isNotEmpty() }
        }
        assertEquals(listOf(4000L), desk.slip.lines.map { it.qty })
    }
}
