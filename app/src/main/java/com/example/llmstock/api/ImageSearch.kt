package com.example.llmstock.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url
import javax.inject.Inject
import javax.inject.Singleton

/** Name-based picture search. URLs are absolute because the calls go to different hosts. No key needed. */
interface ImageSearchApiService {
    @GET
    suspend fun searchWikipedia(
        @Url url: String,
        @Query("gsrsearch") name: String,
        @Query("action") action: String = "query",
        @Query("format") format: String = "json",
        @Query("generator") generator: String = "search",
        @Query("gsrlimit") limit: Int = 5,
        @Query("prop") prop: String = "pageimages",
        @Query("piprop") imageProp: String = "thumbnail",
        @Query("pithumbsize") size: Int = 500
    ): WikipediaResponse

    @GET
    suspend fun searchOpenFoodFacts(
        @Url url: String,
        @Query("search_terms") name: String,
        @Query("search_simple") simple: Int = 1,
        @Query("action") action: String = "process",
        @Query("json") json: Int = 1,
        @Query("page_size") pageSize: Int = 6,
        @Query("fields") fields: String = "product_name,image_front_url"
    ): FoodSearchResponse
}

data class WikipediaResponse(val query: WikipediaQuery? = null)
data class WikipediaQuery(val pages: Map<String, WikipediaPage>? = null)
data class WikipediaPage(val index: Int? = null, val thumbnail: WikipediaThumbnail? = null)
data class WikipediaThumbnail(val source: String? = null)
data class FoodSearchResponse(val products: List<OpenFoodFactsProduct>? = null)

/** Picture links in search order, without the tracking parameters Wikipedia appends. */
fun WikipediaResponse.imageUrls(): List<String> =
    query?.pages.orEmpty().values
        .sortedBy { it.index ?: Int.MAX_VALUE }
        .mapNotNull { it.thumbnail?.source?.substringBefore('?') }
        .filter { it.startsWith("https://") }

/** Finds pictures for items without a barcode, such as loose fruit. */
@Singleton
class ImageSearchService @Inject constructor(private val api: ImageSearchApiService) {

    /**
     * Wikipedia first (plain fruit and vegetables), then Open Food Facts (packaged products).
     * One failing source is ignored; throws only when all of them failed.
     */
    suspend fun search(name: String, language: String): List<String> = coroutineScope {
        val wiki = if (language.startsWith("pt")) "pt" else "en"
        val results = listOf(
            async { attempt { api.searchWikipedia("https://$wiki.wikipedia.org/w/api.php", name).imageUrls() } },
            async {
                attempt {
                    api.searchOpenFoodFacts("https://world.openfoodfacts.org/cgi/search.pl", name)
                        .products.orEmpty().mapNotNull { it.allImageUrls().firstOrNull() }
                }
            }
        ).awaitAll()
        if (results.all { it.isFailure }) throw results.first().exceptionOrNull()!!
        results.flatMap { it.getOrDefault(emptyList()) }.distinct()
    }

    private suspend fun attempt(block: suspend () -> List<String>): Result<List<String>> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
