package com.example.llmstock.data.model

import com.example.llmstock.util.IsoDate
import java.util.UUID

/** PRINTED: the date was read from the package. ESTIMATED: derived from a freshness period and [Batch.startDate]. */
enum class DateType { PRINTED, ESTIMATED }

/**
 * A group of units of one item that share an expiry date.
 *
 * Dates are ISO-8601 `yyyy-MM-dd` strings (java.time is unavailable on minSdk 23 without desugaring),
 * so plain string comparison orders them. A null [expiryDate] means no date is known.
 * [startDate] is the day the unit was bought or opened and is only meaningful for ESTIMATED dates.
 *
 * Every parameter has a default so Gson can read older or partial payloads through the no-arg constructor.
 */
data class Batch(
    val id: String = UUID.randomUUID().toString(),
    val quantity: Int = 0,
    val expiryDate: String? = null,
    val dateType: DateType = DateType.PRINTED,
    /** Day the units were bought. Keeps its old name so stored and synced JSON still reads. */
    val startDate: String? = null,
    /** Day the units were opened; null = still sealed. */
    val openedDate: String? = null
) {
    /**
     * The day an ESTIMATED date counts from: opened if set, otherwise bought.
     * PRINTED dates are never recalculated; their bought/opened dates are a record only.
     */
    val clockStart: String?
        get() = openedDate ?: startDate
}

/** Why a bought/opened pair was refused. */
enum class BatchDateError { OPENED_BEFORE_BOUGHT, DATE_IN_FUTURE }

/** Checks a bought/opened pair: neither may be after [today], and opening cannot precede buying. */
fun validateBatchDates(bought: String?, opened: String?, today: String): BatchDateError? {
    if (bought != null && bought > today) return BatchDateError.DATE_IN_FUTURE
    if (opened != null && opened > today) return BatchDateError.DATE_IN_FUTURE
    if (bought != null && opened != null && opened < bought) return BatchDateError.OPENED_BEFORE_BOUGHT
    return null
}

/**
 * Sets the bought and opened dates on [units] units of batch [batchId]. When [units] is less than the batch,
 * those units split off into a new batch, so opening one carton does not mark the whole pack as opened.
 * An ESTIMATED batch gets a new expiry of `clockStart + periodDays`; with no period it keeps its date.
 * Returns the list unchanged when the batch is missing or the dates fail [validateBatchDates].
 */
fun updateBatchDates(
    batches: List<Batch>,
    batchId: String,
    units: Int,
    bought: String?,
    opened: String?,
    periodDays: Int?,
    today: String
): List<Batch> {
    val target = batches.firstOrNull { it.id == batchId } ?: return batches
    if (target.quantity <= 0) return batches
    if (validateBatchDates(bought, opened, today) != null) return batches
    val take = units.coerceIn(1, target.quantity)
    var changed = target.copy(quantity = take, startDate = bought, openedDate = opened)
    if (changed.dateType == DateType.ESTIMATED && periodDays != null) {
        changed.clockStart?.let { IsoDate.addDays(it, periodDays) }?.let { changed = changed.copy(expiryDate = it) }
    }
    if (take == target.quantity) return batches.map { if (it.id == batchId) changed else it }
    val split = changed.copy(id = UUID.randomUUID().toString())
    return batches.flatMap {
        if (it.id == batchId) listOf(it.copy(quantity = it.quantity - take), split) else listOf(it)
    }
}

/** Soonest expiry first; batches without a date last. */
private val CONSUME_ORDER: Comparator<Batch> =
    compareBy<Batch>({ it.expiryDate == null }, { it.expiryDate.orEmpty() })

/**
 * Drops empty batches and, if the batches hold more units than [total], removes the excess from the
 * soonest-expiring batches first. Returns null when no batch remains. Returns an equal list when nothing changes.
 */
fun trimBatchesToTotal(batches: List<Batch>?, total: Int): List<Batch>? {
    val live = batches.orEmpty().filter { it.quantity > 0 }
    var excess = live.sumOf { it.quantity } - total.coerceAtLeast(0)
    if (excess <= 0) return live.ifEmpty { null }
    val reduceBy = mutableMapOf<String, Int>()
    for (batch in live.sortedWith(CONSUME_ORDER)) {
        if (excess <= 0) break
        val take = minOf(batch.quantity, excess)
        reduceBy[batch.id] = take
        excess -= take
    }
    return live
        .map { it.copy(quantity = it.quantity - (reduceBy[it.id] ?: 0)) }
        .filter { it.quantity > 0 }
        .ifEmpty { null }
}

/** Result of [assignDatedUnits]: the new total and batches. */
data class DatedUnits(val total: Int, val batches: List<Batch>)

/**
 * Gives [units] units the expiry date [expiryDate]. Units that currently have no date are used first; if
 * [units] is more than that, the total grows by the difference. Units join an existing batch with the same date.
 */
fun assignDatedUnits(
    total: Int,
    batches: List<Batch>?,
    units: Int,
    expiryDate: String,
    dateType: DateType = DateType.PRINTED,
    startDate: String? = null
): DatedUnits {
    val current = trimBatchesToTotal(batches, total).orEmpty()
    if (units <= 0) return DatedUnits(total, current)
    val untracked = (total - current.sumOf { it.quantity }).coerceAtLeast(0)
    val newTotal = total + (units - untracked).coerceAtLeast(0)
    // New units are sealed, so they never join an opened batch even when the dates match.
    val index = current.indexOfFirst {
        it.expiryDate == expiryDate && it.dateType == dateType && it.startDate == startDate && it.openedDate == null
    }
    val updated = if (index >= 0) {
        current.mapIndexed { i, b -> if (i == index) b.copy(quantity = b.quantity + units) else b }
    } else {
        current + Batch(quantity = units, expiryDate = expiryDate, dateType = dateType, startDate = startDate)
    }
    return DatedUnits(newTotal, updated)
}
