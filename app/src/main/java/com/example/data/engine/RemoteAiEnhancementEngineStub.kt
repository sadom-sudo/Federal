package com.example.data.engine

import android.graphics.Bitmap
import com.example.data.model.EnhancementConfig

/**
 * Architectural extension point for future remote AI photo enhancement APIs
 * (e.g., Super-Resolution, Face Restoration, or Cloud Generative Enhancement).
 *
 * To activate a cloud API later:
 * 1. Implement the multipart upload & response decoding inside [enhance].
 * 2. Provide this engine instance to StudioViewModel instead of [LocalPhotoEnhancementEngine].
 */
class RemoteAiEnhancementEngineStub(
    private val fallbackEngine: PhotoEnhancementEngine = LocalPhotoEnhancementEngine()
) : PhotoEnhancementEngine {

    override val engineDisplayName: String = "Uzak Yapay Zekâ API (Hazırlık)"
    override val isRemoteApi: Boolean = true

    override suspend fun enhance(
        source: Bitmap,
        config: EnhancementConfig,
        onProgress: (progress: Float, stageMessage: String) -> Unit
    ): EnhancementResult {
        // Delegating to local engine until remote API endpoint is connected in Phase 2.
        return fallbackEngine.enhance(source, config, onProgress)
    }
}
