package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class StagedPhotoResult(
    val filePath: String,
    val fileUri: String,
    val width: Int,
    val height: Int,
    val byteSize: Long,
)

object ProductImageProcessor {
    const val MAX_IMAGE_DIMENSION_PX = 1080
    const val JPEG_QUALITY = 82
    private const val PHOTOS_DIR = "product_photos"

    fun isRemoteHttpUrl(value: String?): Boolean {
        val trimmed = value?.trim().orEmpty()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    fun isLocalPhotoReference(value: String?): Boolean {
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

    fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        maxDimensionPx: Int = MAX_IMAGE_DIMENSION_PX,
    ): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || maxDimensionPx <= 0) return 1
        var inSampleSize = 1
        val maxSide = max(rawWidth, rawHeight)
        while ((maxSide / (inSampleSize * 2)) >= maxDimensionPx) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    fun computeScaledDimensions(
        width: Int,
        height: Int,
        maxDimensionPx: Int = MAX_IMAGE_DIMENSION_PX,
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val maxSide = max(width, height)
        if (maxSide <= maxDimensionPx) return width to height
        val scale = maxDimensionPx.toDouble() / maxSide.toDouble()
        val targetW = (width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (height * scale).roundToInt().coerceAtLeast(1)
        return targetW to targetH
    }

    suspend fun stageProductPhoto(
        context: Context,
        storeId: String,
        sourceUri: Uri,
    ): Result<StagedPhotoResult> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val openedBoundsStream = resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
                true
            } ?: false
            if (!openedBoundsStream) {
                throw IllegalStateException("No se pudo abrir la imagen seleccionada.")
            }

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IllegalStateException("El archivo seleccionado no es una imagen válida.")
            }

            val exifOrientation = resolver.openInputStream(sourceUri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val sampledBitmap = resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalStateException("No se pudo decodificar la imagen seleccionada.")

            var orientedBitmap: Bitmap? = null
            var finalBitmap: Bitmap? = null
            try {
                orientedBitmap = applyExifOrientation(sampledBitmap, exifOrientation)
                if (orientedBitmap !== sampledBitmap && !sampledBitmap.isRecycled) {
                    sampledBitmap.recycle()
                }

                val (targetW, targetH) = computeScaledDimensions(
                    orientedBitmap.width,
                    orientedBitmap.height,
                )
                finalBitmap = if (targetW != orientedBitmap.width || targetH != orientedBitmap.height) {
                    Bitmap.createScaledBitmap(orientedBitmap, targetW, targetH, true).also { scaled ->
                        if (scaled !== orientedBitmap && !orientedBitmap.isRecycled) {
                            orientedBitmap.recycle()
                        }
                    }
                } else {
                    orientedBitmap
                }

                val safeStoreDir = storeId.ifBlank { "default" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val dir = File(File(context.filesDir, PHOTOS_DIR), safeStoreDir).apply { mkdirs() }
                val destFile = File(dir, "prod_${UUID.randomUUID().toString().replace("-", "").take(16)}.jpg")

                FileOutputStream(destFile).use { fos ->
                    val compressed = finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
                    if (!compressed) {
                        throw IllegalStateException("No se pudo comprimir la imagen a JPEG.")
                    }
                    fos.flush()
                }

                StagedPhotoResult(
                    filePath = destFile.absolutePath,
                    fileUri = toLocalFileUri(destFile.absolutePath),
                    width = finalBitmap.width,
                    height = finalBitmap.height,
                    byteSize = destFile.length(),
                )
            } finally {
                if (finalBitmap != null && !finalBitmap.isRecycled) {
                    finalBitmap.recycle()
                } else if (orientedBitmap != null && !orientedBitmap.isRecycled) {
                    orientedBitmap.recycle()
                } else if (!sampledBitmap.isRecycled) {
                    sampledBitmap.recycle()
                }
            }
        }
    }

    fun deleteStagedFile(pathOrUri: String?) {
        val localPath = extractLocalFilePath(pathOrUri) ?: return
        runCatching {
            val file = File(localPath)
            if (file.exists() && file.absolutePath.contains(PHOTOS_DIR)) {
                file.delete()
            }
        }
    }

    fun clearStoreStagedPhotos(context: Context, storeId: String) {
        if (storeId.isBlank()) return
        val safeStoreDir = storeId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val dir = File(File(context.filesDir, PHOTOS_DIR), safeStoreDir)
        runCatching {
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
