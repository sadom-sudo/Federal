package com.example.data.engine

import android.graphics.Bitmap
import com.example.data.model.EnhancementConfig
import com.example.data.model.EnhancementMode

/**
 * Modular photo enhancement engine contract.
 *
 * Currently backed by [LocalPhotoEnhancementEngine] for fast, offline, zero-cost processing.
 * In the next phase, a remote AI API implementation (e.g. [RemoteAiEnhancementEngineStub])
 * can be swapped in via dependency injection without changing ViewModels or Compose screens.
 */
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
