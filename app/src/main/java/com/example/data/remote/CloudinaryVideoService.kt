package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.ProductVideo
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

const val CLOUDINARY_API_BASE_URL = "https://api.cloudinary.com/"
const val CLOUDINARY_PLACEHOLDER_CLOUD_NAME = "MY_CLOUDINARY_CLOUD_NAME"
const val CLOUDINARY_PLACEHOLDER_UPLOAD_PRESET = "MY_CLOUDINARY_UPLOAD_PRESET"
const val CLOUDINARY_WEBM_TRANSFORM = "ac_none,c_limit,w_720,h_1280,q_auto"
const val CLOUDINARY_THUMB_TRANSFORM = "c_limit,w_640,q_auto,so_0"

@JsonClass(generateAdapter = true)
data class CloudinaryUploadResponse(
    @Json(name = "secure_url") val secureUrl: String? = null,
    val url: String? = null,
    @Json(name = "public_id") val publicId: String? = null,
    val format: String? = null,
    val bytes: Long? = null,
    val duration: Double? = null,
    val error: CloudinaryError? = null,
)

@JsonClass(generateAdapter = true)
data class CloudinaryError(
    val message: String? = null,
)

interface CloudinaryVideoApiService {
    @Multipart
    @POST("v1_1/{cloudName}/video/upload")
    suspend fun uploadVideo(
        @Path("cloudName") cloudName: String,
        @Part file: MultipartBody.Part,
        @Part("upload_preset") uploadPreset: RequestBody,
    ): Response<CloudinaryUploadResponse>
}

sealed class CloudinaryUploadOutcome {
    data class Success(
        val secureUrl: String,
        val thumbnailUrl: String,
        val durationMs: Long,
        val sizeBytes: Long,
        val format: String,
    ) : CloudinaryUploadOutcome()

    data class RetryableFailure(val reason: String) : CloudinaryUploadOutcome()
    data class PermanentFailure(val reason: String) : CloudinaryUploadOutcome()
}

