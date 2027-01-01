package com.vaaikanakku.app

import android.app.Activity
import androidx.compose.ui.test.*
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.vaaikanakku.app.login.Otp
import com.vaaikanakku.app.login.Otp.Result
import com.vaaikanakku.app.login.otpService
import com.vaaikanakku.app.login.why
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SmsApp : TestApp() {
    var next = Result.OK
    val checked = mutableListOf<String>()
    val sms = MutableStateFlow<String?>(null)
    override val otp: Otp by lazy { object : Otp {
        override val real = true
        override val arrived = sms
        override suspend fun send(screen: Activity, mobile: String) = next
        override suspend fun check(mobile: String, code: String): Result { checked += "$mobile $code"; return next }
    } }
}

/** What the owner sees when real messages are sent. */
@Config(application = SmsApp::class)
class SignInTest : Screens() {
    @Test fun `messages that fail, run out and arrive`() {
        val w = desk.words; val app = ui.activity.application as SmsApp
        ui.onAllNodesWithText(w.otpTest).assertCountEquals(0)
        type(w.yourNumber, "9876543210")
        for ((r, t) in listOf(Result.NO_INTERNET to w.otpOffline, Result.TOO_MANY to w.otpTooMany, Result.NOT_READY to w.otpNotReady)) { app.next = r; tap(w.sendOtp); see(t) }
        app.next = Result.OK; tap(w.sendOtp); see(w.enterOtp)
        app.next = Result.EXPIRED; type(w.enterOtp, "111111"); see(w.otpExpired); picture("39-expired")
        app.next = Result.OK; ui.runOnUiThread { app.sms.value = "654321" } // read from the SMS by the phone
        see(w.yourShop); assertEquals(listOf("9876543210 111111", "9876543210 654321"), app.checked)

        ui.runOnUiThread { desk.signOut() }; app.next = Result.VERIFIED
        type(w.yourNumber, "9876543210"); tap(w.sendOtp); see(w.yourShop); assertEquals(2, app.checked.size)
    }

    @Test fun `Firebase's reasons`() {
        assertEquals(Result.NO_INTERNET, why(FirebaseNetworkException("x"))); assertEquals(Result.TOO_MANY, why(FirebaseTooManyRequestsException("x")))
        fun auth(code: String) = why(FirebaseAuthInvalidCredentialsException(code, "x"))
        assertEquals(listOf(Result.WRONG_CODE, Result.EXPIRED, Result.NOT_READY), listOf("ERROR_INVALID_VERIFICATION_CODE", "ERROR_SESSION_EXPIRED", "ERROR_APP_NOT_AUTHORIZED").map(::auth))
        if (com.google.firebase.FirebaseApp.getApps(ui.activity).isEmpty()) assertFalse(otpService(ui.activity).real)
    }
}
