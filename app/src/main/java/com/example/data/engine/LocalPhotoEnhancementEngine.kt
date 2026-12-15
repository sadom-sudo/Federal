package com.example.data.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.example.data.model.EnhancementConfig
import com.example.data.model.EnhancementMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure-Kotlin on-device prototype enhancement engine providing real clarity,
 * contrast, restoration, portrait detail, and proportional 2x/4x upscaling preview
 * without requiring paid remote APIs.
 */
class LocalPhotoEnhancementEngine : PhotoEnhancementEngine {

    override val engineDisplayName: String = "Prototip Önizleme Motoru"
    override val isRemoteApi: Boolean = false

    override suspend fun enhance(
        source: Bitmap,
        config: EnhancementConfig,
        onProgress: (progress: Float, stageMessage: String) -> Unit
    ): EnhancementResult = withContext(Dispatchers.Default) {
        val startTime = System.currentTimeMillis()
        val strength = config.intensity.coerceIn(0.15f, 1.0f)

        onProgress(0.15f, "Fotoğraf çözünürlüğü ve ışık dengesi analiz ediliyor…")
        delay(140)

        // Step 1: Optional proportional upscale for 2x / 4x mode (strictly preserving exact aspect ratio)
        val workingBitmap = if (config.mode == EnhancementMode.UPSCALE) {
            upscaleProportionally(source, factor = config.upscaleFactor)
        } else {
            source
        }

        onProgress(0.42f, "Kenar detayları ve netlik hesaplanıyor…")

        // Step 2: Color, dynamic range, and contrast preview filter
        val toneAdjusted = applyColorAndToneMatrix(
            source = workingBitmap,
            mode = config.mode,
            strength = strength
        )
        if (workingBitmap !== source && workingBitmap !== toneAdjusted) {
            workingBitmap.recycle()
        }

        onProgress(0.72f, "Ton dengesi ve detaylar optimize ediliyor…")

        // Step 3: Edge-preserving unsharp mask clarity enhancement
        val sharpenGain = when (config.mode) {
            EnhancementMode.DEBLUR -> 0.85f + 1.10f * strength
            EnhancementMode.OLD_PHOTO_RESTORE -> 0.60f + 0.75f * strength
            EnhancementMode.FACE_ENHANCE -> 0.45f + 0.65f * strength
            EnhancementMode.UPSCALE -> 0.65f + 0.80f * strength
        }

        val noiseThreshold = when (config.mode) {
            EnhancementMode.FACE_ENHANCE -> 8
            EnhancementMode.OLD_PHOTO_RESTORE -> 6
            EnhancementMode.DEBLUR -> 3
            EnhancementMode.UPSCALE -> 4
        }

        val sharpened = applyUnsharpMask(
            source = toneAdjusted,
            amount = sharpenGain,
            threshold = noiseThreshold
        )
        if (toneAdjusted !== source && toneAdjusted !== sharpened) {
            toneAdjusted.recycle()
        }

        val finalBitmap = if (config.mode == EnhancementMode.DEBLUR && strength > 0.65f) {
            val secondPass = applyUnsharpMask(
                source = sharpened,
                amount = 0.30f * strength,
                threshold = 4
            )
            if (secondPass !== sharpened) sharpened.recycle()
            secondPass
        } else {
            sharpened
        }

        delay(100)
        onProgress(1.0f, "Orijinal oranla çıktı hazırlanıyor…")

        val elapsed = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
        EnhancementResult(
            originalBitmap = source,
            enhancedBitmap = finalBitmap,
            mode = config.mode,
            intensity = config.intensity,
            processingTimeMs = elapsed,
            engineName = engineDisplayName,
            width = finalBitmap.width,
            height = finalBitmap.height
        )
    }

