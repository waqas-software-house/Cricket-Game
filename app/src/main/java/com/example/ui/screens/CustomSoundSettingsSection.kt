package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.GameSettings
import com.example.engine.SoundCue
import com.example.engine.SoundSourceKind
import com.example.ui.components.BroadcastPill
import com.example.ui.components.GlassCard
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CricketCrimson
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfEmerald
import com.example.viewmodel.ApexCricketViewModel
import kotlin.math.roundToInt

@Composable
fun CustomSoundSettingsSection(
    viewModel: ApexCricketViewModel,
    settings: GameSettings
) {
    val context = LocalContext.current
    var pendingCue by remember { mutableStateOf<SoundCue?>(null) }

    // Zero-permission SAF audio picker — complies with Google Play policy (no READ_MEDIA_AUDIO / READ_EXTERNAL_STORAGE)
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val cue = pendingCue
        pendingCue = null
        if (uri != null && cue != null) {
            viewModel.importCustomSound(context, cue, uri)
        }
    }

    val hasAnyCustom = settings.customSoundPaths.isNotEmpty()

    GlassCard(accentGlow = TurfEmerald) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.VolumeUp,
                    contentDescription = null,
                    tint = TurfEmerald,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "SOUND & CUSTOM AUDIO",
                    style = MaterialTheme.typography.titleLarge,
                    color = TurfEmerald
                )
            }
            Switch(
                checked = settings.soundEnabled,
                onCheckedChange = { viewModel.setSoundEnabled(it) },
                modifier = Modifier.testTag("sound_master_switch")
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = "Effects Volume: ${(settings.effectsVolume * 100f).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
        Slider(
            value = settings.effectsVolume,
            onValueChange = { viewModel.setEffectsVolume(it) },
            enabled = settings.soundEnabled,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = TurfEmerald,
                activeTrackColor = TurfEmerald
            ),
            modifier = Modifier.fillMaxWidth().testTag("effects_volume_slider")
        )

        Spacer(Modifier.height(4.dp))
        Text(
            text = "Crowd & Ambience Volume: ${(settings.crowdVolume * 100f).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
        Slider(
            value = settings.crowdVolume,
            onValueChange = { viewModel.setCrowdVolume(it) },
            enabled = settings.soundEnabled,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = BroadcastCyan,
                activeTrackColor = BroadcastCyan
            ),
            modifier = Modifier.fillMaxWidth().testTag("crowd_volume_slider")
        )

        Spacer(Modifier.height(6.dp))
        Text(
            text = "Import WAV, OGG, MP3, M4A, AAC, or FLAC files (max 5 MB SFX / 15 MB ambience). Saved privately on device.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        if (hasAnyCustom) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { viewModel.resetAllCustomSounds(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("reset_all_sounds_button")
            ) {
                Icon(Icons.Filled.Restore, contentDescription = null, tint = CricketCrimson)
                Spacer(Modifier.width(8.dp))
                Text("RESET ALL CUSTOM SOUNDS", color = CricketCrimson)
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
        Spacer(Modifier.height(6.dp))

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SoundCue.entries.forEach { cue ->
                val isCustom = settings.customSoundPaths.containsKey(cue.name)
                val sourceKind = remember(isCustom, settings.customSoundPaths[cue.name]) {
                    if (isCustom) SoundSourceKind.CUSTOM else viewModel.getSoundSourceKind(cue)
                }
                val badgeColor = when (sourceKind) {
                    SoundSourceKind.CUSTOM -> TurfEmerald
                    SoundSourceKind.BUNDLED_RECORDING -> BroadcastCyan
                    SoundSourceKind.SYNTHESIZED_FALLBACK -> ChampionshipGold
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AudioFile,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = cue.displayLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BroadcastPill(text = sourceKind.label, color = badgeColor)
                            Text(
                                text = if (cue.isCrowdOrAmbience) "Crowd" else "SFX",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.previewSound(cue) },
                            enabled = settings.soundEnabled,
                            modifier = Modifier.testTag("preview_sound_${cue.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Preview ${cue.displayLabel}",
                                tint = if (settings.soundEnabled) TurfEmerald else TextMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                pendingCue = cue
                                audioPicker.launch(arrayOf("audio/*"))
                            },
                            modifier = Modifier.testTag("import_sound_${cue.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.UploadFile,
                                contentDescription = "Import audio for ${cue.displayLabel}",
                                tint = BroadcastCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (isCustom) {
                            IconButton(
                                onClick = { viewModel.resetCustomSound(cue) },
                                modifier = Modifier.testTag("reset_sound_${cue.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Restore,
                                    contentDescription = "Reset ${cue.displayLabel}",
                                    tint = CricketCrimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
            }
        }
    }
}
