package com.example.llmstock.data.model

/** Names of the in-stock items worth notifying about. */
data class ExpirySummary(val expired: List<String>, val soon: List<String>) {
    val isEmpty: Boolean get() = expired.isEmpty() && soon.isEmpty()
}

/** Splits in-stock items into expired and expiring (today or within the item's warning window). */
fun expirySummary(items: List<Item>, today: String, leadDays: Int): ExpirySummary {
    val expired = mutableListOf<String>()
    val soon = mutableListOf<String>()
    items.filter { !it.deleted && it.quantity > 0 }
        .sortedBy { it.soonestExpiryDate }
        .forEach { item ->
            when (item.expiryStatus(today, leadDays).level) {
                ExpiryLevel.EXPIRED -> expired += item.name
                ExpiryLevel.TODAY, ExpiryLevel.SOON -> soon += item.name
                ExpiryLevel.OK, ExpiryLevel.NONE -> Unit
            }
        }
    return ExpirySummary(expired, soon)
}
