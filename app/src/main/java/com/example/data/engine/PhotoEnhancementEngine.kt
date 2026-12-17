package com.example.data.engine

import android.graphics.Bitmap
import com.example.data.model.EnhancementConfig
import com.example.data.model.EnhancementMode

interface PhotoEnhancementEngine {
    val engineDisplayName: String
    val isRemoteApi: Boolean

    suspend fun enhance(
        source: Bitmap,
        config: EnhancementConfig,
        onProgress: (progress: Float, stageMessage: String) -> Unit
    ): EnhancementResult
}

data class EnhancementResult(
    val originalBitmap: Bitmap,
    val enhancedBitmap: Bitmap,
    val mode: EnhancementMode,
    val intensity: Float,
    val processingTimeMs: Long,
    val engineName: String,
    val width: Int,
    val height: Int
)
