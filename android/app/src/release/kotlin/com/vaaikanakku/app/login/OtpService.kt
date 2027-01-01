package com.vaaikanakku.app.login

/** Lets nobody in until an SMS service is chosen and connected here. */
fun otpService(): Otp = object : Otp {
    override val real = true
    override suspend fun send(mobile: String) = Otp.Result.NOT_READY
    override suspend fun check(mobile: String, code: String) = Otp.Result.NOT_READY
}
