package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.BroadcastPill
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
fun TournamentScreen(viewModel: ApexCricketViewModel) {
    BackHandler { viewModel.navigateTo(AppScreen.DASHBOARD) }

    val tournamentsState by viewModel.tournamentsState.collectAsStateWithLifecycle()
    val teams = remember { viewModel.availableTeams() }
    var selectedTeam by remember { mutableStateOf(teams.first()) }
    var selectedMode by remember { mutableStateOf("WORLD_CUP") }

    val modes = listOf(
        "WORLD_CUP" to "World Cup T20",
        "CHAMPIONS_TROPHY" to "Champions ODI",
        "PREMIER_LEAGUE" to "Premier League",
        "TEST_SERIES" to "Test Championship"
    )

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
                        Text("WORLD CUP & TOURNAMENTS", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    }
                }

                item {
                    GlassCard(accentGlow = ChampionshipGold) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_world_cup_trophy),
                                contentDescription = "Championship Trophy",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(14.dp))
                            )
                            Column {
                                Text("NEW CHAMPIONSHIP", style = MaterialTheme.typography.titleLarge, color = ChampionshipGold)
                                Text("Compete through Group Stages, Knockouts & Finals", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(modes) { (code, label) ->
                                FilterChip(
                                    selected = selectedMode == code,
                                    onClick = { selectedMode = code },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(teams) { t ->
                                FilterChip(
                                    selected = selectedTeam.id == t.id,
                                    onClick = { selectedTeam = t },
                                    label = { Text(t.shortCode) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val title = modes.first { it.first == selectedMode }.second
                                viewModel.startTournament(title, selectedMode, selectedTeam)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ChampionshipGold, contentColor = StadiumMidnight),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_tournament_button")
                        ) {
                            Icon(Icons.Filled.EmojiEvents, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("ENTER TOURNAMENT", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                item {
                    Text("ACTIVE & PAST CAMPAIGNS", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                }

                when (val s = tournamentsState) {
                    CloudUiState.Loading -> {
                        item { Text("Loading tournaments...", color = TextSecondary) }
                    }
                    is CloudUiState.Error -> {
                        item { Text(s.message, color = CricketCrimson) }
                    }
                    is CloudUiState.Success -> {
                        if (s.data.isEmpty()) {
                            item {
                                GlassCard {
                                    Text("No active tournaments yet. Pick a team above to start your title run!", color = TextSecondary)
                                }
                            }
                        } else {
                            items(s.data) { tour ->
                                GlassCard(accentGlow = if (tour.stage == "CHAMPION") ChampionshipGold else TurfEmerald) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(tour.name, style = MaterialTheme.typography.titleLarge, color = Color.White)
                                            Text("${tour.userTeamName} • ${tour.matchesWon}/${tour.matchesPlayed} Won • ${tour.points} Pts • NRR ${"%.2f".format(tour.netRunRate)}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        }
                                        BroadcastPill(
                                            text = tour.stage.replace("_", " "),
                                            color = when (tour.stage) {
                                                "CHAMPION" -> ChampionshipGold
                                                "ELIMINATED" -> CricketCrimson
                                                else -> BroadcastCyan
                                            }
                                        )
                                    }
                                    if (tour.stage != "CHAMPION" && tour.stage != "ELIMINATED") {
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = { viewModel.playNextTournamentMatch(tour) },
                                            colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
                                            modifier = Modifier.fillMaxWidth().height(48.dp)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("PLAY NEXT FIXTURE", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
