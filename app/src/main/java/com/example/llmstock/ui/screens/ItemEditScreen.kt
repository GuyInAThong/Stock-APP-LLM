package com.example.llmstock.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.llmstock.R
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import com.example.llmstock.data.model.Category
import com.example.llmstock.data.model.FreshnessDefaults
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.Store
import com.example.llmstock.ui.components.AddUnitDateDialog
import com.example.llmstock.ui.components.CameraTextPreview
import com.example.llmstock.ui.components.ExpirySection
import com.example.llmstock.ui.viewmodel.OpenFoodFactsLookupResult
import com.example.llmstock.ui.viewmodel.ItemEditUiState
import com.example.llmstock.ui.viewmodel.ItemEditViewModel
import com.example.llmstock.ui.viewmodel.untrackedQuantity
import com.example.llmstock.util.ImageStorageUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemEditScreen(
    onNavigateBack: () -> Unit,
    onNavigateToScanner: () -> Unit,
    scannedBarcode: String? = null,
    onScannedBarcodeConsumed: () -> Unit = {},
    viewModel: ItemEditViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val scannedFallbackName = stringResource(R.string.product_fallback_name, scannedBarcode.orEmpty())
    LaunchedEffect(scannedBarcode) {
        if (!scannedBarcode.isNullOrBlank()) {
            viewModel.onBarcodeScanned(scannedBarcode, fallbackName = scannedFallbackName)
            onScannedBarcodeConsumed()
        }
    }

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) onNavigateBack()
    }

    val scope = rememberCoroutineScope()
    // Kept here so the form returns to the same place after the expiry-date camera closes.
    val formScrollState = rememberScrollState()

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            pendingCameraFile?.let { file ->
                if (file.exists()) scope.launch {
                    withContext(Dispatchers.IO) { ImageStorageUtil.compressInPlace(context, file) }
                    viewModel.onImageSelected(file.absolutePath)
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, file) = ImageStorageUtil.createCameraCaptureUri(context)
            pendingCameraFile = file
            takePictureLauncher.launch(uri)
        }
    }

    // Separate from cameraPermissionLauncher above: granting this one must just let the OCR preview
    // render on the next recomposition, not launch a photo capture.
    var ocrCameraPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val ocrCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> ocrCameraPermissionGranted = granted }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                withContext(Dispatchers.IO) { ImageStorageUtil.copyUriToInternalStorage(context, uri) }
                    ?.let(viewModel::onImageSelected)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (uiState.isNewItem) R.string.add_item else R.string.edit_item))
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (!uiState.isNewItem) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        // Auto-launched right after a barcode scan: points the camera at the package to read the expiry date,
        // same OCR used by the bulk stock scanner. No manual tap needed to start it.
        if (uiState.showExpiryOcrCamera) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (ocrCameraPermissionGranted) {
                    CameraTextPreview(onTextDetected = { date -> viewModel.onExpiryOcrDetected(date) })
                } else {
                    LaunchedEffect(Unit) { ocrCameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
                }
                // The barcode lookup runs in the background while this camera is up; the user needs to know
                // right away when the scanned code was not recognized, instead of silently falling back to a
                // "Product {barcode}" placeholder name with no feedback at all.
                when (uiState.lookupResult) {
                    is OpenFoodFactsLookupResult.NotFound -> {
                        Surface(
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp, start = 16.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(stringResource(R.string.lookup_not_found), style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.barcode_catalog_limitation), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    OpenFoodFactsLookupResult.Error -> {
                        Surface(
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp, start = 16.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.lookup_failed),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                    else -> {}
                }
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(color = Color.Black.copy(alpha = 0.75f), shape = RoundedCornerShape(20.dp)) {
                        Text(
                            text = stringResource(R.string.scan_expiry_prompt, uiState.name),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { viewModel.skipExpiryOcrCamera() }) {
                        Text(stringResource(R.string.scan_expiry_manual_backup))
                    }
                }
            }
        }

        // Shown once the OCR camera found a date (or the user backed out to enter it manually).
        if (uiState.showExpiryScanDialog) {
            AddUnitDateDialog(
                item = Item(
                    id = uiState.id ?: "",
                    name = uiState.name,
                    barcode = uiState.barcode.ifBlank { null },
                    quantity = 1,
                    minQuantity = 0,
                    location = uiState.location?.id.orEmpty(),
                    imageUrl = uiState.imageUrl,
                    freshDays = uiState.freshDays
                ),
                lastExpiryDate = null,
                recognizedDate = uiState.recognizedExpiryDate,
                recognizedFreshnessDays = uiState.freshDays,
                onDateChosen = { date: String ->
                    viewModel.assignExpiry(1, date)
                    viewModel.clearRecognizedExpiryDate()
                    viewModel.hideExpiryScanDialog()
                },
                onEstimated = {
                    viewModel.assignEstimatedExpiry(1)
                    viewModel.clearRecognizedExpiryDate()
                    viewModel.hideExpiryScanDialog()
                },
                onScanExpiry = { viewModel.rescanExpiryOcr() },
                onCancel = {
                    viewModel.clearRecognizedExpiryDate()
                    viewModel.hideExpiryScanDialog()
                }
            )
        }

        // The form is not drawn over the expiry-date camera.
        if (uiState.showExpiryOcrCamera) return@Scaffold

        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            ItemEditForm(
                uiState = uiState,
                viewModel = viewModel,
                scrollState = formScrollState,
                onScanBarcode = onNavigateToScanner,
                onNavigateBack = onNavigateBack,
                onTakePhoto = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        val (uri, file) = ImageStorageUtil.createCameraCaptureUri(context)
                        pendingCameraFile = file
                        takePictureLauncher.launch(uri)
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onPickFromGallery = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.padding(innerPadding)
            )
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_item_title)) },
            text = { Text(stringResource(R.string.delete_item_confirm, uiState.name)) },
            confirmButton = {
                TextButton(onClick = { showDeleteDialog = false; viewModel.deleteItem() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemEditForm(
    uiState: ItemEditUiState,
    viewModel: ItemEditViewModel,
    scrollState: androidx.compose.foundation.ScrollState,
    onScanBarcode: () -> Unit,
    onNavigateBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(scrollState).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedTextField(
            value = uiState.name,
            onValueChange = viewModel::onNameChange,
            label = { Text(stringResource(R.string.item_name)) },
            isError = uiState.nameError,
            supportingText = if (uiState.nameError) {
                { Text(stringResource(R.string.name_required)) }
            } else null,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = uiState.barcode,
            onValueChange = viewModel::onBarcodeChange,
            label = { Text(stringResource(R.string.barcode)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = onScanBarcode) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = stringResource(R.string.scan_barcode))
                }
            }
        )

        uiState.lookupResult?.let { result ->
            when (result) {
                is OpenFoodFactsLookupResult.Success -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = stringResource(R.string.lookup_result),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(8.dp))
                            result.productName?.let { name ->
                                Text(text = name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            result.brands?.let { brands ->
                                Text(text = brands, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            result.quantity?.let { qty ->
                                Text(text = qty, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = stringResource(R.string.lookup_source, result.source.displayName),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (result.source.checkName) {
                                Text(
                                    text = stringResource(R.string.lookup_check_name),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val fallbackName = stringResource(R.string.product_fallback_name, uiState.barcode)
                                Button(onClick = { viewModel.applyLookupResult(fallbackName) }) {
                                    Text(stringResource(R.string.apply_lookup))
                                }
                            }
                        }
                    }
                }
                is OpenFoodFactsLookupResult.NotFound -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Column {
                                Text(text = stringResource(R.string.lookup_not_found), style = MaterialTheme.typography.bodyMedium)
                                Text(text = stringResource(R.string.barcode_catalog_limitation), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                OpenFoodFactsLookupResult.Error -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(text = stringResource(R.string.lookup_failed), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        Text(stringResource(R.string.location), style = MaterialTheme.typography.titleSmall)
        if (uiState.availableLocations.isEmpty()) {
            Text(
                text = stringResource(R.string.locations_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // "Undetermined" chip — selecting it clears the room.
                FilterChip(
                    selected = uiState.location == null,
                    onClick = { viewModel.onLocationChange(null) },
                    label = { Text(stringResource(R.string.location_undetermined)) }
                )
                uiState.availableLocations.forEach { loc ->
                    FilterChip(
                        selected = uiState.location?.id == loc.id,
                        onClick = { viewModel.onLocationChange(loc) },
                        label = { Text(loc.name) }
                    )
                }
            }
            if (uiState.location == null) {
                Text(
                    text = stringResource(R.string.location_undetermined_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            SubLocationPicker(
                location = uiState.location,
                subLocations = uiState.availableSubLocations,
                selected = uiState.subLocation,
                onSelect = viewModel::onSubLocationChange
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuantityStepperField(
                label = stringResource(R.string.quantity),
                value = uiState.quantity,
                onIncrement = viewModel::incrementQuantity,
                onDecrement = viewModel::decrementQuantity,
                modifier = Modifier.weight(1f)
            )
            QuantityStepperField(
                label = stringResource(R.string.min_quantity),
                value = uiState.minQuantity,
                onIncrement = viewModel::incrementMinQuantity,
                onDecrement = viewModel::decrementMinQuantity,
                modifier = Modifier.weight(1f)
            )
        }

        if (uiState.quantity > 0) {
            ExpirySection(
                itemKey = uiState.id,
                onScanExpiry = viewModel::rescanExpiryOcr,
                batches = uiState.batches.orEmpty(),
                untrackedUnits = uiState.untrackedQuantity,
                showError = uiState.expiryError,
                freshDays = uiState.freshDays,
                defaultFreshDays = FreshnessDefaults.forCategory(uiState.category),
                onFreshDaysChange = viewModel::onFreshDaysChange,
                onAssign = viewModel::assignExpiry,
                onAssignEstimated = viewModel::assignEstimatedExpiry,
                onRemoveBatch = viewModel::removeBatch,
                onUpdateBatchDates = viewModel::updateBatchDates
            )
        }

        // ---- Grocery list toggle ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = stringResource(R.string.auto_restock_label),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.auto_restock_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = uiState.autoRestock,
                onCheckedChange = viewModel::onAutoRestockChange
            )
        }

        val configuration = LocalConfiguration.current
        val currentLanguage = configuration.locales[0]?.language ?: "en"
        var categoryExpanded by remember { mutableStateOf(false) }
        val displayCategory = uiState.category.takeIf { it.isNotBlank() }?.let {
            Category.categoryForStoredValue(it).localizedName(currentLanguage)
        }.orEmpty()

        ExposedDropdownMenuBox(
            expanded = categoryExpanded,
            onExpandedChange = { categoryExpanded = it },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = displayCategory,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.category)) },
                placeholder = { Text(stringResource(R.string.select_category)) },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(),
                singleLine = true
            )
            ExposedDropdownMenu(
                expanded = categoryExpanded,
                onDismissRequest = { categoryExpanded = false }
            ) {
                Category.ALL.forEach { cat ->
                    val localized = cat.localizedName(currentLanguage)
                    DropdownMenuItem(
                        text = { Text(localized) },
                        onClick = {
                            viewModel.onCategoryChange(cat.key)
                            categoryExpanded = false
                        }
                    )
                }
            }
        }

        Text(stringResource(R.string.stores), style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Store.entries.forEach { store ->
                FilterChip(
                    selected = uiState.stores.contains(store),
                    onClick = { viewModel.toggleStore(store) },
                    label = { Text(stringResource(store.labelRes)) }
                )
            }
        }

        Text(stringResource(R.string.item_image), style = MaterialTheme.typography.titleSmall)
        if (!uiState.imageUrl.isNullOrBlank()) {
            val model: Any = File(uiState.imageUrl).takeIf { it.exists() } ?: uiState.imageUrl
            AsyncImage(
                model = model,
                contentDescription = uiState.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp))
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onTakePhoto, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.CameraAlt, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.take_photo))
            }
            OutlinedButton(onClick = onPickFromGallery, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.choose_gallery))
            }
        }
        OutlinedButton(
            onClick = viewModel::searchImagesByName,
            enabled = uiState.name.isNotBlank() && !uiState.imageSearchInProgress,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (uiState.imageSearchInProgress) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.ImageSearch, contentDescription = null)
            }
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.image_search_by_name))
        }
        uiState.imageSearchMessage?.let {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!uiState.imageUrl.isNullOrBlank()) {
            TextButton(onClick = { viewModel.onImageSelected(null) }) {
                Text(stringResource(R.string.remove_image), color = MaterialTheme.colorScheme.error)
            }
        }

        if (uiState.showingOnlineImages && uiState.onlineImages.isNotEmpty()) {
            Text(
                text = stringResource(R.string.potential_images),
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.onlineImages.forEach { imageUrl ->
                    val isSelected = uiState.imageUrl == imageUrl || uiState.selectedOnlineImage == imageUrl
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { viewModel.onOnlineImageSelected(imageUrl) }
                    ) {
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isSelected) {
                            Surface(
                                shape = RoundedCornerShape(bottomStart = 8.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(2.dp).size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { viewModel.saveItem { onNavigateBack() } },
            enabled = !uiState.isSaving,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.save))
        }
    }
}

/** Dropdown for the exact spot inside the chosen room. The first entry clears the spot. Hidden if [location] has no spots. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubLocationPicker(
    location: LocationEntity?,
    subLocations: List<SubLocationEntity>,
    selected: SubLocationEntity?,
    onSelect: (SubLocationEntity?) -> Unit
) {
    if (location == null) return
    val options = subLocations.filter { it.locationId == location.id }
    if (options.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val noneLabel = stringResource(R.string.sub_location_none)
    val shownValue = selected?.name ?: noneLabel

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = shownValue,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.sub_location)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(),
            singleLine = true
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(noneLabel) },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.name) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun QuantityStepperField(
    label: String,
    value: Int,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        modifier = modifier,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.increase_value, label))
                }
                IconButton(
                    onClick = onDecrement,
                    enabled = value > 0,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.decrease_value, label))
                }
            }
        }
    }
}

