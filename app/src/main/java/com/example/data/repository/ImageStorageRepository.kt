package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.DrawableRes
import com.example.data.model.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class SavedPhotoOutput(
    val uri: Uri,
    val displayName: String
)

data class SavedHistoryPair(
    val beforePath: String?,
    val afterPath: String?
)

class ImageStorageRepository(
    private val context: Context
) {

    /**
     * Loads a user-selected image URI without cropping, preserving exact original aspect ratio
     * and EXIF orientation while staying memory-safe for very large camera sensors.
     */
    suspend fun decodeUriUncropped(uri: Uri, maxEdgePx: Int = 2560): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOptions = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOptions)
                }

                val rawWidth = boundsOptions.outWidth
                val rawHeight = boundsOptions.outHeight
                if (rawWidth <= 0 || rawHeight <= 0) return@runCatching null

                val sampleSize = calculateInSampleSize(rawWidth, rawHeight, maxEdgePx)
                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }

                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: return@runCatching null

                val rotated = applyExifOrientation(uri, decoded)
                scaleDownProportionally(rotated, maxEdgePx)
            }.getOrNull()
        }

    /**
     * Loads a bundled sample drawable preserving its exact aspect ratio without cropping.
     */
    suspend fun decodeDrawableUncropped(@DrawableRes resId: Int, maxEdgePx: Int = 1440): Bitmap =
        withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeResource(context.resources, resId, options)
            scaleDownProportionally(decoded, maxEdgePx)
        }

    suspend fun loadBitmapFromFile(path: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext null
        runCatching {
            val file = File(path)
            if (file.exists()) {
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                )
            } else {
                null
            }
        }.getOrNull()
    }

    /**
     * Exports the enhanced photo into the device's public Pictures/FotoFix AI album
     * via MediaStore in the exact selected format (JPG or PNG), preserving full resolution
     * and original aspect ratio without cropping.
     */
    suspend fun saveToGallery(
        bitmap: Bitmap,
        format: ExportFormat,
        quality: Int,
        modeTag: String
    ): Result<SavedPhotoOutput> = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeTag = modeTag.replace(Regex("[^A-Za-z0-9]"), "")
            val displayName = "FotoFixAI_${safeTag}_$timestamp.${format.extension}"

            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/FotoFix AI"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: error("MediaStore URI oluşturulamadı")

            val compressFormat = when (format) {
                ExportFormat.JPG -> Bitmap.CompressFormat.JPEG
                ExportFormat.PNG -> Bitmap.CompressFormat.PNG
            }

            resolver.openOutputStream(uri)?.use { outputStream ->
                val ok = bitmap.compress(compressFormat, quality.coerceIn(75, 100), outputStream)
                if (!ok) error("Fotoğraf sıkıştırılamadı")
            } ?: error("Çıkış akışı açılamadı")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }

            SavedPhotoOutput(uri = uri, displayName = displayName)
        }
    }

    /**
     * Persists both Before and After bitmaps locally in app-private storage so tapping any
     * item in History reopens directly in the interactive Before/After Compare screen.
     */
    suspend fun saveHistoryPair(
        beforeBitmap: Bitmap,
        afterBitmap: Bitmap,
        itemId: String
    ): SavedHistoryPair = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "history_pairs").apply { mkdirs() }
        val beforePath = runCatching {
            val file = File(dir, "before_$itemId.jpg")
            val scaled = scaleDownProportionally(beforeBitmap, 1280)
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            if (scaled !== beforeBitmap) scaled.recycle()
            file.absolutePath
        }.getOrNull()

        val afterPath = runCatching {
            val file = File(dir, "after_$itemId.jpg")
            val scaled = scaleDownProportionally(afterBitmap, 1280)
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (scaled !== afterBitmap) scaled.recycle()
            file.absolutePath
        }.getOrNull()

        SavedHistoryPair(beforePath = beforePath, afterPath = afterPath)
    }

    suspend fun deleteHistoryFiles(beforePath: String?, afterPath: String?) =
        withContext(Dispatchers.IO) {
            if (!beforePath.isNullOrBlank()) runCatching { File(beforePath).delete() }
            if (!afterPath.isNullOrBlank()) runCatching { File(afterPath).delete() }
        }

    suspend fun clearAllHistoryFiles() = withContext(Dispatchers.IO) {
        runCatching {
            File(context.filesDir, "history_pairs").deleteRecursively()
            File(context.filesDir, "history_thumbs").deleteRecursively()
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        var longest = max(width, height)
        while (longest / 2 >= maxEdge) {
            inSampleSize *= 2
            longest /= 2
        }
        return inSampleSize
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }

        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun scaleDownProportionally(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
