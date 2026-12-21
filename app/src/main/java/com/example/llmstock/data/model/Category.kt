package com.example.llmstock.data.model

data class Category(
    val key: String,
    val nameEn: String,
    val namePt: String
) {
    fun localizedName(language: String): String {
        return if (language.startsWith("pt")) namePt else nameEn
    }

    companion object {
        // Stable keys are persisted in Item.category. Labels are presentation-only.
        val ALL = listOf(
            Category("pantry", "Pantry", "Despensa"),
            Category("snacks", "Snacks", "Snacks"),
            Category("cooking", "Cooking", "Cozinhar"),
            Category("canned_packaged", "Canned & packaged", "Conservas e embalados"),
            Category("dairy_chilled", "Dairy & chilled", "Laticínios e refrigerados"),
            Category("fresh_food", "Fresh food", "Alimentos frescos"),
            Category("frozen_food", "Frozen food", "Congelados"),
            Category("drinks", "Drinks", "Bebidas"),
            Category("coffee_tea", "Coffee & tea", "Café e chá"),
            Category("laundry", "Laundry", "Lavandaria"),
            Category("cleaning", "Cleaning", "Limpeza"),
            Category("hair_care", "Hair care", "Cuidados do cabelo"),
            Category("skin_care", "Skin care", "Cuidados da pele"),
            Category("oral_care", "Oral care", "Higiene oral"),
            Category("cosmetics", "Cosmetics", "Cosméticos"),
            Category("medication", "Medication", "Medicamentos"),
            Category("pet_food", "Pet food", "Alimentação animal"),
            Category("pet_care", "Pet care", "Cuidados de animais"),
            Category("other", "Other", "Outros")
        )

        private val LEGACY_CATEGORY_KEYS = mapOf(
            "food" to "pantry", "pantry_staples" to "pantry", "uncooked_food" to "cooking", "cooking_baking" to "cooking", "spices" to "cooking",
            "canned_goods" to "canned_packaged", "dairy" to "dairy_chilled", "frozen" to "frozen_food",
            "bakery" to "cooking", "cleaning" to "cleaning", "kitchen_cleaning" to "cleaning", "bathroom_cleaning" to "cleaning",
            "paper_products" to "other", "personal_care" to "skin_care", "health" to "medication", "first_aid" to "medication",
            "vitamins" to "medication", "kitchen_supplies" to "cooking", "home_maintenance" to "other", "office_school" to "other",
            "baby" to "other", "pets" to "pet_care"
        )

        private val KEY_ALIASES = mapOf("household" to "other")

        /** Converts old keys, localized labels, and older free-text values to one stable key. */
        fun keyForStoredValue(value: String?): String {
            val raw = value?.trim()?.lowercase().orEmpty()
            if (raw.isBlank()) return "other"
            return byKey(raw)?.key
                ?: ALL.firstOrNull { it.nameEn.lowercase() == raw || it.namePt.lowercase() == raw }?.key
                ?: KEY_ALIASES[raw]
                ?: LEGACY_CATEGORY_KEYS[raw]
                ?: when {
                    raw.contains("snack") -> "snacks"
                    raw.contains("bak") || raw.contains("cook") || raw.contains("spice") -> "cooking"
                    raw.contains("canned") || raw.contains("packaged") -> "canned_packaged"
                    raw.contains("dairy") || raw.contains("chilled") -> "dairy_chilled"
                    raw.contains("fresh") || raw.contains("produce") || raw.contains("meat") || raw.contains("fish") -> "fresh_food"
                    raw.contains("frozen") -> "frozen_food"
                    raw.contains("drink") || raw.contains("beverage") || raw.contains("bebida") -> "drinks"
                    raw.contains("coffee") || raw.contains("tea") -> "coffee_tea"
                    raw.contains("laundry") || raw.contains("lavand") -> "laundry"
                    raw.contains("bathroom") || raw.contains("casa de banho") || raw.contains("kitchen") && raw.contains("clean") || raw == "clean" || raw.contains("limpeza") -> "cleaning"
                    raw.contains("paper") || raw.contains("toilet") -> "other"
                    raw.contains("hair") || raw.contains("cabelo") -> "hair_care"
                    raw.contains("skin") || raw.contains("pele") -> "skin_care"
                    raw.contains("oral") || raw.contains("dental") -> "oral_care"
                    raw.contains("cosmetic") || raw.contains("makeup") || raw.contains("beauty") -> "cosmetics"
                    raw.contains("medic") || raw.contains("health") || raw.contains("farm") -> "medication"
                    raw.contains("first aid") || raw.contains("vitamin") || raw.contains("supplement") -> "medication"
                    raw.contains("office") || raw.contains("school") -> "other"
                    raw.contains("pet") || raw.contains("animal") -> if (raw.contains("food")) "pet_food" else "pet_care"
                    raw.contains("home") || raw.contains("maint") || raw.contains("baby") -> "other"
                    raw.contains("pantry") || raw.contains("food") -> "pantry"
                    else -> "other"
                }
        }

        fun categoryForStoredValue(value: String?): Category = byKey(keyForStoredValue(value)) ?: ALL.last()

        fun matches(value: String?, query: String): Boolean {
            val q = query.trim()
            if (q.isBlank()) return true
            val category = categoryForStoredValue(value)
            return value?.contains(q, true) == true || category.nameEn.contains(q, true) || category.namePt.contains(q, true)
        }

        fun byKey(key: String): Category? =
            ALL.firstOrNull { it.key.equals(key, ignoreCase = true) }

        fun allLocalizedNames(language: String): List<String> =
            ALL.map { it.localizedName(language) }
    }
}