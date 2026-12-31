package com.vaaikanakku.app.login

/** For testing only: sends nothing and accepts 123456. This file is not part of the release build. */
fun otpService(): Otp = object : Otp {
    override val real = false
    override suspend fun send(mobile: String) = Otp.Result.OK
    override suspend fun check(mobile: String, code: String) = if (code == "123456") Otp.Result.OK else Otp.Result.WRONG_CODE
}
