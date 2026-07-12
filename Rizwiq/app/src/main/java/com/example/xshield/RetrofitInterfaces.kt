package com.example.xshield

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.*

// ----------------------------------------------------
// Data Models for REST Request/Response Payloads
// ----------------------------------------------------

data class RegisterDeviceRequest(
    val device_uuid: String,
    val device_name: String,
    val os_version: String? = null
)

data class RegisterDeviceResponse(
    val status: String,
    val message: String,
    val token: String? = null
)

data class UploadResponse(
    val status: String,
    val message: String,
    val file_id: Int? = null,
    val original_size: Long? = null,
    val compressed_size: Long? = null,
    val compression_ratio: Float? = null
)

data class FileMetadata(
    val id: Int,
    val file_name: String,
    val file_type: String,
    val original_size: Long,
    val compressed_size: Long,
    val compression_ratio: Float,
    val created_at: String,
    val storage_path: String,
    val thumbnail_path: String? = null,
    val preview_path: String? = null
)

data class ListFilesResponse(
    val status: String,
    val page: Int,
    val limit: Int,
    val total_records: Int,
    val total_pages: Int,
    val data: List<FileMetadata>
)

data class DeleteFileResponse(
    val status: String,
    val message: String,
    val physical_deleted: Boolean
)

// ----------------------------------------------------
// Retrofit Endpoint Definitions
// ----------------------------------------------------

interface XshieldApiService {

    /**
     * Registers a new device or fetches the existing token credentials.
     * Does not require Bearer token authorization.
     */
    @POST("kss/register_device.php")
    fun registerDevice(
        @Body request: RegisterDeviceRequest
    ): Call<RegisterDeviceResponse>

    /**
     * Uploads media payloads with custom type mappings.
     * Supports WebP images, screenshots, audio, and compressed videos.
     * Requires Authorization Bearer token header.
     */
    @Multipart
    @POST("kss/upload.php")
    fun uploadFile(
        @Header("Authorization") bearerToken: String,
        @Part file: MultipartBody.Part,
        @Part("file_type") fileType: RequestBody
    ): Call<UploadResponse>

    /**
     * Lists uploaded files index registry with pagination and filters.
     * Requires Authorization Bearer token header.
     */
    @GET("kss/list_files.php")
    fun listFiles(
        @Header("Authorization") bearerToken: String,
        @Query("file_type") fileType: String? = null,
        @Query("page") page: Int? = null,
        @Query("limit") limit: Int? = null
    ): Call<ListFilesResponse>

    /**
     * Downloads target files or low-res previews.
     * Requires Authorization Bearer token header.
     */
    @Streaming
    @GET("kss/download.php")
    fun downloadFile(
        @Header("Authorization") bearerToken: String,
        @Query("file_id") fileId: Int,
        @Query("version") version: String? = "original" // "original", "preview", "thumb"
    ): Call<ResponseBody>

    /**
     * Deletes file registry and physical media files from the server.
     * Requires Authorization Bearer token header.
     */
    @DELETE("kss/download.php") // Map to download endpoint handling DELETE method
    fun deleteFile(
        @Header("Authorization") bearerToken: String,
        @Query("file_id") fileId: Int
    ): Call<DeleteFileResponse>
}
