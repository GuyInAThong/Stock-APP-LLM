package com.example.llmstock

import com.example.llmstock.api.BarcodeLookupEngine
import com.example.llmstock.api.LookupSource
import com.example.llmstock.api.OpenFoodFactsProduct
import com.example.llmstock.api.OpenLibraryAuthor
import com.example.llmstock.api.OpenLibraryBook
import com.example.llmstock.api.OpenLibraryPublisher
import com.example.llmstock.api.ProductInfo
import com.example.llmstock.api.ProductSource
import com.example.llmstock.api.UpcItemDbItem
import com.example.llmstock.api.UpcItemDbResponse
import com.example.llmstock.api.barcodeVariants
import com.example.llmstock.api.isIsbnBarcode
import com.example.llmstock.api.toProductInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeLookupTests {

    private fun info(source: LookupSource, name: String = source.displayName) =
        ProductInfo(name, null, null, emptyList(), source)

    /** Fake catalog that knows [known] barcodes and records every code it was asked for. */
    private class Fake(private val known: Map<String, ProductInfo>, val fail: Boolean = false) : ProductSource {
        val asked = mutableListOf<String>()
        override suspend fun find(barcode: String): ProductInfo? {
            synchronized(asked) { asked.add(barcode) }
            if (fail) throw RuntimeException("boom")
            return known[barcode]
        }
    }

    @Test
    fun variants_addTheOtherUpcEanSpelling() {
        assertEquals(listOf("012345678905", "0012345678905"), barcodeVariants("012345678905"))
        assertEquals(listOf("0012345678905", "012345678905"), barcodeVariants("0012345678905"))
        assertEquals(listOf("5601312110014"), barcodeVariants(" 5601312110014 "))
        assertEquals(listOf("ABC-1"), barcodeVariants("ABC-1"))
        assertEquals(emptyList<String>(), barcodeVariants("  "))
    }

    @Test
    fun variants_isbn10ExpandsToIsbn13() {
        // Drop last digit (check), prepend 978
        val result = barcodeVariants("0141185198")
        assertEquals("0141185198", result[0])
        assertEquals("978014118519", result[1])  // 978 + first 9 digits of ISBN-10
    }

    @Test
    fun isIsbnBarcode_onlyForKnownBookPrefixes() {
        assertTrue(isIsbnBarcode("9780141185194"))
        assertTrue(isIsbnBarcode("9790141185194"))
        assertFalse(isIsbnBarcode("5449000000996"))  // Coca-Cola EAN
        assertFalse(isIsbnBarcode("012345678905"))   // 12-digit UPC
    }

    @Test
    fun openLibraryBook_mapsToProductInfo() {
        val book = OpenLibraryBook(
            title = "1984",
            authors = listOf(OpenLibraryAuthor("George Orwell")),
            publishers = listOf(OpenLibraryPublisher("Penguin"))
        )
        val info = book.toProductInfo()!!
        assertEquals("1984", info.name)
        assertEquals("George Orwell", info.brands)
        assertEquals(LookupSource.OPEN_LIBRARY, info.source)
    }

    @Test
    fun openLibraryBook_noTitle_returnsNull() {
        assertNull(OpenLibraryBook(title = null).toProductInfo())
        assertNull(OpenLibraryBook(title = "   ").toProductInfo())
    }

    @Test
    fun firstPrimarySourceInOrderWins_evenIfALaterOneAlsoKnowsIt() = runTest {
        val food = Fake(mapOf("123" to info(LookupSource.OPEN_FOOD_FACTS)))
        val beauty = Fake(mapOf("123" to info(LookupSource.OPEN_BEAUTY_FACTS)))
        val result = BarcodeLookupEngine(listOf(food, beauty), emptyList()).lookup("123")
        assertEquals(LookupSource.OPEN_FOOD_FACTS, result?.source)
    }

    @Test
    fun aFailingSourceDoesNotHideTheOthers() = runTest {
        val broken = Fake(emptyMap(), fail = true)
        val pet = Fake(mapOf("123" to info(LookupSource.OPEN_PET_FOOD_FACTS)))
        val result = BarcodeLookupEngine(listOf(broken, pet), emptyList()).lookup("123")
        assertEquals(LookupSource.OPEN_PET_FOOD_FACTS, result?.source)
    }

    @Test
    fun fallbackIsOnlyAskedWhenNoOpenCatalogHasIt() = runTest {
        val food = Fake(mapOf("123" to info(LookupSource.OPEN_FOOD_FACTS)))
        val upc = Fake(mapOf("123" to info(LookupSource.UPCITEMDB)))
        BarcodeLookupEngine(listOf(food), listOf(upc)).lookup("123")
        assertTrue(upc.asked.isEmpty())

        val miss = Fake(emptyMap())
        val result = BarcodeLookupEngine(listOf(miss), listOf(upc)).lookup("123")
        assertEquals(LookupSource.UPCITEMDB, result?.source)
    }

    @Test
    fun aUpcIsFoundUnderItsEanSpelling() = runTest {
        val food = Fake(mapOf("0012345678905" to info(LookupSource.OPEN_FOOD_FACTS)))
        val result = BarcodeLookupEngine(listOf(food), emptyList()).lookup("012345678905")
        assertEquals(LookupSource.OPEN_FOOD_FACTS, result?.source)
        assertEquals(listOf("012345678905", "0012345678905"), food.asked)
    }

    @Test
    fun nothingAnywhere_returnsNull() = runTest {
        assertNull(BarcodeLookupEngine(listOf(Fake(emptyMap())), listOf(Fake(emptyMap()))).lookup("123"))
    }

    @Test
    fun openFactsProductWithNoNameAndNoImage_countsAsNotFound() {
        assertNull(OpenFoodFactsProduct(code = "1").toProductInfo(LookupSource.OPEN_FOOD_FACTS))
        val named = OpenFoodFactsProduct(productName = " Leite ", brands = " ").toProductInfo(LookupSource.OPEN_FOOD_FACTS)
        assertEquals("Leite", named?.name)
        assertNull(named?.brands)
    }

    @Test
    fun upcItemDb_mapsTitleBrandSizeAndHttpImagesOnly() {
        val response = UpcItemDbResponse(
            code = "OK", total = 1,
            items = listOf(
                UpcItemDbItem(
                    title = " Coke 330ml ", brand = "Coca-Cola", size = "", weight = "1 lbs",
                    images = listOf("https://a/x.jpg", "ftp://bad", "https://a/x.jpg")
                )
            )
        )
        val result = response.toProductInfo()
        assertEquals("Coke 330ml", result?.name)
        assertEquals("Coca-Cola", result?.brands)
        assertEquals("1 lbs", result?.quantity)
        assertEquals(listOf("https://a/x.jpg"), result?.imageUrls)
        assertEquals(LookupSource.UPCITEMDB, result?.source)
        assertTrue(result!!.source.checkName)
    }

    @Test
    fun upcItemDb_emptyOrUntitled_isNotFound() {
        assertNull(UpcItemDbResponse(code = "OK", total = 0, items = emptyList()).toProductInfo())
        assertNull(UpcItemDbResponse(items = listOf(UpcItemDbItem(title = " "))).toProductInfo())
    }
}
