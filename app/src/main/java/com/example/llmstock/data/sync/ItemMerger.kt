package com.example.llmstock.data.sync

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.Item

/**
 * Three-way merge of items in cloud form, matched by id across every location at once, so a moved item
 * never ends up twice. [base] is what this device last saw in the cloud.
 */
object ItemMerger {

    /** [purgeMissing]: this device was away so long that deletion markers may already be gone. */
    fun merge(
        base: Map<String, Item>,
        local: List<Item>,
        cloud: List<Item>,
        purgeMissing: Boolean = false
    ): List<Item> {
        val localById = local.associateBy { it.id }
        val cloudById = cloud.associateBy { it.id }
        return (localById.keys + cloudById.keys).sorted().mapNotNull { id ->
            val mine = localById[id]
            val theirs = cloudById[id]
            val old = base[id]
            when {
                theirs == null -> mine?.takeUnless { purgeMissing && it == old }
                mine == null || mine == theirs -> theirs
                old == null -> newest(mine, theirs).let { winner ->
                    winner.copy(imageKey = winner.imageKey ?: mine.imageKey ?: theirs.imageKey).toCloud()
                }
                mine == old -> theirs
                theirs == old -> mine
                else -> mergeBoth(old, mine, theirs)
            }
        }
    }

    private fun newest(mine: Item, theirs: Item) = if (mine.lastUpdated > theirs.lastUpdated) mine else theirs

    /** Newest wins for every field except stock, where both devices' additions and removals count. */
    private fun mergeBoth(old: Item, mine: Item, theirs: Item): Item {
        val winner = newest(mine, theirs)
        if (winner.deleted) return winner
        // The picture follows whichever device changed it, even when the other edit is newer.
        val picture = when {
            mine.imageKey == old.imageKey && mine.imageUrl == old.imageUrl -> theirs
            theirs.imageKey == old.imageKey && theirs.imageUrl == old.imageUrl -> mine
            else -> winner
        }
        return winner.copy(
            imageUrl = picture.imageUrl,
            imageKey = picture.imageKey,
            quantity = (theirs.quantity + mine.quantity - old.quantity).coerceAtLeast(0),
            batches = mergeBatches(old.batchList, mine.batchList, theirs.batchList),
            lastUpdated = maxOf(mine.lastUpdated, theirs.lastUpdated)
        ).reconciled()
    }

    private fun mergeBatches(old: List<Batch>, mine: List<Batch>, theirs: List<Batch>): List<Batch>? {
        val oldById = old.associateBy { it.id }
        val mineById = mine.associateBy { it.id }
        val theirsById = theirs.associateBy { it.id }
        return (theirsById.keys + mineById.keys).mapNotNull { id ->
            val o = oldById[id]
            val m = mineById[id]
            val t = theirsById[id]
            val quantity = (t?.quantity ?: 0) + (m?.quantity ?: 0) - (o?.quantity ?: 0)
            // Dates come from the side that edited them.
            val datesEditedHere = m != null && (o == null || m.copy(quantity = o.quantity) != o)
            val dates = if (datesEditedHere) m else t ?: m
            dates?.copy(quantity = quantity)?.takeIf { quantity > 0 }
        }.ifEmpty { null }
    }
}
