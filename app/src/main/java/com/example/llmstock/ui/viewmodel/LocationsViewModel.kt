package com.example.llmstock.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.R
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import com.example.llmstock.data.repository.LocationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LocationsUiState(
    val locations: List<LocationEntity> = emptyList(),
    val subLocations: List<SubLocationEntity> = emptyList(),
    /** Room currently expanded to show/edit its sub-locations; null = none expanded. */
    val expandedLocationId: String? = null,
    val feedbackMessage: UiMessage? = null
) {
    fun subLocationsFor(locationId: String): List<SubLocationEntity> =
        subLocations.filter { it.locationId == locationId }
}

@HiltViewModel
class LocationsViewModel @Inject constructor(
    private val repository: LocationRepository
) : ViewModel() {

    private val _expandedLocationId = MutableStateFlow<String?>(null)
    private val _feedbackMessage = MutableStateFlow<UiMessage?>(null)

    val uiState: StateFlow<LocationsUiState> = combine(
        repository.getLocations(),
        repository.getSubLocations(),
        _expandedLocationId,
        _feedbackMessage
    ) { locations, subLocations, expandedId, feedback ->
        LocationsUiState(
            locations = locations,
            subLocations = subLocations,
            expandedLocationId = expandedId,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LocationsUiState()
    )

    fun addLocation(name: String) {
        viewModelScope.launch {
            val added = repository.addLocation(name)
            _feedbackMessage.value = if (added == null) UiMessage(R.string.already_exists) else null
        }
    }

    fun renameLocation(id: String, newName: String) {
        viewModelScope.launch {
            if (!repository.renameLocation(id, newName)) _feedbackMessage.value = UiMessage(R.string.already_exists)
        }
    }

    fun deleteLocation(id: String) {
        viewModelScope.launch {
            repository.deleteLocation(id)
            if (_expandedLocationId.value == id) _expandedLocationId.value = null
        }
    }

    fun toggleExpanded(id: String) {
        _expandedLocationId.value = if (_expandedLocationId.value == id) null else id
    }

    fun addSubLocation(locationId: String, name: String) {
        viewModelScope.launch {
            val added = repository.addSubLocation(locationId, name)
            _feedbackMessage.value = if (added == null) UiMessage(R.string.already_exists) else null
        }
    }

    fun renameSubLocation(id: String, newName: String) {
        viewModelScope.launch {
            if (!repository.renameSubLocation(id, newName)) _feedbackMessage.value = UiMessage(R.string.already_exists)
        }
    }

    fun deleteSubLocation(id: String) {
        viewModelScope.launch { repository.deleteSubLocation(id) }
    }

    fun importFromUri(uri: Uri, context: Context) {
        viewModelScope.launch {
            try {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (content.isNullOrBlank()) {
                    _feedbackMessage.value = UiMessage(R.string.import_file_empty)
                    return@launch
                }
                val result = repository.importFromText(content)
                _feedbackMessage.value = UiMessage(R.string.locations_imported, listOf(result.locationsAdded, result.subLocationsAdded))
            } catch (e: Exception) {
                _feedbackMessage.value = UiMessage(R.string.import_failed, listOf(e.message.orEmpty()))
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }
}
