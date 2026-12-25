package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.ProductVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class StagedVideoResult(
    val filePath: String,
    val fileUri: String,
    val thumbnailPath: String,
    val thumbnailUri: String,
    val durationMs: Long,
    val sizeBytes: Long,
)

object ProductVideoProcessor {
    const val MAX_VIDEOS_PER_PRODUCT = ProductVideo.MAX_VIDEOS_PER_PRODUCT
    const val MAX_VIDEO_DURATION_MS = ProductVideo.MAX_PRODUCT_VIDEO_DURATION_MS
    const val MAX_VIDEO_SIZE_BYTES = ProductVideo.MAX_PRODUCT_VIDEO_SIZE_BYTES
    private const val VIDEOS_DIR = "product_videos"
    private const val THUMB_MAX_DIMENSION_PX = 640

    private val EBML_MAGIC_HEADER = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
    private val KNOWN_MP4_BRANDS = listOf(
        "isom", "iso2", "iso3", "iso4", "iso5", "iso6",
        "mp41", "mp42", "m4v", "avc1", "av01", "dash", "f4v",
    )

    fun isRemoteHttpUrl(value: String?): Boolean {
        val trimmed = value?.trim().orEmpty()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    fun isLocalVideoReference(value: String?): Boolean {
        val trimmed = value?.trim().orEmpty()
        return trimmed.isNotBlank() && !isRemoteHttpUrl(trimmed)
    }

    fun extractLocalFilePath(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isBlank() || isRemoteHttpUrl(trimmed)) return null
        return when {
            trimmed.startsWith("file://", ignoreCase = true) ->
                runCatching { java.net.URI(trimmed).path }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: trimmed.substring(7).takeIf { it.isNotBlank() }
            trimmed.startsWith("/") -> trimmed
            else -> null
        }
    }

    fun isStagedLocalFile(value: String?): Boolean {
        val path = extractLocalFilePath(value) ?: return false
        return File(path).exists()
    }

    fun toLocalFileUri(filePath: String): String = Uri.fromFile(File(filePath)).toString()

