package com.example.llmstock.api

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/** Where a lookup result came from. [checkName] = the source is known to return wrong or odd names. */
enum class LookupSource(val displayName: String, val checkName: Boolean = false) {
    OPEN_FOOD_FACTS("Open Food Facts"),
    OPEN_BEAUTY_FACTS("Open Beauty Facts"),
    OPEN_PET_FOOD_FACTS("Open Pet Food Facts"),
    OPEN_PRODUCTS_FACTS("Open Products Facts"),
    OPEN_LIBRARY("Open Library"),
    UPCITEMDB("UPCitemdb", checkName = true)
}

/** A product found online, whatever catalog it came from. */
data class ProductInfo(
    val name: String?,
    val brands: String?,
    val quantity: String?,
    val imageUrls: List<String>,
    val source: LookupSource
)

/**
 * Other spellings of the same barcode, original first.
 * - 12-digit UPC-A ↔ 13-digit EAN-13 (leading zero).
 * - 10-digit ISBN-10 → 13-digit ISBN-13 (prepend "978"), so book codes are tried as EAN-13 too.
 * Non-digit input is returned as-is (e.g. QR codes).
 */
fun barcodeVariants(code: String): List<String> {
    val trimmed = code.trim()
    if (trimmed.isEmpty() || !trimmed.all { it.isDigit() }) return listOfNotNull(trimmed.ifEmpty { null })
    val variants = linkedSetOf(trimmed)
    when (trimmed.length) {
        10 -> variants.add("978${trimmed.dropLast(1)}")  // ISBN-10 → ISBN-13 (drop check digit, prepend 978)
        12 -> variants.add("0$trimmed")
        13 -> if (trimmed.startsWith("0")) variants.add(trimmed.drop(1))
    }
    return variants.toList()
}

/** True when this barcode is an ISBN (book): EAN-13 starting with 978 or 979. */
fun isIsbnBarcode(code: String): Boolean = code.length == 13 && (code.startsWith("978") || code.startsWith("979"))

fun OpenFoodFactsProduct.toProductInfo(source: LookupSource): ProductInfo? {
    val name = bestName()
    val images = allImageUrls()
    if (name == null && images.isEmpty()) return null
    return ProductInfo(name, brands?.trim()?.ifBlank { null }, quantity?.trim()?.ifBlank { null }, images, source)
}

fun UpcItemDbResponse.toProductInfo(): ProductInfo? {
    val item = items.orEmpty().firstOrNull { !it.title.isNullOrBlank() } ?: return null
    return ProductInfo(
        name = item.title?.trim(),
        brands = item.brand?.trim()?.ifBlank { null },
        quantity = (item.size?.ifBlank { null } ?: item.weight)?.trim()?.ifBlank { null },
        imageUrls = item.images.orEmpty().map { it.trim() }.filter { it.startsWith("http") }.distinct(),
        source = LookupSource.UPCITEMDB
    )
}

/** One catalog: returns a product or null (not found, error, or rate-limited all count as null). */
fun interface ProductSource {
    suspend fun find(barcode: String): ProductInfo?
}

/**
 * Asks the open catalogs in parallel (first in [primary] order wins), trying each barcode variant in turn,
 * and only then the rate-limited [fallback] sources, one call per variant at most.
 */
class BarcodeLookupEngine(
    private val primary: List<ProductSource>,
    private val fallback: List<ProductSource>,
    /** Diagnostics sink. A parameter so this class stays free of Android and testable on the JVM. */
    private val log: (String) -> Unit = {}
) {
    suspend fun lookup(barcode: String): ProductInfo? {
        val variants = barcodeVariants(barcode)
        for (code in variants) {
            val results = coroutineScope { primary.map { s -> async { safeFind(s, code) } }.awaitAll() }
            results.firstOrNull { it != null }?.let { return it }
        }
        for (source in fallback) {
            for (code in variants) safeFind(source, code)?.let { return it }
        }
        // Says plainly that the code was read fine but no catalog had it; see To Do #19.
        log("No catalog knows ${variants.joinToString("/")}")
        return null
    }

    private suspend fun safeFind(source: ProductSource, code: String): ProductInfo? = try {
        source.find(code)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        // Network, HTTP or parse error: treated as "not in that catalog", but logged so a broken
        // source is not mistaken for an unknown product.
        log("Source failed for $code: ${e.javaClass.simpleName} ${e.message}")
        null
    }
}

/**
 * App-wide lookup chain:
 *   Primary (parallel): Open Food/Beauty/Pet Food/Products Facts + Open Library (for ISBNs)
 *   Fallback (sequential, rate-limited): UPCitemdb
 *
 * Open Library is queried only for ISBN barcodes (978/979 prefix) to avoid unnecessary calls.
 */
@Singleton
class BarcodeLookupService @Inject constructor(
    @Named("openfoodfacts") private val openFoodFacts: OpenFoodFactsApiService,
    @Named("openbeautyfacts") private val openBeautyFacts: OpenFoodFactsApiService,
    @Named("openpetfoodfacts") private val openPetFoodFacts: OpenFoodFactsApiService,
    @Named("openproductsfacts") private val openProductsFacts: OpenFoodFactsApiService,
    private val openLibrary: OpenLibraryApiService,
    private val upcItemDb: UpcItemDbApiService
) {
    /** UPCitemdb answers 429 once the free quota is used; stop asking it for a while instead of hammering it. */
    @Volatile private var upcBlockedUntil = 0L

    private fun openFacts(api: OpenFoodFactsApiService, source: LookupSource) = ProductSource { code ->
        val r = api.getProductByBarcode(code)
        if (r.status == 1) r.product?.toProductInfo(source) else null
    }

    /** Open Library: only called for ISBN barcodes (978/979). Returns null for everything else. */
    private val openLibrarySource = ProductSource { code ->
        if (!isIsbnBarcode(code)) return@ProductSource null
        val key = "ISBN:$code"
        openLibrary.getByIsbn(key)[key]?.toProductInfo()
    }

    private val upcSource = ProductSource { code ->
        if (System.currentTimeMillis() < upcBlockedUntil) return@ProductSource null
        try {
            upcItemDb.lookup(code).toProductInfo()
        } catch (e: HttpException) {
            if (e.code() == 429) upcBlockedUntil = System.currentTimeMillis() + UPC_BACKOFF_MS
            null
        }
    }

    private val engine = BarcodeLookupEngine(
        primary = listOf(
            openFacts(openFoodFacts, LookupSource.OPEN_FOOD_FACTS),
            openFacts(openBeautyFacts, LookupSource.OPEN_BEAUTY_FACTS),
            openFacts(openPetFoodFacts, LookupSource.OPEN_PET_FOOD_FACTS),
            openFacts(openProductsFacts, LookupSource.OPEN_PRODUCTS_FACTS),
            openLibrarySource
        ),
        fallback = listOf(upcSource),
        log = { android.util.Log.i("BarcodeLookup", it) }
    )

    suspend fun lookup(barcode: String): ProductInfo? = engine.lookup(barcode)

    private companion object {
        const val UPC_BACKOFF_MS = 10 * 60 * 1000L
    }
}
