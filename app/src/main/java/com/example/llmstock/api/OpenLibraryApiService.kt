package com.example.llmstock.api

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Open Library Books API — covers ISBN barcodes (978/979 prefix). No key, no stated rate limit.
 * Returns a map keyed by "ISBN:{code}". Empty map = not found.
 * https://openlibrary.org/dev/docs/api#anchor_books
 */
interface OpenLibraryApiService {
    @GET("api/books")
    suspend fun getByIsbn(
        @Query("bibkeys") bibkeys: String,         // "ISBN:9780141185194"
        @Query("format") format: String = "json",
        @Query("jscmd") jscmd: String = "data"
    ): Map<String, OpenLibraryBook>
}

data class OpenLibraryBook(
    val title: String? = null,
    val authors: List<OpenLibraryAuthor>? = null,
    val publishers: List<OpenLibraryPublisher>? = null,
    @SerializedName("publish_date") val publishDate: String? = null
)

data class OpenLibraryAuthor(val name: String? = null)
data class OpenLibraryPublisher(val name: String? = null)

fun OpenLibraryBook.toProductInfo(): ProductInfo? {
    val name = title?.trim()?.ifBlank { null } ?: return null
    val authors = authors?.mapNotNull { it.name?.trim()?.ifBlank { null } }?.joinToString(", ")
    val publisher = publishers?.firstOrNull()?.name?.trim()?.ifBlank { null }
    val brands = authors?.ifBlank { null } ?: publisher
    return ProductInfo(
        name = name,
        brands = brands,
        quantity = null,
        imageUrls = emptyList(),
        source = LookupSource.OPEN_LIBRARY
    )
}
