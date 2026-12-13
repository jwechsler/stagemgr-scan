package org.theaterwit.stagemgrscan.camera

import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

/**
 * Looks for QR codes in camera frames with ML Kit's bundled model (built into the app, so it
 * works on a phone without Google Play services or a Google account). Calls [onQr] on the main
 * thread with the text of each QR found; callers decide whether to act on repeats.
 *
 * Never logs the decoded text: a ticket code is as good as the ticket.
 */
class QrAnalyzer(private val onQr: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val scanner: BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
    )

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        scanner.process(input)
            .addOnSuccessListener { barcodes ->
                barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }?.let(onQr)
            }
            .addOnFailureListener { e -> Log.w(LOG_TAG, "QR detection failed on a frame", e) }
            // The camera sends no new frame until this one is closed.
            .addOnCompleteListener { imageProxy.close() }
    }

    fun close() {
        scanner.close()
    }

    private companion object {
        const val LOG_TAG = "StagemgrScanCamera"
    }
}
