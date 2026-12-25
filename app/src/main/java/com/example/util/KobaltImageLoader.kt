package com.example.util

import android.content.Context
import android.util.Log
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.network.HttpException
import coil.util.Logger
import com.example.BuildConfig
import com.example.data.remote.CLOUDINARY_PLACEHOLDER_CLOUD_NAME
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

object KobaltImageLoader {
    private const val TAG = "KobaltImageLoader"
    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val IMAGE_ACCEPT_HEADER =
        "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
    private const val IMGBB_DIRECT_CONNECT_TIMEOUT_SECONDS = 10
    private const val IMGBB_DIRECT_READ_TIMEOUT_SECONDS = 15
    private const val DEFAULT_CONNECT_TIMEOUT_SECONDS = 25
    private const val DEFAULT_READ_TIMEOUT_SECONDS = 35
    private const val IMGBB_FALLBACK_COOLDOWN_MS = 10L * 60L * 1000L
    private val FALLBACK_HTTP_CODES = setOf(403, 429, 500, 502, 503, 504)

    @Volatile
    private var installed = false

    @Volatile
    private var bypassDirectImgBbUntilMs: Long = 0L

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext
            Coil.setImageLoader(buildImageLoader(appContext))
            installed = true
        }
    }

    fun buildImageLoader(
        context: Context,
        cloudinaryCloudNameProvider: () -> String = { BuildConfig.CLOUDINARY_CLOUD_NAME },
    ): ImageLoader {
        val okHttpClient = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(DEFAULT_CONNECT_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
            .readTimeout(DEFAULT_READ_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val originalUrl = original.url.toString()
                val host = original.url.host.lowercase(Locale.US)
                val cloudName = cloudinaryCloudNameProvider().trim()
                val canFallbackToCloudinary = isImgBbHost(host) &&
                    cloudName.isNotBlank() &&
                    cloudName != CLOUDINARY_PLACEHOLDER_CLOUD_NAME

                val baseRequestBuilder = original.newBuilder()
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", IMAGE_ACCEPT_HEADER)
                    .header("Accept-Language", "es-419,es;q=0.9,en;q=0.8")

                val proxyUrl = if (canFallbackToCloudinary) {
                    buildCloudinaryFetchUrl(originalUrl, cloudName)
                } else {
                    null
                }

                // If direct i.ibb.co recently timed out or failed, route immediately via Cloudinary/Cloudflare CDN.
                if (proxyUrl != null && System.currentTimeMillis() < bypassDirectImgBbUntilMs) {
                    val proxyRequest = baseRequestBuilder
                        .url(proxyUrl)
                        .removeHeader("Referer")
                        .build()
                    return@addInterceptor chain
                        .withConnectTimeout(DEFAULT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        .withReadTimeout(DEFAULT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        .proceed(proxyRequest)
                }

                val directRequest = baseRequestBuilder.apply {
                    if (isImgBbHost(host)) {
                        header("Referer", "https://ibb.co/")
                    }
                }.build()

                val directResponse = try {
                    chain
                        .withConnectTimeout(
                            if (proxyUrl != null) IMGBB_DIRECT_CONNECT_TIMEOUT_SECONDS else DEFAULT_CONNECT_TIMEOUT_SECONDS,
                            TimeUnit.SECONDS,
                        )
                        .withReadTimeout(
                            if (proxyUrl != null) IMGBB_DIRECT_READ_TIMEOUT_SECONDS else DEFAULT_READ_TIMEOUT_SECONDS,
                            TimeUnit.SECONDS,
                        )
                        .proceed(directRequest)
                } catch (e: IOException) {
                    if (proxyUrl != null && !chain.call().isCanceled() && shouldFallbackToCloudinary(e)) {
                        markDirectImgBbUnavailable()
                        Log.w(TAG, "Direct ImgBB failed (${e.javaClass.simpleName}); falling back to Cloudinary CDN")
                        val proxyRequest = original.newBuilder()
                            .url(proxyUrl)
                            .header("User-Agent", BROWSER_USER_AGENT)
                            .header("Accept", IMAGE_ACCEPT_HEADER)
                            .header("Accept-Language", "es-419,es;q=0.9,en;q=0.8")
                            .removeHeader("Referer")
                            .build()
                        return@addInterceptor chain
                            .withConnectTimeout(DEFAULT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                            .withReadTimeout(DEFAULT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                            .proceed(proxyRequest)
                    }
                    throw e
                }

                if (proxyUrl != null && directResponse.code in FALLBACK_HTTP_CODES) {
                    val code = directResponse.code
                    directResponse.close()
                    markDirectImgBbUnavailable()
                    Log.w(TAG, "Direct ImgBB returned HTTP $code; falling back to Cloudinary CDN")
                    val proxyRequest = original.newBuilder()
                        .url(proxyUrl)
                        .header("User-Agent", BROWSER_USER_AGENT)
                        .header("Accept", IMAGE_ACCEPT_HEADER)
                        .header("Accept-Language", "es-419,es;q=0.9,en;q=0.8")
                        .removeHeader("Referer")
                        .build()
                    return@addInterceptor chain
                        .withConnectTimeout(DEFAULT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        .withReadTimeout(DEFAULT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        .proceed(proxyRequest)
                }

                directResponse
            }
            .build()

        return ImageLoader.Builder(context)
            .okHttpClient(okHttpClient)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "kobalt_image_cache"))
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .logger(object : Logger {
                override var level: Int = Log.WARN

                override fun log(
                    tag: String,
                    priority: Int,
                    message: String?,
                    throwable: Throwable?,
                ) {
                    if (priority >= Log.WARN) {
                        Log.println(priority, TAG, listOfNotNull(tag, message).joinToString(": "))
                        if (throwable != null) {
                            Log.w(TAG, throwable.toString(), throwable)
                        }
                    }
                }
            })
            .build()
    }

    private fun markDirectImgBbUnavailable() {
        bypassDirectImgBbUntilMs = System.currentTimeMillis() + IMGBB_FALLBACK_COOLDOWN_MS
    }

    fun shouldFallbackToCloudinary(throwable: Throwable): Boolean {
        return throwable is SocketTimeoutException ||
            throwable is UnknownHostException ||
            throwable is SSLException ||
            throwable is InterruptedIOException ||
            throwable is IOException
    }

    fun buildCloudinaryFetchUrl(sourceUrl: String?, cloudName: String?): String? {
        val cleanCloud = cloudName?.trim().orEmpty()
        if (cleanCloud.isBlank() || cleanCloud == CLOUDINARY_PLACEHOLDER_CLOUD_NAME) return null
        val normalized = normalizeImageUrl(sourceUrl)?.replace(" ", "%20") ?: return null
        if (!normalized.startsWith("https://", ignoreCase = true) &&
            !normalized.startsWith("http://", ignoreCase = true)
        ) {
            return null
        }
        val host = runCatching { URI(normalized).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
        if (!isImgBbHost(host)) return null
        val safeUrl = normalized
            .replace("?", "%3F")
            .replace("#", "%23")
        return "https://res.cloudinary.com/$cleanCloud/image/fetch/$safeUrl"
    }

    fun isImgBbHost(host: String?): Boolean {
        val clean = host?.trim()?.lowercase(Locale.US).orEmpty()
        return clean == "ibb.co" ||
            clean.endsWith(".ibb.co") ||
            clean == "imgbb.com" ||
            clean.endsWith(".imgbb.com")
    }

    fun normalizeImageUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (!trimmed.startsWith("http://", ignoreCase = true)) return trimmed
        val host = runCatching { URI(trimmed).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
        return if (isImgBbHost(host) || host.endsWith("cloudinary.com")) {
            "https://" + trimmed.substring(7)
        } else {
            trimmed
        }
    }

    fun extractHostLabel(raw: String?): String {
        val normalized = normalizeImageUrl(raw) ?: return ""
        return when {
            normalized.startsWith("file://", ignoreCase = true) -> "archivo local"
            normalized.startsWith("/") -> "archivo local"
            else -> runCatching { URI(normalized).host.orEmpty() }.getOrDefault("")
        }
    }

    fun formatImageLoadError(throwable: Throwable?, uri: String?): String {
        val host = when (throwable) {
            is HttpException -> throwable.response.request.url.host.ifBlank { extractHostLabel(uri) }
            else -> extractHostLabel(uri)
        }
        val suffix = if (host.isNotBlank()) " ($host)" else ""
        return when (throwable) {
            is HttpException -> "Error HTTP ${throwable.response.code}$suffix"
            is UnknownHostException -> "Sin DNS / conexión$suffix"
            is SocketTimeoutException -> {
                val msg = throwable.message?.lowercase(Locale.US).orEmpty()
                when {
                    "connect" in msg -> "Conexión agotada$suffix"
                    "read" in msg -> "Lectura agotada$suffix"
                    else -> "Tiempo agotado$suffix"
                }
            }
            is SSLException -> "Error SSL/TLS$suffix"
            is FileNotFoundException -> "Archivo no encontrado$suffix"
            null -> "No se pudo cargar$suffix"
            else -> {
                val simple = throwable.javaClass.simpleName.ifBlank { "Error" }
                "$simple$suffix"
            }
        }
    }
}
