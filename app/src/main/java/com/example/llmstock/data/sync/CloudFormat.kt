package com.example.llmstock.data.sync

import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import com.example.llmstock.data.model.Item
import java.security.MessageDigest

/** Layout of the bucket. Raise [SCHEMA_VERSION] when a change would break older apps. */
object CloudFormat {
    const val SCHEMA_VERSION = 1
    const val CHANGELOG = "changelog.json"
    const val LOCK = "sync.lock"
    const val LOCATIONS_PREFIX = "locations/"
    const val UNASSIGNED = "locations/unassigned.json"
    const val IMAGES_PREFIX = "images/"
    const val LEGACY_ITEMS = "llmstock_items.json"
    const val LEGACY_LOCATIONS = "llmstock_locations.json"
    const val MAX_ENTRIES = 500

    fun locationFile(id: String) = "$LOCATIONS_PREFIX$id.json"
}

/** One location with its spots and items. `location` is null in the unassigned file. */
data class LocationDatabase(
    val schemaVersion: Int = CloudFormat.SCHEMA_VERSION,
    val location: LocationEntity? = null,
    val subLocations: List<SubLocationEntity> = emptyList(),
    val items: List<Item> = emptyList()
)

data class DatabaseRef(val fileId: String = "", val sha1: String = "", val updatedAt: Long = 0L)

data class DatabaseChange(val database: String = "", val oldSha1: String? = null, val newSha1: String = "")

data class ChangeEntry(
    val id: String = "",
    val revision: Long = 0L,
    val timestamp: Long = 0L,
    val deviceId: String = "",
    val changes: List<DatabaseChange> = emptyList()
)

data class Changelog(
    val schemaVersion: Int = CloudFormat.SCHEMA_VERSION,
    val databases: Map<String, DatabaseRef> = emptyMap(),
    val entries: List<ChangeEntry> = emptyList(),
    /** Pictures no item points at, with the time that was first noticed. */
    val unusedImages: Map<String, Long> = emptyMap()
)

fun isWebUrl(value: String?): Boolean =
    value != null && (value.startsWith("http://") || value.startsWith("https://"))

fun isLocalPath(value: String?): Boolean =
    !value.isNullOrBlank() && !isWebUrl(value) && !value.startsWith("b2://")

/** Carries the picture name of the old format (`b2://key`) over to [Item.imageKey]. */
fun Item.withLegacyImageKey(): Item {
    if (imageKey != null) return this
    val legacy = imageUrl?.takeIf { it.startsWith("b2://") } ?: return this
    return copy(imageKey = legacy.removePrefix("b2://"))
}

/** The device-independent form that is compared and uploaded: no local paths. */
fun Item.toCloud(): Item = withLegacyImageKey().let { item ->
    item.copy(
        imageUrl = item.imageUrl.takeIf { item.imageKey == null && isWebUrl(it) },
        onlineImageUrl = item.onlineImageUrl.takeIf { isWebUrl(it) },
        subLocation = item.subLocation?.takeIf { it.isNotBlank() },
        batches = item.batches?.ifEmpty { null }
    )
}

/** Turns a merged cloud item back into a row, keeping this device's picture file while the picture is the same. */
fun Item.toLocal(row: Item?): Item {
    val keep = row != null && row.imageKey == imageKey &&
        (isLocalPath(row.imageUrl) || (imageKey != null && isWebUrl(row.imageUrl)))
    return if (keep) copy(imageUrl = row?.imageUrl) else this
}

fun sha1Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
