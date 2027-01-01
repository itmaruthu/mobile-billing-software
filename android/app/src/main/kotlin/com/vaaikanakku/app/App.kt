package com.vaaikanakku.app

import android.app.Application
import android.content.Intent
import com.vaaikanakku.app.data.Backup
import com.vaaikanakku.app.data.Settings
import com.vaaikanakku.app.data.Shop
import com.vaaikanakku.app.data.ShopDb
import com.vaaikanakku.app.login.Otp
import com.vaaikanakku.app.login.otpService
import com.vaaikanakku.app.speech.Recorder
import com.vaaikanakku.app.speech.openEars
import com.vaaikanakku.speech.SpeechToText

open class App : Application() {
    private val db by lazy { Backup.finish(this, settings); ShopDb.open(this) }
    val shop by lazy { Shop(db) }
    val backup by lazy { Backup(this, db, settings) }
    val settings by lazy { Settings(this) }
    open val otp: Otp by lazy { otpService(this) }
    open fun recorder() = Recorder()
    /** A restored book is put in place while the app starts. */
    open fun restart() {
        startActivity(Intent.makeRestartActivityTask(packageManager.getLaunchIntentForPackage(packageName)!!.component))
        Runtime.getRuntime().exit(0)
    }
    open suspend fun ears(): SpeechToText = openEars(this)
}
