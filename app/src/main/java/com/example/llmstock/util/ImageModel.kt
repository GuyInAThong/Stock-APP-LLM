package com.example.llmstock.util

/**
 * Picks the image reference a loader can actually fetch, or null when there is none.
 *
 * After a sync `Item.imageUrl` may hold a `b2://` key. Coil cannot fetch that, so showing it would
 * leave an empty frame; the original online URL is used instead when one exists.
 *
 * [fileExists] is injected so this stays a pure function and can be unit-tested without the filesystem.
 */
fun resolveImageModel(
    imageUrl: String?,
    onlineImageUrl: String?,
    fileExists: (String) -> Boolean
): String? {
    for (candidate in listOf(imageUrl, onlineImageUrl)) {
        val value = candidate?.trim()
        if (value.isNullOrBlank() || value.startsWith("b2://")) continue
        val path = value.removePrefix("file://")
        if (fileExists(path)) return path
        if (value.startsWith("http://") || value.startsWith("https://")) return value
    }
    return null
}