class CloudinaryVideoUploader(
    private val service: CloudinaryVideoApiService = createDefaultService(),
    private val probeClient: OkHttpClient = defaultProbeClient,
    private val cloudNameProvider: () -> String = { BuildConfig.CLOUDINARY_CLOUD_NAME },
    private val uploadPresetProvider: () -> String = { BuildConfig.CLOUDINARY_UPLOAD_PRESET },
) {
    suspend fun upload(
        videoFile: File,
        fallbackDurationMs: Long = 0L,
        fallbackSizeBytes: Long = videoFile.length(),
    ): CloudinaryUploadOutcome {
        val cloudName = cloudNameProvider().trim()
        val uploadPreset = uploadPresetProvider().trim()

        if (cloudName.isBlank() ||
            cloudName == CLOUDINARY_PLACEHOLDER_CLOUD_NAME ||
            uploadPreset.isBlank() ||
            uploadPreset == CLOUDINARY_PLACEHOLDER_UPLOAD_PRESET
        ) {
            return CloudinaryUploadOutcome.PermanentFailure(
                "Falta configurar CLOUDINARY_CLOUD_NAME y CLOUDINARY_UPLOAD_PRESET en el panel de Secrets."
            )
        }

        if (!videoFile.exists() || videoFile.length() <= 0L) {
            return CloudinaryUploadOutcome.PermanentFailure(
                "El archivo local del video no existe."
            )
        }

        val (mimeType, uploadFilename) = resolveUploadMetadata(videoFile)
        val videoBody = videoFile.asRequestBody(mimeType.toMediaType())
        val filePart = MultipartBody.Part.createFormData(
            name = "file",
            filename = uploadFilename,
            body = videoBody,
        )
        val presetBody = uploadPreset.toRequestBody("text/plain".toMediaType())

        return try {
            val response = service.uploadVideo(
                cloudName = cloudName,
                file = filePart,
                uploadPreset = presetBody,
            )
            parseUploadResponse(
                response = response,
                fallbackDurationMs = fallbackDurationMs,
                fallbackSizeBytes = fallbackSizeBytes,
            )
        } catch (e: IOException) {
            CloudinaryUploadOutcome.RetryableFailure(
                e.localizedMessage ?: "Error de red al subir el video a Cloudinary."
            )
        } catch (e: Exception) {
            CloudinaryUploadOutcome.RetryableFailure(
                e.localizedMessage ?: "Error inesperado al comunicarse con Cloudinary."
            )
        }
    }

    suspend fun prewarmAndMeasureWebmSize(
        webmUrl: String,
        fallbackSizeBytes: Long,
    ): Long = withContext(Dispatchers.IO) {
        val cleanFallback = fallbackSizeBytes.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_SIZE_BYTES)
        if (!webmUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext cleanFallback
        }
        val request = Request.Builder()
            .url(webmUrl)
            .head()
            .build()
        runCatching {
            probeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use cleanFallback
                val headerSize = response.header("Content-Length")
                    ?.toLongOrNull()
                    ?.takeIf { it > 0L }
                val measured = headerSize ?: response.body?.contentLength()?.takeIf { it > 0L }
                measured?.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_SIZE_BYTES) ?: cleanFallback
            }
        }.getOrDefault(cleanFallback)
    }

    internal fun parseUploadResponse(
        response: Response<CloudinaryUploadResponse>,
        fallbackDurationMs: Long = 0L,
        fallbackSizeBytes: Long = 0L,
    ): CloudinaryUploadOutcome {
        if (response.isSuccessful) {
            val body = response.body()
            val rawSecureUrl = body?.secureUrl?.trim()
                ?.takeIf { it.startsWith("https://", ignoreCase = true) }
                ?: body?.url?.trim()
                    ?.replaceFirst("http://", "https://", ignoreCase = true)
                    ?.takeIf { it.startsWith("https://", ignoreCase = true) }

            return if (!rawSecureUrl.isNullOrBlank()) {
                val optimizedWebmUrl = buildOptimizedWebmUrl(rawSecureUrl)
                val resolvedDurationMs = body?.duration
                    ?.takeIf { it > 0.0 }
                    ?.let { (it * 1000.0).roundToLong() }
                    ?: fallbackDurationMs.coerceAtLeast(1L)
                val resolvedBytes = body?.bytes
                    ?.takeIf { it > 0L }
                    ?: fallbackSizeBytes.coerceAtLeast(1L)
                val resolvedFormat = if (optimizedWebmUrl.endsWith(".webm", ignoreCase = true)) {
                    "webm"
                } else {
                    body?.format?.lowercase(Locale.US)?.ifBlank { "webm" } ?: "webm"
                }
                val thumbnailUrl = buildThumbnailUrl(rawSecureUrl)

                CloudinaryUploadOutcome.Success(
                    secureUrl = optimizedWebmUrl,
                    thumbnailUrl = thumbnailUrl,
                    durationMs = resolvedDurationMs,
                    sizeBytes = resolvedBytes,
                    format = resolvedFormat,
                )
            } else {
                CloudinaryUploadOutcome.PermanentFailure(
                    body?.error?.message ?: "Cloudinary no devolvió una URL HTTPS válida."
                )
            }
        }

        val code = response.code()
        val errorBody = runCatching { response.errorBody()?.string() }.getOrNull()
        val parsedMsg = errorBody?.let {
            runCatching {
                Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                    .adapter(CloudinaryUploadResponse::class.java)
                    .fromJson(it)
                    ?.error
                    ?.message
            }.getOrNull()
        }

        val message = parsedMsg ?: "Error HTTP $code de Cloudinary"
        return if (code == 429 || code >= 500) {
            CloudinaryUploadOutcome.RetryableFailure(message)
        } else {
            CloudinaryUploadOutcome.PermanentFailure(message)
        }
    }

    companion object {
        private const val VIDEO_UPLOAD_MARKER = "/video/upload/"

        private val defaultProbeClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        internal fun resolveUploadMetadata(videoFile: File): Pair<String, String> {
            val name = videoFile.name.trim().ifBlank { "product_video.mp4" }
            val lower = name.lowercase(Locale.US)
            return when {
                lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4" to name
                lower.endsWith(".webm") -> "video/webm" to name
                else -> "video/webm" to "$name.webm"
            }
        }

        fun buildOptimizedWebmUrl(secureVideoUrl: String): String {
            val clean = secureVideoUrl.trim()
            val idx = clean.indexOf(VIDEO_UPLOAD_MARKER)
            if (idx < 0) return clean
            val prefix = clean.substring(0, idx + VIDEO_UPLOAD_MARKER.length)
            val suffix = clean.substring(idx + VIDEO_UPLOAD_MARKER.length)
            val strippedSuffix = if (suffix.startsWith("$CLOUDINARY_WEBM_TRANSFORM/")) {
                suffix.removePrefix("$CLOUDINARY_WEBM_TRANSFORM/")
            } else {
                suffix
            }
            val dotIdx = strippedSuffix.lastIndexOf('.')
            val slashIdx = strippedSuffix.lastIndexOf('/')
            val webmSuffix = if (dotIdx > slashIdx) {
                strippedSuffix.substring(0, dotIdx) + ".webm"
            } else {
                "$strippedSuffix.webm"
            }
            return "$prefix$CLOUDINARY_WEBM_TRANSFORM/$webmSuffix"
        }

        fun buildThumbnailUrl(secureVideoUrl: String): String {
            val clean = secureVideoUrl.trim()
            val idx = clean.indexOf(VIDEO_UPLOAD_MARKER)
            if (idx < 0) return ""
            val prefix = clean.substring(0, idx + VIDEO_UPLOAD_MARKER.length)
            var suffix = clean.substring(idx + VIDEO_UPLOAD_MARKER.length)
            if (suffix.startsWith("$CLOUDINARY_WEBM_TRANSFORM/")) {
                suffix = suffix.removePrefix("$CLOUDINARY_WEBM_TRANSFORM/")
            }
            val withOffset = if (suffix.startsWith("$CLOUDINARY_THUMB_TRANSFORM/") || suffix.startsWith("so_")) {
                "$prefix$suffix"
            } else {
                "$prefix$CLOUDINARY_THUMB_TRANSFORM/$suffix"
            }
            val dotIdx = withOffset.lastIndexOf('.')
            val slashIdx = withOffset.lastIndexOf('/')
            return if (dotIdx > slashIdx) {
                withOffset.substring(0, dotIdx) + ".jpg"
            } else {
                "$withOffset.jpg"
            }
        }

        fun createDefaultService(baseUrl: String = CLOUDINARY_API_BASE_URL): CloudinaryVideoApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .add(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(CloudinaryVideoApiService::class.java)
        }
    }
}
