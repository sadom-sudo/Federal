package com.example.data.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.model.EnhancementConfig
import com.example.data.model.EnhancementMode
import kotlinx.coroutines.Dispatchers.Default
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class LocalPhotoEnhancementEngine : PhotoEnhancementEngine {

    override val engineDisplayName: String = "FotoFix Akıllı Otomatik Motor"
    override val isRemoteApi: Boolean = false

    override suspend fun enhance(
        source: Bitmap,
        config: EnhancementConfig,
        onProgress: (progress: Float, stageMessage: String) -> Unit
    ): EnhancementResult = withContext(Default) {
        val startMs = System.currentTimeMillis()
        val strength = config.intensity.coerceIn(0.2f, 1.0f)

        onProgress(0.15f, "Işık ve renk dengesi analiz ediliyor...")
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // 1) Histogram ve ortalama parlaklık/renk analizi (hızlı örnekleme)
        val lumHist = IntArray(256)
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var sampleCount = 0

        val step = max(1, (width * height) / 60_000)
        var i = 0
        while (i < pixels.size) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
            lumHist[lum]++
            sumR += r
            sumG += g
            sumB += b
            sampleCount++
            i += step
        }

        val lowClip = findPercentile(lumHist, sampleCount, 0.01f)
        val highClip = findPercentile(lumHist, sampleCount, 0.99f)
        val range = max(40, highClip - lowClip)

        val avgR = if (sampleCount > 0) sumR.toFloat() / sampleCount else 128f
        val avgG = if (sampleCount > 0) sumG.toFloat() / sampleCount else 128f
        val avgB = if (sampleCount > 0) sumB.toFloat() / sampleCount else 128f
        val avgGray = (avgR + avgG + avgB) / 3f

        // Hafif otomatik beyaz dengesi (renk kaymalarını düzeltir)
        val wbStrength = when (config.mode) {
            EnhancementMode.OLD_PHOTO_RESTORE -> 0.45f * strength
            EnhancementMode.FACE_ENHANCE -> 0.25f * strength
            else -> 0.22f * strength
        }
        val gainR = 1f + (((avgGray / max(40f, avgR)) - 1f).coerceIn(-0.18f, 0.18f)) * wbStrength
        val gainG = 1f + (((avgGray / max(40f, avgG)) - 1f).coerceIn(-0.12f, 0.12f)) * wbStrength
        val gainB = 1f + (((avgGray / max(40f, avgB)) - 1f).coerceIn(-0.18f, 0.18f)) * wbStrength

        // Otomatik pozlama / gölge açma (karanlık fotoğrafları belirgin şekilde açar)
        val targetMid = if (config.mode == EnhancementMode.FACE_ENHANCE || config.faceEnhance) 136f else 128f
        val gamma = when {
            avgGray < targetMid - 12f -> (1f - ((targetMid - avgGray) / 260f) * strength).coerceIn(0.76f, 0.98f)
            avgGray > targetMid + 28f -> (1f + ((avgGray - targetMid) / 320f) * strength).coerceIn(1.02f, 1.18f)
            else -> 1f
        }

        // Otomatik kontrast germe oranı
        val levelsMix = when (config.mode) {
            EnhancementMode.OLD_PHOTO_RESTORE -> 0.65f * strength
            EnhancementMode.DEBLUR -> 0.45f * strength
            EnhancementMode.UPSCALE -> 0.35f * strength
            EnhancementMode.FACE_ENHANCE -> 0.38f * strength
        }

        // Canlılık (Vibrance) ayarı
        val vibranceBoost = when (config.mode) {
            EnhancementMode.OLD_PHOTO_RESTORE -> 0.28f * strength
            EnhancementMode.FACE_ENHANCE -> 0.14f * strength
            else -> 0.20f * strength
        }

        // Hızlı arama tablosu (LUT) oluştur
        val toneLut = IntArray(256)
        for (v in 0..255) {
            val stretched = (((v - lowClip).toFloat() / range) * 255f).coerceIn(0f, 255f)
            val blended = v + (stretched - v) * levelsMix
            val gammaCorrected = ((blended / 255f).coerceIn(0f, 1f).pow(gamma) * 255f)
            toneLut[v] = gammaCorrected.roundToInt().coerceIn(0, 255)
        }

        onProgress(0.45f, "Otomatik ışık ve renk iyileştiriliyor...")

        val adjusted = IntArray(pixels.size)
        for (idx in pixels.indices) {
            val c = pixels[idx]
            val a = c ushr 24
            var r = toneLut[(c shr 16) and 0xFF] * gainR
            var g = toneLut[(c shr 8) and 0xFF] * gainG
            var b = toneLut[c and 0xFF] * gainB

            // Hafif portre sıcaklığı (Yüz İyileştirme açıksa)
            if (config.mode == EnhancementMode.FACE_ENHANCE || config.faceEnhance) {
                r += 4f * strength
                g += 1.5f * strength
                b -= 2f * strength
            }

            // Canlılık (zaten doygun renklere az, soluk renklere biraz daha fazla etki eder)
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = if (maxC > 1f) (maxC - minC) / maxC else 0f
            val localBoost = 1f + vibranceBoost * (1f - sat * 0.7f)
            val luma = r * 0.299f + g * 0.587f + b * 0.114f

            val outR = (luma + (r - luma) * localBoost).roundToInt().coerceIn(0, 255)
            val outG = (luma + (g - luma) * localBoost).roundToInt().coerceIn(0, 255)
            val outB = (luma + (b - luma) * localBoost).roundToInt().coerceIn(0, 255)
            adjusted[idx] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
        }

        onProgress(0.72f, "Netlik ve kenar detayları artırılıyor...")

        val sharpenAmount = when (config.mode) {
            EnhancementMode.DEBLUR -> 0.85f * strength
            EnhancementMode.UPSCALE -> 0.60f * strength
            EnhancementMode.OLD_PHOTO_RESTORE -> 0.45f * strength
            EnhancementMode.FACE_ENHANCE -> 0.32f * strength
        }

        val sharpened = applyUnsharpMask(adjusted, width, height, sharpenAmount)
        var resultBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        resultBitmap.setPixels(sharpened, 0, width, 0, 0, width, height)

        // Gerçek 2x / 4x çözünürlük büyütme (hafıza taşmasını önlemek için en uzun kenar max 4096px)
        val wantsUpscale = config.mode == EnhancementMode.UPSCALE || config.upscaleFactor > 1
        val requestedScale = if (config.mode == EnhancementMode.UPSCALE) {
            if (config.upscaleFactor >= 4) 4 else 2
        } else {
            1
        }

        if (wantsUpscale && requestedScale > 1) {
            onProgress(0.88f, "${requestedScale}x çözünürlük artırılıyor...")
            val maxEdgeAllowed = 4096
            val currentMaxEdge = max(width, height).toFloat()
            val safeScale = min(requestedScale.toFloat(), maxEdgeAllowed / max(1f, currentMaxEdge))
            if (safeScale > 1.05f) {
                val targetW = (width * safeScale).roundToInt().coerceAtLeast(width)
                val targetH = (height * safeScale).roundToInt().coerceAtLeast(height)
                resultBitmap = Bitmap.createScaledBitmap(resultBitmap, targetW, targetH, true)
            }
        }

        delay(180)
        onProgress(1.0f, "Tamamlandı")

        EnhancementResult(
            originalBitmap = source,
            enhancedBitmap = resultBitmap,
            mode = config.mode,
            intensity = strength,
            processingTimeMs = System.currentTimeMillis() - startMs,
            engineName = engineDisplayName,
            width = resultBitmap.width,
            height = resultBitmap.height
        )
    }

    fun createSoftDemoVersion(sharp: Bitmap): Bitmap {
        val w = sharp.width
        val h = sharp.height
        val smallW = max(1, w / 3)
        val smallH = max(1, h / 3)
        val tiny = Bitmap.createScaledBitmap(sharp, smallW, smallH, true)
        val soft = Bitmap.createScaledBitmap(tiny, w, h, true)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        soft.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            val r = (Color.red(c) * 0.88f + 16f).roundToInt().coerceIn(0, 255)
            val g = (Color.green(c) * 0.88f + 14f).roundToInt().coerceIn(0, 255)
            val b = (Color.blue(c) * 0.88f + 12f).roundToInt().coerceIn(0, 255)
            pixels[i] = Color.argb(a, r, g, b)
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        if (tiny != sharp) tiny.recycle()
        if (soft != sharp) soft.recycle()
        return out
    }

    private fun findPercentile(hist: IntArray, total: Int, fraction: Float): Int {
        if (total <= 0) return 0
        val target = (total * fraction).roundToInt()
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= target) return i
        }
        return 255
    }

    private fun applyUnsharpMask(
        src: IntArray,
        width: Int,
        height: Int,
        amount: Float
    ): IntArray {
        if (amount <= 0.01f || width < 3 || height < 3) return src
        val dst = src.copyOf()
        for (y in 1 until height - 1) {
            val row = y * width
            val rowUp = row - width
            val rowDown = row + width
            for (x in 1 until width - 1) {
                val idx = row + x
                val c = src[idx]
                val a = c ushr 24
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val cL = src[idx - 1]
                val cR = src[idx + 1]
                val cU = src[rowUp + x]
                val cD = src[rowDown + x]

                val blurR = (((cL shr 16) and 0xFF) + ((cR shr 16) and 0xFF) +
                    ((cU shr 16) and 0xFF) + ((cD shr 16) and 0xFF)) * 0.25f
                val blurG = (((cL shr 8) and 0xFF) + ((cR shr 8) and 0xFF) +
                    ((cU shr 8) and 0xFF) + ((cD shr 8) and 0xFF)) * 0.25f
                val blurB = ((cL and 0xFF) + (cR and 0xFF) +
                    (cU and 0xFF) + (cD and 0xFF)) * 0.25f

                val outR = (r + (r - blurR) * amount).roundToInt().coerceIn(0, 255)
                val outG = (g + (g - blurG) * amount).roundToInt().coerceIn(0, 255)
                val outB = (b + (b - blurB) * amount).roundToInt().coerceIn(0, 255)
                dst[idx] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
        return dst
    }
}
