package com.example.llmstock.api

import com.google.gson.annotations.SerializedName
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

data class B2AuthorizeResponse(
    @SerializedName("accountId") val accountId: String,
    @SerializedName("authorizationToken") val authorizationToken: String,
    @SerializedName("apiUrl") val apiUrl: String,
    @SerializedName("downloadUrl") val downloadUrl: String,
    @SerializedName("allowed") val allowed: B2Allowed? = null
)

data class B2Allowed(
    @SerializedName("bucketId") val bucketId: String? = null,
    @SerializedName("bucketName") val bucketName: String? = null,
    @SerializedName("capabilities") val capabilities: List<String>? = null
)

data class B2ListBucketsRequest(
    @SerializedName("accountId") val accountId: String,
    @SerializedName("bucketId") val bucketId: String? = null
)

data class B2ListBucketsResponse(
    @SerializedName("buckets") val buckets: List<B2Bucket> = emptyList()
)

data class B2Bucket(
    @SerializedName("bucketId") val bucketId: String,
    @SerializedName("bucketName") val bucketName: String
)

data class B2ListFilesRequest(
    @SerializedName("bucketId") val bucketId: String,
    @SerializedName("prefix") val prefix: String? = null,
    @SerializedName("maxFileCount") val maxFileCount: Int = 1000,
    @SerializedName("startFileName") val startFileName: String? = null,
    /** Only for listing versions. */
    @SerializedName("startFileId") val startFileId: String? = null
)

data class B2ListFilesResponse(
    @SerializedName("files") val files: List<B2FileInfo> = emptyList(),
    @SerializedName("nextFileName") val nextFileName: String? = null,
    @SerializedName("nextFileId") val nextFileId: String? = null
)

data class B2FileInfo(
    @SerializedName("fileId") val fileId: String,
    @SerializedName("fileName") val fileName: String,
    @SerializedName("contentLength") val contentLength: Long = 0L,
    @SerializedName("contentSha1") val contentSha1: String? = null,
    @SerializedName("uploadTimestamp") val uploadTimestamp: Long = 0L,
    @SerializedName("action") val action: String? = null
)

data class B2GetUploadUrlRequest(
    @SerializedName("bucketId") val bucketId: String
)

data class B2UploadUrlResponse(
    @SerializedName("bucketId") val bucketId: String,
    @SerializedName("uploadUrl") val uploadUrl: String,
    @SerializedName("authorizationToken") val authorizationToken: String
)

data class B2UploadFileResponse(
    @SerializedName("fileId") val fileId: String,
    @SerializedName("fileName") val fileName: String,
    @SerializedName("contentLength") val contentLength: Long = 0L,
    @SerializedName("contentSha1") val contentSha1: String = "",
    @SerializedName("uploadTimestamp") val uploadTimestamp: Long = 0L
)

data class B2DeleteFileRequest(
    @SerializedName("fileName") val fileName: String,
    @SerializedName("fileId") val fileId: String
)

interface B2ApiService {

    @POST
    suspend fun deleteFileVersion(
        @Url url: String,
        @Header("Authorization") authToken: String,
        @Body request: B2DeleteFileRequest
    ): ResponseBody

    @GET("https://api.backblazeb2.com/b2api/v2/b2_authorize_account")
    suspend fun authorizeAccount(
        @Header("Authorization") basicAuth: String
    ): B2AuthorizeResponse

    @POST
    suspend fun listBuckets(
        @Url url: String,
        @Header("Authorization") authToken: String,
        @Body request: B2ListBucketsRequest
    ): B2ListBucketsResponse

    @POST
    suspend fun listFileNames(
        @Url url: String,
        @Header("Authorization") authToken: String,
        @Body request: B2ListFilesRequest
    ): B2ListFilesResponse

    @POST
    suspend fun getUploadUrl(
        @Url url: String,
        @Header("Authorization") authToken: String,
        @Body request: B2GetUploadUrlRequest
    ): B2UploadUrlResponse

    @POST
    suspend fun uploadFile(
        @Url uploadUrl: String,
        @Header("Authorization") uploadAuthToken: String,
        @Header("X-Bz-File-Name") encodedFileName: String,
        @Header("Content-Type") contentType: String,
        @Header("X-Bz-Content-Sha1") sha1Hex: String,
        @Body body: RequestBody
    ): B2UploadFileResponse

    @GET
    suspend fun downloadFile(
        @Url downloadUrl: String,
        @Header("Authorization") authToken: String
    ): ResponseBody
}
