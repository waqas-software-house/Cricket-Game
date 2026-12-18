package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CameraAngle
import com.example.data.model.GraphicsQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gameSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "apex_cricket_settings")

data class GameSettings(
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val targetFps: Int = 60,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val commentaryEnabled: Boolean = true,
    val defaultCamera: CameraAngle = CameraAngle.BROADCAST
)

class GamePreferencesRepository(private val context: Context) {
    private val qualityKey = stringPreferencesKey("graphics_quality")
    private val fpsKey = intPreferencesKey("target_fps")
    private val soundKey = booleanPreferencesKey("sound_enabled")
    private val hapticsKey = booleanPreferencesKey("haptics_enabled")
    private val commentaryKey = booleanPreferencesKey("commentary_enabled")
    private val cameraKey = stringPreferencesKey("default_camera")

    val settingsFlow: Flow<GameSettings> = context.gameSettingsDataStore.data.map { prefs ->
        val quality = prefs[qualityKey]?.let { raw ->
            GraphicsQuality.entries.firstOrNull { it.name == raw }
        } ?: GraphicsQuality.HIGH
        val fps = prefs[fpsKey] ?: 60
        val camera = prefs[cameraKey]?.let { raw ->
            CameraAngle.entries.firstOrNull { it.name == raw }
        } ?: CameraAngle.BROADCAST
        GameSettings(
            graphicsQuality = quality,
            targetFps = if (fps == 30) 30 else 60,
            soundEnabled = prefs[soundKey] ?: true,
            hapticsEnabled = prefs[hapticsKey] ?: true,
            commentaryEnabled = prefs[commentaryKey] ?: true,
            defaultCamera = camera
        )
    }

    suspend fun setGraphicsQuality(quality: GraphicsQuality) {
        context.gameSettingsDataStore.edit { it[qualityKey] = quality.name }
    }

    suspend fun setTargetFps(fps: Int) {
        context.gameSettingsDataStore.edit { it[fpsKey] = if (fps <= 30) 30 else 60 }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.gameSettingsDataStore.edit { it[soundKey] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.gameSettingsDataStore.edit { it[hapticsKey] = enabled }
    }

    suspend fun setCommentaryEnabled(enabled: Boolean) {
        context.gameSettingsDataStore.edit { it[commentaryKey] = enabled }
    }

    suspend fun setDefaultCamera(camera: CameraAngle) {
        context.gameSettingsDataStore.edit { it[cameraKey] = camera.name }
    }
}
