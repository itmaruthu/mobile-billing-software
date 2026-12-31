package com.vaaikanakku.app.login

/** Sends and checks the SMS code. The debug build has a stand-in; the release build needs a real SMS service. */
interface Otp {
    /** False when no SMS is really sent, so the screen can say so. */
    val real: Boolean
    suspend fun send(mobile: String): Result
    suspend fun check(mobile: String, code: String): Result

    enum class Result { OK, WRONG_CODE, NO_INTERNET, NOT_READY }
}
