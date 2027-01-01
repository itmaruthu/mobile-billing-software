package com.vaaikanakku.app.login

import android.app.Activity

/** A release build without google-services.json lets nobody in. */
fun withoutSms(): Otp = object : Otp {
    override val real = true
    override suspend fun send(screen: Activity, mobile: String) = Otp.Result.NOT_READY
    override suspend fun check(mobile: String, code: String) = Otp.Result.NOT_READY
}
