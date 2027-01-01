package com.vaaikanakku.app.scan

import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/** Camera view that reports each barcode once until it has been out of sight for [AWAY_MS]. */
@OptIn(ExperimentalGetImage::class)
@Composable
fun Scanner(modifier: Modifier, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val tell by rememberUpdatedState(onCode)
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(owner) {
        val work = Executors.newSingleThreadExecutor()
        val reader = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(
            Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E, Barcode.FORMAT_CODE_128).build())
        val seen = Repeats(AWAY_MS)
        val ready = ProcessCameraProvider.getInstance(context)
        var gone = false
        ready.addListener({
            if (gone) return@addListener
            val preview = Preview.Builder().build().apply { surfaceProvider = view.surfaceProvider }
            val look = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            look.setAnalyzer(work) { frame ->
                val image = frame.image
                if (image == null) { frame.close(); return@setAnalyzer }
                reader.process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
                    .addOnSuccessListener { found -> found.mapNotNull { it.rawValue }.distinct().filter { seen.isNew(it, System.currentTimeMillis()) }.forEach { tell(it) } }
                    .addOnCompleteListener { frame.close() }
            }
            ready.get().apply { unbindAll(); bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, look) }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            gone = true
            if (ready.isDone) ready.get().unbindAll()
            reader.close()
            work.shutdown()
        }
    }
    AndroidView({ view }, modifier)
}

private const val AWAY_MS = 1200L

/** The camera sees the same packet many times a second. */
class Repeats(private val away: Long) {
    private val last = mutableMapOf<String, Long>()
    fun isNew(code: String, now: Long): Boolean {
        val before = last.put(code, now)
        return before == null || now - before > away
    }
}
