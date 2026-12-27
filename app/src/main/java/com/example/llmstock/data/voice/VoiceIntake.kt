package com.example.llmstock.data.voice

import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.effectiveFreshDays
import com.example.llmstock.util.IsoDate

/** A heard item with what saving it would do. Shown to the user before anything is stored. */
data class VoicePreview(
    /** Item already in stock that the units are added to; null = a new item is created. */
    val existing: Item?,
    /** Null = no date known, so the user must choose one. */
    val expiryDate: String?,
    val estimated: Boolean
)

/** Compares names ignoring case, accents and a plural "s", so "bananas" finds "Banana". */
internal fun spokenNameKey(name: String): String =
    foldWord(name).trim().split(Regex("\\s+")).joinToString(" ") { it.removeSuffix("s") }

/** Finds the matching item, and falls back to its freshness period when no date was spoken. */
fun previewSpokenItem(spoken: SpokenItem, items: List<Item>, today: String): VoicePreview {
    val key = spokenNameKey(spoken.name)
    val existing = if (key.isEmpty()) null else items.firstOrNull { !it.deleted && spokenNameKey(it.name) == key }
    if (spoken.expiryDate != null) return VoicePreview(existing, spoken.expiryDate, spoken.estimated)
    val fallback = existing?.effectiveFreshDays?.let { IsoDate.addDays(today, it) }
    return VoicePreview(existing, fallback, fallback != null)
}

/** The item to store, or null when the name or the date is still missing. */
fun itemToStore(spoken: SpokenItem, preview: VoicePreview, today: String): Item? {
    val name = spoken.name.trim()
    val date = preview.expiryDate
    if (name.isEmpty() || date == null || spoken.quantity <= 0) return null
    val base = preview.existing
        ?: Item(name = name, barcode = null, quantity = 0, minQuantity = 0, location = "", imageUrl = null)
    val type = if (preview.estimated) DateType.ESTIMATED else DateType.PRINTED
    return base.withBatchAdded(spoken.quantity, date, type, today)
}
