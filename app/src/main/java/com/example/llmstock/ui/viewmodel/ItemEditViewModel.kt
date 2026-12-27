package com.example.llmstock.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.R
import com.example.llmstock.api.BarcodeLookupService
import com.example.llmstock.api.ImageSearchService
import com.example.llmstock.api.LookupSource
import com.example.llmstock.data.local.StoreListConverter
import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.Category
import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.FreshnessDefaults
import com.example.llmstock.util.IsoDate
import com.example.llmstock.data.model.assignDatedUnits
import com.example.llmstock.data.model.trimBatchesToTotal
import com.example.llmstock.data.model.updateBatchDates
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import com.example.llmstock.data.model.Store
import com.example.llmstock.data.repository.LocationRepository
import com.example.llmstock.data.repository.StockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

data class ItemEditUiState(
    val id: String? = null,
    val isNewItem: Boolean = true,
    val name: String = "",
    val barcode: String = "",
    val quantity: Int = 1,
    val minQuantity: Int = 0,
    /** The room this item is filed in; null = not assigned to any room yet. */
    val location: LocationEntity? = null,
    /** Exact spot inside [location]; null = not set. Cleared when the location changes to another one. */
    val subLocation: SubLocationEntity? = null,
    /** All user-defined rooms, for the picker. */
    val availableLocations: List<LocationEntity> = emptyList(),
    /** All user-defined spots, for the picker (filtered to [location] by the UI). */
    val availableSubLocations: List<SubLocationEntity> = emptyList(),
    val category: String = "",
    val stores: List<Store> = emptyList(),
    val imageUrl: String? = null,
    val onlineImageUrl: String? = null,
    /** Carried through unchanged so saving the form never drops an item's expiry batches. */
    val batches: List<Batch>? = null,
    /** Freshness period for undated products; null = category default. Edited in the item editor and in Settings. */
    val freshDays: Int? = null,
    /** Whether this item appears on the shopping list when it is low or out. */
    val autoRestock: Boolean = true,
    /** Undated units the item already had when it was opened; those are grandfathered, new ones are not. */
    val originalUntracked: Int = 0,
    val expiryError: Boolean = false,
    val selectedOnlineImage: String? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isDeleted: Boolean = false,
    val nameError: Boolean = false,
    val lookupInProgress: Boolean = false,
    val lookupResult: OpenFoodFactsLookupResult? = null,
    val onlineImages: List<String> = emptyList(),
    val showingOnlineImages: Boolean = false,
    val imageSearchInProgress: Boolean = false,
    /** String resource explaining why a picture search showed nothing; null = nothing to say. */
    val imageSearchMessage: Int? = null,
    /** If true, show the expiry date dialog after barcode scan */
    val showExpiryScanDialog: Boolean = false,
    /** If true, the OCR camera is active (auto-launched right after a barcode scan). */
    val showExpiryOcrCamera: Boolean = false,
    /** Date the OCR camera found, if any; shown as a priority button in the expiry dialog. */
    val recognizedExpiryDate: String? = null
)

/** Units in the form that belong to no dated batch. */
val ItemEditUiState.untrackedQuantity: Int
    get() = (quantity - batches.orEmpty().sumOf { it.quantity }).coerceAtLeast(0)

/**
 * Expiry dates are mandatory, but undated units that already existed (legacy stock) are grandfathered:
 * saving is only blocked when the form would add more undated units than the item had when opened.
 */
val ItemEditUiState.hasUnacceptableUndatedUnits: Boolean
    get() = untrackedQuantity > originalUntracked

/**
 * When "Good for (days)" is filled in, gives newly added undated units an estimated date ([today] + that period)
 * so the user needs no extra step. Grandfathered undated units stay as they are.
 */
fun ItemEditUiState.withAutoEstimatedDates(today: String): ItemEditUiState {
    val days = freshDays ?: return this
    val newUndated = untrackedQuantity - originalUntracked
    if (newUndated <= 0) return this
    val until = IsoDate.addDays(today, days) ?: return this
    val result = assignDatedUnits(quantity, batches, newUndated, until, DateType.ESTIMATED, today)
    return copy(quantity = result.total, batches = result.batches, expiryError = false)
}

