package com.example.llmstock.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.llmstock.data.model.FreshnessDefaults
import com.example.llmstock.data.recipe.Allergen
import com.example.llmstock.data.recipe.Diet
import com.example.llmstock.data.recipe.RecipePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsManager(private val context: Context) {

    companion object {
        val LANGUAGE = stringPreferencesKey("language")
        val B2_KEY_ID = stringPreferencesKey("b2_key_id")
        val B2_APPLICATION_KEY = stringPreferencesKey("b2_application_key")
        val B2_BUCKET_ID = stringPreferencesKey("b2_bucket_id")
        val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
        val LAST_SYNC_STATUS = stringPreferencesKey("last_sync_status")
        val DEVICE_ID = stringPreferencesKey("sync_device_id")
        val SYNC_BUCKET_ID = stringPreferencesKey("sync_bucket_id")
        val SYNC_PENDING_REVISION = stringPreferencesKey("sync_pending_revision")
        val SYNC_LAST_SUCCESS = longPreferencesKey("sync_last_success")
        val EXPIRY_LEAD_DAYS = intPreferencesKey("expiry_lead_days")
        val EXPIRY_NOTIFICATIONS = booleanPreferencesKey("expiry_notifications")
        val CATEGORY_FRESH_DAYS = stringSetPreferencesKey("category_fresh_days")
        val RECIPE_DIETS = stringSetPreferencesKey("recipe_diets")
        val RECIPE_ALLERGIES = stringSetPreferencesKey("recipe_allergies")
        val RECIPE_DISLIKES = stringSetPreferencesKey("recipe_dislikes")
    }

    /** Recipe preferences, stored as enum names / ingredient ids. Unknown names (from a newer version) are skipped. */
    val recipePreferencesFlow: Flow<RecipePreferences> = context.dataStore.data.map { p ->
        RecipePreferences(
            diets = p[RECIPE_DIETS].orEmpty().mapNotNull { n -> Diet.entries.firstOrNull { it.name == n } }.toSet(),
            allergies = p[RECIPE_ALLERGIES].orEmpty().mapNotNull { n -> Allergen.entries.firstOrNull { it.name == n } }.toSet(),
            dislikes = p[RECIPE_DISLIKES].orEmpty()
        )
    }

    suspend fun updateRecipePreferences(prefs: RecipePreferences) {
        context.dataStore.edit { p ->
            p[RECIPE_DIETS] = prefs.diets.map { it.name }.toSet()
            p[RECIPE_ALLERGIES] = prefs.allergies.map { it.name }.toSet()
            p[RECIPE_DISLIKES] = prefs.dislikes
        }
    }

    val appSettingsFlow: Flow<AppSettings> = context.dataStore.data.map { preferences ->
        AppSettings(
            language = preferences[LANGUAGE] ?: "en",
            b2KeyId = preferences[B2_KEY_ID] ?: "",
            b2ApplicationKey = preferences[B2_APPLICATION_KEY] ?: "",
            b2BucketId = preferences[B2_BUCKET_ID] ?: "",
            lastSyncTimestamp = preferences[LAST_SYNC_TIMESTAMP] ?: 0L,
            lastSyncStatus = preferences[LAST_SYNC_STATUS] ?: "",
            expiryLeadDays = (preferences[EXPIRY_LEAD_DAYS] ?: AppSettings.DEFAULT_EXPIRY_LEAD_DAYS)
                .coerceIn(0, AppSettings.MAX_EXPIRY_LEAD_DAYS),
            expiryNotifications = preferences[EXPIRY_NOTIFICATIONS] ?: false
        )
    }

    /** The user's own freshness period per category, in days. */
    val categoryFreshDaysFlow: Flow<Map<String, Int>> =
        context.dataStore.data.map { FreshnessDefaults.decode(it[CATEGORY_FRESH_DAYS].orEmpty()) }

    /** Sets one category's period; null goes back to the built-in one. */
    suspend fun updateCategoryFreshDays(categoryKey: String, days: Int?) {
        context.dataStore.edit { p ->
            val current = FreshnessDefaults.decode(p[CATEGORY_FRESH_DAYS].orEmpty())
            p[CATEGORY_FRESH_DAYS] =
                FreshnessDefaults.encode(if (days == null) current - categoryKey else current + (categoryKey to days))
        }
    }

    suspend fun updateExpiryNotifications(enabled: Boolean) {
        context.dataStore.edit { it[EXPIRY_NOTIFICATIONS] = enabled }
    }

    val expiryLeadDaysFlow: Flow<Int> = appSettingsFlow.map { it.expiryLeadDays }

    suspend fun updateExpiryLeadDays(days: Int) {
        context.dataStore.edit { preferences ->
            preferences[EXPIRY_LEAD_DAYS] = days.coerceIn(0, AppSettings.MAX_EXPIRY_LEAD_DAYS)
        }
    }

    val languageFlow: Flow<String> = appSettingsFlow.map { it.language }

    suspend fun updateLanguage(lang: String) {
        context.dataStore.edit { preferences ->
            preferences[LANGUAGE] = lang
        }
    }

    suspend fun updateB2Credentials(
        keyId: String,
        applicationKey: String,
        bucketId: String
    ) {
        context.dataStore.edit { preferences ->
            preferences[B2_KEY_ID] = keyId.trim()
            preferences[B2_APPLICATION_KEY] = applicationKey.trim()
            preferences[B2_BUCKET_ID] = bucketId.trim()
        }
    }

    suspend fun updateSyncStatus(timestamp: Long, status: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_SYNC_TIMESTAMP] = timestamp
            preferences[LAST_SYNC_STATUS] = status
        }
    }

    /** Random id that names this install in the lock and the changelog. */
    suspend fun deviceId(): String = context.dataStore.edit { p ->
        if (p[DEVICE_ID] == null) p[DEVICE_ID] = UUID.randomUUID().toString()
    }[DEVICE_ID].orEmpty()

    suspend fun syncState(): SyncState = context.dataStore.data.first().let { p ->
        SyncState(p[SYNC_BUCKET_ID].orEmpty(), p[SYNC_PENDING_REVISION].orEmpty(), p[SYNC_LAST_SUCCESS] ?: 0L)
    }

    suspend fun updatePendingRevision(id: String) {
        context.dataStore.edit { it[SYNC_PENDING_REVISION] = id }
    }

    suspend fun updateLastSuccess(time: Long) {
        context.dataStore.edit { it[SYNC_LAST_SUCCESS] = time }
    }

    suspend fun resetSyncState(bucketId: String) {
        context.dataStore.edit {
            it[SYNC_BUCKET_ID] = bucketId
            it.remove(SYNC_PENDING_REVISION)
            it.remove(SYNC_LAST_SUCCESS)
        }
    }
}

data class SyncState(val bucketId: String, val pendingRevision: String, val lastSuccess: Long)
