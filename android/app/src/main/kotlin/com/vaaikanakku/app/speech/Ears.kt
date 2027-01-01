package com.vaaikanakku.app.speech

import android.content.Context
import com.vaaikanakku.app.BuildConfig
import com.vaaikanakku.speech.SpeechToText
import com.vaaikanakku.speech.TinyAsr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.GZIPInputStream

/** Unpacks the Tamil model on first use, then opens it. */
suspend fun openEars(c: Context): SpeechToText = withContext(Dispatchers.IO) {
    val root = File(c.noBackupFilesDir, "speech")
    val dir = File(root, BuildConfig.SPEECH_VERSION).apply { mkdirs() }
    root.listFiles()?.filter { it != dir }?.forEach { it.deleteRecursively() } // the model of an older version
    fun unpack(name: String): String {
        val f = File(dir, name)
        if (!f.exists()) {
            val part = File(dir, "$name.part")
            GZIPInputStream(c.assets.open("speech/$name.bin")).use { from -> part.outputStream().use { from.copyTo(it, 1 shl 16) } }
            check(part.renameTo(f)) { "Cannot store the speech model" }
        }
        return f.path
    }
    TinyAsr(unpack("ta"), unpack("vad"), threads = fastCores())
}

/** The big cores of the phone. Small ones slow the whole group down. */
private fun fastCores(): Int {
    val speeds = (0 until Runtime.getRuntime().availableProcessors()).mapNotNull {
        runCatching { File("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrNull()
    }
    val top = speeds.maxOrNull() ?: return 2
    return speeds.count { it * 10 >= top * 9 }.coerceIn(1, 4)
}
