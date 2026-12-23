package com.example.llmstock.data.sync

import com.example.llmstock.api.B2ApiService
import com.example.llmstock.api.B2DeleteFileRequest
import com.example.llmstock.api.B2FileInfo
import com.example.llmstock.api.B2GetUploadUrlRequest
import com.example.llmstock.api.B2ListFilesRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder

/** [CloudStore] on the Backblaze B2 native API, for one authorized session. */
class B2CloudStore(
    private val api: B2ApiService,
    private val apiUrl: String,
    private val downloadUrl: String,
    private val token: String,
    private val bucketId: String
) : CloudStore {

    override suspend fun list(prefix: String): List<CloudFile> = listAll("b2_list_file_names", prefix)

    override suspend fun versions(prefix: String): List<CloudFile> = listAll("b2_list_file_versions", prefix)

    private suspend fun listAll(operation: String, prefix: String): List<CloudFile> {
        val files = mutableListOf<CloudFile>()
        var request = B2ListFilesRequest(bucketId = bucketId, prefix = prefix)
        while (true) {
            val page = api.listFileNames("$apiUrl/b2api/v2/$operation", token, request)
            files += page.files.filter { it.action == null || it.action == "upload" }.map { it.toCloudFile() }
            val next = page.nextFileName ?: return files
            request = request.copy(startFileName = next, startFileId = page.nextFileId)
        }
    }

    override suspend fun upload(name: String, bytes: ByteArray, contentType: String): CloudFile {
        val target = api.getUploadUrl(
            "$apiUrl/b2api/v2/b2_get_upload_url", token, B2GetUploadUrlRequest(bucketId)
        )
        val response = api.uploadFile(
            uploadUrl = target.uploadUrl,
            uploadAuthToken = target.authorizationToken,
            encodedFileName = URLEncoder.encode(name, "UTF-8").replace("+", "%20").replace("%2F", "/"),
            contentType = contentType,
            sha1Hex = sha1Hex(bytes),
            body = bytes.toRequestBody(contentType.toMediaType())
        )
        return CloudFile(response.fileId, name, response.contentSha1, response.uploadTimestamp)
    }

    override suspend fun download(fileId: String): ByteArray =
        api.downloadFile("$downloadUrl/b2api/v2/b2_download_file_by_id?fileId=$fileId", token).bytes()

    override suspend fun delete(file: CloudFile) {
        api.deleteFileVersion(
            "$apiUrl/b2api/v2/b2_delete_file_version", token, B2DeleteFileRequest(file.name, file.fileId)
        ).close()
    }

    private fun B2FileInfo.toCloudFile() = CloudFile(fileId, fileName, contentSha1, uploadTimestamp)
}
