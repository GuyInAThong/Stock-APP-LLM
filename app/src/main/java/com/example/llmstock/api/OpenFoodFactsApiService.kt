package com.example.llmstock.api

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface OpenFoodFactsApiService {

    /**
     * v2 JSON-only endpoint. The old `/product/{barcode}.json` path may return HTML when a product
     * page exists but the Accept header is missing; the v2 path always returns JSON.
     */
    @GET("api/v2/product/{barcode}")
    suspend fun getProductByBarcode(
        @Path("barcode") barcode: String,
        @Query("fields") fields: String = "code,product_name,product_name_en,product_name_pt,generic_name,image_url,image_small_url,image_front_url,image_front_small_url,image_ingredients_url,image_nutrition_url,image_packaging_url,selected_images,brands,categories,quantity"
    ): OpenFoodFactsResponse
}

data class OpenFoodFactsResponse(
    val status: Int = 0,
    val product: OpenFoodFactsProduct? = null,
    @SerializedName("status_verbose") val message: String? = null
)

data class OpenFoodFactsProduct(
    val code: String? = null,
    @SerializedName("product_name") val productName: String? = null,
    @SerializedName("product_name_en") val productNameEn: String? = null,
    @SerializedName("product_name_pt") val productNamePt: String? = null,
    @SerializedName("generic_name") val genericName: String? = null,
    @SerializedName("image_url") val imageUrl: String? = null,
    @SerializedName("image_small_url") val imageSmallUrl: String? = null,
    @SerializedName("image_front_url") val imageFrontUrl: String? = null,
    @SerializedName("image_front_small_url") val imageFrontSmallUrl: String? = null,
    @SerializedName("image_ingredients_url") val imageIngredientsUrl: String? = null,
    @SerializedName("image_nutrition_url") val imageNutritionUrl: String? = null,
    @SerializedName("image_packaging_url") val imagePackagingUrl: String? = null,
    @SerializedName("selected_images") val selectedImages: Map<String, OpenFoodFactsSelectedImageGroup>? = null,
    val brands: String? = null,
    val categories: String? = null,
    val quantity: String? = null
) {
    fun bestName(language: String = java.util.Locale.getDefault().language): String? =
        (if (language == "pt") listOf(productNamePt, productName, productNameEn, genericName, brands)
        else listOf(productName, productNamePt, productNameEn, genericName, brands))
        .firstOrNull { !it.isNullOrBlank() }
        ?.trim()

    fun allImageUrls(): List<String> {
        val urls = linkedSetOf<String>()
        listOf(
            imageFrontUrl,
            imageUrl,
            imagePackagingUrl,
            imageIngredientsUrl,
            imageNutritionUrl,
            imageFrontSmallUrl,
            imageSmallUrl
        ).forEach { url ->
            if (!url.isNullOrBlank()) urls.add(url.trim())
        }
        selectedImages?.values?.forEach { group ->
            group.display?.values?.forEach { url ->
                if (!url.isNullOrBlank()) urls.add(url.trim())
            }
            group.small?.values?.forEach { url ->
                if (!url.isNullOrBlank()) urls.add(url.trim())
            }
        }
        return urls.toList()
    }
}

data class OpenFoodFactsSelectedImageGroup(
    val display: Map<String, String?>? = null,
    val small: Map<String, String?>? = null
)