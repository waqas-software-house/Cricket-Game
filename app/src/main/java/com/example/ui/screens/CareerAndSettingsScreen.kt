package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CameraAngle
import com.example.data.model.CareerProfile
import com.example.data.model.GraphicsQuality
import com.example.data.remote.signOutUser
import com.example.ui.components.GlassCard
import com.example.ui.components.StadiumBackdrop
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CricketCrimson
import com.example.ui.theme.StadiumMidnight
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfEmerald
import com.example.viewmodel.ApexCricketViewModel
import com.example.viewmodel.AppScreen
import com.example.viewmodel.CloudUiState

@Composable
fun CareerAndSettingsScreen(viewModel: ApexCricketViewModel) {
    BackHandler { viewModel.navigateTo(AppScreen.DASHBOARD) }

    val careerState by viewModel.careerState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val highlights by viewModel.localHighlights.collectAsStateWithLifecycle()
    val career = (careerState as? CloudUiState.Success)?.data ?: CareerProfile()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    StadiumBackdrop {
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.navigateTo(AppScreen.DASHBOARD) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Text("CAREER & GRAPHICS", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    }
                }

                // Career & Skill Upgrades
                item {
                    GlassCard(accentGlow = ChampionshipGold) {
                        Text("${career.displayName} • LEVEL ${career.level}", style = MaterialTheme.typography.headlineMedium, color = ChampionshipGold)
                        Text("XP Available: ${career.xp} • Matches: ${career.matchesWon}/${career.matchesPlayed} • 6s: ${career.sixesHit} • 4s: ${career.foursHit}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        Spacer(Modifier.height(12.dp))
                        Text("TRAIN ATTRIBUTES (100 XP PER +2 BOOST)", style = MaterialTheme.typography.labelLarge, color = TurfEmerald)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SkillUpgradeBtn("BAT ${career.skillBatting}", career.xp >= 100L, Modifier.weight(1f)) { viewModel.upgradeSkill("BAT") }
                            SkillUpgradeBtn("BWL ${career.skillBowling}", career.xp >= 100L, Modifier.weight(1f)) { viewModel.upgradeSkill("BOWL") }
                            SkillUpgradeBtn("FLD ${career.skillFielding}", career.xp >= 100L, Modifier.weight(1f)) { viewModel.upgradeSkill("FIELD") }
                        }
                    }
                }

                // Graphics & FPS Optimization
                item {
                    GlassCard(accentGlow = BroadcastCyan) {
                        Text("GRAPHICS & PERFORMANCE", style = MaterialTheme.typography.titleLarge, color = BroadcastCyan)
                        Spacer(Modifier.height(8.dp))
                        Text("Quality Preset", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(GraphicsQuality.entries) { q ->
                                FilterChip(
                                    selected = settings.graphicsQuality == q,
                                    onClick = { viewModel.setGraphicsQuality(q) },
                                    label = { Text(q.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Frame Rate Mode", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 60).forEach { fps ->
                                FilterChip(
                                    selected = settings.targetFps == fps,
                                    onClick = { viewModel.setTargetFps(fps) },
                                    label = { Text("$fps FPS") },
                                    modifier = Modifier.testTag("fps_${fps}_chip")
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Default Camera Angle", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CameraAngle.entries) { cam ->
                                FilterChip(
                                    selected = settings.defaultCamera == cam,
                                    onClick = { viewModel.setDefaultCamera(cam) },
                                    label = { Text(cam.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        SettingToggleRow("Bat & Stump Haptics", settings.hapticsEnabled) { viewModel.setHapticsEnabled(it) }
                        SettingToggleRow("Live Broadcast Commentary", settings.commentaryEnabled) { viewModel.setCommentaryEnabled(it) }
                    }
                }

                // Sound, Volume Mixers & Custom Audio Imports
                item {
                    CustomSoundSettingsSection(viewModel = viewModel, settings = settings)
                }

                // Highlights Vault
                item {
                    Text("SAVED HIGHLIGHTS (${highlights.size})", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                }
                if (highlights.isEmpty()) {
                    item {
                        GlassCard {
                            Text("Hit boundaries or take wickets to automatically capture slow-motion highlights!", color = TextSecondary)
                        }
                    }
                } else {
                    items(highlights.take(10)) { hl ->
                        GlassCard(accentGlow = if (hl.isWicket) CricketCrimson else TurfEmerald) {
                            Text("${hl.matchTitle} • Over ${hl.overBallLabel}", style = MaterialTheme.typography.labelSmall, color = ChampionshipGold)
                            Text(hl.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(hl.commentary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }

                // Sign Out
                item {
                    OutlinedButton(
                        onClick = { signOutUser(credentialManager, scope) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = CricketCrimson)
                        Spacer(Modifier.width(8.dp))
                        Text("SIGN OUT", color = CricketCrimson)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillUpgradeBtn(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
        modifier = modifier.height(48.dp)
    ) {
        Icon(Icons.Filled.Upgrade, contentDescription = null)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