    fun hasValidEbmlHeader(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < EBML_MAGIC_HEADER.size) return false
        for (i in EBML_MAGIC_HEADER.indices) {
            if (headerBytes[i] != EBML_MAGIC_HEADER[i]) return false
        }
        return true
    }

    fun containsWebmDocType(headerBytes: ByteArray): Boolean {
        val text = String(headerBytes, Charsets.ISO_8859_1).lowercase(Locale.US)
        return text.contains("webm")
    }

    fun hasValidMp4Header(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 12) return false
        if (headerBytes[4] != 'f'.code.toByte() ||
            headerBytes[5] != 't'.code.toByte() ||
            headerBytes[6] != 'y'.code.toByte() ||
            headerBytes[7] != 'p'.code.toByte()
        ) {
            return false
        }
        val boxTailLength = (headerBytes.size - 8).coerceAtMost(64)
        val boxTail = String(headerBytes, 8, boxTailLength, Charsets.ISO_8859_1).lowercase(Locale.US)
        return KNOWN_MP4_BRANDS.any { boxTail.contains(it) }
    }

    fun isWebmFormatHint(mimeType: String?, displayName: String?): Boolean {
        val cleanMime = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        val cleanName = displayName?.trim()?.lowercase(Locale.US).orEmpty()
        return cleanMime == "video/webm" || cleanName.endsWith(".webm")
    }

    fun isMp4FormatHint(mimeType: String?, displayName: String?): Boolean {
        val cleanMime = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        val cleanName = displayName?.trim()?.lowercase(Locale.US).orEmpty()
        return cleanMime == "video/mp4" ||
            cleanMime == "video/m4v" ||
            cleanName.endsWith(".mp4") ||
            cleanName.endsWith(".m4v")
    }

    fun resolveVideoExtension(
        headerBytes: ByteArray,
        mimeType: String?,
        displayName: String?,
    ): String? {
        val ebmlOk = hasValidEbmlHeader(headerBytes)
        val webmHint = isWebmFormatHint(mimeType, displayName)
        if (ebmlOk && (webmHint || containsWebmDocType(headerBytes))) {
            return "webm"
        }
        val mp4Hint = isMp4FormatHint(mimeType, displayName)
        val hasFtypBox = headerBytes.size >= 8 &&
            headerBytes[4] == 'f'.code.toByte() &&
            headerBytes[5] == 't'.code.toByte() &&
            headerBytes[6] == 'y'.code.toByte() &&
            headerBytes[7] == 'p'.code.toByte()
        if (hasValidMp4Header(headerBytes) || (mp4Hint && hasFtypBox)) {
            return "mp4"
        }
        return null
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    fun formatFileSize(sizeBytes: Long): String {
        val mb = sizeBytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = (sizeBytes.coerceAtLeast(0L) / 1024.0).coerceAtLeast(1.0)
            String.format(Locale.US, "%.0f KB", kb)
        }
    }

    suspend fun stageProductVideo(
        context: Context,
        storeId: String,
        sourceUri: Uri,
    ): Result<StagedVideoResult> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = runCatching { resolver.getType(sourceUri) }.getOrNull()
            var displayName: String? = null
            var reportedSize = -1L

            resolver.query(sourceUri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

            if (reportedSize > MAX_VIDEO_SIZE_BYTES) {
                throw IllegalArgumentException(
                    "El video pesa ${formatFileSize(reportedSize)} (máximo permitido: 15 MB)."
                )
            }

            val headerBytes = ByteArray(128)
            val headerRead = resolver.openInputStream(sourceUri)?.use { input ->
                var total = 0
                while (total < headerBytes.size) {
                    val read = input.read(headerBytes, total, headerBytes.size - total)
                    if (read <= 0) break
                    total += read
                }
                total
            } ?: throw IllegalStateException("No se pudo abrir el video seleccionado.")

            val actualHeader = headerBytes.copyOf(headerRead)
            val resolvedExtension = resolveVideoExtension(actualHeader, mimeType, displayName)
                ?: throw IllegalArgumentException(
                    "Solo se permiten archivos de video .mp4 o .webm válidos."
                )

            val safeStoreDir = storeId.ifBlank { "default" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val dir = File(File(context.filesDir, VIDEOS_DIR), safeStoreDir).apply { mkdirs() }
            val fileToken = UUID.randomUUID().toString().replace("-", "").take(16)
            val destVideoFile = File(dir, "vid_$fileToken.$resolvedExtension")
            val destThumbFile = File(dir, "vid_${fileToken}_thumb.jpg")

            var copiedBytes = 0L
            try {
                resolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(destVideoFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            copiedBytes += read
                            if (copiedBytes > MAX_VIDEO_SIZE_BYTES) {
                                throw IllegalArgumentException(
                                    "El video supera el máximo permitido de 15 MB."
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                } ?: throw IllegalStateException("No se pudo copiar el archivo de video.")

                if (copiedBytes <= 0L) {
                    throw IllegalArgumentException("El archivo de video está vacío.")
                }

                val durationMs = extractDurationAndThumbnail(destVideoFile, destThumbFile)
                if (durationMs <= 0L) {
                    throw IllegalArgumentException(
                        "No se pudo leer la duración del video. Verifica que no esté dañado."
                    )
                }
                if (durationMs > MAX_VIDEO_DURATION_MS) {
                    val secs = (durationMs / 1000.0).roundToInt()
                    throw IllegalArgumentException(
                        "El video dura ${secs} s (máximo permitido: 30 s)."
                    )
                }

                StagedVideoResult(
                    filePath = destVideoFile.absolutePath,
                    fileUri = toLocalFileUri(destVideoFile.absolutePath),
                    thumbnailPath = if (destThumbFile.exists()) destThumbFile.absolutePath else "",
                    thumbnailUri = if (destThumbFile.exists()) toLocalFileUri(destThumbFile.absolutePath) else "",
                    durationMs = durationMs,
                    sizeBytes = copiedBytes,
                )
            } catch (e: Throwable) {
                runCatching { destVideoFile.delete() }
                runCatching { destThumbFile.delete() }
                throw e
            }
        }
    }

    private fun extractDurationAndThumbnail(videoFile: File, thumbDestFile: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val durationMs = durationStr?.toLongOrNull() ?: 0L

            val rawFrame = runCatching {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull()

            if (rawFrame != null) {
                try {
                    val maxSide = max(rawFrame.width, rawFrame.height)
                    val target = if (maxSide > THUMB_MAX_DIMENSION_PX) {
                        val scale = THUMB_MAX_DIMENSION_PX.toDouble() / maxSide.toDouble()
                        Bitmap.createScaledBitmap(
                            rawFrame,
                            (rawFrame.width * scale).roundToInt().coerceAtLeast(1),
                            (rawFrame.height * scale).roundToInt().coerceAtLeast(1),
                            true,
                        )
                    } else {
                        rawFrame
                    }
                    try {
                        FileOutputStream(thumbDestFile).use { fos ->
                            target.compress(Bitmap.CompressFormat.JPEG, 80, fos)
                            fos.flush()
                        }
                    } finally {
                        if (target !== rawFrame && !target.isRecycled) {
                            target.recycle()
                        }
                    }
                } finally {
                    if (!rawFrame.isRecycled) {
                        rawFrame.recycle()
                    }
                }
            }
            durationMs
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun deleteStagedFile(pathOrUri: String?) {
        val localPath = extractLocalFilePath(pathOrUri) ?: return
        runCatching {
            val file = File(localPath)
            if (file.exists() && file.absolutePath.contains(VIDEOS_DIR)) {
                file.delete()
            }
        }
    }

    fun clearStoreStagedVideos(context: Context, storeId: String) {
        if (storeId.isBlank()) return
        val safeStoreDir = storeId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val dir = File(File(context.filesDir, VIDEOS_DIR), safeStoreDir)
        runCatching {
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }
}
