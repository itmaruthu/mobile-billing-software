package com.vaaikanakku.app.login

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.*
import com.vaaikanakku.app.login.Otp.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Firebase when the build has google-services.json, otherwise what this kind of build does without it. */
fun otpService(c: Context): Otp = if (FirebaseApp.getApps(c).isEmpty()) withoutSms() else FirebaseOtp()

/** Firebase only proves that the number is theirs. The book stays on the phone, so no Firebase session is kept. */
class FirebaseOtp : Otp {
    override val real = true
    override val arrived = MutableStateFlow<String?>(null)
    private val auth get() = FirebaseAuth.getInstance()
    private var sentTo: String? = null
    private var id: String? = null
    private var again: PhoneAuthProvider.ForceResendingToken? = null

    override suspend fun send(screen: Activity, mobile: String): Result {
        arrived.value = null
        if (sentTo != mobile) { sentTo = mobile; id = null; again = null }
        val proof = suspendCancellableCoroutine<Any> { wait ->
            fun answer(a: Any) { if (wait.isActive) wait.resume(a) }
            val calls = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onCodeSent(newId: String, token: PhoneAuthProvider.ForceResendingToken) {
                    if (sentTo == mobile) { id = newId; again = token }
                    answer(Result.OK)
                }
                override fun onVerificationCompleted(c: PhoneAuthCredential) {
                    if (wait.isActive) answer(c) else if (sentTo == mobile) arrived.value = c.smsCode
                }
                override fun onVerificationFailed(e: FirebaseException) = answer(why(e))
            }
            val o = PhoneAuthOptions.newBuilder(auth).setPhoneNumber("+91$mobile").setTimeout(60, TimeUnit.SECONDS).setActivity(screen).setCallbacks(calls)
            again?.let(o::setForceResendingToken)
            PhoneAuthProvider.verifyPhoneNumber(o.build())
        }
        return if (proof is PhoneAuthCredential) prove(proof).let { if (it == Result.OK) Result.VERIFIED else it } else proof as Result
    }

    override suspend fun check(mobile: String, code: String): Result {
        val i = id.takeIf { sentTo == mobile } ?: return Result.EXPIRED // the app was closed in between
        return prove(PhoneAuthProvider.getCredential(i, code))
    }

    private suspend fun prove(c: PhoneAuthCredential): Result {
        val e = auth.signInWithCredential(c).failure()
        auth.signOut()
        return if (e == null) Result.OK else why(e)
    }

    private suspend fun Task<*>.failure() = suspendCancellableCoroutine<Exception?> { w ->
        addOnCompleteListener { w.resume(if (it.isSuccessful) null else it.exception ?: IllegalStateException("cancelled")) }
    }
}

internal fun why(e: Exception): Result = when {
    e is FirebaseNetworkException -> Result.NO_INTERNET
    e is FirebaseTooManyRequestsException -> Result.TOO_MANY
    e is FirebaseAuthException && e.errorCode == "ERROR_SESSION_EXPIRED" -> Result.EXPIRED
    e is FirebaseAuthException && e.errorCode == "ERROR_INVALID_VERIFICATION_CODE" -> Result.WRONG_CODE
    // Firebase is not set up for this app: fingerprint, phone sign-in, region or billing
    else -> Result.NOT_READY.also { Log.w("Otp", "${e.javaClass.simpleName} ${(e as? FirebaseAuthException)?.errorCode.orEmpty()}") }
}
