package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CameraAngle
import com.example.data.model.GraphicsQuality
import com.example.engine.SoundCue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gameSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "apex_cricket_settings")

data class GameSettings(
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val targetFps: Int = 60,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val commentaryEnabled: Boolean = true,
    val defaultCamera: CameraAngle = CameraAngle.ACTION_STRIKER,
    val effectsVolume: Float = 0.90f,
    val crowdVolume: Float = 0.65f,
    val customSoundPaths: Map<String, String> = emptyMap()
)

class GamePreferencesRepository(private val context: Context) {
    private val qualityKey = stringPreferencesKey("graphics_quality")
    private val fpsKey = intPreferencesKey("target_fps")
    private val soundKey = booleanPreferencesKey("sound_enabled")
    private val hapticsKey = booleanPreferencesKey("haptics_enabled")
    private val commentaryKey = booleanPreferencesKey("commentary_enabled")
    private val cameraKey = stringPreferencesKey("default_camera")
    private val effectsVolumeKey = floatPreferencesKey("effects_volume")
    private val crowdVolumeKey = floatPreferencesKey("crowd_volume")

    private fun customSoundKey(cueName: String) = stringPreferencesKey("custom_sound_$cueName")

    val settingsFlow: Flow<GameSettings> = context.gameSettingsDataStore.data.map { prefs ->
        val quality = prefs[qualityKey]?.let { raw ->
            GraphicsQuality.entries.firstOrNull { it.name == raw }
        } ?: GraphicsQuality.HIGH
        val fps = prefs[fpsKey] ?: 60
        val camera = prefs[cameraKey]?.let { raw ->
            CameraAngle.entries.firstOrNull { it.name == raw }
        } ?: CameraAngle.ACTION_STRIKER
        val customMap = buildMap {
            for (cue in SoundCue.entries) {
                val path = prefs[customSoundKey(cue.name)]
                if (!path.isNullOrBlank()) put(cue.name, path)
            }
        }
        GameSettings(
            graphicsQuality = quality,
            targetFps = if (fps == 30) 30 else 60,
            soundEnabled = prefs[soundKey] ?: true,
            hapticsEnabled = prefs[hapticsKey] ?: true,
            commentaryEnabled = prefs[commentaryKey] ?: true,
            defaultCamera = camera,
            effectsVolume = (prefs[effectsVolumeKey] ?: 0.90f).coerceIn(0f, 1f),
            crowdVolume = (prefs[crowdVolumeKey] ?: 0.65f).coerceIn(0f, 1f),
            customSoundPaths = customMap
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

    suspend fun setEffectsVolume(volume: Float) {
        context.gameSettingsDataStore.edit { it[effectsVolumeKey] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setCrowdVolume(volume: Float) {
        context.gameSettingsDataStore.edit { it[crowdVolumeKey] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setCustomSoundPath(cueName: String, path: String?) {
        val key = customSoundKey(cueName)
        context.gameSettingsDataStore.edit { prefs ->
            if (path.isNullOrBlank()) prefs.remove(key) else prefs[key] = path
        }
    }

    suspend fun clearAllCustomSounds() {
        context.gameSettingsDataStore.edit { prefs ->
            for (cue in SoundCue.entries) {
                prefs.remove(customSoundKey(cue.name))
            }
        }
    }
}
