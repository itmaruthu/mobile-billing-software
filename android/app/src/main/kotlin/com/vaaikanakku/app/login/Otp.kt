package com.vaaikanakku.app.login

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Sends and checks the SMS code. */
interface Otp {
    /** False when no SMS is really sent, so the screen can say so. */
    val real: Boolean
    /** The code, when the phone could read it from the SMS by itself. */
    val arrived: StateFlow<String?> get() = NOTHING
    suspend fun send(screen: Activity, mobile: String): Result
    suspend fun check(mobile: String, code: String): Result

    /** VERIFIED: the number was proved without a code, as some phones can. */
    enum class Result { OK, VERIFIED, WRONG_CODE, EXPIRED, TOO_MANY, NO_INTERNET, NOT_READY }

    private companion object { val NOTHING = MutableStateFlow<String?>(null) }
}
