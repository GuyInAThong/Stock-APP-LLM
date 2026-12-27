package com.example.llmstock.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.R
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.repository.StockRepository
import com.example.llmstock.data.voice.SpokenItem
import com.example.llmstock.data.voice.SpokenItemParser
import com.example.llmstock.data.voice.itemToStore
import com.example.llmstock.data.voice.previewSpokenItem
import com.example.llmstock.util.IsoDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/** One row of the confirmation list: what was heard, and what saving it would do. */
data class VoiceRow(
    val spoken: SpokenItem,
    /** Item already in stock this would add to; null = a new item. */
    val existing: Item?,
    val expiryDate: String?,
    val estimated: Boolean
) {
    val needsDate: Boolean get() = expiryDate == null
}

/** Always derived from the current name, so correcting a name also corrects which item gets the units. */
fun voiceRow(spoken: SpokenItem, items: List<Item>, today: String): VoiceRow {
    val preview = previewSpokenItem(spoken, items, today)
    return VoiceRow(spoken, preview.existing, preview.expiryDate, preview.estimated)
}

data class VoiceAddUiState(
    val listening: Boolean = false,
    /** What the recognizer heard, shown so the user can see why a row is wrong. */
    val heardText: String = "",
    val rows: List<VoiceRow> = emptyList(),
    val saving: Boolean = false,
    val message: UiMessage? = null
) {
    val canSave: Boolean
        get() = !saving && !listening && rows.isNotEmpty() && rows.none { it.needsDate || it.spoken.name.isBlank() }
}

/** Adds stock from spoken sentences. Nothing is stored until the user confirms the list. */
@HiltViewModel
class VoiceAddViewModel @Inject constructor(
    private val repository: StockRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(VoiceAddUiState())
    val uiState: StateFlow<VoiceAddUiState> = _uiState.asStateFlow()

    private var items: List<Item> = emptyList()

    fun onListeningChange(listening: Boolean) = _uiState.update { it.copy(listening = listening) }

    fun onError(message: UiMessage) = _uiState.update { it.copy(listening = false, message = message) }

    fun clearMessage() = _uiState.update { it.copy(message = null) }

    /** Adds what was heard to the list, so several sentences can be dictated in a row. */
    fun onSpeechResult(text: String) {
        viewModelScope.launch {
            items = repository.getAllItems().first()
            val today = IsoDate.today()
            val rows = SpokenItemParser(today, Locale.getDefault().language).parse(text)
                .map { voiceRow(it, items, today) }
            _uiState.update {
                it.copy(
                    heardText = text,
                    rows = it.rows + rows,
                    message = if (rows.isEmpty()) UiMessage(R.string.voice_not_understood) else null
                )
            }
        }
    }

    fun setName(index: Int, name: String) = change(index) { it.copy(name = name) }

    fun setQuantity(index: Int, quantity: Int) = change(index) { it.copy(quantity = quantity.coerceIn(1, 999)) }

    /** A date the user picked counts as a printed date, not an estimate. */
    fun setDate(index: Int, isoDate: String) = change(index) { it.copy(expiryDate = isoDate, estimated = false) }

    fun removeRow(index: Int) =
        _uiState.update { state -> state.copy(rows = state.rows.filterIndexed { i, _ -> i != index }) }

    fun clearAll() = _uiState.update { it.copy(rows = emptyList(), heardText = "") }

    fun save(onDone: () -> Unit) {
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val today = IsoDate.today()
            state.rows.forEach { row ->
                // Read again for every row: an earlier row may have created or changed the same item.
                val current = repository.getAllItems().first()
                val preview = previewSpokenItem(row.spoken, current, today)
                    .copy(expiryDate = row.expiryDate, estimated = row.estimated)
                val item = itemToStore(row.spoken, preview, today) ?: return@forEach
                if (preview.existing == null) repository.insertItem(item) else repository.updateItem(item)
            }
            onDone()
        }
    }

    private fun change(index: Int, edit: (SpokenItem) -> SpokenItem) = _uiState.update { state ->
        state.copy(rows = state.rows.mapIndexed { i, row ->
            if (i == index) voiceRow(edit(row.spoken), items, IsoDate.today()) else row
        })
    }
}
