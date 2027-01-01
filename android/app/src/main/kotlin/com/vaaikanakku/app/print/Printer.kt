package com.vaaikanakku.app.print

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.content.ActivityNotFoundException
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class PrinterName(val address: String, val name: String)

/** The standard serial service every 58 mm Bluetooth receipt printer offers. */
private val SERIAL = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

@SuppressLint("MissingPermission") // the screen asks before calling
class Printer(private val c: Context) {
    private val radio get() = c.getSystemService(BluetoothManager::class.java)?.adapter

    /** Paired devices, those that call themselves printers first. */
    fun paired(): List<PrinterName> = radio?.bondedDevices.orEmpty()
        .sortedByDescending { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.IMAGING }
        .map { PrinterName(it.address, it.name ?: it.address) }

    suspend fun print(address: String, picture: Bitmap): Boolean = withContext(Dispatchers.IO) {
        val device: BluetoothDevice = radio?.takeIf { it.isEnabled }?.getRemoteDevice(address) ?: return@withContext false
        val data = picture.toPrinter()
        try {
            device.createRfcommSocketToServiceRecord(SERIAL).use { s ->
                s.connect()
                for (from in data.indices step CHUNK) {
                    s.outputStream.write(data, from, minOf(CHUNK, data.size - from))
                    delay(20) // cheap printers drop data that comes faster than they print
                }
                s.outputStream.flush()
                delay(800) // closing at once cuts off the last lines
            }
            true
        } catch (e: IOException) { false }
    }

    private companion object { const val CHUNK = 1024 }
}

/** Opens WhatsApp with the bill picture; if it is not there, any app that takes pictures. */
suspend fun sendPicture(c: Context, picture: Bitmap, billNo: Long) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(c.cacheDir, "bills").apply { deleteRecursively(); mkdirs() }
        // White edges and double size: WhatsApp shrinks and crops small pictures.
        val big = Bitmap.createBitmap(picture.width * 2 + 80, picture.height * 2 + 80, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(big).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(picture, null, android.graphics.Rect(40, 40, 40 + picture.width * 2, 40 + picture.height * 2), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        }
        File(dir, "bill-$billNo.png").also { f -> f.outputStream().use { big.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val send = Intent(Intent.ACTION_SEND).setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(c, "${c.packageName}.files", file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    for (app in listOf("com.whatsapp", "com.whatsapp.w4b")) try { c.startActivity(Intent(send).setPackage(app)); return } catch (e: ActivityNotFoundException) { continue }
    c.startActivity(Intent.createChooser(send, null))
}
