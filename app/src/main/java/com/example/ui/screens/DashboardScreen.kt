package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CareerProfile
import com.example.ui.components.BroadcastPill
import com.example.ui.components.GlassCard
import com.example.ui.components.StadiumBackdrop
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CricketCrimson
import com.example.ui.theme.GlassBorderHighlight
import com.example.ui.theme.StadiumMidnight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfEmerald
import com.example.viewmodel.ApexCricketViewModel
import com.example.viewmodel.AppScreen
import com.example.viewmodel.CloudUiState

@Composable
fun DashboardScreen(viewModel: ApexCricketViewModel) {
    val careerState by viewModel.careerState.collectAsStateWithLifecycle()
    val savedMatchesState by viewModel.savedMatchesState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val career = (careerState as? CloudUiState.Success)?.data ?: CareerProfile()

    StadiumBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Glass Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "APEX CRICKET 3D",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudDone,
                                    contentDescription = "Cloud synced",
                                    tint = TurfEmerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${career.displayName} • LVL ${career.level} • ${settings.targetFps} FPS ${settings.graphicsQuality.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.navigateTo(AppScreen.CAREER_AND_SETTINGS) },
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Career and Settings",
                                tint = ChampionshipGold,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                // Hero Stadium Banner + Instant Quick Match
                item {
                    GlassCard(
                        borderColor = GlassBorderHighlight,
                        accentGlow = TurfEmerald,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_stadium_hero),
                                contentDescription = "Stadium hero arena",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                StadiumMidnight.copy(alpha = 0.92f),
                                                StadiumMidnight.copy(alpha = 0.55f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BroadcastPill(
                                    text = "LIVE STADIUM ENGINE",
                                    color = TurfEmerald,
                                    icon = Icons.Filled.Bolt
                                )
                                Text(
                                    text = "QUICK BLITZ 5v5",
                                    style = MaterialTheme.typography.displayMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "Floodlit night pitch • Real 3D ball physics & DRS",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                                Button(
                                    onClick = { viewModel.startQuickMatch() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TurfEmerald,
                                        contentColor = StadiumMidnight
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("quick_match_button")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("PLAY NOW", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                // Career & Skill Telemetry Strip
                item {
                    GlassCard(
                        accentGlow = ChampionshipGold,
                        onClick = { viewModel.navigateTo(AppScreen.CAREER_AND_SETTINGS) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("career_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CAREER PROGRESSION",
                                style = MaterialTheme.typography.labelLarge,
                                color = ChampionshipGold
                            )
                            Text(
                                text = "${career.xp} XP • ${career.trophiesWon} TROPHIES",
                                style = MaterialTheme.typography.labelMedium,
                                color = TurfEmerald
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val levelProg = ((career.xp % 250L) / 250f).coerceIn(0.05f, 1f)
                        LinearProgressIndicator(
                            progress = { levelProg },
                            color = TurfEmerald,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatBlock("RUNS", career.totalRuns.toString())
                            StatBlock("WKTS", career.totalWickets.toString())
                            StatBlock("HIGH", career.highScore.toString())
                            StatBlock("BAT / BWL", "${career.skillBatting}/${career.skillBowling}")
                        }
                    }
                }

                // Primary Game Modes Grid (2 columns)
                item {
                    Text(
                        text = "GAME MODES",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ModeTile(
                                title = "T20 / ODI / TEST",
                                subtitle = "Custom Rules & Weather",
                                icon = Icons.Filled.SportsCricket,
                                accent = TurfEmerald,
                                testTag = "match_setup_button",
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.navigateTo(AppScreen.MATCH_SETUP) }
                            )
                            ModeTile(
                                title = "WORLD CUP",
                                subtitle = "Brackets & Trophy Chase",
                                icon = Icons.Filled.EmojiEvents,
                                accent = ChampionshipGold,
                                testTag = "tournament_button",
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.navigateTo(AppScreen.TOURNAMENT) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ModeTile(
                                title = "MULTIPLAYER PVP",
                                subtitle = "Live Online Room Match",
                                icon = Icons.Filled.Public,
                                accent = BroadcastCyan,
                                testTag = "multiplayer_button",
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.navigateTo(AppScreen.MULTIPLAYER) }
                            )
                            ModeTile(
                                title = "TEAM BUILDER",
                                subtitle = "Custom Squads & Kits",
                                icon = Icons.Filled.Groups,
                                accent = CricketCrimson,
                                testTag = "team_builder_button",
                                modifier = Modifier.weight(1f),
                                onClick = { viewModel.navigateTo(AppScreen.TEAM_BUILDER) }
                            )
                        }
                    }
                }

                // World Cup Showcase Card
                item {
                    GlassCard(
                        accentGlow = ChampionshipGold,
                        onClick = { viewModel.navigateTo(AppScreen.TOURNAMENT) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_world_cup_trophy),
                                contentDescription = "World Cup Championship Trophy",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CHAMPIONSHIP ROAD",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ChampionshipGold
                                )
                                Text(
                                    text = "Lead your nation through Group Stages, Semi-Finals, and lift the Cup with full NRR tracking.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                // Recent Cloud & Local Matches
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RECENT SCORECARDS",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                        IconButton(onClick = { viewModel.navigateTo(AppScreen.CAREER_AND_SETTINGS) }) {
                            Icon(Icons.Filled.Tune, contentDescription = "Graphics and FPS", tint = TextSecondary)
                        }
                    }
                }

                item {
                    val matches = (savedMatchesState as? CloudUiState.Success)?.data ?: emptyList()
                    if (matches.isEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "No completed matches yet. Play Quick Blitz or start a World Cup tournament!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(matches.take(8)) { match ->
                                GlassCard(
                                    modifier = Modifier.width(230.dp),
                                    accentGlow = if (match.completed) TurfEmerald else ChampionshipGold
                                ) {
                                    Text(
                                        text = match.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${match.runs}/${match.wickets} (${match.ballsBowled / 6}.${match.ballsBowled % 6} ov)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TurfEmerald
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = match.resultSummary.ifBlank { match.stadiumName },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleLarge, color = Color.White)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

@Composable
private fun ModeTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    GlassCard(
        accentGlow = accent,
        borderColor = accent.copy(alpha = 0.4f),
        onClick = onClick,
        modifier = modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accent,
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}
