package com.example.llmstock.api

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * UPCitemdb free "trial" endpoint: no key, but limited to 100 lookups a day and 6 a minute per IP
 * (HTTP 429 when exceeded). Broad retail coverage, unreliable names, so it is the last resort.
 */
interface UpcItemDbApiService {
    @GET("prod/trial/lookup")
    suspend fun lookup(@Query("upc") upc: String): UpcItemDbResponse
}

data class UpcItemDbResponse(
    val code: String? = null,
    val total: Int = 0,
    val items: List<UpcItemDbItem>? = null
)

data class UpcItemDbItem(
    val ean: String? = null,
    val upc: String? = null,
    val title: String? = null,
    val brand: String? = null,
    val size: String? = null,
    val weight: String? = null,
    val images: List<String>? = null
)
