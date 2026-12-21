package com.example.llmstock.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.llmstock.data.recipe.Allergen
import com.example.llmstock.data.recipe.Diet
import com.example.llmstock.data.recipe.RecipePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsManager(private val context: Context) {

    companion object {
        val LANGUAGE = stringPreferencesKey("language")
        val B2_KEY_ID = stringPreferencesKey("b2_key_id")
        val B2_APPLICATION_KEY = stringPreferencesKey("b2_application_key")
        val B2_BUCKET_ID = stringPreferencesKey("b2_bucket_id")
        val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
        val LAST_SYNC_STATUS = stringPreferencesKey("last_sync_status")
        val LAST_INVENTORY_UPLOAD_HASH = stringPreferencesKey("last_inventory_upload_hash")
        val EXPIRY_LEAD_DAYS = intPreferencesKey("expiry_lead_days")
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
            lastInventoryUploadHash = preferences[LAST_INVENTORY_UPLOAD_HASH] ?: "",
            expiryLeadDays = (preferences[EXPIRY_LEAD_DAYS] ?: AppSettings.DEFAULT_EXPIRY_LEAD_DAYS)
                .coerceIn(0, AppSettings.MAX_EXPIRY_LEAD_DAYS)
        )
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

    suspend fun updateLastInventoryUploadHash(hash: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_INVENTORY_UPLOAD_HASH] = hash
        }
    }
}

