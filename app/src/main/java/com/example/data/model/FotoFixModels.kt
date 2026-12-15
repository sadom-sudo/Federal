package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class ExportFormat(val label: String, val mimeType: String, val extension: String) {
    JPG("JPG", "image/jpeg", "jpg"),
    PNG("PNG", "image/png", "png")
}

enum class EnhancementMode(
    @StringRes val titleRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val descriptionRes: Int,
    val badgeText: String,
    val estimatedTimeLabel: String
) {
    DEBLUR(
        titleRes = R.string.mode_deblur_title,
        shortLabelRes = R.string.mode_deblur_short,
        descriptionRes = R.string.mode_deblur_desc,
        badgeText = "NETLİK",
        estimatedTimeLabel = "~1.2 sn"
    ),
    OLD_PHOTO_RESTORE(
        titleRes = R.string.mode_restore_title,
        shortLabelRes = R.string.mode_restore_short,
        descriptionRes = R.string.mode_restore_desc,
        badgeText = "ONARIM",
        estimatedTimeLabel = "~1.4 sn"
    ),
    FACE_ENHANCE(
        titleRes = R.string.mode_face_title,
        shortLabelRes = R.string.mode_face_short,
        descriptionRes = R.string.mode_face_desc,
        badgeText = "PORTRE",
        estimatedTimeLabel = "~1.3 sn"
    ),
    UPSCALE(
        titleRes = R.string.mode_upscale_title,
        shortLabelRes = R.string.mode_upscale_short,
        descriptionRes = R.string.mode_upscale_desc,
        badgeText = "2x / 4x",
        estimatedTimeLabel = "~1.5 sn"
    )
}

data class EnhancementConfig(
    val mode: EnhancementMode = EnhancementMode.DEBLUR,
    val intensity: Float = 0.75f,
    val upscaleFactor: Int = 2,
    val faceEnhance: Boolean = false
)

data class SamplePhoto(
    val id: String,
    val title: String,
    val subtitle: String,
    val recommendedMode: EnhancementMode,
    @DrawableRes val drawableRes: Int
)

object SamplePhotosCatalog {
    val items: List<SamplePhoto> = listOf(
        SamplePhoto(
            id = "sample_portrait",
            title = "Altın Saat Portre",
            subtitle = "Yüz detayı ve ışık dengesi",
            recommendedMode = EnhancementMode.FACE_ENHANCE,
            drawableRes = R.drawable.img_sample_portrait_1797296667111
        ),
        SamplePhoto(
            id = "sample_bosphorus",
            title = "İstanbul Boğazı",
            subtitle = "2x / 4x büyütme ve netlik",
            recommendedMode = EnhancementMode.UPSCALE,
            drawableRes = R.drawable.img_sample_bosphorus_1797296666555
        ),
        SamplePhoto(
            id = "sample_street",
            title = "Galata Akşamı",
            subtitle = "Bulanık netleştirme ve restorasyon",
            recommendedMode = EnhancementMode.DEBLUR,
            drawableRes = R.drawable.img_sample_street_1797296669282
        )
    )
}

data class HistoryItem(
    val id: String,
    val title: String,
    val mode: EnhancementMode,
    val intensityPercent: Int,
    val upscaleFactor: Int = 2,
    val width: Int,
    val height: Int,
    val timestampMillis: Long,
    val beforePath: String?,
    val afterPath: String?,
    val savedGalleryUri: String?,
    val isSavedToGallery: Boolean
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val exportFormat: ExportFormat = ExportFormat.JPG,
    val exportQuality: Int = 95,
    val keepOriginalAspectRatio: Boolean = true
)
