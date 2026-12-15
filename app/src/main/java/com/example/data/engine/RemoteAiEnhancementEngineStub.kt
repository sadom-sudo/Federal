package com.example.data.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Base64.NO_WRAP
import com.example.data.model.EnhancementConfig
import com.example.data.model.EnhancementMode
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class RemoteAiEnhancementEngineStub : PhotoEnhancementEngine {

    override val engineDisplayName: String = "FotoFix AI Bulut (Real-ESRGAN 2x)"
    override val isRemoteApi: Boolean = true

    private val endpointUrl = "https://fotofix-api.kementhami52.workers.dev/enhance"

    override suspend fun enhance(
        source: Bitmap,
        config: EnhancementConfig,
        onProgress: (progress: Float, stageMessage: String) -> Unit
    ): EnhancementResult = withContext(IO) {
        val startMs = System.currentTimeMillis()
        onProgress(0.15f, "Fotoğraf hazırlanıyor...")

        val prepared = resizeForUpload(source, maxEdgePx = 1280)
        val baos = ByteArrayOutputStream()
        prepared.compress(Bitmap.CompressFormat.JPEG, 88, baos)
        val base64 = Base64.encodeToString(baos.toByteArray(), NO_WRAP)
        val dataUri = "data:image/jpeg;base64,$base64"

        onProgress(0.35f, "Güvenli sunucuya gönderiliyor...")

        val payload = JSONObject().apply {
            put("image", dataUri)
            put("scale", 2)
            put("faceEnhance", config.faceEnhance || config.mode == EnhancementMode.FACE_ENHANCE)
        }

        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 70_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        try {
            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            onProgress(0.65f, "Yapay zekâ fotoğrafı iyileştiriyor...")

            val statusCode = conn.responseCode
            val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
            val bodyText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(bodyText) }.getOrNull()

            if (statusCode !in 200..299 || json?.optBoolean("ok", false) != true) {
                val errMsg = json?.optString("error").orEmpty().ifBlank {
                    "Sunucu hatası (HTTP $statusCode)"
                }
                throw IllegalStateException(errMsg)
            }

            val outputUrl = json.optString("outputUrl").orEmpty()
            if (outputUrl.isBlank()) {
                throw IllegalStateException("Sunucudan görsel bağlantısı alınamadı.")
            }

            onProgress(0.85f, "İyileştirilmiş fotoğraf indiriliyor...")

            val imgConn = (URL(outputUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 40_000
            }
            val enhancedBitmap = (try {
                imgConn.inputStream.use { BitmapFactory.decodeStream(it) }
            } finally {
                imgConn.disconnect()
            }) ?: throw IllegalStateException("İyileştirilmiş fotoğraf çözümlenemedi.")

            onProgress(1.0f, "Tamamlandı")
            EnhancementResult(
                originalBitmap = source,
                enhancedBitmap = enhancedBitmap,
                mode = config.mode,
                intensity = config.intensity,
                processingTimeMs = System.currentTimeMillis() - startMs,
                engineName = engineDisplayName,
                width = enhancedBitmap.width,
                height = enhancedBitmap.height
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun resizeForUpload(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= maxEdgePx) return bitmap
        val ratio = maxEdgePx.toFloat() / maxDim.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
