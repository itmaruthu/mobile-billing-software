package com.vaaikanakku.app

import android.app.Application
import com.vaaikanakku.app.data.Settings
import com.vaaikanakku.app.data.Shop
import com.vaaikanakku.app.data.ShopDb
import com.vaaikanakku.app.login.Otp
import com.vaaikanakku.app.login.otpService
import com.vaaikanakku.app.speech.Recorder
import com.vaaikanakku.app.speech.openEars
import com.vaaikanakku.speech.SpeechToText

open class App : Application() {
    open val shop by lazy { Shop(ShopDb.open(this)) }
    val settings by lazy { Settings(this) }
    open val otp: Otp by lazy { otpService() }
    open fun recorder() = Recorder()
    open suspend fun ears(): SpeechToText = openEars(this)
}
