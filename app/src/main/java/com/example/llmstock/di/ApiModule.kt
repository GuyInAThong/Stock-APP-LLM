package com.example.llmstock.di

import com.example.llmstock.api.B2ApiService
import com.example.llmstock.api.ImageSearchApiService
import com.example.llmstock.api.OpenFoodFactsApiService
import com.example.llmstock.api.OpenLibraryApiService
import com.example.llmstock.api.UpcItemDbApiService
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ApiModule {

    private const val BASE_URL = "https://api.backblazeb2.com/"
    private const val OPEN_FOOD_FACTS_BASE_URL = "https://world.openfoodfacts.org/"
    private const val OPEN_BEAUTY_FACTS_BASE_URL = "https://world.openbeautyfacts.org/"
    private const val OPEN_PRODUCTS_FACTS_BASE_URL = "https://world.openproductsfacts.org/"
    private const val OPEN_PET_FOOD_FACTS_BASE_URL = "https://world.openpetfoodfacts.org/"
    private const val OPEN_LIBRARY_BASE_URL = "https://openlibrary.org/"
    private const val UPCITEMDB_BASE_URL = "https://api.upcitemdb.com/"
    /** Wikimedia refuses picture downloads without a real contact address here. */
    const val USER_AGENT = "LLMStock/1.0 (https://github.com/GuyInAThong/Stock-APP-LLM)"

    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder().create()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    @Named("backblaze")
    fun provideBackblazeRetrofit(okHttpClient: OkHttpClient, gson: Gson): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    @Provides
    @Singleton
    @Named("openfoodfacts")
    fun provideOpenFoodFactsRetrofit(okHttpClient: OkHttpClient, gson: Gson): Retrofit =
        lookupRetrofit(OPEN_FOOD_FACTS_BASE_URL, okHttpClient, gson)

    @Provides
    @Singleton
    fun provideB2ApiService(@Named("backblaze") retrofit: Retrofit): B2ApiService {
        return retrofit.create(B2ApiService::class.java)
    }

    /** The Open*Facts projects ask API clients to identify themselves with a User-Agent. */
    private fun withUserAgent(okHttpClient: OkHttpClient): OkHttpClient = okHttpClient.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .build()

    private fun lookupRetrofit(baseUrl: String, okHttpClient: OkHttpClient, gson: Gson): Retrofit =
        Retrofit.Builder().baseUrl(baseUrl).client(withUserAgent(okHttpClient))
            .addConverterFactory(GsonConverterFactory.create(gson)).build()

    @Provides
    @Singleton
    @Named("openbeautyfacts")
    fun provideOpenBeautyFactsRetrofit(okHttpClient: OkHttpClient, gson: Gson): Retrofit =
        lookupRetrofit(OPEN_BEAUTY_FACTS_BASE_URL, okHttpClient, gson)

    @Provides
    @Singleton
    @Named("openproductsfacts")
    fun provideOpenProductsFactsRetrofit(okHttpClient: OkHttpClient, gson: Gson): Retrofit =
        lookupRetrofit(OPEN_PRODUCTS_FACTS_BASE_URL, okHttpClient, gson)

    @Provides
    @Singleton
    @Named("openpetfoodfacts")
    fun provideOpenPetFoodFactsRetrofit(okHttpClient: OkHttpClient, gson: Gson): Retrofit =
        lookupRetrofit(OPEN_PET_FOOD_FACTS_BASE_URL, okHttpClient, gson)

    @Provides
    @Singleton
    @Named("openpetfoodfacts")
    fun provideOpenPetFoodFactsApiService(@Named("openpetfoodfacts") retrofit: Retrofit): OpenFoodFactsApiService =
        retrofit.create(OpenFoodFactsApiService::class.java)

    @Provides
    @Singleton
    fun provideUpcItemDbApiService(okHttpClient: OkHttpClient, gson: Gson): UpcItemDbApiService =
        lookupRetrofit(UPCITEMDB_BASE_URL, okHttpClient, gson).create(UpcItemDbApiService::class.java)

    @Provides
    @Singleton
    @Named("openbeautyfacts")
    fun provideOpenBeautyFactsApiService(@Named("openbeautyfacts") retrofit: Retrofit): OpenFoodFactsApiService =
        retrofit.create(OpenFoodFactsApiService::class.java)

    @Provides
    @Singleton
    @Named("openproductsfacts")
    fun provideOpenProductsFactsApiService(@Named("openproductsfacts") retrofit: Retrofit): OpenFoodFactsApiService =
        retrofit.create(OpenFoodFactsApiService::class.java)

    @Provides
    @Singleton
    @Named("openfoodfacts")
    fun provideOpenFoodFactsApiService(@Named("openfoodfacts") retrofit: Retrofit): OpenFoodFactsApiService {
        return retrofit.create(OpenFoodFactsApiService::class.java)
    }

    /** Its calls use absolute URLs, so the base URL here is only a formality. */
    @Provides
    @Singleton
    fun provideImageSearchApiService(okHttpClient: OkHttpClient, gson: Gson): ImageSearchApiService =
        lookupRetrofit(OPEN_FOOD_FACTS_BASE_URL, okHttpClient, gson).create(ImageSearchApiService::class.java)

    @Provides
    @Singleton
    fun provideOpenLibraryApiService(okHttpClient: OkHttpClient, gson: Gson): OpenLibraryApiService =
        lookupRetrofit(OPEN_LIBRARY_BASE_URL, okHttpClient, gson).create(OpenLibraryApiService::class.java)
}
