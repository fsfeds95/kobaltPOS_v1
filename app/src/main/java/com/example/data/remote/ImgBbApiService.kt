package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

const val IMGBB_BASE_URL = "https://api.imgbb.com/"
const val IMGBB_PLACEHOLDER_KEY = "MY_IMGBB_API_KEY"

@JsonClass(generateAdapter = true)
data class ImgBbUploadResponse(
    val data: ImgBbData? = null,
    val success: Boolean = false,
    val status: Int = 0,
    val error: ImgBbError? = null,
)

@JsonClass(generateAdapter = true)
data class ImgBbData(
    val id: String? = null,
    val title: String? = null,
    val url: String? = null,
    @Json(name = "display_url") val displayUrl: String? = null,
    @Json(name = "delete_url") val deleteUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class ImgBbError(
    val message: String? = null,
    val code: Int? = null,
)

interface ImgBbApiService {
    @Multipart
    @POST("1/upload")
    suspend fun uploadImage(
        @Query("key") apiKey: String,
        @Part image: MultipartBody.Part,
        @Part("name") name: RequestBody? = null,
    ): Response<ImgBbUploadResponse>
}

sealed class ImgBbUploadOutcome {
    data class Success(val imageUrl: String) : ImgBbUploadOutcome()
    data class RetryableFailure(val reason: String) : ImgBbUploadOutcome()
    data class PermanentFailure(val reason: String) : ImgBbUploadOutcome()
}

class ImgBbUploader(
    private val service: ImgBbApiService = createDefaultService(),
    private val apiKeyProvider: () -> String = { BuildConfig.IMGBB_API_KEY },
) {
    suspend fun upload(
        imageFile: File,
        imageName: String,
    ): ImgBbUploadOutcome {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank() || apiKey == IMGBB_PLACEHOLDER_KEY) {
            return ImgBbUploadOutcome.PermanentFailure(
                "Falta configurar IMGBB_API_KEY en el panel de Secrets."
            )
        }
        if (!imageFile.exists() || imageFile.length() <= 0L) {
            return ImgBbUploadOutcome.PermanentFailure(
                "El archivo local de la imagen no existe."
            )
        }

        val imageBody = imageFile.asRequestBody("image/jpeg".toMediaType())
        val imagePart = MultipartBody.Part.createFormData(
            name = "image",
            filename = imageFile.name.ifBlank { "product.jpg" },
            body = imageBody,
        )
        val cleanName = imageName.trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(64)
            .ifBlank { "kobalt_product" }
        val nameBody = cleanName.toRequestBody("text/plain".toMediaType())

        return try {
            val response = service.uploadImage(
                apiKey = apiKey,
                image = imagePart,
                name = nameBody,
            )
            parseUploadResponse(response)
        } catch (e: IOException) {
            ImgBbUploadOutcome.RetryableFailure(
                e.localizedMessage ?: "Error de red al subir la imagen a ImgBB."
            )
        } catch (e: Exception) {
            ImgBbUploadOutcome.RetryableFailure(
                e.localizedMessage ?: "Error inesperado al comunicarse con ImgBB."
            )
        }
    }

    internal fun parseUploadResponse(response: Response<ImgBbUploadResponse>): ImgBbUploadOutcome {
        if (response.isSuccessful) {
            val body = response.body()
            val resolvedUrl = body?.data?.url?.trim()
                ?.let { raw ->
                    when {
                        raw.startsWith("https://", ignoreCase = true) -> raw
                        raw.startsWith("http://", ignoreCase = true) -> "https://" + raw.substring(7)
                        else -> null
                    }
                }
                ?: body?.data?.displayUrl?.trim()
                    ?.let { raw ->
                        when {
                            raw.startsWith("https://", ignoreCase = true) -> raw
                            raw.startsWith("http://", ignoreCase = true) -> "https://" + raw.substring(7)
                            else -> null
                        }
                    }

            return if (body?.success == true && !resolvedUrl.isNullOrBlank()) {
                ImgBbUploadOutcome.Success(resolvedUrl)
            } else {
                ImgBbUploadOutcome.PermanentFailure(
                    body?.error?.message ?: "ImgBB no devolvió una URL válida."
                )
            }
        }

        val code = response.code()
        val errorBody = runCatching { response.errorBody()?.string() }.getOrNull()
        val parsedMsg = errorBody?.let {
            runCatching {
                Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                    .adapter(ImgBbUploadResponse::class.java)
                    .fromJson(it)
                    ?.error
                    ?.message
            }.getOrNull()
        }

        val message = parsedMsg ?: "Error HTTP $code de ImgBB"
        return if (code == 429 || code >= 500) {
            ImgBbUploadOutcome.RetryableFailure(message)
        } else {
            ImgBbUploadOutcome.PermanentFailure(message)
        }
    }

    companion object {
        fun createDefaultService(baseUrl: String = IMGBB_BASE_URL): ImgBbApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(45, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .add(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(ImgBbApiService::class.java)
        }
    }
}