sealed class OpenFoodFactsLookupResult {
    data class Success(
        val productName: String?,
        val imageUrl: String?,
        val brands: String?,
        val quantity: String?,
        val isApplied: Boolean = false,
        /** Catalog the product came from; shown so the user knows how far to trust the name. */
        val source: LookupSource = LookupSource.OPEN_FOOD_FACTS
    ) : OpenFoodFactsLookupResult()
    data object NotFound : OpenFoodFactsLookupResult()
    data object Error : OpenFoodFactsLookupResult()
}

@HiltViewModel
class ItemEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: StockRepository,
    private val locationRepository: LocationRepository,
    private val barcodeLookup: BarcodeLookupService,
    private val imageSearch: ImageSearchService
) : ViewModel() {

    private val itemIdArg: String? = savedStateHandle.get<String>("itemId")
    private val initialLocationArg: String? = savedStateHandle.get<String>("location")
    private val initialBarcodeArg: String? = savedStateHandle.get<String>("barcode")

    private val _uiState = MutableStateFlow(ItemEditUiState())
    val uiState: StateFlow<ItemEditUiState> = _uiState.asStateFlow()

    private var lookupJob: Job? = null

    init {
        viewModelScope.launch {
            val allLocations = locationRepository.getLocations().first()
            val allSubLocations = locationRepository.getSubLocations().first()
            _uiState.update { it.copy(availableLocations = allLocations, availableSubLocations = allSubLocations) }

            if (!itemIdArg.isNullOrBlank() && itemIdArg != "new") {
                loadItem(itemIdArg, allLocations, allSubLocations)
            } else {
                val defaultLoc = initialLocationArg?.let { argId -> allLocations.firstOrNull { it.id == argId } }
                val initialBarcode = initialBarcodeArg.orEmpty()
                _uiState.update {
                    it.copy(
                        isNewItem = true,
                        location = defaultLoc,
                        barcode = initialBarcode
                    )
                }
                if (initialBarcode.isNotBlank()) {
                    lookupBarcodeOnline(initialBarcode, autoApply = true)
                    _uiState.update { it.copy(showExpiryOcrCamera = true) }
                }
            }
        }
    }

    private fun loadItem(id: String, allLocations: List<LocationEntity>, allSubLocations: List<SubLocationEntity>) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val existing = repository.getItemById(id)
            if (existing != null) {
                val loadedLocation = allLocations.firstOrNull { it.id == existing.location }
                val loadedSubLocation = allSubLocations.firstOrNull {
                    it.id == existing.subLocation && it.locationId == loadedLocation?.id
                }
                _uiState.update {
                    it.copy(
                        id = existing.id,
                        isNewItem = false,
                        name = existing.name,
                        barcode = existing.barcode.orEmpty(),
                        quantity = existing.quantity,
                        minQuantity = existing.minQuantity,
                        location = loadedLocation,
                        subLocation = loadedSubLocation,
                        category = existing.category.orEmpty(),
                        stores = existing.storeList,
                        imageUrl = existing.imageUrl,
                        onlineImageUrl = existing.onlineImageUrl,
                        batches = existing.batches,
                        freshDays = existing.freshDays,
                        autoRestock = existing.autoRestock,
                        originalUntracked = existing.untrackedQuantity,
                        isLoading = false
                    )
                }
            } else {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun onNameChange(value: String) {
        _uiState.update { it.copy(name = value, nameError = false) }
    }

    fun onBarcodeChange(value: String) {
        _uiState.update { it.copy(barcode = value) }
        val trimmed = value.trim()
        if (trimmed.length >= 8) {
            lookupBarcodeOnline(trimmed, debounceMs = 350L)
        } else if (trimmed.isEmpty()) {
            lookupJob?.cancel()
            _uiState.update {
                it.copy(
                    lookupInProgress = false,
                    lookupResult = null,
                    onlineImages = emptyList(),
                    showingOnlineImages = false
                )
            }
        }
    }

    /** [fallbackName] is supplied by the screen (translated) and used only when the catalog has no usable name. */
    fun onBarcodeScanned(barcode: String, fallbackName: String? = null) {
        val trimmed = barcode.trim()
        _uiState.update { it.copy(barcode = trimmed) }
        if (trimmed.isNotBlank()) {
            lookupBarcodeOnline(trimmed, debounceMs = 0L, autoApply = true, fallbackName = fallbackName)
            // Jump straight into the OCR camera so the user isn't asked to tap "Scan expiry date" manually.
            // Not needed when "Good for (days)" is filled in: saving dates the new units from it.
            _uiState.update { it.copy(showExpiryOcrCamera = it.freshDays == null) }
        }
    }

    fun onQuantityChange(value: Int) {
        setQuantity(value)
    }

    /** Changes the total and keeps batches consistent (a lower total trims the soonest-expiring batches first). */
    private fun setQuantity(value: Int) {
        _uiState.update {
            val total = value.coerceAtLeast(0)
            it.copy(quantity = total, batches = trimBatchesToTotal(it.batches, total), expiryError = false)
        }
    }

    /** Text-field input for the freshness period: digits only, blank clears it, capped at the maximum. */
    fun onAutoRestockChange(enabled: Boolean) {
        _uiState.update { it.copy(autoRestock = enabled) }
    }

    fun onFreshDaysChange(text: String) {
        val digits = text.filter { it.isDigit() }.take(4)
        val value = digits.toIntOrNull()?.takeIf { it > 0 }?.coerceAtMost(FreshnessDefaults.MAX_DAYS)
        _uiState.update { it.copy(freshDays = value) }
    }

    /** Gives [units] of the currently undated units an estimated date: today + the freshness period. */
    fun assignEstimatedExpiry(units: Int) {
        val state = _uiState.value
        val days = state.freshDays ?: FreshnessDefaults.forCategory(state.category) ?: return
        val today = IsoDate.today()
        val until = IsoDate.addDays(today, days) ?: return
        _uiState.update {
            val result = assignDatedUnits(
                it.quantity, it.batches, units.coerceAtMost(it.untrackedQuantity), until, DateType.ESTIMATED, today
            )
            it.copy(quantity = result.total, batches = result.batches, expiryError = false)
        }
    }

    /** Gives [units] of the currently undated units the expiry date [isoDate]. */
    fun assignExpiry(units: Int, isoDate: String) {
        _uiState.update {
            val result = assignDatedUnits(
                it.quantity, it.batches, units.coerceAtMost(it.untrackedQuantity), isoDate,
                DateType.PRINTED, IsoDate.today()
            )
            it.copy(quantity = result.total, batches = result.batches, expiryError = false)
        }
    }

    /**
     * Sets bought/opened dates on [units] units of a batch (splitting them off when fewer than the batch).
     * An estimated batch's expiry is recalculated from the opened date, or the bought date when unopened.
     */
    fun updateBatchDates(batchId: String, units: Int, bought: String?, opened: String?) {
        _uiState.update { state ->
            val period = state.freshDays ?: FreshnessDefaults.forCategory(state.category)
            val updated = updateBatchDates(
                state.batches.orEmpty(), batchId, units, bought, opened, period, IsoDate.today()
            )
            state.copy(batches = updated.ifEmpty { null })
        }
    }

    /** Removes a dated batch; its units become undated again (and need a date before saving). */
    fun removeBatch(batchId: String) {
        _uiState.update { state ->
            state.copy(batches = state.batches.orEmpty().filter { it.id != batchId }.ifEmpty { null }, expiryError = false)
        }
    }

    fun onMinQuantityChange(value: Int) {
        _uiState.update { it.copy(minQuantity = value.coerceAtLeast(0)) }
    }

    fun incrementQuantity() {
        setQuantity(_uiState.value.quantity + 1)
    }

    fun decrementQuantity() {
        setQuantity(_uiState.value.quantity - 1)
    }

    fun incrementMinQuantity() {
        _uiState.update { it.copy(minQuantity = (it.minQuantity + 1).coerceAtLeast(0)) }
    }

    fun decrementMinQuantity() {
        _uiState.update { it.copy(minQuantity = (it.minQuantity - 1).coerceAtLeast(0)) }
    }

    /** Changing the room drops a spot that belongs to the old room, so an item is never filed somewhere impossible. */
    fun onLocationChange(location: LocationEntity?) {
        _uiState.update {
            val validSub = it.subLocation?.takeIf { sub -> sub.locationId == location?.id }
            it.copy(location = location, subLocation = validSub)
        }
    }

    /** Sets the exact spot; null clears it. A spot from another room is ignored. */
    fun onSubLocationChange(subLocation: SubLocationEntity?) {
        _uiState.update {
            val validSub = subLocation?.takeIf { sub -> sub.locationId == it.location?.id }
            it.copy(subLocation = validSub)
        }
    }

    fun onCategoryChange(value: String) {
        _uiState.update { it.copy(category = value) }
    }

    fun onImageSelected(imagePath: String?) {
        _uiState.update { it.copy(imageUrl = imagePath, selectedOnlineImage = null) }
    }

    fun toggleStore(store: Store) {
        _uiState.update {
            val current = it.stores
            if (current.contains(store)) {
                it.copy(stores = current - store)
            } else {
                it.copy(stores = current + store)
            }
        }
    }

    fun onOnlineImageSelected(imageUrl: String) {
        _uiState.update {
            it.copy(
                imageUrl = imageUrl,
                onlineImageUrl = imageUrl,
                selectedOnlineImage = imageUrl
            )
        }
    }

    /** Looks for pictures by the typed name, for items without a barcode. The user picks one; nothing is applied. */
    fun searchImagesByName() {
        val name = _uiState.value.name.trim()
        if (name.isEmpty() || _uiState.value.imageSearchInProgress) return
        viewModelScope.launch {
            _uiState.update { it.copy(imageSearchInProgress = true, imageSearchMessage = null) }
            try {
                val images = imageSearch.search(name, Locale.getDefault().language)
                _uiState.update {
                    it.copy(
                        onlineImages = images,
                        showingOnlineImages = images.isNotEmpty(),
                        imageSearchMessage = if (images.isEmpty()) R.string.image_search_empty else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("ImageSearch", "Picture search failed", e)
                _uiState.update { it.copy(imageSearchMessage = R.string.image_search_failed) }
            } finally {
                _uiState.update { it.copy(imageSearchInProgress = false) }
            }
        }
    }

    fun toggleOnlineImages(show: Boolean) {
        _uiState.update { it.copy(showingOnlineImages = show) }
    }

    fun lookupBarcodeOnline(
        barcode: String = _uiState.value.barcode,
        debounceMs: Long = 0L,
        autoApply: Boolean = false,
        fallbackName: String? = null
    ) {
        val trimmed = barcode.trim()
        if (trimmed.isBlank()) return
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.update { it.copy(lookupInProgress = true, lookupResult = null) }
            try {
                val product = barcodeLookup.lookup(trimmed)
                if (product != null) {
                    val images = product.imageUrls
                    val success = OpenFoodFactsLookupResult.Success(
                        productName = product.name,
                        imageUrl = images.firstOrNull(),
                        brands = product.brands,
                        quantity = product.quantity,
                        isApplied = false,
                        source = product.source
                    )
                    _uiState.update {
                        it.copy(
                            lookupInProgress = false,
                            onlineImages = images,
                            showingOnlineImages = images.isNotEmpty(),
                            lookupResult = success
                        )
                    }
                    // Auto-apply on scan: populates name/image immediately so the user doesn't need to tap Apply.
                    if (autoApply) {
                        _uiState.update { state ->
                            val resolvedName = success.productName?.takeIf { it.isNotBlank() }
                                ?: success.brands?.takeIf { it.isNotBlank() }
                                ?: state.name.takeIf { it.isNotBlank() }
                                ?: fallbackName
                                ?: trimmed
                            val resolvedImage = success.imageUrl ?: state.imageUrl
                            state.copy(
                                name = resolvedName,
                                nameError = false,
                                imageUrl = resolvedImage,
                                onlineImageUrl = resolvedImage ?: state.onlineImageUrl,
                                lookupResult = success.copy(isApplied = true)
                            )
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            lookupInProgress = false,
                            onlineImages = emptyList(),
                            showingOnlineImages = false,
                            lookupResult = OpenFoodFactsLookupResult.NotFound
                        )
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("BarcodeLookup", "Lookup failed for $trimmed", e)
                _uiState.update {
                    it.copy(
                        lookupInProgress = false,
                        lookupResult = OpenFoodFactsLookupResult.Error
                    )
                }
            }
        }
    }

    /** [fallbackName] is supplied by the screen so it is translated; used only when the catalog has no usable name. */
    fun applyLookupResult(fallbackName: String) {
        val state = _uiState.value
        val result = state.lookupResult
        if (result is OpenFoodFactsLookupResult.Success) {
            val resolvedName = result.productName?.takeIf { it.isNotBlank() }
                ?: result.brands?.takeIf { it.isNotBlank() }
                ?: state.name.takeIf { it.isNotBlank() }
                ?: fallbackName
            val resolvedImage = state.selectedOnlineImage
                ?: result.imageUrl
                ?: state.onlineImages.firstOrNull()
                ?: state.imageUrl
            _uiState.update {
                it.copy(
                    name = resolvedName,
                    nameError = false,
                    imageUrl = resolvedImage,
                    onlineImageUrl = resolvedImage ?: it.onlineImageUrl,
                    selectedOnlineImage = resolvedImage ?: it.selectedOnlineImage,
                    lookupResult = result.copy(isApplied = true)
                )
            }
        }
    }

    fun saveItem(onComplete: () -> Unit) {
        val state = _uiState.value.withAutoEstimatedDates(IsoDate.today())
        val trimmedName = state.name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(nameError = true) }
            return
        }
        if (state.hasUnacceptableUndatedUnits) {
            _uiState.update { it.copy(expiryError = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val item = Item(
                id = state.id ?: UUID.randomUUID().toString(),
                name = trimmedName,
                barcode = state.barcode.trim().ifBlank { null },
                quantity = state.quantity.coerceAtLeast(0),
                minQuantity = state.minQuantity.coerceAtLeast(0),
                location = state.location?.id.orEmpty(),
                subLocation = state.subLocation?.takeIf { it.locationId == state.location?.id }?.id,
                imageUrl = state.imageUrl,
                category = state.category.trim().takeIf { it.isNotBlank() }?.let(Category::keyForStoredValue),
                stores = StoreListConverter.storesToString(state.stores),
                onlineImageUrl = state.onlineImageUrl,
                lastUpdated = System.currentTimeMillis(),
                batches = state.batches,
                freshDays = state.freshDays,
                autoRestock = state.autoRestock
            )
            if (state.isNewItem) {
                repository.insertItem(item)
            } else {
                repository.updateItem(item)
            }
            _uiState.update { it.copy(isSaving = false) }
            onComplete()
        }
    }

    fun deleteItem() {
        val id = _uiState.value.id ?: return
        viewModelScope.launch {
            repository.deleteItemById(id)
            _uiState.update { it.copy(isDeleted = true) }
        }
    }

    fun showExpiryScanDialog() {
        _uiState.update { it.copy(showExpiryScanDialog = true) }
    }

    fun hideExpiryScanDialog() {
        _uiState.update { it.copy(showExpiryScanDialog = false) }
    }

    /** OCR camera found a date: stop the camera and show the dialog with that date pre-filled. */
    fun onExpiryOcrDetected(date: String) {
        _uiState.update {
            it.copy(showExpiryOcrCamera = false, recognizedExpiryDate = date, showExpiryScanDialog = true)
        }
    }

    /** User backs out of the OCR camera to enter the date manually instead. */
    fun skipExpiryOcrCamera() {
        _uiState.update { it.copy(showExpiryOcrCamera = false, showExpiryScanDialog = true) }
    }

    /** Re-opens the OCR camera from inside the expiry dialog ("Scan expiry date again"). */
    fun rescanExpiryOcr() {
        _uiState.update { it.copy(showExpiryScanDialog = false, showExpiryOcrCamera = true) }
    }

    fun clearRecognizedExpiryDate() {
        _uiState.update { it.copy(recognizedExpiryDate = null) }
    }
}
