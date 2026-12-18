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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.model.ShotType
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun MultiplayerScreen(viewModel: ApexCricketViewModel) {
    val activeRoom by viewModel.activeMultiplayerRoom.collectAsStateWithLifecycle()
    val waitingLobbies by viewModel.waitingLobbiesState.collectAsStateWithLifecycle()
    val myMatches by viewModel.myMultiplayerMatchesState.collectAsStateWithLifecycle()
    val teams = remember { viewModel.availableTeams() }

    var selectedTeam by remember { mutableStateOf(teams.first()) }
    var overs by remember { mutableIntStateOf(5) }
    var joinCodeInput by remember { mutableStateOf("") }
    var selectedShot by remember { mutableStateOf(ShotType.GROUND_DRIVE) }
    val currentUid = Firebase.auth.currentUser?.uid ?: ""

    BackHandler {
        if (activeRoom != null) {
            viewModel.leaveMultiplayerRoomView()
        } else {
            viewModel.navigateTo(AppScreen.DASHBOARD)
        }
    }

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
                        IconButton(onClick = {
                            if (activeRoom != null) viewModel.leaveMultiplayerRoomView()
                            else viewModel.navigateTo(AppScreen.DASHBOARD)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        Text("ONLINE MULTIPLAYER PVP", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    }
                }

                val room = activeRoom
                if (room != null) {
                    item {
                        GlassCard(accentGlow = BroadcastCyan) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("ROOM CODE: ${room.id}", style = MaterialTheme.typography.headlineMedium, color = ChampionshipGold)
                                    Text("${room.hostName} (${room.hostTeam}) vs ${room.guestName ?: "Waiting..."} (${room.guestTeam ?: "-"})", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                                BroadcastPill(text = room.status, color = TurfEmerald)
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "INNINGS ${room.innings}: ${room.runs}/${room.wickets} (${room.ballsBowled / 6}.${room.ballsBowled % 6} / ${room.oversLimit} ov)",
                                style = MaterialTheme.typography.displayMedium,
                                color = TurfEmerald
                            )
                            if (room.targetScore > 0L) {
                                Text("Target: ${room.targetScore}", style = MaterialTheme.typography.titleMedium, color = ChampionshipGold)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(room.lastDeliverySummary, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                            Spacer(Modifier.height(14.dp))

                            when (room.status) {
                                "WAITING" -> {
                                    Text("Share code ${room.id} with a friend so they can join!", color = BroadcastCyan)
                                    if (room.hostId == currentUid) {
                                        Spacer(Modifier.height(10.dp))
                                        OutlinedButton(
                                            onClick = { viewModel.cancelWaitingMultiplayerRoom(room.id) },
                                            modifier = Modifier.fillMaxWidth().height(48.dp)
                                        ) { Text("CANCEL ROOM") }
                                    }
                                }
                                "ACTIVE" -> {
                                    val isMyTurn = room.turnUid == currentUid
                                    if (isMyTurn) {
                                        Text("YOUR TURN TO BAT! Select shot & strike:", style = MaterialTheme.typography.labelLarge, color = TurfEmerald)
                                        Spacer(Modifier.height(8.dp))
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(ShotType.entries) { shot ->
                                                FilterChip(
                                                    selected = selectedShot == shot,
                                                    onClick = { selectedShot = shot },
                                                    label = { Text(shot.label) }
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = { viewModel.playMultiplayerBall(room, selectedShot, timingAccuracy = 0.82f) },
                                            colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
                                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("play_pvp_ball_button")
                                        ) {
                                            Icon(Icons.Filled.SportsCricket, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("PLAY DELIVERY", style = MaterialTheme.typography.labelLarge)
                                        }
                                    } else {
                                        Text("Waiting for opponent's delivery...", style = MaterialTheme.typography.titleMedium, color = ChampionshipGold)
                                    }
                                }
                                "COMPLETED" -> {
                                    val won = room.winnerId == currentUid
                                    Text(
                                        text = when {
                                            room.winnerId == "TIE" -> "MATCH TIED!"
                                            won -> "VICTORY! YOU WON THE ONLINE MATCH!"
                                            else -> "OPPONENT WON THIS MATCH"
                                        },
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (won) TurfEmerald else ChampionshipGold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Create or Join Room
                    item {
                        GlassCard(accentGlow = TurfEmerald) {
                            Text("CREATE ONLINE ROOM", style = MaterialTheme.typography.titleLarge, color = TurfEmerald)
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
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1 to "SUPER_OVER", 5 to "QUICK_5", 20 to "T20").forEach { (ov, fmt) ->
                                    FilterChip(
                                        selected = overs == ov,
                                        onClick = { overs = ov },
                                        label = { Text(if (ov == 1) "Super Over" else "$ov Ov") }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val fmt = when (overs) {
                                        1 -> "SUPER_OVER"
                                        5 -> "QUICK_5"
                                        else -> "T20"
                                    }
                                    viewModel.createMultiplayerRoom(selectedTeam, fmt, overs)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_pvp_room_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("CREATE MATCH ROOM", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    item {
                        GlassCard(accentGlow = BroadcastCyan) {
                            Text("JOIN BY ROOM CODE", style = MaterialTheme.typography.titleLarge, color = BroadcastCyan)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = joinCodeInput,
                                onValueChange = { joinCodeInput = it.uppercase().take(8) },
                                label = { Text("Enter 6-Char Room Code") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("join_room_code_input")
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { viewModel.joinMultiplayerRoom(joinCodeInput, selectedTeam) },
                                enabled = joinCodeInput.length >= 4,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("join_pvp_room_button")
                            ) {
                                Icon(Icons.Filled.Public, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("JOIN MATCH", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    item {
                        Text("OPEN LOBBIES", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    }
                    when (val w = waitingLobbies) {
                        CloudUiState.Loading -> item { Text("Scanning lobbies...", color = TextSecondary) }
                        is CloudUiState.Error -> item { Text(w.message, color = CricketCrimson) }
                        is CloudUiState.Success -> {
                            if (w.data.isEmpty()) {
                                item {
                                    GlassCard { Text("No open rooms right now. Create one above!", color = TextSecondary) }
                                }
                            } else {
                                items(w.data) { lobby ->
                                    GlassCard(onClick = { viewModel.joinMultiplayerRoom(lobby.id, selectedTeam) }) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text("${lobby.hostName} • ${lobby.hostTeam}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                                Text("Code: ${lobby.id} • ${lobby.oversLimit} Overs", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                            }
                                            BroadcastPill(text = "JOIN", color = TurfEmerald)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val mine = (myMatches as? CloudUiState.Success)?.data ?: emptyList()
                    if (mine.isNotEmpty()) {
                        item {
                            Text("MY ONLINE MATCHES", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        }
                        items(mine) { m ->
                            GlassCard(onClick = { viewModel.observeMultiplayerRoom(m.id) }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("${m.id} • ${m.hostTeam} vs ${m.guestTeam ?: "Open"}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                        Text("${m.runs}/${m.wickets} • ${m.status}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    }
                                    BroadcastPill(text = m.status, color = BroadcastCyan)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
