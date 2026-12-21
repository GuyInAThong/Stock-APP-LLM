package com.example.llmstock.data.model

import com.example.llmstock.util.IsoDate

enum class ExpiryLevel { NONE, EXPIRED, TODAY, SOON, OK }

/** [days] is days until expiry (negative when already expired); null when there is no usable date. */
data class ExpiryStatus(val level: ExpiryLevel, val days: Int? = null, val estimated: Boolean = false) {
    companion object {
        const val DEFAULT_LEAD_DAYS = 3

        /** Upper bound for a warning window, matching `AppSettings.MAX_EXPIRY_LEAD_DAYS`. */
        const val MAX_LEAD_DAYS = 30

        fun of(
            expiryDate: String?,
            today: String,
            leadDays: Int = DEFAULT_LEAD_DAYS,
            estimated: Boolean = false
        ): ExpiryStatus {
            val days = IsoDate.daysBetween(today, expiryDate) ?: return ExpiryStatus(ExpiryLevel.NONE)
            return when {
                days < 0 -> ExpiryStatus(ExpiryLevel.EXPIRED, days, estimated)
                days == 0 -> ExpiryStatus(ExpiryLevel.TODAY, 0, estimated)
                days <= leadDays -> ExpiryStatus(ExpiryLevel.SOON, days, estimated)
                else -> ExpiryStatus(ExpiryLevel.OK, days, estimated)
            }
        }
    }
}

/**
 * The batch that expires first, ignoring empty and undated ones. On a tie a printed date wins over an estimate,
 * because a printed date is the stronger signal.
 */
val Item.soonestBatch: Batch?
    get() = batchList
        .filter { it.quantity > 0 && IsoDate.isValid(it.expiryDate) }
        .sortedWith(compareBy<Batch>({ it.expiryDate }, { it.dateType == DateType.ESTIMATED }))
        .firstOrNull()

/** Earliest known expiry date among this item's batches, or null. Undated batches are ignored, never "expired". */
val Item.soonestExpiryDate: String?
    get() = soonestBatch?.expiryDate

/**
 * Days before expiry this item should start warning: its own [Item.warnDays] when set, otherwise the
 * global setting. Values outside 0..MAX are ignored rather than trusted, so bad data cannot hide a warning.
 */
fun Item.effectiveWarnDays(globalLeadDays: Int = ExpiryStatus.DEFAULT_LEAD_DAYS): Int =
    warnDays?.takeIf { it in 0..ExpiryStatus.MAX_LEAD_DAYS } ?: globalLeadDays

fun Item.expiryStatus(today: String, leadDays: Int = ExpiryStatus.DEFAULT_LEAD_DAYS): ExpiryStatus {
    val batch = soonestBatch
    return ExpiryStatus.of(
        batch?.expiryDate,
        today,
        effectiveWarnDays(leadDays),
        estimated = batch?.dateType == DateType.ESTIMATED
    )
}
