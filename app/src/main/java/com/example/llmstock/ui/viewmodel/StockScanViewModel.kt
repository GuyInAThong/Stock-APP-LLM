package com.example.llmstock.ui.viewmodel

import androidx.lifecycle.ViewModel
import android.graphics.Bitmap
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.repository.StockRepository
import com.example.llmstock.util.TextRecognitionUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

sealed interface StockScanResult {
    data class Adjusted(val item: Item, val delta: Int) : StockScanResult
    data class Unknown(val barcode: String) : StockScanResult
}

@HiltViewModel
class StockScanViewModel @Inject constructor(
    private val repository: StockRepository
) : ViewModel() {

    /** Finds the item for a scanned barcode without changing anything. */
    suspend fun findItem(barcode: String): Item? = repository.getItemByBarcode(barcode.trim())

    /** Adds one unit with an expiry date. */
    suspend fun addUnit(barcode: String, expiryDate: String): StockScanResult {
        val trimmed = barcode.trim()
        val updated = repository.addDatedUnitByBarcode(trimmed, expiryDate)
        return if (updated != null) StockScanResult.Adjusted(updated, 1) else StockScanResult.Unknown(trimmed)
    }

    /** Adds one unit with an estimated expiry from the item's freshness period (no printed date). */
    suspend fun addEstimatedUnit(barcode: String): StockScanResult {
        val trimmed = barcode.trim()
        val updated = repository.addEstimatedUnitByBarcode(trimmed)
        return if (updated != null) StockScanResult.Adjusted(updated, 1) else StockScanResult.Unknown(trimmed)
    }

    /** Removes one unit from the only possible source (single batch or undated units). */
    suspend fun removeUnit(barcode: String): StockScanResult {
        val trimmed = barcode.trim()
        val updated = repository.adjustQuantityByBarcode(trimmed, -1)
        return if (updated != null) StockScanResult.Adjusted(updated, -1) else StockScanResult.Unknown(trimmed)
    }

    /** Removes one unit from the batch the user picked (null = the undated units). */
    suspend fun removeUnitFromBatch(item: Item, batchId: String?): StockScanResult {
        val updated = repository.removeUnitFromBatch(item.id, batchId)
        return if (updated != null) StockScanResult.Adjusted(updated, -1) else StockScanResult.Unknown(item.barcode.orEmpty())
    }

    /** Extracts expiry date and freshness days from package text using OCR. */
    suspend fun recognizePackageText(bitmap: Bitmap): Pair<String?, Int?> {
        val date = TextRecognitionUtil.extractExpiryDate(bitmap)
        val freshness = TextRecognitionUtil.extractFreshnessDays(bitmap)
        return date to freshness
    }

    /** Runs the full OCR pipeline on the given camera frame and returns any expiry date found. */
    suspend fun scanExpiryFromBitmap(bitmap: Bitmap): String? = TextRecognitionUtil.extractExpiryDate(bitmap)

    /** Updates item's freshness period if OCR found one, then returns it. */
    suspend fun updateItemFreshnessIfRecognized(barcode: String, recognizedFreshnessDays: Int?): Item? {
        if (recognizedFreshnessDays == null) return null
        val item = repository.getItemByBarcode(barcode.trim()) ?: return null
        if (item.freshDays != null) return item  // Keep user override
        val updated = item.copy(freshDays = recognizedFreshnessDays)
        repository.updateItem(updated)
        return updated
    }
}
