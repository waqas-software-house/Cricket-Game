package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.view.ViewTreeObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DeliveryType
import com.example.data.model.FieldPreset
import com.example.data.model.MatchFormat
import com.example.data.model.PitchZone
import com.example.data.model.ShotType
import com.example.engine.LiveMatchState
import com.example.engine.MatchPhase
import com.example.ui.components.BroadcastPill
import com.example.ui.components.GlassCard
import com.example.ui.render3d.Cricket3DViewport
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CricketCrimson
import com.example.ui.theme.StadiumMidnight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfEmerald
import com.example.viewmodel.ApexCricketViewModel
import com.example.viewmodel.AppScreen
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameplayScreen(viewModel: ApexCricketViewModel) {
    val state = viewModel.matchState.collectAsStateWithLifecycle().value
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val weatherTick by viewModel.weatherTick.collectAsStateWithLifecycle()
    val drsBanner by viewModel.drsVerdictBanner.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val rootView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showScorecard by remember { mutableStateOf(false) }
    var isLandscapeLocked by remember { mutableStateOf(true) }
    var liveFps by remember { mutableStateOf(settings.targetFps) }
    var showOutcomeBanner by remember { mutableStateOf(false) }

    fun hideSystemBarsSticky() {
        val window = activity?.window ?: return
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    // Auto-fade OUT, FOUR, SIX and run banners after 2 seconds
    LaunchedEffect(state?.outcomeBanner, state?.legalBallsBowled, state?.totalExtras, state?.phase) {
        val banner = state?.outcomeBanner
        if (!banner.isNullOrBlank() && state.phase == MatchPhase.PRE_DELIVERY) {
            showOutcomeBanner = true
            delay(2000L)
            showOutcomeBanner = false
        } else {
            showOutcomeBanner = false
        }
    }

    // Re-hide system bars on entry, rotation, resume, window focus regain, and dialog dismissal
    DisposableEffect(activity, rootView, lifecycleOwner, isLandscapeLocked) {
        hideSystemBarsSticky()
        rootView.post { hideSystemBarsSticky() }
        activity?.requestedOrientation = if (isLandscapeLocked) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hideSystemBarsSticky()
                rootView.post { hideSystemBarsSticky() }
            }
        }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                hideSystemBarsSticky()
                rootView.post { hideSystemBarsSticky() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        rootView.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            if (rootView.viewTreeObserver.isAlive) {
                rootView.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
            }
            val window = activity?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Ensure bars re-hide right after scorecard modal closes
    LaunchedEffect(showScorecard) {
        if (!showScorecard) {
            hideSystemBarsSticky()
            rootView.post { hideSystemBarsSticky() }
        }
    }

    fun toggleOrientation() {
        isLandscapeLocked = !isLandscapeLocked
    }

    BackHandler {
        viewModel.saveCurrentMatch()
        viewModel.navigateTo(AppScreen.DASHBOARD)
    }

    if (state == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Button(onClick = { viewModel.navigateTo(AppScreen.DASHBOARD) }) {
                Text("Return to Dashboard")
            }
        }
        return
    }

    val safeHudInsets = WindowInsets.safeDrawing
        .union(WindowInsets.displayCutout)
        .union(WindowInsets.navigationBars)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight

        // Genuine Real-Time OpenGL ES 2.0 3D Stadium & Cricket Engine
        Cricket3DViewport(
            matchState = state,
            quality = settings.graphicsQuality,
            targetFps = settings.targetFps,
            weatherTick = weatherTick,
            onFpsMeasured = { liveFps = it },
            modifier = Modifier.fillMaxSize()
        )

        // Foreground Broadcast HUD strictly respecting safe areas so Play Ball & FPS are never obscured
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(safeHudInsets)
                .padding(horizontal = if (isLandscape) 10.dp else 8.dp, vertical = if (isLandscape) 4.dp else 6.dp)
        ) {
            // TOP HUD: Single Slim Merged Score + Commentary + Camera/FPS + Utility Icons Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TopBroadcastHud(
                    state = state,
                    isLandscape = isLandscape,
                    liveFps = liveFps,
                    commentaryEnabled = settings.commentaryEnabled,
                    onToggleOrientation = { toggleOrientation() },
                    onSwitchCamera = { viewModel.cycleCameraAngle() },
                    onOpenScorecard = { showScorecard = true },
                    onSaveMatch = { viewModel.saveCurrentMatch() },
                    onExitMatch = {
                        viewModel.saveCurrentMatch()
                        viewModel.navigateTo(AppScreen.DASHBOARD)
                    }
                )

                // Outcome banner anchored near the TOP (never over players), auto-fades after 2 seconds
                AnimatedVisibility(
                    visible = showOutcomeBanner && !state.outcomeBanner.isNullOrBlank(),
                    enter = fadeIn(tween(180)) + slideInVertically { -it / 2 } + scaleIn(initialScale = 0.92f),
                    exit = fadeOut(tween(380))
                ) {
                    val text = state.outcomeBanner ?: ""
                    val bannerColor = when {
                        text.contains("OUT", ignoreCase = true) || text.contains("WICKET", ignoreCase = true) -> CricketCrimson
                        text.contains("SIX", ignoreCase = true) -> ChampionshipGold
                        text.contains("FOUR", ignoreCase = true) -> TurfEmerald
                        else -> BroadcastCyan
                    }
                    BroadcastPill(text = text, color = bannerColor)
                }
            }

            // BOTTOM INTERACTIVE CONTROLS PER MATCH PHASE (anchored to bottom edges/corners)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                when (state.phase) {
                    MatchPhase.TOSS -> TossOverlay(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.widthIn(max = 520.dp).align(Alignment.BottomCenter)
                    )
                    MatchPhase.PRE_DELIVERY,
                    MatchPhase.BOWLER_RUN_UP,
                    MatchPhase.BALL_IN_FLIGHT,
                    MatchPhase.TIMING_WINDOW,
                    MatchPhase.BALL_PLAYOUT -> {
                        if (state.userBattingNow) {
                            BattingControlsPanel(
                                state = state,
                                isLandscape = isLandscape,
                                viewModel = viewModel
                            )
                        } else {
                            BowlingControlsPanel(
                                state = state,
                                isLandscape = isLandscape,
                                viewModel = viewModel
                            )
                        }
                    }
                    MatchPhase.DRS_APPEAL_PROMPT -> DrsPromptOverlay(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.widthIn(max = 520.dp).align(Alignment.BottomCenter)
                    )
                    MatchPhase.DRS_REVIEW -> DrsReviewOverlay(
                        state = state,
                        verdict = drsBanner ?: "",
                        viewModel = viewModel,
                        modifier = Modifier.widthIn(max = 540.dp).align(Alignment.BottomCenter)
                    )
                    MatchPhase.REPLAY_PLAYBACK -> ReplayControlsOverlay(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.widthIn(max = 520.dp).align(Alignment.BottomCenter)
                    )
                    MatchPhase.INNINGS_BREAK -> InningsBreakOverlay(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.widthIn(max = 520.dp).align(Alignment.BottomCenter)
                    )
                    MatchPhase.MATCH_OVER -> MatchOverOverlay(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.widthIn(max = 520.dp).align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    if (showScorecard) {
        ModalBottomSheet(
            onDismissRequest = {
                showScorecard = false
                hideSystemBarsSticky()
            },
            containerColor = StadiumMidnight
        ) {
            ScorecardSheetContent(
                state = state,
                onReplayHighlight = {
                    showScorecard = false
                    hideSystemBarsSticky()
                    viewModel.startInstantReplay(0.5f)
                }
            )
        }
    }
}