    /**
     * Creates a gently softened copy for the Home hero comparison showcase.
     */
    suspend fun createSoftDemoVersion(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val downW = (w / 4).coerceAtLeast(48)
        val downH = (h / 4).coerceAtLeast(48)
        val small = Bitmap.createScaledBitmap(source, downW, downH, true)
        val blurred = Bitmap.createScaledBitmap(small, w, h, true)
        if (small !== source && small !== blurred) small.recycle()

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val matrix = ColorMatrix().apply {
            setSaturation(0.76f)
            val contrast = 0.88f
            val translate = (-0.5f * contrast + 0.5f) * 255f - 6f
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(blurred, 0f, 0f, paint)
        blurred.recycle()
        output
    }

    private fun upscaleProportionally(source: Bitmap, factor: Int): Bitmap {
        val safeFactor = if (factor >= 4) 4 else 2
        val maxAllowedEdge = 3200
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val targetLongest = (longest * safeFactor).coerceAtMost(maxAllowedEdge)
        if (targetLongest <= longest) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val scale = targetLongest.toFloat() / longest.toFloat()
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun applyColorAndToneMatrix(
        source: Bitmap,
        mode: EnhancementMode,
        strength: Float
    ): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val colorMatrix = ColorMatrix()

        val saturation = when (mode) {
            EnhancementMode.DEBLUR -> 1f + 0.10f * strength
            EnhancementMode.OLD_PHOTO_RESTORE -> 1f + 0.28f * strength
            EnhancementMode.FACE_ENHANCE -> 1f + 0.12f * strength
            EnhancementMode.UPSCALE -> 1f + 0.16f * strength
        }
        colorMatrix.setSaturation(saturation)

        val contrast = when (mode) {
            EnhancementMode.DEBLUR -> 1f + 0.13f * strength
            EnhancementMode.OLD_PHOTO_RESTORE -> 1f + 0.22f * strength
            EnhancementMode.FACE_ENHANCE -> 1f + 0.10f * strength
            EnhancementMode.UPSCALE -> 1f + 0.14f * strength
        }

        val brightnessLift = when (mode) {
            EnhancementMode.DEBLUR -> 3f * strength
            EnhancementMode.OLD_PHOTO_RESTORE -> 6f * strength
            EnhancementMode.FACE_ENHANCE -> 9f * strength
            EnhancementMode.UPSCALE -> 4f * strength
        }

        val redGain = when (mode) {
            EnhancementMode.FACE_ENHANCE -> 1f + 0.035f * strength
            EnhancementMode.OLD_PHOTO_RESTORE -> 1f + 0.02f * strength
            else -> 1f
        }
        val blueGain = when (mode) {
            EnhancementMode.FACE_ENHANCE -> 1f - 0.015f * strength
            EnhancementMode.OLD_PHOTO_RESTORE -> 1f + 0.025f * strength
            else -> 1f
        }

        val translate = (-0.5f * contrast + 0.5f) * 255f + brightnessLift
        val toneMatrix = ColorMatrix(
            floatArrayOf(
                contrast * redGain, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast * blueGain, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        colorMatrix.postConcat(toneMatrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    private fun applyUnsharpMask(
        source: Bitmap,
        amount: Float,
        threshold: Int
    ): Bitmap {
        val width = source.width
        val height = source.height
        if (width < 3 || height < 3) return source.copy(Bitmap.Config.ARGB_8888, false)

        val srcPixels = IntArray(width * height)
        val outPixels = IntArray(width * height)
        source.getPixels(srcPixels, 0, width, 0, 0, width, height)
        System.arraycopy(srcPixels, 0, outPixels, 0, srcPixels.size)

        for (y in 1 until height - 1) {
            val rowOffset = y * width
            val prevRow = (y - 1) * width
            val nextRow = (y + 1) * width

            for (x in 1 until width - 1) {
                val idx = rowOffset + x
                val c = srcPixels[idx]
                val a = c ushr 24
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF

                val tl = srcPixels[prevRow + x - 1]
                val tc = srcPixels[prevRow + x]
                val tr = srcPixels[prevRow + x + 1]
                val ml = srcPixels[rowOffset + x - 1]
                val mr = srcPixels[rowOffset + x + 1]
                val bl = srcPixels[nextRow + x - 1]
                val bc = srcPixels[nextRow + x]
                val br = srcPixels[nextRow + x + 1]

                val blurR = (
                    ((tl ushr 16) and 0xFF) + (((tc ushr 16) and 0xFF) shl 1) + ((tr ushr 16) and 0xFF) +
                        (((ml ushr 16) and 0xFF) shl 1) + (r shl 2) + (((mr ushr 16) and 0xFF) shl 1) +
                        ((bl ushr 16) and 0xFF) + (((bc ushr 16) and 0xFF) shl 1) + ((br ushr 16) and 0xFF)
                    ) ushr 4

                val blurG = (
                    ((tl ushr 8) and 0xFF) + (((tc ushr 8) and 0xFF) shl 1) + ((tr ushr 8) and 0xFF) +
                        (((ml ushr 8) and 0xFF) shl 1) + (g shl 2) + (((mr ushr 8) and 0xFF) shl 1) +
                        ((bl ushr 8) and 0xFF) + (((bc ushr 8) and 0xFF) shl 1) + ((br ushr 8) and 0xFF)
                    ) ushr 4

                val blurB = (
                    (tl and 0xFF) + ((tc and 0xFF) shl 1) + (tr and 0xFF) +
                        ((ml and 0xFF) shl 1) + (b shl 2) + ((mr and 0xFF) shl 1) +
                        (bl and 0xFF) + ((bc and 0xFF) shl 1) + (br and 0xFF)
                    ) ushr 4

                val diffR = r - blurR
                val diffG = g - blurG
                val diffB = b - blurB

                val outR = if (abs(diffR) > threshold) {
                    (r + (diffR * amount).roundToInt()).coerceIn(0, 255)
                } else {
                    r
                }
                val outG = if (abs(diffG) > threshold) {
                    (g + (diffG * amount).roundToInt()).coerceIn(0, 255)
                } else {
                    g
                }
                val outB = if (abs(diffB) > threshold) {
                    (b + (diffB * amount).roundToInt()).coerceIn(0, 255)
                } else {
                    b
                }

                outPixels[idx] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        return output
    }
}
