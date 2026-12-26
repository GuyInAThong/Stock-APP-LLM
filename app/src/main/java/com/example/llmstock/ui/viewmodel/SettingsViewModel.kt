package com.example.llmstock.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmstock.R
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.repository.StockRepository
import com.example.llmstock.worker.ExpiryNotificationScheduler
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val language: String = "en",
    val b2KeyId: String = "",
    val b2ApplicationKey: String = "",
    val b2BucketId: String = "",
    val lastSyncTimestamp: Long = 0L,
    val lastSyncStatus: String = "",
    val isSyncing: Boolean = false,
    val expiryNotifications: Boolean = false,
    val feedbackMessage: UiMessage? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsManager: SettingsManager,
    private val repository: StockRepository,
    private val notificationScheduler: ExpiryNotificationScheduler
) : ViewModel() {

    /** Stores the switch, then checks right away so the user sees what a notification looks like. */
    fun setExpiryNotifications(enabled: Boolean) {
        viewModelScope.launch {
            settingsManager.updateExpiryNotifications(enabled)
            if (enabled) notificationScheduler.checkNow()
        }
    }

    fun onNotificationsBlocked() {
        _feedbackMessage.value = UiMessage(R.string.notifications_blocked)
    }

    private val _b2KeyId = MutableStateFlow<String?>(null)
    private val _b2ApplicationKey = MutableStateFlow<String?>(null)
    private val _b2BucketId = MutableStateFlow<String?>(null)
    private val _isSyncing = MutableStateFlow(false)
    private val _feedbackMessage = MutableStateFlow<UiMessage?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsManager.appSettingsFlow,
        _b2KeyId,
        _b2ApplicationKey,
        _b2BucketId,
        combine(_isSyncing, _feedbackMessage) { syncing, msg -> syncing to msg }
    ) { settings, keyIdDraft, appKeyDraft, bucketDraft, syncPair ->
        SettingsUiState(
            language = settings.language,
            b2KeyId = keyIdDraft ?: settings.b2KeyId,
            b2ApplicationKey = appKeyDraft ?: settings.b2ApplicationKey,
            b2BucketId = bucketDraft ?: settings.b2BucketId,
            lastSyncTimestamp = settings.lastSyncTimestamp,
            lastSyncStatus = settings.lastSyncStatus,
            isSyncing = syncPair.first,
            expiryNotifications = settings.expiryNotifications,
            feedbackMessage = syncPair.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun onB2KeyIdChange(value: String) {
        _b2KeyId.value = value
    }

    fun onB2ApplicationKeyChange(value: String) {
        _b2ApplicationKey.value = value
    }

    fun onB2BucketIdChange(value: String) {
        _b2BucketId.value = value
    }

    fun saveB2Credentials() {
        val current = uiState.value
        viewModelScope.launch {
            settingsManager.updateB2Credentials(
                keyId = current.b2KeyId,
                applicationKey = current.b2ApplicationKey,
                bucketId = current.b2BucketId
            )
            _b2KeyId.value = null
            _b2ApplicationKey.value = null
            _b2BucketId.value = null
            _feedbackMessage.value = UiMessage(R.string.credentials_saved)
        }
    }

    fun importB2CredentialsFromUri(uri: Uri, context: Context) {
        viewModelScope.launch {
            try {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (content.isNullOrBlank()) {
                    _feedbackMessage.value = UiMessage(R.string.import_file_empty)
                    return@launch
                }
                val parsed = parseB2Credentials(content)
                if (parsed == null) {
                    _feedbackMessage.value = UiMessage(R.string.import_credentials_incomplete)
                    return@launch
                }
                val (keyId, applicationKey, bucketId) = parsed
                settingsManager.updateB2Credentials(
                    keyId = keyId,
                    applicationKey = applicationKey,
                    bucketId = bucketId
                )
                _b2KeyId.value = null
                _b2ApplicationKey.value = null
                _b2BucketId.value = null
                _feedbackMessage.value = UiMessage(R.string.credentials_imported)
            } catch (e: Exception) {
                _feedbackMessage.value = UiMessage(R.string.import_failed, listOf(e.message.orEmpty()))
            }
        }
    }

    internal fun parseB2Credentials(rawContent: String): Triple<String, String, String>? {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return null

        // 1. Try JSON object
        if (trimmed.startsWith("{")) {
            try {
                val type = object : TypeToken<Map<String, Any?>>() {}.type
                val map: Map<String, Any?> = Gson().fromJson(trimmed, type)
                val normalized = map.entries.associate { (k, v) ->
                    k.lowercase().replace("_", "").replace("-", "").trim() to (v?.toString()?.trim() ?: "")
                }
                val keyId = normalized["keyid"] ?: normalized["b2keyid"] ?: normalized["applicationkeyid"]
                val appKey = normalized["applicationkey"] ?: normalized["b2applicationkey"] ?: normalized["appkey"]
                val bucketId = normalized["bucketid"] ?: normalized["b2bucketid"]
                if (!keyId.isNullOrBlank() && !appKey.isNullOrBlank() && !bucketId.isNullOrBlank()) {
                    return Triple(keyId, appKey, bucketId)
                }
            } catch (_: Exception) {
                // Fall through to line parsing
            }
        }

        val lines = trimmed.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }

        // 2. Try key=value or key: value lines
        val kvMap = mutableMapOf<String, String>()
        for (line in lines) {
            val sepIdx = listOf(line.indexOf('='), line.indexOf(':'))
                .filter { it > 0 }
                .minOrNull() ?: continue
            val rawKey = line.substring(0, sepIdx).lowercase().replace("_", "").replace("-", "").replace(" ", "")
            val rawVal = line.substring(sepIdx + 1).trim().trim('"', '\'')
            if (rawVal.isNotEmpty()) kvMap[rawKey] = rawVal
        }
        val kvKeyId = kvMap["keyid"] ?: kvMap["b2keyid"] ?: kvMap["applicationkeyid"]
        val kvAppKey = kvMap["applicationkey"] ?: kvMap["b2applicationkey"] ?: kvMap["appkey"]
        val kvBucketId = kvMap["bucketid"] ?: kvMap["b2bucketid"]
        if (!kvKeyId.isNullOrBlank() && !kvAppKey.isNullOrBlank() && !kvBucketId.isNullOrBlank()) {
            return Triple(kvKeyId, kvAppKey, kvBucketId)
        }

        // 3. Fallback: 3 plain lines (Key ID, Application Key, Bucket ID)
        if (lines.size >= 3) {
            return Triple(lines[0], lines[1], lines[2])
        }
        return null
    }

    fun setLanguage(languageCode: String) {
        viewModelScope.launch {
            settingsManager.updateLanguage(languageCode)
        }
    }

    fun syncNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _feedbackMessage.value = null
            val current = uiState.value
            settingsManager.updateB2Credentials(
                keyId = current.b2KeyId,
                applicationKey = current.b2ApplicationKey,
                bucketId = current.b2BucketId
            )
            _feedbackMessage.value = repository.syncWithBackblaze().toUiMessage()
            _isSyncing.value = false
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }
}
