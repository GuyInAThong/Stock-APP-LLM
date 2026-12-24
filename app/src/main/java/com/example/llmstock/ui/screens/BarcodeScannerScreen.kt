package com.example.llmstock.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.llmstock.data.model.Item
import com.example.llmstock.ui.components.AddUnitDateDialog
import com.example.llmstock.ui.components.PickBatchDialog
import com.example.llmstock.ui.viewmodel.StockScanResult
import com.example.llmstock.ui.viewmodel.StockScanViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.llmstock.R
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.example.llmstock.util.TextRecognitionUtil
import java.util.concurrent.Executors

enum class ScanMode { ADD, REMOVE }
enum class FrameMode { BARCODE, EXPIRY_OCR }

private const val SCAN_COOLDOWN_MS = 2000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarcodeScannerScreen(
    onBarcodeDetected: (String) -> Unit,
    onUnknownBarcode: (String) -> Unit = {},
    adjustStock: Boolean = false,
    onNavigateBack: () -> Unit,
    stockScanViewModel: StockScanViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var scanMode by remember { mutableStateOf(ScanMode.ADD) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var resumeScanning by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingAdd by remember { mutableStateOf<Item?>(null) }
    var pendingRemove by remember { mutableStateOf<Item?>(null) }
    var lastExpiryDate by remember { mutableStateOf<String?>(null) }
    var recognizedDate by remember { mutableStateOf<String?>(null) }
    var recognizedFreshnessDays by remember { mutableStateOf<Int?>(null) }
    var frameMode by remember { mutableStateOf(FrameMode.BARCODE) }
    var ocrResult by remember { mutableStateOf<String?>(null) }  // date found in expiry-OCR mode
    val scope = rememberCoroutineScope()
    val addedFormat = stringResource(R.string.scan_added_stock)
    val removedFormat = stringResource(R.string.scan_removed_stock)
    val nothingToRemoveFormat = stringResource(R.string.scan_nothing_to_remove)

    // Shows the outcome, then waits out the cooldown so a barcode left in frame is not counted repeatedly.
    suspend fun finishScan(result: StockScanResult) {
        when (result) {
            is StockScanResult.Adjusted -> {
                val format = if (result.delta > 0) addedFormat else removedFormat
                statusMessage = format.format(result.item.name, result.item.quantity)
                // Auto-set freshness from OCR if recognized and not user-set
                if (result.delta > 0 && recognizedFreshnessDays != null) {
                    result.item.barcode?.let {
                        stockScanViewModel.updateItemFreshnessIfRecognized(it, recognizedFreshnessDays)
                    }
                    Log.d("OCR", "Updated freshness: ${result.item.name} = $recognizedFreshnessDays days")
                }
                delay(SCAN_COOLDOWN_MS)
                resumeScanning?.invoke()
            }
            is StockScanResult.Unknown -> onUnknownBarcode(result.barcode)
        }
    }

    fun cancelPending() {
        pendingAdd = null
        pendingRemove = null
        scope.launch {
            delay(SCAN_COOLDOWN_MS)
            resumeScanning?.invoke()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.scan_barcode)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (hasCameraPermission) {
                        IconButton(onClick = {
                            torchEnabled = !torchEnabled
                            cameraRef?.cameraControl?.enableTorch(torchEnabled)
                        }) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = stringResource(R.string.toggle_flash)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        pendingAdd?.let { item ->
            if (frameMode == FrameMode.EXPIRY_OCR) {
                // Show camera with OCR mode active; overlay a prompt and a "back to manual" button.
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (hasCameraPermission) {
                        CameraTextPreview(
                            onTextDetected = { date ->
                                ocrResult = date
                                recognizedDate = date
                                frameMode = FrameMode.BARCODE  // return to dialog
                            },
                            onRescanReady = { resumeScanning = it }
                        )
                    }
                    Column(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(color = Color.Black.copy(alpha = 0.75f), shape = RoundedCornerShape(20.dp)) {
                            Text(
                                text = stringResource(R.string.scan_expiry_prompt, item.name),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { frameMode = FrameMode.BARCODE }) {
                            Text(stringResource(R.string.scan_expiry_manual_backup))
                        }
                    }
                }
            } else {
                AddUnitDateDialog(
                    item = item,
                    lastExpiryDate = lastExpiryDate,
                    recognizedDate = recognizedDate,
                    recognizedFreshnessDays = recognizedFreshnessDays,
                    onDateChosen = { date ->
                        pendingAdd = null
                        lastExpiryDate = date
                        recognizedDate = null
                        recognizedFreshnessDays = null
                        ocrResult = null
                        scope.launch { item.barcode?.let { finishScan(stockScanViewModel.addUnit(it, date)) } }
                    },
                    onEstimated = {
                        pendingAdd = null
                        recognizedDate = null
                        recognizedFreshnessDays = null
                        ocrResult = null
                        scope.launch { item.barcode?.let { finishScan(stockScanViewModel.addEstimatedUnit(it)) } }
                    },
                    onScanExpiry = { frameMode = FrameMode.EXPIRY_OCR },
                    onCancel = ::cancelPending
                )
            }
        }
        pendingRemove?.let { item ->
            PickBatchDialog(
                item = item,
                onChosen = { batchId ->
                    pendingRemove = null
                    scope.launch { finishScan(stockScanViewModel.removeUnitFromBatch(item, batchId)) }
                },
                onCancel = ::cancelPending
            )
        }
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (hasCameraPermission) {
                CameraBarcodePreview(
                    onBarcodeDetected = { barcode ->
                        if (!adjustStock) {
                            onBarcodeDetected(barcode)
                            return@CameraBarcodePreview
                        }
                        scope.launch {
                            val item = stockScanViewModel.findItem(barcode)
                            when {
                                item == null -> onUnknownBarcode(barcode.trim())
                                // Adding needs an expiry date: ask first; scanning stays paused meanwhile.
                                scanMode == ScanMode.ADD -> pendingAdd = item
                                item.quantity <= 0 -> {
                                    statusMessage = nothingToRemoveFormat.format(item.name)
                                    delay(SCAN_COOLDOWN_MS)
                                    resumeScanning?.invoke()
                                }
                                // Several batches: ask which one to take from.
                                item.needsBatchChoice -> pendingRemove = item
                                else -> finishScan(stockScanViewModel.removeUnit(barcode))
                            }
                        }
                    },
                    onCameraBound = { cameraRef = it },
                    onResumeReady = { resumeScanning = it }
                )
                Box(
                    modifier = Modifier
                        .size(260.dp, 160.dp)
                        .align(Alignment.Center)
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                )
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (statusMessage != null) {
                        Surface(color = Color.Black.copy(alpha = 0.75f), shape = RoundedCornerShape(20.dp)) {
                            Text(
                                text = statusMessage.orEmpty(),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (adjustStock) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilterChip(
                            selected = scanMode == ScanMode.ADD,
                            onClick = { scanMode = ScanMode.ADD },
                            label = { Text(stringResource(R.string.scan_mode_add)) },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) }
                        )
                        FilterChip(
                            selected = scanMode == ScanMode.REMOVE,
                            onClick = { scanMode = ScanMode.REMOVE },
                            label = { Text(stringResource(R.string.scan_mode_remove)) },
                            leadingIcon = { Icon(Icons.Default.Remove, contentDescription = null) }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(stringResource(R.string.camera_permission_required), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text(stringResource(R.string.grant_permission))
                    }
                }
            }
        }
    }
}

/** Camera preview that feeds frames to ML Kit Text Recognition and calls [onTextDetected] on the first date found. */
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
private fun CameraTextPreview(
    onTextDetected: (String) -> Unit,
    onRescanReady: ((() -> Unit) -> Unit) = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val textRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    var detected by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { onRescanReady { detected = false } }
    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown(); textRecognizer.close() }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                val provider = future.get()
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

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
private fun CameraBarcodePreview(
    onBarcodeDetected: (String) -> Unit,
    onCameraBound: (Camera) -> Unit,
    onResumeReady: ((() -> Unit) -> Unit) = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_CODABAR,         // Medication, food products
                Barcode.FORMAT_PDF417           // Medical devices, complex barcodes
            )
            .build()
        BarcodeScanning.getClient(options)
    }
    var detected by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        onResumeReady { detected = false }
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
            barcodeScanner.close()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            val mediaImage = imageProxy.image
                            if (mediaImage != null && !detected) {
                                val image = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees
                                )
                                barcodeScanner.process(image)
                                    .addOnSuccessListener { barcodes ->
                                        val value = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                        if (!value.isNullOrBlank() && !detected) {
                                            detected = true
                                            onBarcodeDetected(value)
                                        }
                                    }
                                    .addOnFailureListener { e ->
                                        Log.e("BarcodeScanner", "Barcode analysis failed", e)
                                    }
                                    .addOnCompleteListener { imageProxy.close() }
                            } else {
                                imageProxy.close()
                            }
                        }
                    }

                try {
                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                    onCameraBound(camera)
                } catch (e: Exception) {
                    Log.e("BarcodeScanner", "Camera binding failed", e)
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