@Composable
private fun TopBroadcastHud(
    state: LiveMatchState,
    isLandscape: Boolean,
    liveFps: Int,
    commentaryEnabled: Boolean,
    onToggleOrientation: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenScorecard: () -> Unit,
    onSaveMatch: () -> Unit,
    onExitMatch: () -> Unit
) {
    val fpsColor = when {
        liveFps >= 50 -> TurfEmerald
        liveFps >= 35 -> ChampionshipGold
        else -> CricketCrimson
    }
    val targetStr = if (state.targetScore > 0) {
        "TGT ${state.targetScore}"
    } else {
        "CRR ${"%.1f".format(state.currentRunRate)}"
    }
    val striker = state.striker
    val bowler = state.currentBowler

    GlassCard(
        contentPadding = PaddingValues(horizontal = if (isLandscape) 6.dp else 8.dp, vertical = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isLandscape) {
            // Single ultra-slim merged bar: Back + Score + Batter/Bowler/Commentary + Dots + Cam/FPS + Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onExitMatch,
                    modifier = Modifier.testTag("exit_match_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Save and Exit",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "${state.battingTeam.shortCode} ${state.currentRuns}/${state.currentWickets}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = TurfEmerald,
                    maxLines = 1,
                    modifier = Modifier.testTag("scoreboard_text")
                )
                Text(
                    text = "(${state.oversString}/${state.oversLimit})",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1
                )
                if (state.isFreeHit) {
                    BroadcastPill(text = "FH", color = ChampionshipGold)
                }
                Text(
                    text = "•",
                    color = TextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
                val infoLine = if (commentaryEnabled) {
                    "${striker?.runs ?: 0}(${striker?.balls ?: 0}) • $targetStr • ${state.commentary}"
                } else {
                    "${striker?.player?.name ?: "Batter"}* ${striker?.runs ?: 0}(${striker?.balls ?: 0}) • ${bowler?.player?.name ?: "Bowler"} ${bowler?.wickets ?: 0}-${bowler?.runsConceded ?: 0} • $targetStr • DRS ${state.userDrsRemaining}"
                }
                Text(
                    text = infoLine,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (state.recentBalls.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        state.recentBalls.takeLast(4).forEach { BallDotBadge(it) }
                    }
                }
                Text(
                    text = "${state.cameraAngle.label.take(7)} $liveFps",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = fpsColor,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp, end = 2.dp)
                )
                IconButton(
                    onClick = onToggleOrientation,
                    modifier = Modifier.testTag("orientation_toggle_button")
                ) {
                    Icon(
                        Icons.Filled.ScreenRotation,
                        contentDescription = "Toggle Landscape Fullscreen",
                        tint = ChampionshipGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onSwitchCamera,
                    modifier = Modifier.testTag("camera_toggle_button")
                ) {
                    Icon(
                        Icons.Filled.Cameraswitch,
                        contentDescription = "Switch Camera Angle",
                        tint = BroadcastCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onOpenScorecard,
                    modifier = Modifier.testTag("scorecard_button")
                ) {
                    Icon(
                        Icons.Filled.FormatListNumbered,
                        contentDescription = "Full Scorecard",
                        tint = ChampionshipGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onSaveMatch,
                    modifier = Modifier.testTag("save_match_button")
                ) {
                    Icon(
                        Icons.Filled.Save,
                        contentDescription = "Save Match",
                        tint = TurfEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            // Compact merged portrait bar (score + actions on row 1, commentary + over dots + FPS on row 2)
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onExitMatch,
                        modifier = Modifier.testTag("exit_match_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Save and Exit",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "${state.battingTeam.shortCode} ${state.currentRuns}/${state.currentWickets}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = TurfEmerald,
                        maxLines = 1,
                        modifier = Modifier.testTag("scoreboard_text")
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "(${state.oversString}/${state.oversLimit})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onToggleOrientation,
                        modifier = Modifier.testTag("orientation_toggle_button")
                    ) {
                        Icon(Icons.Filled.ScreenRotation, contentDescription = "Toggle Landscape Fullscreen", tint = ChampionshipGold, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onSwitchCamera,
                        modifier = Modifier.testTag("camera_toggle_button")
                    ) {
                        Icon(Icons.Filled.Cameraswitch, contentDescription = "Switch Camera Angle", tint = BroadcastCyan, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onOpenScorecard,
                        modifier = Modifier.testTag("scorecard_button")
                    ) {
                        Icon(Icons.Filled.FormatListNumbered, contentDescription = "Full Scorecard", tint = ChampionshipGold, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onSaveMatch,
                        modifier = Modifier.testTag("save_match_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save Match", tint = TurfEmerald, modifier = Modifier.size(18.dp))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (commentaryEnabled) state.commentary else "$targetStr • DRS ${state.userDrsRemaining}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.recentBalls.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            state.recentBalls.takeLast(4).forEach { BallDotBadge(it) }
                        }
                    }
                    Text(
                        text = "$liveFps FPS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = fpsColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BallDotBadge(tag: String) {
    val col = when (tag) {
        "W" -> CricketCrimson
        "6" -> ChampionshipGold
        "4" -> TurfEmerald
        "Wd", "Nb" -> BroadcastCyan
        else -> Color.White.copy(alpha = 0.25f)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(col.copy(alpha = 0.35f))
            .border(1.dp, col, CircleShape)
    ) {
        Text(
            text = tag,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun TossOverlay(
    state: LiveMatchState,
    viewModel: ApexCricketViewModel,
    modifier: Modifier = Modifier
) {
    GlassCard(accentGlow = ChampionshipGold, modifier = modifier.fillMaxWidth()) {
        Text(
            text = "MATCH TOSS • ${state.venue.name}",
            style = MaterialTheme.typography.titleLarge,
            color = ChampionshipGold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(state.commentary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 2)
        Spacer(Modifier.height(10.dp))
        if (!state.commentary.contains("won the toss")) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { viewModel.callToss(true) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("toss_heads_button")
                ) { Text("CALL HEADS", maxLines = 1) }
                Button(
                    onClick = { viewModel.callToss(false) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("toss_tails_button")
                ) { Text("CALL TAILS", maxLines = 1) }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { viewModel.chooseTossOption(true) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("choose_bat_button")
                ) { Text("BAT FIRST", maxLines = 1) }
                OutlinedButton(
                    onClick = { viewModel.chooseTossOption(false) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("choose_bowl_button")
                ) { Text("BOWL FIRST", maxLines = 1) }
            }
        }
    }
}

@Composable
private fun CompactShotGrid(
    selectedShot: ShotType,
    onSelect: (ShotType) -> Unit,
    modifier: Modifier = Modifier
) {
    val row1 = listOf(ShotType.DEFEND, ShotType.GROUND_DRIVE, ShotType.CUT, ShotType.PULL_HOOK)
    val row2 = listOf(ShotType.LOFTED_HIT, ShotType.SWEEP_SLOG, ShotType.LEAVE)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row1.forEach { shot ->
                CompactShotTile(
                    shot = shot,
                    selected = selectedShot == shot,
                    onClick = { onSelect(shot) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row2.forEach { shot ->
                CompactShotTile(
                    shot = shot,
                    selected = selectedShot == shot,
                    onClick = { onSelect(shot) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CompactShotTile(
    shot: ShotType,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) TurfEmerald else Color.White.copy(alpha = 0.12f)
    val fg = if (selected) StadiumMidnight else Color.White
    val borderCol = if (selected) TurfEmerald else Color.White.copy(alpha = 0.24f)
    // Reserve strict >= 48.dp touch target while keeping the visual pill compact over the grass
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("shot_chip_${shot.name.lowercase()}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .border(1.dp, borderCol, RoundedCornerShape(10.dp))
                .padding(horizontal = 4.dp)
        ) {
            Text(
                text = shot.label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BattingControlsPanel(
    state: LiveMatchState,
    isLandscape: Boolean,
    viewModel: ApexCricketViewModel
) {
    // Hide shot panel, wheel, Replay, and Sim Over immediately once the run-up starts
    val showShotPicker = state.phase == MatchPhase.PRE_DELIVERY
    if (isLandscape) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Compact bottom-left corner shot cluster (never spans across the pitch/batter)
            androidx.compose.animation.AnimatedVisibility(
                visible = showShotPicker,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.BottomStart)
            ) {
                GlassCard(
                    accentGlow = TurfEmerald,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.width(282.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ShotDirectionWheel(
                            angleDeg = state.selectedShotAngleDeg,
                            onAngleChanged = { viewModel.selectShotAngle(it) },
                            modifier = Modifier.size(66.dp).testTag("shot_direction_wheel")
                        )
                        CompactShotGrid(
                            selectedShot = state.selectedShotType,
                            onSelect = { viewModel.selectShotType(it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Compact bottom-right corner action cluster
            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                if (state.phase == MatchPhase.BOWLER_RUN_UP) {
                    GlassCard(
                        accentGlow = ChampionshipGold,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.widthIn(max = 210.dp).testTag("swing_wait_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = state.selectedShotType.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1
                            )
                            BroadcastPill(text = "WATCH", color = ChampionshipGold)
                        }
                    }
                } else {
                    GlassCard(
                        accentGlow = TurfEmerald,
                        contentPadding = PaddingValues(6.dp),
                        modifier = Modifier.width(204.dp)
                    ) {
                        BattingActionDeck(state = state, viewModel = viewModel)
                    }
                }
            }
        }
    } else {
        if (state.phase == MatchPhase.BOWLER_RUN_UP) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomEnd) {
                GlassCard(
                    accentGlow = ChampionshipGold,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("swing_wait_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = state.selectedShotType.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1
                        )
                        BroadcastPill(text = "WATCH", color = ChampionshipGold)
                    }
                }
            }
        } else {
            GlassCard(
                accentGlow = TurfEmerald,
                contentPadding = PaddingValues(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AnimatedVisibility(visible = showShotPicker) {
                        CompactShotGrid(
                            selectedShot = state.selectedShotType,
                            onSelect = { viewModel.selectShotType(it) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (showShotPicker) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShotDirectionWheel(
                                angleDeg = state.selectedShotAngleDeg,
                                onAngleChanged = { viewModel.selectShotAngle(it) },
                                modifier = Modifier.size(68.dp).testTag("shot_direction_wheel")
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                BattingActionDeck(state = state, viewModel = viewModel)
                            }
                        }
                    } else {
                        BattingActionDeck(state = state, viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun BattingActionDeck(state: LiveMatchState, viewModel: ApexCricketViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            state.phase == MatchPhase.PRE_DELIVERY -> {
                Button(
                    onClick = { viewModel.startDelivery() },
                    colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("face_delivery_button")
                ) {
                    Icon(Icons.Filled.SportsCricket, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PLAY BALL", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    if (state.activeSimulation != null) {
                        OutlinedButton(
                            onClick = { viewModel.startInstantReplay(0.5f) },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("instant_replay_button")
                        ) {
                            Icon(Icons.Filled.Replay, contentDescription = "Replay", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Replay", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedButton(
                        onClick = { viewModel.simulateOvers(1) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("sim_over_button")
                    ) {
                        Icon(Icons.Filled.FastForward, contentDescription = "Sim Over", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Sim Ov", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (state.format == MatchFormat.TEST) {
                    OutlinedButton(
                        onClick = { viewModel.declareTestInnings() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("Declare Innings", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
            }
            state.phase == MatchPhase.BALL_PLAYOUT -> {
                if (state.canCallRunNow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.isRunningActive) {
                                "RUNNING (${state.completedRunsThisBall} banked)"
                            } else {
                                "COMPLETED: ${state.completedRunsThisBall} • THROW INCOMING"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isRunningActive) TurfEmerald else ChampionshipGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { viewModel.callRunBetweenWickets() },
                            colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("call_run_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (state.isRunningActive) "+1 MORE" else "RUN!", maxLines = 1)
                        }
                        if (state.isRunningActive) {
                            OutlinedButton(
                                onClick = { viewModel.cancelRunBetweenWickets() },
                                modifier = Modifier.weight(1f).height(50.dp).testTag("hold_run_button")
                            ) {
                                Icon(Icons.Filled.PanTool, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("HOLD", maxLines = 1)
                            }
                        }
                    }
                } else {
                    Text(
                        text = if (state.isRunOutOnLivePlay) "DIRECT HIT! RUN OUT!" else "BALL IN PLAY...",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.isRunOutOnLivePlay) CricketCrimson else ChampionshipGold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            state.phase == MatchPhase.BOWLER_RUN_UP -> {
                ShotTimingMeterBar(
                    progress = 0f,
                    inSweetSpot = false,
                    modifier = Modifier.fillMaxWidth().height(16.dp)
                )
                Button(
                    onClick = {},
                    enabled = false,
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = StadiumMidnight.copy(alpha = 0.72f),
                        disabledContentColor = TextSecondary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("swing_wait_button")
                ) {
                    Text(
                        text = "WATCH BOWLER...",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            else -> {
                val inSweetSpot = state.timingProgress in 0.66f..0.94f
                val isLate = state.timingProgress > 0.94f
                ShotTimingMeterBar(
                    progress = state.timingProgress,
                    inSweetSpot = inSweetSpot,
                    modifier = Modifier.fillMaxWidth().height(16.dp)
                )
                Button(
                    onClick = { viewModel.onUserSwingPressed() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when {
                            inSweetSpot -> TurfEmerald
                            isLate -> CricketCrimson
                            else -> ChampionshipGold
                        },
                        contentColor = StadiumMidnight
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("swing_bat_button")
                ) {
                    Text(
                        text = when {
                            inSweetSpot -> "PERFECT! SWING!"
                            isLate -> "LATE! SWING!"
                            else -> "SWING NOW!"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ShotTimingMeterBar(
    progress: Float,
    inSweetSpot: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.clip(RoundedCornerShape(50))) {
        drawRect(color = Color.White.copy(alpha = 0.16f), size = size)
        // Highlighted Sweet-Spot band (66% - 94%) + Peak 80% tick + Late crimson tail (94% - 100%)
        val sweetStart = size.width * 0.66f
        val sweetWidth = size.width * 0.28f
        drawRect(
            color = TurfEmerald.copy(alpha = 0.44f),
            topLeft = Offset(sweetStart, 0f),
            size = Size(sweetWidth, size.height)
        )
        drawRect(
            color = CricketCrimson.copy(alpha = 0.36f),
            topLeft = Offset(size.width * 0.94f, 0f),
            size = Size(size.width * 0.06f, size.height)
        )
        drawLine(
            color = Color.White.copy(alpha = 0.7f),
            start = Offset(size.width * 0.80f, 0f),
            end = Offset(size.width * 0.80f, size.height),
            strokeWidth = 2.5f
        )
        // Live timing needle
        val markerX = (progress.coerceIn(0f, 1f) * size.width).coerceIn(4f, size.width - 4f)
        drawRect(
            color = when {
                inSweetSpot -> TurfEmerald
                progress > 0.94f -> CricketCrimson
                else -> ChampionshipGold
            },
            topLeft = Offset(0f, size.height * 0.25f),
            size = Size(markerX, size.height * 0.5f)
        )
        drawCircle(
            color = Color.White,
            radius = size.height * 0.48f,
            center = Offset(markerX, size.height * 0.5f)
        )
    }
}

@Composable
private fun ShotDirectionWheel(
    angleDeg: Float,
    onAngleChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val deg = (atan2(offset.x - cx, cy - offset.y) * 180.0 / PI).toFloat()
                    onAngleChanged(deg)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val deg = (atan2(change.position.x - cx, cy - change.position.y) * 180.0 / PI).toFloat()
                    onAngleChanged(deg)
                }
            }
    ) {
        val r = size.minDimension * 0.45f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color(0x3300E676), radius = r, center = center)
        drawCircle(TurfEmerald, radius = r, center = center, style = Stroke(2.5f))
        // Subtle pitch strip & 30-yard reference crosshair
        drawCircle(Color.White.copy(alpha = 0.25f), radius = r * 0.48f, center = center, style = Stroke(1.5f))
        drawLine(Color(0x88E2CE9A), Offset(center.x, center.y - r * 0.35f), Offset(center.x, center.y + r * 0.35f), strokeWidth = 5f)
        drawLine(Color.White.copy(alpha = 0.25f), Offset(center.x - r, center.y), Offset(center.x + r, center.y), strokeWidth = 1.5f)
        val rad = (angleDeg * PI / 180.0).toFloat()
        val tip = Offset(center.x + r * sin(rad), center.y - r * cos(rad))
        drawLine(ChampionshipGold, center, tip, strokeWidth = 4f)
        drawCircle(ChampionshipGold, radius = 6f, center = tip)
    }
}

@Composable
private fun BowlingControlsPanel(
    state: LiveMatchState,
    isLandscape: Boolean,
    viewModel: ApexCricketViewModel
) {
    var showCustomFieldDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    if (showCustomFieldDialog) {
        CustomFieldPlacementDialog(
            state = state,
            viewModel = viewModel,
            onDismiss = {
                showCustomFieldDialog = false
                val window = activity?.window
                if (window != null) {
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                }
            }
        )
    }

    if (state.phase != MatchPhase.PRE_DELIVERY) {
        // Collapse bowling setup pad into a sleek corner telemetry pill so the 3D action stays clear
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomEnd) {
            GlassCard(
                accentGlow = BroadcastCyan,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${state.selectedDeliveryType.label} • ${state.selectedPitchZone.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    BroadcastPill(text = "IN PLAY", color = BroadcastCyan)
                }
            }
        }
        return
    }

    if (isLandscape) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Flexible left panel gives delivery & field chips full room with compact height over the pitch
            GlassCard(
                accentGlow = BroadcastCyan,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PitchAimPad(
                            pitchX = state.selectedPitchX,
                            zone = state.selectedPitchZone,
                            onSelect = { x, z -> viewModel.selectPitchTarget(x, z) },
                            modifier = Modifier.size(width = 68.dp, height = 80.dp).testTag("pitch_aim_pad")
                        )
                        Text(
                            text = state.selectedPitchZone.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = BroadcastCyan,
                            maxLines = 1
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "BALL",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                                color = BroadcastCyan,
                                maxLines = 1,
                                modifier = Modifier.width(38.dp)
                            )
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(end = 8.dp)
                            ) {
                                items(DeliveryType.entries) { del ->
                                    FilterChip(
                                        selected = state.selectedDeliveryType == del,
                                        onClick = { viewModel.selectDeliveryType(del) },
                                        label = {
                                            Text(
                                                text = del.label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BroadcastCyan,
                                            selectedLabelColor = StadiumMidnight
                                        )
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "FIELD",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                                color = if (state.customFielders != null) TurfEmerald else TextSecondary,
                                maxLines = 1,
                                modifier = Modifier.width(38.dp)
                            )
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(end = 8.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = state.customFielders != null,
                                        onClick = { showCustomFieldDialog = true },
                                        label = {
                                            Text(
                                                text = "Custom",
                                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TurfEmerald,
                                            selectedLabelColor = StadiumMidnight
                                        ),
                                        modifier = Modifier.testTag("custom_field_button")
                                    )
                                }
                                items(FieldPreset.entries) { preset ->
                                    FilterChip(
                                        selected = state.customFielders == null && state.fieldPreset == preset,
                                        onClick = { viewModel.selectFieldPreset(preset) },
                                        label = {
                                            Text(
                                                text = preset.label,
                                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ChampionshipGold,
                                            selectedLabelColor = StadiumMidnight
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            GlassCard(
                accentGlow = BroadcastCyan,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier.width(236.dp)
            ) {
                BowlingMeterAndButton(state = state, viewModel = viewModel)
            }
        }
    } else {
        GlassCard(
            accentGlow = BroadcastCyan,
            contentPadding = PaddingValues(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PitchAimPad(
                            pitchX = state.selectedPitchX,
                            zone = state.selectedPitchZone,
                            onSelect = { x, z -> viewModel.selectPitchTarget(x, z) },
                            modifier = Modifier.size(width = 72.dp, height = 88.dp).testTag("pitch_aim_pad")
                        )
                        Text(
                            text = state.selectedPitchZone.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = BroadcastCyan,
                            maxLines = 1
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "DELIVERY",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
                            color = BroadcastCyan,
                            maxLines = 1
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(end = 6.dp)
                        ) {
                            items(DeliveryType.entries) { del ->
                                FilterChip(
                                    selected = state.selectedDeliveryType == del,
                                    onClick = { viewModel.selectDeliveryType(del) },
                                    label = {
                                        Text(
                                            text = del.label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BroadcastCyan,
                                        selectedLabelColor = StadiumMidnight
                                    )
                                )
                            }
                        }
                        Text(
                            text = if (state.customFielders != null) "FIELD • CUSTOM" else "FIELD",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                            color = if (state.customFielders != null) TurfEmerald else TextSecondary,
                            maxLines = 1
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(end = 6.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = state.customFielders != null,
                                    onClick = { showCustomFieldDialog = true },
                                    label = {
                                        Text(
                                            text = "Custom",
                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TurfEmerald,
                                        selectedLabelColor = StadiumMidnight
                                    ),
                                    modifier = Modifier.testTag("custom_field_button")
                                )
                            }
                            items(FieldPreset.entries) { preset ->
                                FilterChip(
                                    selected = state.customFielders == null && state.fieldPreset == preset,
                                    onClick = { viewModel.selectFieldPreset(preset) },
                                    label = {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ChampionshipGold,
                                        selectedLabelColor = StadiumMidnight
                                    )
                                )
                            }
                        }
                    }
                }
                BowlingMeterAndButton(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun PitchAimPad(
    pitchX: Float,
    zone: PitchZone,
    onSelect: (Float, PitchZone) -> Unit,
    modifier: Modifier = Modifier
) {
    fun mapPointToTarget(x: Float, y: Float, w: Float, h: Float) {
        val normX = ((x / w).coerceIn(0f, 1f) - 0.5f) * 0.90f
        val normY = (y / h).coerceIn(0f, 1f)
        val pickedZone = when {
            normY < 0.25f -> PitchZone.SHORT
            normY < 0.55f -> PitchZone.GOOD_LENGTH
            normY < 0.80f -> PitchZone.FULL
            else -> PitchZone.YORKER
        }
        onSelect(normX, pickedZone)
    }

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    mapPointToTarget(offset.x, offset.y, size.width.toFloat(), size.height.toFloat())
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    mapPointToTarget(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat())
                }
            }
    ) {
        drawRoundRect(
            color = Color(0xFF473726),
            cornerRadius = CornerRadius(12f, 12f),
            size = size
        )
        drawRoundRect(
            color = BroadcastCyan.copy(alpha = 0.7f),
            cornerRadius = CornerRadius(12f, 12f),
            style = Stroke(2f),
            size = size
        )
        // Crease & Stump guide lines
        drawLine(Color.White.copy(alpha = 0.7f), Offset(6f, size.height * 0.88f), Offset(size.width - 6f, size.height * 0.88f), 2f)
        // Target marker
        val cx = ((pitchX / 0.90f) + 0.5f).coerceIn(0.1f, 0.9f) * size.width
        val cy = when (zone) {
            PitchZone.SHORT -> size.height * 0.16f
            PitchZone.GOOD_LENGTH -> size.height * 0.40f
            PitchZone.FULL -> size.height * 0.66f
            PitchZone.YORKER -> size.height * 0.86f
        }
        drawCircle(TurfEmerald.copy(alpha = 0.4f), radius = 14f, center = Offset(cx, cy))
        drawCircle(ChampionshipGold, radius = 6f, center = Offset(cx, cy))
    }
}

@Composable
private fun BowlingMeterAndButton(state: LiveMatchState, viewModel: ApexCricketViewModel) {
    val inRedNoBallZone = state.speedMeterProgress >= 0.90f
    val meterColor = when {
        inRedNoBallZone -> CricketCrimson
        state.speedMeterProgress >= 0.72f -> TurfEmerald
        else -> ChampionshipGold
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (inRedNoBallZone) "PACE (OVERSTEP!)" else "PACE (${state.selectedPitchZone.label})",
                style = MaterialTheme.typography.labelSmall,
                color = if (inRedNoBallZone) CricketCrimson else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { state.speedMeterProgress },
                color = meterColor,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
            )
        }
        Button(
            onClick = { viewModel.startDelivery() },
            enabled = state.phase == MatchPhase.PRE_DELIVERY,
            colors = ButtonDefaults.buttonColors(containerColor = BroadcastCyan, contentColor = StadiumMidnight),
            modifier = Modifier.height(48.dp).testTag("bowl_delivery_button")
        ) {
            Text(
                text = if (state.phase == MatchPhase.PRE_DELIVERY) "BOWL!" else "IN PLAY",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DrsPromptOverlay(state: LiveMatchState, viewModel: ApexCricketViewModel, modifier: Modifier = Modifier) {
    GlassCard(accentGlow = ChampionshipGold, modifier = modifier.fillMaxWidth()) {
        Text("UMPIRE DECISION REVIEW (DRS)", style = MaterialTheme.typography.titleLarge, color = ChampionshipGold, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "On-field call: ${if (state.activeSimulation?.onFieldOutDecision == true) "OUT" else "NOT OUT"} • Reviews left: ${state.userDrsRemaining}",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { viewModel.triggerDrsReview() },
                colors = ButtonDefaults.buttonColors(containerColor = ChampionshipGold, contentColor = StadiumMidnight),
                modifier = Modifier.weight(1f).height(48.dp).testTag("trigger_drs_button")
            ) {
                Icon(Icons.Filled.Visibility, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("TAKE DRS", maxLines = 1)
            }
            OutlinedButton(
                onClick = { viewModel.acceptOnFieldDecision() },
                modifier = Modifier.weight(1f).height(48.dp).testTag("accept_decision_button")
            ) {
                Text("ACCEPT CALL", maxLines = 1)
            }
        }
    }
}

@Composable
private fun DrsReviewOverlay(
    state: LiveMatchState,
    verdict: String,
    viewModel: ApexCricketViewModel,
    modifier: Modifier = Modifier
) {
    val drs = state.activeSimulation?.drsData
    GlassCard(accentGlow = BroadcastCyan, modifier = modifier.fillMaxWidth()) {
        Text("HAWK-EYE & ULTRA-EDGE", style = MaterialTheme.typography.titleLarge, color = BroadcastCyan, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        if (drs != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DrsBox("PITCHING", drs.pitchingZone, Modifier.weight(1f))
                DrsBox("IMPACT", drs.impactZone, Modifier.weight(1f))
                DrsBox("WICKETS", drs.wicketsVerdict, Modifier.weight(1f), highlight = drs.isOut)
            }
            Spacer(Modifier.height(6.dp))
            Text("ULTRA-EDGE AUDIO", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            LinearProgressIndicator(
                progress = { drs.ultraEdgeSpike },
                color = if (drs.ultraEdgeSpike > 0.5f) CricketCrimson else TurfEmerald,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50))
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(verdict, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { viewModel.completeDrsReview() },
            colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("complete_drs_button")
        ) {
            Text("CONTINUE MATCH", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun DrsBox(title: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val col = if (highlight) CricketCrimson else TurfEmerald
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(col.copy(alpha = 0.16f))
            .border(1.dp, col, RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
        Text(value, style = MaterialTheme.typography.labelMedium, color = col, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ReplayControlsOverlay(state: LiveMatchState, viewModel: ApexCricketViewModel, modifier: Modifier = Modifier) {
    val angleLabel = when (state.replayCameraIndex % 3) {
        0 -> "SIDE ACTION"
        1 -> "CHASE CAM"
        else -> "SPIDERCAM"
    }
    val replayHeader = if (state.isAutoReplay) {
        val kind = when {
            state.activeSimulation?.isSix == true -> "SIX"
            state.activeSimulation?.isFour == true -> "FOUR"
            else -> "WICKET"
        }
        "HIGHLIGHT • $kind ($angleLabel)"
    } else {
        "REPLAY • $angleLabel (${state.replaySpeedMultiplier}x)"
    }
    GlassCard(accentGlow = ChampionshipGold, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = replayHeader,
                style = MaterialTheme.typography.titleMedium,
                color = ChampionshipGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.25f, 0.5f, 1.0f).forEach { spd ->
                    FilterChip(
                        selected = state.replaySpeedMultiplier == spd,
                        onClick = { viewModel.setReplaySpeed(spd) },
                        label = { Text("${spd}x", maxLines = 1) }
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { viewModel.cycleReplayCamera() },
                modifier = Modifier.weight(0.45f).height(48.dp).testTag("cycle_replay_angle_button")
            ) {
                Text("ANGLE", maxLines = 1)
            }
            Button(
                onClick = { viewModel.exitReplay() },
                colors = ButtonDefaults.buttonColors(containerColor = ChampionshipGold, contentColor = StadiumMidnight),
                modifier = Modifier.weight(0.55f).height(48.dp).testTag("exit_replay_button")
            ) {
                Text(if (state.isAutoReplay) "SKIP REPLAY" else "RETURN LIVE", maxLines = 1)
            }
        }
    }
}

@Composable
private fun InningsBreakOverlay(state: LiveMatchState, viewModel: ApexCricketViewModel, modifier: Modifier = Modifier) {
    GlassCard(accentGlow = TurfEmerald, modifier = modifier.fillMaxWidth()) {
        Text("INNINGS BREAK", style = MaterialTheme.typography.headlineMedium, color = TurfEmerald, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(state.commentary, style = MaterialTheme.typography.bodyLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { viewModel.proceedToNextInnings() },
            colors = ButtonDefaults.buttonColors(containerColor = TurfEmerald, contentColor = StadiumMidnight),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("next_innings_button")
        ) {
            Text("START INNINGS ${state.inningsNumber + 1}", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun MatchOverOverlay(state: LiveMatchState, viewModel: ApexCricketViewModel, modifier: Modifier = Modifier) {
    GlassCard(accentGlow = ChampionshipGold, modifier = modifier.fillMaxWidth()) {
        Text("MATCH COMPLETE", style = MaterialTheme.typography.labelLarge, color = ChampionshipGold, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(state.resultHeadline, style = MaterialTheme.typography.headlineMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Player of the Match: ${state.playerOfTheMatchSummary}",
            style = MaterialTheme.typography.titleSmall,
            color = BroadcastCyan,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Your Runs: ${state.userMatchRuns} • Wickets: ${state.userMatchWickets} • Boundaries: ${state.userFours}x4, ${state.userSixes}x6",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 2
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { viewModel.startQuickMatch() },
                modifier = Modifier.weight(1f).height(48.dp)
            ) { Text("REMATCH", maxLines = 1) }
            OutlinedButton(
                onClick = { viewModel.navigateTo(AppScreen.DASHBOARD) },
                modifier = Modifier.weight(1f).height(48.dp).testTag("finish_to_dashboard_button")
            ) { Text("DASHBOARD", maxLines = 1) }
        }
    }
}

@Composable
private fun ScorecardSheetContent(
    state: LiveMatchState,
    onReplayHighlight: (com.example.engine.HighlightClip) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("${state.battingTeam.name} BATTING", style = MaterialTheme.typography.headlineMedium, color = TurfEmerald)
            Text(
                text = "Extras: ${state.totalExtras} (Wd ${state.extrasWides}, Nb ${state.extrasNoBalls}, B ${state.extrasByes}, LB ${state.extrasLegByes})",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        items(state.battingCard.filter { it.balls > 0 || it.isOut }) { b ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(b.player.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.dismissalText, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("${b.runs} (${b.balls}) • SR ${"%.0f".format(b.strikeRate)}", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text("${state.bowlingTeam.name} BOWLING (O-M-R-W)", style = MaterialTheme.typography.headlineMedium, color = BroadcastCyan)
        }
        items(state.bowlingCard.filter { it.legalBalls > 0 }) { bw ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(bw.player.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${bw.oversFormatted}-${bw.maidens}-${bw.runsConceded}-${bw.wickets} (Ec ${"%.1f".format(bw.economy)})", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
        if (state.highlights.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text("MATCH HIGHLIGHTS", style = MaterialTheme.typography.headlineMedium, color = ChampionshipGold)
            }
            items(state.highlights) { clip ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onReplayHighlight(clip) }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${clip.overBall} • ${clip.title}", style = MaterialTheme.typography.titleMedium, color = ChampionshipGold, maxLines = 1)
                        Text(clip.commentary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Filled.Replay, contentDescription = "Watch Replay", tint = TurfEmerald)
                }
            }
        }
    }
}
