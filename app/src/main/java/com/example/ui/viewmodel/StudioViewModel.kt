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
    private val enhancementEngine: PhotoEnhancementEngine = localEngine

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
                    
