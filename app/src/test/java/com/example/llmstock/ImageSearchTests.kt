package com.example.llmstock

import com.example.llmstock.api.FoodSearchResponse
import com.example.llmstock.api.ImageSearchApiService
import com.example.llmstock.api.ImageSearchService
import com.example.llmstock.api.WikipediaResponse
import com.example.llmstock.data.model.FreshnessDefaults
import com.google.gson.Gson
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ImageSearchTests {

    private val wikiJson = """{"query":{"pages":{
        "9":{"index":2,"thumbnail":{"source":"https://img/second.jpg?utm_source=x"}},
        "3":{"index":3},
        "5":{"index":1,"thumbnail":{"source":"https://img/first.jpg"}}}}}"""
    private val foodJson = """{"products":[{"product_name":"Chips","image_front_url":"https://img/chips.jpg"}]}"""

    private class FakeApi(val wiki: () -> WikipediaResponse, val food: () -> FoodSearchResponse) : ImageSearchApiService {
        var wikiUrl = ""
        override suspend fun searchWikipedia(
            url: String, name: String, action: String, format: String, generator: String,
            limit: Int, prop: String, imageProp: String, size: Int
        ): WikipediaResponse { wikiUrl = url; return wiki() }

        override suspend fun searchOpenFoodFacts(
            url: String, name: String, simple: Int, action: String, json: Int, pageSize: Int, fields: String
        ): FoodSearchResponse = food()
    }

    private fun wiki() = Gson().fromJson(wikiJson, WikipediaResponse::class.java)
    private fun food() = Gson().fromJson(foodJson, FoodSearchResponse::class.java)

    @Test
    fun wikipediaComesFirst_inSearchOrder() = runTest {
        val api = FakeApi(::wiki, ::food)

        val images = ImageSearchService(api).search("banana", "pt")

        assertEquals(listOf("https://img/first.jpg", "https://img/second.jpg", "https://img/chips.jpg"), images)
        assertTrue(api.wikiUrl.startsWith("https://pt."))
    }

    @Test
    fun oneFailingSource_isIgnored() = runTest {
        val images = ImageSearchService(FakeApi({ throw IOException() }, ::food)).search("chips", "en")

        assertEquals(listOf("https://img/chips.jpg"), images)
    }

    @Test
    fun allSourcesFailing_isReported() = runTest {
        val service = ImageSearchService(FakeApi({ throw IOException() }, { throw IOException() }))

        assertTrue(runCatching { service.search("x", "en") }.exceptionOrNull() is IOException)
    }

    @Test
    fun categoryPeriods_overrideBuiltIn_andSurviveStorage() {
        val saved = FreshnessDefaults.decode(FreshnessDefaults.encode(mapOf("fresh_food" to 3, "pantry" to 90)))

        assertEquals(3, FreshnessDefaults.forCategory("fresh_food", saved))
        assertEquals(90, FreshnessDefaults.forCategory("pantry", saved))
        assertEquals(7, FreshnessDefaults.forCategory("dairy_chilled", saved))
        assertTrue(FreshnessDefaults.decode(setOf("fresh_food=abc", "broken", "pantry=0")).isEmpty())
    }
}
