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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DefaultTeamsAndVenues
import com.example.data.model.DifficultyLevel
import com.example.data.model.MatchFormat
import com.example.data.model.WeatherCondition
import com.example.ui.components.GlassCard
import com.example.ui.components.StadiumBackdrop
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.StadiumMidnight
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfEmerald
import com.example.viewmodel.ApexCricketViewModel
import com.example.viewmodel.AppScreen

@Composable
fun MatchSetupScreen(viewModel: ApexCricketViewModel) {
    BackHandler { viewModel.navigateTo(AppScreen.DASHBOARD) }

    val customTeams by viewModel.customTeamsState.collectAsStateWithLifecycle()
    val teams = remember(customTeams) { viewModel.availableTeams() }
    val venues = DefaultTeamsAndVenues.stadiums

    var selectedFormat by remember { mutableStateOf(MatchFormat.T20) }
    var oversLimit by remember { mutableIntStateOf(10) }
    var homeTeam by remember { mutableStateOf(teams.first()) }
    var awayTeam by remember { mutableStateOf(teams.getOrElse(1) { teams.first() }) }
    var venue by remember { mutableStateOf(venues.first()) }
    var weather by remember { mutableStateOf(WeatherCondition.NIGHT_LIGHTS) }
    var difficulty by remember { mutableStateOf(DifficultyLevel.PRO) }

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
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { viewModel.navigateTo(AppScreen.DASHBOARD) },
                            modifier = Modifier.testTag("back_to_dashboard")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Text("MATCH CONFIGURATION", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    }
                }

                // Format & Overs
                item {
                    GlassCard(accentGlow = TurfEmerald) {
                        Text("MATCH FORMAT", style = MaterialTheme.typography.labelLarge, color = TurfEmerald)
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MatchFormat.entries) { fmt ->
                                FilterChip(
                                    selected = selectedFormat == fmt,
                                    onClick = {
                                        selectedFormat = fmt
                                        oversLimit = when (fmt) {
                                            MatchFormat.QUICK -> 5
                                            MatchFormat.T20 -> 20
                                            MatchFormat.ODI -> 50
                                            MatchFormat.TEST -> 45
                                        }
                                    },
                                    label = { Text(fmt.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TurfEmerald,
                                        selectedLabelColor = StadiumMidnight
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("OVERS PER INNINGS", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(2, 5, 10, 20, 50)) { ov ->
                                FilterChip(
                                    selected = oversLimit == ov,
                                    onClick = { oversLimit = ov },
                                    label = { Text("$ov Ov") }
                                )
                            }
                        }
                    }
                }

                // Squad Selection
                item {
                    GlassCard(accentGlow = ChampionshipGold) {
                        Text("YOUR TEAM", style = MaterialTheme.typography.labelLarge, color = ChampionshipGold)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(teams) { team ->
                                FilterChip(
                                    selected = homeTeam.id == team.id,
                                    onClick = { homeTeam = team },
                                    label = { Text("${team.shortCode} (${team.battingRating})") }
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("OPPONENT TEAM", style = MaterialTheme.typography.labelLarge, color = BroadcastCyan)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(teams.filter { it.id != homeTeam.id }) { team ->
                                FilterChip(
                                    selected = awayTeam.id == team.id,
                                    onClick = { awayTeam = team },
                                    label = { Text("${team.shortCode} (${team.bowlingRating})") }
                                )
                            }
                        }
                    }
                }

                // Stadium, Weather, Difficulty
                item {
                    GlassCard(accentGlow = BroadcastCyan) {
                        Text("STADIUM & PITCH", style = MaterialTheme.typography.labelLarge, color = BroadcastCyan)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(venues) { v ->
                                FilterChip(
                                    selected = venue.id == v.id,
                                    onClick = { venue = v },
                                    label = { Text(v.name) }
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("WEATHER & LIGHTING", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(WeatherCondition.entries) { w ->
                                FilterChip(
                                    selected = weather == w,
                                    onClick = { weather = w },
                                    label = { Text(w.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("AI DIFFICULTY", style = MaterialTheme.typography.labelLarge, color = ChampionshipGold)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(DifficultyLevel.entries) { d ->
                                FilterChip(
                                    selected = difficulty == d,
                                    onClick = { difficulty = d },
                                    label = { Text(d.label) }
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            viewModel.launchNewMatch(
                                format = selectedFormat,
                                oversLimit = oversLimit,
                                userTeam = homeTeam,
                                opponentTeam = awayTeam,
                                venue = venue,
                                weather = weather,
                                difficulty = difficulty
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TurfEmerald,
                            contentColor = StadiumMidnight
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("start_match_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("HEAD TO TOSS & STADIUM", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
