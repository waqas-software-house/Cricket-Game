package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.FieldPreset
import com.example.engine.CricketPhysicsEngine
import com.example.engine.LiveMatchState
import com.example.ui.components.GlassCard
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CricketCrimson
import com.example.ui.theme.StadiumMidnight
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfEmerald
import com.example.viewmodel.ApexCricketViewModel
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Interactive top-down stadium oval editor allowing drag-and-drop placement of all 9 outfielders.
 * Positions sync straight to both the live 3D renderer and physics catch/intercept calculations.
 */
@Composable
fun CustomFieldPlacementDialog(
    state: LiveMatchState,
    viewModel: ApexCricketViewModel,
    onDismiss: () -> Unit
) {
    val activeFielders = state.customFielders ?: CricketPhysicsEngine.fieldersForPreset(state.fieldPreset)
    val boundaryR = state.venue.boundaryRadiusMeters.coerceAtLeast(62f)
    var selectedIdx by remember { mutableIntStateOf(0) }
    val clampedIdx = selectedIdx.coerceIn(0, (activeFielders.size - 1).coerceAtLeast(0))
    val activeNode = activeFielders.getOrNull(clampedIdx)
    val isCustomActive = state.customFielders != null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(StadiumMidnight.copy(alpha = 0.78f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isWide = maxWidth > maxHeight
            GlassCard(
                accentGlow = BroadcastCyan,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isWide) 680.dp else 440.dp)
            ) {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FieldDragOval(
                            fielders = activeFielders,
                            selectedIdx = clampedIdx,
                            boundaryR = boundaryR,
                            onSelect = { selectedIdx = it },
                            onDragFielder = { idx, wx, wz -> viewModel.moveCustomFielder(idx, wx, wz) },
                            modifier = Modifier
                                .weight(0.54f)
                                .aspectRatio(1f)
                                .testTag("custom_field_oval")
                        )
                        Column(
                            modifier = Modifier.weight(0.46f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CustomFieldControlsHeader(
                                activeFieldersCount = activeFielders.size,
                                selectedLabel = activeNode?.label ?: "Fielder",
                                selectedX = activeNode?.basePos?.x ?: 0f,
                                selectedZ = activeNode?.basePos?.z ?: 10f,
                                isCustomActive = isCustomActive
                            )
                            CustomFieldPresetRow(state = state, viewModel = viewModel)
                            CustomFieldActionButtons(
                                onReset = { viewModel.resetCustomField() },
                                onDone = onDismiss
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CustomFieldControlsHeader(
                            activeFieldersCount = activeFielders.size,
                            selectedLabel = activeNode?.label ?: "Fielder",
                            selectedX = activeNode?.basePos?.x ?: 0f,
                            selectedZ = activeNode?.basePos?.z ?: 10f,
                            isCustomActive = isCustomActive
                        )
                        FieldDragOval(
                            fielders = activeFielders,
                            selectedIdx = clampedIdx,
                            boundaryR = boundaryR,
                            onSelect = { selectedIdx = it },
                            onDragFielder = { idx, wx, wz -> viewModel.moveCustomFielder(idx, wx, wz) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 320.dp)
                                .aspectRatio(1f)
                                .testTag("custom_field_oval")
                        )
                        CustomFieldPresetRow(state = state, viewModel = viewModel)
                        CustomFieldActionButtons(
                            onReset = { viewModel.resetCustomField() },
                            onDone = onDismiss
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomFieldControlsHeader(
    activeFieldersCount: Int,
    selectedLabel: String,
    selectedX: Float,
    selectedZ: Float,
    isCustomActive: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CUSTOM FIELD",
                style = MaterialTheme.typography.titleLarge,
                color = ChampionshipGold,
                maxLines = 1
            )
            Text(
                text = if (isCustomActive) "MODIFIED" else "PRESET",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = if (isCustomActive) TurfEmerald else TextSecondary,
                maxLines = 1
            )
        }
        Text(
            text = "Drag any of the $activeFieldersCount fielders inside the rope. Selected: $selectedLabel (${selectedX.roundToInt()}m, ${(selectedZ - 10f).roundToInt()}m)",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CustomFieldPresetRow(
    state: LiveMatchState,
    viewModel: ApexCricketViewModel
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(FieldPreset.entries) { preset ->
            FilterChip(
                selected = state.customFielders == null && state.fieldPreset == preset,
                onClick = { viewModel.selectFieldPreset(preset) },
                label = { Text(preset.label, maxLines = 1, fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ChampionshipGold,
                    selectedLabelColor = StadiumMidnight
                )
            )
        }
    }
}

@Composable
private fun CustomFieldActionButtons(
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onReset,
            modifier = Modifier
                .weight(0.42f)
                .height(48.dp)
                .testTag("reset_custom_field_button")
        ) {
            Text("RESET", maxLines = 1)
        }
        Button(
            onClick = onDone,
            colors = ButtonDefaults.buttonColors(
                containerColor = TurfEmerald,
                contentColor = StadiumMidnight
            ),
            modifier = Modifier
                .weight(0.58f)
                .height(48.dp)
                .testTag("apply_custom_field_button")
        ) {
            Text("APPLY FIELD", maxLines = 1)
        }
    }
}

@Composable
private fun FieldDragOval(
    fielders: List<com.example.engine.FielderState>,
    selectedIdx: Int,
    boundaryR: Float,
    onSelect: (Int) -> Unit,
    onDragFielder: (Int, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val worldSpan = boundaryR * 2.12f
    var draggingIdx by remember { mutableIntStateOf(-1) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0A3219))
            .border(1.5.dp, BroadcastCyan.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .pointerInput(fielders, boundaryR) {
                detectTapGestures { tap ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val wx = ((tap.x / w) - 0.5f) * worldSpan
                    val wz = 10f - ((tap.y / h) - 0.5f) * worldSpan
                    val nearestIdx = fielders.indices.minByOrNull { idx ->
                        val f = fielders[idx].basePos
                        hypot(f.x - wx, f.z - wz)
                    } ?: return@detectTapGestures
                    val nearestDist = hypot(
                        fielders[nearestIdx].basePos.x - wx,
                        fielders[nearestIdx].basePos.z - wz
                    )
                    if (nearestDist <= 14f) {
                        onSelect(nearestIdx)
                    } else {
                        onDragFielder(selectedIdx, wx, wz)
                    }
                }
            }
            .pointerInput(fielders, boundaryR) {
                detectDragGestures(
                    onDragStart = { start ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val wx = ((start.x / w) - 0.5f) * worldSpan
                        val wz = 10f - ((start.y / h) - 0.5f) * worldSpan
                        val nearestIdx = fielders.indices.minByOrNull { idx ->
                            val f = fielders[idx].basePos
                            hypot(f.x - wx, f.z - wz)
                        } ?: -1
                        draggingIdx = nearestIdx
                        if (nearestIdx >= 0) onSelect(nearestIdx)
                    },
                    onDragEnd = { draggingIdx = -1 },
                    onDragCancel = { draggingIdx = -1 },
                    onDrag = { change, _ ->
                        change.consume()
                        val idx = draggingIdx
                        if (idx in fielders.indices) {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val wx = ((change.position.x / w) - 0.5f) * worldSpan
                            val wz = 10f - ((change.position.y / h) - 0.5f) * worldSpan
                            onDragFielder(idx, wx, wz)
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val pxPerMeter = size.width / worldSpan

            // Outfield turf oval & boundary rope
            val ropeRadiusPx = boundaryR * pxPerMeter
            drawCircle(color = Color(0xFF14532D), radius = ropeRadiusPx, center = Offset(cx, cy))
            drawCircle(
                color = BroadcastCyan,
                radius = ropeRadiusPx,
                center = Offset(cx, cy),
                style = Stroke(width = 3.dp.toPx())
            )
            // 30-yard restriction ring
            drawCircle(
                color = Color.White.copy(alpha = 0.65f),
                radius = 27.4f * pxPerMeter,
                center = Offset(cx, cy),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
            )
            // 22-yard pitch strip
            val pitchW = 4.2f * pxPerMeter
            val pitchH = 22.8f * pxPerMeter
            drawRoundRect(
                color = Color(0xFFD6BE8A),
                topLeft = Offset(cx - pitchW * 0.5f, cy - pitchH * 0.5f),
                size = Size(pitchW, pitchH),
                cornerRadius = CornerRadius(4f, 4f)
            )
            // Bowler (top) & Keeper/Batter (bottom) reference dots
            val bowlerY = cy - (19.4f - 10f) * pxPerMeter
            val keeperY = cy - (-2.25f - 10f) * pxPerMeter
            drawCircle(color = CricketCrimson, radius = 4.5.dp.toPx(), center = Offset(cx, bowlerY))
            drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = Offset(cx, keeperY))

            // 9 Draggable Outfielders
            fielders.forEachIndexed { idx, fielder ->
                val sx = cx + fielder.basePos.x * pxPerMeter
                val sy = cy - (fielder.basePos.z - 10f) * pxPerMeter
                val isSelected = idx == selectedIdx
                if (isSelected) {
                    drawCircle(
                        color = ChampionshipGold.copy(alpha = 0.35f),
                        radius = 15.dp.toPx(),
                        center = Offset(sx, sy)
                    )
                }
                drawCircle(
                    color = if (isSelected) ChampionshipGold else BroadcastCyan,
                    radius = if (isSelected) 9.5.dp.toPx() else 7.5.dp.toPx(),
                    center = Offset(sx, sy)
                )
                drawCircle(
                    color = StadiumMidnight,
                    radius = if (isSelected) 9.5.dp.toPx() else 7.5.dp.toPx(),
                    center = Offset(sx, sy),
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
        }
        Spacer(Modifier.size(1.dp))
    }
}
