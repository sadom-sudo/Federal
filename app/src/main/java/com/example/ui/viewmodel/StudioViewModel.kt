package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.engine.EnhancementResult
import com.example.data.engine.LocalPhotoEnhancementEngine
import com.example.data.engine.PhotoEnhancementEngine
import com.example.data.engine.RemoteAiEnhancementEngineStub
import com.example.data.model.EnhancementConfig
import com.example.data.model.EnhancementMode
import com.example.data.model.ExportFormat
import com.example.data.model.HistoryItem
import com.example.data.model.SamplePhoto
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import com.example.data.repository.ImageStorageRepository
import com.example.data.repository.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface ProcessingState {
    data object Idle : ProcessingState
    data object LoadingPhoto : ProcessingState
    data class Processing(val progress: Float, val stageMessage: String) : ProcessingState
    data class Error(val message: String) : ProcessingState
}

sealed interface SaveState {
    data object Idle : SaveState
    data object Saving : SaveState
    data class Saved(val uri: Uri, val displayName: String) : SaveState
    data class Error(val message: String) : SaveState
}

data class HeroDemoPair(
    val beforeBitmap: Bitmap,
    val afterBitmap: Bitmap
)

data class StudioUiState(
    val sourceTitle: String = "",
    val sourceBitmap: Bitmap? = null,
    val config: EnhancementConfig = EnhancementConfig(),
    val enhancementResult: EnhancementResult? = null,
    val currentHistoryId: String? = null,
    val processingState: ProcessingState = ProcessingState.Idle,
    val saveState: SaveState = SaveState.Idle,
    val pendingModeForPicker: EnhancementMode? = null,
    val snackbarMessage: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val localEngine = LocalPhotoEnhancementEngine()
    private val enhancementEngine: PhotoEnhancementEngine = RemoteAiEnhancementEngineStub()

    private val storageRepository = ImageStorageRepository(application.applicationContext)
    private val preferencesRepository = PreferencesRepository(application.applicationContext)

    val userPreferences: StateFlow<UserPreferences> = preferencesRepository.userPreferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    val historyItems: StateFlow<List<HistoryItem>> = preferencesRepository.historyItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _heroDemo = MutableStateFlow<HeroDemoPair?>(null)
    val heroDemo: StateFlow<HeroDemoPair?> = _heroDemo.asStateFlow()

    init {
        prepareHeroDemoShowcase()
    }

    private fun prepareHeroDemoShowcase() {
        viewModelScope.launch {
            runCatching {
                val sharp = storageRepository.decodeDrawableUncropped(
                    resId = R.drawable.img_sample_portrait_1797296667111,
                    maxEdgePx = 1080
                )
                val soft = localEngine.createSoftDemoVersion(sharp)
                _heroDemo.value = HeroDemoPair(beforeBitmap = soft, afterBitmap = sharp)
            }
        }
    }

    fun preparePickerWithMode(mode: EnhancementMode?) {
        _uiState.update { it.copy(pendingModeForPicker = mode) }
    }

    fun clearPendingPickerMode() {
        _uiState.update { it.copy(pendingModeForPicker = null) }
    }

    fun loadPhotoFromUri(uri: Uri, onLoaded: () -> Unit) {
        val preferredMode = _uiState.value.pendingModeForPicker ?: _uiState.value.config.mode
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    processingState = ProcessingState.LoadingPhoto,
                    saveState = SaveState.Idle,
                    pendingModeForPicker = null
                )
            }
            val bitmap = storageRepository.decodeUriUncropped(uri)
            if (bitmap != null) {
                _uiState.update {
                    it.copy(
                        sourceTitle = "Galeri Fotoğrafı",
                        sourceBitmap = bitmap,
                        config = it.config.copy(mode = preferredMode),
                        enhancementResult = null,
                        currentHistoryId = null,
                        processingState = ProcessingState.Idle,
                        saveState = SaveState.Idle
                    )
                }
                onLoaded()
            } else {
                _uiState.update {
                    it.copy(
                        processingState = ProcessingState.Error(
                            getApplication<Application>().getString(R.string.error_load_failed)
                        )
                    )
                }
            }
        }
    }

    fun loadSamplePhoto(
        sample: SamplePhoto,
        overrideMode: EnhancementMode? = null,
        onLoaded: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    processingState = ProcessingState.LoadingPhoto,
                    saveState = SaveState.Idle
                )
            }
            val bitmap = runCatching {
                storageRepository.decodeDrawableUncropped(sample.drawableRes)
            }.getOrNull()

            if (bitmap != null) {
                _uiState.update {
                    it.copy(
                        sourceTitle = sample.title,
                        sourceBitmap = bitmap,
                        config = it.config.copy(mode = overrideMode ?: sample.recommendedMode),
                        enhancementResult = null,
                        currentHistoryId = null,
                        processingState = ProcessingState.Idle,
                        saveState = SaveState.Idle
                    )
                }
                onLoaded()
            } else {
                _uiState.update {
                    it.copy(
                        processingState = ProcessingState.Error(
                            getApplication<Application>().getString(R.string.error_load_failed)
                        )
                    )
                }
            }
        }
    }

    fun openHistoryInCompare(item: HistoryItem, onLoaded: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(processingState = ProcessingState.LoadingPhoto) }

            val afterBitmap = storageRepository.loadBitmapFromFile(item.afterPath)
                ?: item.savedGalleryUri?.let { storageRepository.decodeUriUncropped(Uri.parse(it)) }
            val beforeBitmap = storageRepository.loadBitmapFromFile(item.beforePath) ?: afterBitmap

            if (beforeBitmap != null && afterBitmap != null) {
                val restoredResult = EnhancementResult(
                    originalBitmap = beforeBitmap,
                    enhancedBitmap = afterBitmap,
                    mode = item.mode,
                    intensity = item.intensityPercent / 100f,
                    processingTimeMs = 0L,
                    engineName = enhancementEngine.engineDisplayName,
                    width = afterBitmap.width,
                    height = afterBitmap.height
                )
                val restoredSaveState = if (item.isSavedToGallery && item.savedGalleryUri != null) {
                    SaveState.Saved(
                        uri = Uri.parse(item.savedGalleryUri),
                        displayName = item.title
                    )
                } else {
                    SaveState.Idle
                }
                _uiState.update {
                    it.copy(
                        sourceTitle = item.title,
                        sourceBitmap = beforeBitmap,
                        config = EnhancementConfig(
                            mode = item.mode,
                            intensity = (item.intensityPercent / 100f).coerceIn(0.2f, 1.0f),
                            upscaleFactor = item.upscaleFactor
                        ),
                        enhancementResult = restoredResult,
                        currentHistoryId = item.id,
                        processingState = ProcessingState.Idle,
                        saveState = restoredSaveState
                    )
                }
                onLoaded()
            } else {
                _uiState.update {
                    it.copy(
                        processingState = ProcessingState.Error(
                            getApplication<Application>().getString(R.string.error_load_failed)
                        )
                    )
                }
            }
        }
    }

    fun updateEnhancementMode(mode: EnhancementMode) {
        _uiState.update {
            val autoFace = if (mode == EnhancementMode.FACE_ENHANCE) true else it.config.faceEnhance
            it.copy(config = it.config.copy(mode = mode, faceEnhance = autoFace))
        }
    }

    fun updateFaceEnhance(enabled: Boolean) {
        _uiState.update {
            it.copy(config = it.config.copy(faceEnhance = enabled))
        }
    }

    fun updateIntensity(intensity: Float) {
        _uiState.update {
            it.copy(config = it.config.copy(intensity = intensity.coerceIn(0.2f, 1.0f)))
        }
    }

    fun updateUpscaleFactor(factor: Int) {
        val safe = if (factor >= 4) 4 else 2
        _uiState.update {
            it.copy(config = it.config.copy(upscaleFactor = safe))
        }
    }

    fun enhanceCurrentPhoto(onCompleted: () -> Unit) {
        val current = _uiState.value
        val source = current.sourceBitmap ?: return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    processingState = ProcessingState.Processing(
                        progress = 0.08f,
                        stageMessage = getApplication<Application>()
                            .getString(R.string.processing_stage_analyze)
                    ),
                    saveState = SaveState.Idle
                )
            }

            runCatching {
                enhancementEngine.enhance(
                    source = source,
                    config = current.config,
                    onProgress = { progress, message ->
                        _uiState.update { state ->
                            state.copy(
                                processingState = ProcessingState.Processing(
                                    progress = progress,
                                    stageMessage = message
                                )
                            )
                        }
                    }
                )
            }.onSuccess { result ->
                val historyId = UUID.randomUUID().toString()
                val pair = storageRepository.saveHistoryPair(
                    beforeBitmap = result.originalBitmap,
                    afterBitmap = result.enhancedBitmap,
                    itemId = historyId
                )
                val historyEntry = HistoryItem(
                    id = historyId,
                    title = current.sourceTitle.ifBlank { "FotoFix AI Fotoğrafı" },
                    mode = result.mode,
                    intensityPercent = (result.intensity * 100).toInt(),
                    upscaleFactor = current.config.upscaleFactor,
                    width = result.width,
                    height = result.height,
                    timestampMillis = System.currentTimeMillis(),
                    beforePath = pair.beforePath,
                    afterPath = pair.afterPath,
                    savedGalleryUri = null,
                    isSavedToGallery = false
                )
                preferencesRepository.addOrUpdateHistoryItem(historyEntry)

                _uiState.update {
                    it.copy(
                        enhancementResult = result,
                        currentHistoryId = historyId,
                        processingState = ProcessingState.Idle,
                        saveState = SaveState.Idle
                    )
                }
                onCompleted()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        processingState = ProcessingState.Error(
                            err.message?.takeIf { msg -> msg.isNotBlank() }
                                ?: getApplication<Application>().getString(R.string.error_generic)
                        )
                    )
                }
            }
        }
    }

    fun saveEnhancedPhotoToGallery() {
        val result = _uiState.value.enhancementResult ?: return
        val prefs = userPreferences.value

        viewModelScope.launch {
            _uiState.update { it.copy(saveState = SaveState.Saving) }
            val saveOutcome = storageRepository.saveToGallery(
                bitmap = result.enhancedBitmap,
                format = prefs.exportFormat,
                quality = prefs.exportQuality,
                modeTag = result.mode.badgeText
            )
            saveOutcome.onSuccess { output ->
                val savedMsg = getApplication<Application>().getString(R.string.compare_saved_success)
                val historyId = _uiState.value.currentHistoryId ?: UUID.randomUUID().toString()
                val existing = historyItems.value.firstOrNull { it.id == historyId }

                if (existing != null) {
                    preferencesRepository.addOrUpdateHistoryItem(
                        existing.copy(
                            savedGalleryUri = output.uri.toString(),
                            isSavedToGallery = true
                        )
                    )
                } else {
                    val pair = storageRepository.saveHistoryPair(
                        beforeBitmap = result.originalBitmap,
                        afterBitmap = result.enhancedBitmap,
                        itemId = historyId
                    )
                    preferencesRepository.addOrUpdateHistoryItem(
                        HistoryItem(
                            id = historyId,
                            title = _uiState.value.sourceTitle.ifBlank { "FotoFix AI Fotoğrafı" },
                            mode = result.mode,
                            intensityPercent = (result.intensity * 100).toInt(),
                            upscaleFactor = _uiState.value.config.upscaleFactor,
                            width = result.width,
                            height = result.height,
                            timestampMillis = System.currentTimeMillis(),
                            beforePath = pair.beforePath,
                            afterPath = pair.afterPath,
                            savedGalleryUri = output.uri.toString(),
                            isSavedToGallery = true
                        )
                    )
                }

                _uiState.update {
                    it.copy(
                        currentHistoryId = historyId,
                        saveState = SaveState.Saved(output.uri, output.displayName),
                        snackbarMessage = savedMsg
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        saveState = SaveState.Error(
                            getApplication<Application>().getString(R.string.error_save_failed)
                        )
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.update {
            if (it.processingState is ProcessingState.Error) {
                it.copy(processingState = ProcessingState.Idle)
            } else {
                it
            }
        }
    }

    fun consumeSnackbarMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun toggleQuickTheme(isCurrentlyDark: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(
                if (isCurrentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setExportFormat(format: ExportFormat) {
        viewModelScope.launch {
            preferencesRepository.setExportFormat(format)
        }
    }

    fun setExportQuality(quality: Int) {
        viewModelScope.launch {
            preferencesRepository.setExportQuality(quality)
        }
    }

    fun deleteHistoryItem(item: HistoryItem) {
        viewModelScope.launch {
            storageRepository.deleteHistoryFiles(item.beforePath, item.afterPath)
            preferencesRepository.removeHistoryItem(item.id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            storageRepository.clearAllHistoryFiles()
            preferencesRepository.clearHistory()
            val msg = getApplication<Application>().getString(R.string.history_cleared_snackbar)
            _uiState.update { it.copy(snackbarMessage = msg) }
        }
    }
}
