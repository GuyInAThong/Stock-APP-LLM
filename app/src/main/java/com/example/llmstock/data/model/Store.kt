package com.example.llmstock.data.model

import androidx.annotation.StringRes
import com.example.llmstock.R

enum class Store(
    val key: String,
    @StringRes val labelRes: Int
) {
    AUCHAN("auchan", R.string.store_auchan),
    ALDI("aldi", R.string.store_aldi),
    LIDL("lidl", R.string.store_lidl),
    MERCADONA("mercadona", R.string.store_mercadona),
    CONTINENTE("continente", R.string.store_continente),
    PINGO_DOCE("pingo_doce", R.string.store_pingo_doce),
    PHARMACY("pharmacy", R.string.store_pharmacy);

    fun localizedName(language: String): String {
        // Store names are proper nouns, same in both languages
        return when (this) {
            AUCHAN -> "Auchan"
            ALDI -> "Aldi"
            LIDL -> "Lidl"
            MERCADONA -> "Mercadona"
            CONTINENTE -> "Continente"
            PINGO_DOCE -> "Pingo Doce"
            PHARMACY -> if (language.startsWith("pt")) "Farmácia" else "Pharmacy"
        }
    }

    companion object {
        fun fromKey(key: String): Store? =
            entries.find { it.key.equals(key, ignoreCase = true) }

        fun fromLocalizedName(name: String): Store? =
            entries.firstOrNull { it.localizedName("en") == name || it.localizedName("pt") == name }

        fun allLocalizedNames(language: String): List<String> =
            entries.map { it.localizedName(language) }
    }
}