package com.example.llmstock.data.model

import androidx.annotation.StringRes
import com.example.llmstock.R

enum class Location(
    val displayName: String,
    val ptName: String,
    @StringRes val labelRes: Int
) {
    FRIDGE("Fridge", "Frigorífico", R.string.fridge),
    FREEZER("Freezer", "Congelador", R.string.freezer),
    PANTRY("Pantry", "Despensa", R.string.pantry),
    OFFICE("Office", "Escritório", R.string.office);

    fun localizedName(language: String): String {
        return if (language.startsWith("pt")) ptName else displayName
    }

    companion object {
        fun fromString(value: String): Location? =
            entries.find { it.name.equals(value, ignoreCase = true) }
    }
}
