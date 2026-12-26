package com.example.llmstock.ui.components

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.llmstock.util.TextRecognitionUtil
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

/**
 * Camera preview that feeds frames to ML Kit Text Recognition and calls [onTextDetected] once with the
 * first expiry date found. Shared by the bulk stock scanner and the item editor's post-scan expiry prompt.
 */
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
fun CameraTextPreview(
    onTextDetected: (String) -> Unit,
    onRescanReady: ((() -> Unit) -> Unit) = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val textRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    var detected by remember { mutableStateOf(false) }
    // Holds the bound provider so it can be unbound on dispose (the analyzer must not outlive the executor).
    val providerHolder = remember { arrayOfNulls<ProcessCameraProvider>(1) }
    LaunchedEffect(Unit) { onRescanReady { detected = false } }
    DisposableEffect(Unit) {
        onDispose {
            providerHolder[0]?.unbindAll()
            cameraExecutor.shutdown()
            textRecognizer.close()
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                // The preview may already be gone (user backed out before the camera was ready).
                if (cameraExecutor.isShutdown) return@addListener
                val provider = future.get()
                providerHolder[0] = provider
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                    .also { ia ->
                        ia.setAnalyzer(cameraExecutor) { proxy ->
                            val mediaImage = proxy.image
                            if (mediaImage != null && !detected) {
                                val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                                textRecognizer.process(image)
                                    .addOnSuccessListener { visionText ->
                                        if (!detected) {
                                            val date = TextRecognitionUtil.parseExpiryDate(visionText.text)
                                            if (date != null) { detected = true; onTextDetected(date) }
                                        }
                                    }
                                    .addOnCompleteListener { proxy.close() }
                            } else {
                                proxy.close()
                            }
                        }
                    }
                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                } catch (e: Exception) {
                    android.util.Log.e("OCRCamera", "bind failed", e)
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}
