package com.example.llmstock.data.sync

import com.example.llmstock.data.model.Item

data class SyncMergeResult(
    val mergedItems: List<Item>,
    val itemsToSaveLocally: List<Item>,
    val needsRemoteUpload: Boolean
)

/**
 * Pure Last-Write-Wins (LWW) conflict resolver comparing [Item.lastUpdated].
 */
object SyncConflictResolver {

    fun merge(
        localItems: List<Item>,
        remoteItems: List<Item>
    ): SyncMergeResult {
        val localById = localItems.associateBy { it.id }
        val remoteById = remoteItems.associateBy { it.id }
        val allIds = (localById.keys + remoteById.keys).toSet()

        val merged = mutableListOf<Item>()
        val toSaveLocally = mutableListOf<Item>()
        var needsRemoteUpload = false

        for (id in allIds) {
            val local = localById[id]
            val remote = remoteById[id]

            when {
                local != null && remote == null -> {
                    merged.add(local)
                    needsRemoteUpload = true
                }

                local == null && remote != null -> {
                    merged.add(remote)
                    toSaveLocally.add(remote)
                }

                local != null && remote != null -> {
                    if (remote.lastUpdated > local.lastUpdated) {
                        var resolved = remote
                        if (remote.imageUrl.isNullOrBlank() && !local.imageUrl.isNullOrBlank()) {
                            resolved = resolved.copy(imageUrl = local.imageUrl)
                        }
                        // An older app version does not know about subLocation, so its upload has none.
                        // Letting it win would quietly lose the spot; an absent value is not a deletion.
                        if (remote.subLocation.isNullOrBlank() && !local.subLocation.isNullOrBlank()) {
                            resolved = resolved.copy(subLocation = local.subLocation)
                        }
                        if (remote.warnDays == null && local.warnDays != null) {
                            resolved = resolved.copy(warnDays = local.warnDays)
                        }
                        merged.add(resolved)
                        toSaveLocally.add(resolved)
                    } else if (local.lastUpdated > remote.lastUpdated) {
                        merged.add(local)
                        needsRemoteUpload = true
                    } else {
                        // Equal timestamps: keep local, but take anything it is missing that remote has.
                        var resolved = local
                        if (local.imageUrl.isNullOrBlank() && !remote.imageUrl.isNullOrBlank()) {
                            resolved = resolved.copy(imageUrl = remote.imageUrl)
                        }
                        if (local.subLocation.isNullOrBlank() && !remote.subLocation.isNullOrBlank()) {
                            resolved = resolved.copy(subLocation = remote.subLocation)
                        }
                        if (local.warnDays == null && remote.warnDays != null) {
                            resolved = resolved.copy(warnDays = remote.warnDays)
                        }
                        if (resolved != local) toSaveLocally.add(resolved)
                        if (resolved != remote) {
                            needsRemoteUpload = true
                        }
                        merged.add(resolved)
                    }
                }
            }
        }

        val sortedMerged = merged.sortedBy { it.name.lowercase() }
        return SyncMergeResult(
            mergedItems = sortedMerged,
            itemsToSaveLocally = toSaveLocally,
            needsRemoteUpload = needsRemoteUpload || remoteItems.isEmpty() && localItems.isNotEmpty()
        )
    }
}
