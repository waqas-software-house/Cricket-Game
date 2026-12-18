package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CricketPlayer
import com.example.data.model.CricketTeam
import com.example.data.model.PlayerRole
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
import kotlin.math.roundToInt

@Composable
fun TeamBuilderScreen(viewModel: ApexCricketViewModel) {
    BackHandler { viewModel.navigateTo(AppScreen.DASHBOARD) }

    val customTeamsState by viewModel.customTeamsState.collectAsStateWithLifecycle()
    var teamName by remember { mutableStateOf("Apex Challengers") }
    var shortCode by remember { mutableStateOf("APX") }
    var batRating by remember { mutableFloatStateOf(84f) }
    var bowlRating by remember { mutableFloatStateOf(82f) }
    var primaryColorHex by remember { mutableLongStateOf(0xFF00E676) }

    val kitColors = listOf(0xFF00E676, 0xFF38BDF8, 0xFFFFD54F, 0xFFFF3D57, 0xFFA855F7, 0xFFF97316)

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
                        Text("CUSTOM TEAM BUILDER", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    }
                }

                item {
                    GlassCard(accentGlow = TurfEmerald) {
                        Text("CREATE CUSTOM SQUAD", style = MaterialTheme.typography.titleLarge, color = TurfEmerald)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = teamName,
                                onValueChange = { teamName = it.take(30) },
                                label = { Text("Team Name") },
                                singleLine = true,
                                modifier = Modifier.weight(2f).testTag("custom_team_name_input")
                            )
                            OutlinedTextField(
                                value = shortCode,
                                onValueChange = { shortCode = it.uppercase().take(4) },
                                label = { Text("Code") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("custom_team_code_input")
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("JERSEY COLOR", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            kitColors.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (primaryColorHex == hex) 3.dp else 1.dp,
                                            color = if (primaryColorHex == hex) Color.White else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable { primaryColorHex = hex }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Batting Rating: ${batRating.roundToInt()}", color = ChampionshipGold)
                        Slider(value = batRating, onValueChange = { batRating = it }, valueRange = 60f..98f)
                        Text("Bowling Rating: ${bowlRating.roundToInt()}", color = BroadcastCyan)
                        Slider(value = bowlRating, onValueChange = { bowlRating = it }, valueRange = 60f..98f)

                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val bat = batRating.roundToInt()
                                val bowl = bowlRating.roundToInt()
                                val players = (1..11).map { i ->
                                    val role = when (i) {
                                        in 1..4 -> PlayerRole.BAT
                                        5 -> PlayerRole.WK
                                        6, 7 -> PlayerRole.AR
                                        8, 9 -> PlayerRole.PACE
                                        else -> PlayerRole.SPIN
                                    }
                                    CricketPlayer(
                                        id = "cp_$i",
                                        name = "${shortCode.ifBlank { "APX" }} Star $i",
                                        role = role,
                                        battingSkill = bat,
                                        bowlingSkill = bowl,
                                        fieldingSkill = ((bat + bowl) / 2),
                                        isLeftHanded = i % 3 == 0
                                    )
                                }
                                viewModel.saveCustomTeam(
                                    CricketTeam(
                                        id = "team_${System.currentTimeMillis()}",
                                        name = teamName,
                                        shortCode = shortCode,
                                        primaryColorHex = primaryColorHex,
                                        secondaryColorHex = 0xFFFFD54F,
                                        battingRating = bat,
                                        bowlingRating = bowl,
                                        fieldingRating = ((bat + bowl) / 2),
                                        players = players,
                                        isCustom = true
                                    )
                                )
                            },
                            enabled = teamName.trim().length >= 2,
                            colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_custom_team_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("SAVE SQUAD TO CLOUD", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                item {
                    Text("YOUR SAVED CUSTOM TEAMS", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                }

                val teams = (customTeamsState as? CloudUiState.Success)?.data ?: emptyList()
                if (teams.isEmpty()) {
                    item {
                        GlassCard {
                            Text("No custom squads saved yet. Create one above to play with it in any mode!", color = TextSecondary)
                        }
                    }
                } else {
                    items(teams) { team ->
                        GlassCard(accentGlow = Color(team.primaryColorHex)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(team.primaryColorHex))
                                    )
                                    Column {
                                        Text("${team.name} (${team.shortCode})", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                        Text("BAT ${team.battingRating} • BWL ${team.bowlingRating} • ${team.players.size} Players", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    }
                                }
                                IconButton(onClick = { viewModel.deleteCustomTeam(team.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete team", tint = CricketCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
