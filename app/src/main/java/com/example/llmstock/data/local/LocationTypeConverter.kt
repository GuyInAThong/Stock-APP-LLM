package com.example.llmstock.data.local

import androidx.room.TypeConverter
import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.Location
import com.example.llmstock.data.model.Store
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class LocationTypeConverter {
    @TypeConverter
    fun fromLocation(location: Location): String {
        return location.name
    }

    @TypeConverter
    fun toLocation(name: String): Location {
        return Location.fromString(name) ?: Location.FRIDGE
    }
}

object BatchListConverter {
    private val gson = Gson()
    private val batchListType = object : TypeToken<List<Batch>>() {}.type

    @TypeConverter
    fun batchesToString(batches: List<Batch>?): String? =
        batches?.takeIf { it.isNotEmpty() }?.let { gson.toJson(it, batchListType) }

    @TypeConverter
    fun stringToBatches(json: String?): List<Batch>? {
        if (json.isNullOrBlank()) return null
        return try {
            gson.fromJson<List<Batch>>(json, batchListType)?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}

object StoreListConverter {
    private val gson = Gson()
    private val stringListType = object : TypeToken<List<String>>() {}.type

    @TypeConverter
    fun storesToString(stores: List<Store>?): String? =
        stores?.map { it.key }?.let { gson.toJson(it, stringListType) }

    @TypeConverter
    fun stringToStores(json: String?): List<Store> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val keys: List<String> = gson.fromJson(json, stringListType) ?: emptyList()
            keys.mapNotNull { key ->
                Store.fromKey(key.trim()) ?: Store.entries.find { it.name.equals(key.trim(), ignoreCase = true) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}