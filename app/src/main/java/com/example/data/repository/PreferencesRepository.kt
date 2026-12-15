package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.EnhancementMode
import com.example.data.model.ExportFormat
import com.example.data.model.HistoryItem
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.fotoFixDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fotofix_studio_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val EXPORT_FORMAT = stringPreferencesKey("export_format")
        val EXPORT_QUALITY = intPreferencesKey("export_quality")
        val KEEP_RATIO = booleanPreferencesKey("keep_ratio")
        val HISTORY_JSON = stringPreferencesKey("history_json")
    }

    val userPreferences: Flow<UserPreferences> = context.fotoFixDataStore.data.map { prefs ->
        val rawFormat = prefs[Keys.EXPORT_FORMAT]
        val parsedFormat = when (rawFormat) {
            "PNG" -> ExportFormat.PNG
            "JPG", "JPEG" -> ExportFormat.JPG
            else -> ExportFormat.JPG
        }
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK,
            exportFormat = parsedFormat,
            exportQuality = prefs[Keys.EXPORT_QUALITY] ?: 95,
            keepOriginalAspectRatio = prefs[Keys.KEEP_RATIO] ?: true
        )
    }

    val historyItems: Flow<List<HistoryItem>> = context.fotoFixDataStore.data.map { prefs ->
        parseHistory(prefs[Keys.HISTORY_JSON].orEmpty())
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.fotoFixDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setExportFormat(format: ExportFormat) {
        context.fotoFixDataStore.edit { prefs ->
            prefs[Keys.EXPORT_FORMAT] = format.name
        }
    }

    suspend fun setExportQuality(quality: Int) {
        context.fotoFixDataStore.edit { prefs ->
            prefs[Keys.EXPORT_QUALITY] = quality.coerceIn(75, 100)
        }
    }

    suspend fun addOrUpdateHistoryItem(item: HistoryItem) {
        context.fotoFixDataStore.edit { prefs ->
            val current = parseHistory(prefs[Keys.HISTORY_JSON].orEmpty()).toMutableList()
            current.removeAll { it.id == item.id }
            current.add(0, item)
            val trimmed = current.take(30)
            prefs[Keys.HISTORY_JSON] = encodeHistory(trimmed)
        }
    }

    suspend fun removeHistoryItem(id: String) {
        context.fotoFixDataStore.edit { prefs ->
            val current = parseHistory(prefs[Keys.HISTORY_JSON].orEmpty())
                .filterNot { it.id == id }
            prefs[Keys.HISTORY_JSON] = encodeHistory(current)
        }
    }

    suspend fun clearHistory() {
        context.fotoFixDataStore.edit { prefs ->
            prefs[Keys.HISTORY_JSON] = "[]"
        }
    }

    private fun encodeHistory(items: List<HistoryItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("mode", item.mode.name)
                put("intensityPercent", item.intensityPercent)
                put("upscaleFactor", item.upscaleFactor)
                put("width", item.width)
                put("height", item.height)
                put("timestampMillis", item.timestampMillis)
                put("beforePath", item.beforePath ?: JSONObject.NULL)
                put("afterPath", item.afterPath ?: JSONObject.NULL)
                put("savedGalleryUri", item.savedGalleryUri ?: JSONObject.NULL)
                put("isSavedToGallery", item.isSavedToGallery)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun parseHistory(raw: String): List<HistoryItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val mode = parseModeSafely(obj.optString("mode"))
                    val legacyThumb = obj.optString("thumbnailPath")
                        .takeIf { it.isNotBlank() && it != "null" }
                    val beforePath = obj.optString("beforePath")
                        .takeIf { it.isNotBlank() && it != "null" }
                    val afterPath = obj.optString("afterPath")
                        .takeIf { it.isNotBlank() && it != "null" } ?: legacyThumb

                    add(
                        HistoryItem(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            mode = mode,
                            intensityPercent = obj.optInt("intensityPercent", 75),
                            upscaleFactor = obj.optInt("upscaleFactor", 2),
                            width = obj.optInt("width", 0),
                            height = obj.optInt("height", 0),
                            timestampMillis = obj.optLong("timestampMillis", 0L),
                            beforePath = beforePath,
                            afterPath = afterPath,
                            savedGalleryUri = obj.optString("savedGalleryUri")
                                .takeIf { it.isNotBlank() && it != "null" },
                            isSavedToGallery = obj.optBoolean("isSavedToGallery", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseModeSafely(name: String): EnhancementMode {
        return when (name) {
            "DEBLUR" -> EnhancementMode.DEBLUR
            "OLD_PHOTO_RESTORE" -> EnhancementMode.OLD_PHOTO_RESTORE
            "FACE_ENHANCE" -> EnhancementMode.FACE_ENHANCE
            "UPSCALE", "QUALITY_BOOST", "ALL_IN_ONE" -> EnhancementMode.UPSCALE
            else -> EnhancementMode.DEBLUR
        }
    }
}
