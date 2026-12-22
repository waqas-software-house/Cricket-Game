package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ApexCricketDatabase
import com.example.data.local.AudioImportResult
import com.example.data.local.CustomAudioImporter
import com.example.data.local.GamePreferencesRepository
import com.example.data.local.GameSettings
import com.example.data.local.LocalCareerEntity
import com.example.data.local.LocalHighlightEntity
import com.example.data.local.LocalSavedMatchEntity
import com.example.data.model.CameraAngle
import com.example.data.model.CareerProfile
import com.example.data.model.CricketTeam
import com.example.data.model.DefaultTeamsAndVenues
import com.example.data.model.DeliveryType
import com.example.data.model.DifficultyLevel
import com.example.data.model.FieldPreset
import com.example.data.model.GraphicsQuality
import com.example.data.model.MatchFormat
import com.example.data.model.MultiplayerRoomDoc
import com.example.data.model.PitchZone
import com.example.data.model.SavedMatchDoc
import com.example.data.model.ShotType
import com.example.data.model.StadiumVenue
import com.example.data.model.TournamentDoc
import com.example.data.model.WeatherCondition
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.MultiplayerRepository
import com.example.engine.CricketAudioEngine
import com.example.engine.CricketCommentaryEngine
import com.example.engine.CricketMatchEngine
import com.example.engine.CricketPhysicsEngine
import com.example.engine.DeliveryAudioEvent
import com.example.engine.DeliveryAudioSync
import com.example.engine.DeliveryAudioTimeline
import com.example.engine.DismissalType
import com.example.engine.LiveMatchState
import com.example.engine.MatchPhase
import com.example.engine.ScheduledAudioCue
import com.example.engine.SoundCue
import com.example.engine.SoundSourceKind
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class AppScreen {
    DASHBOARD,
    MATCH_SETUP,
    GAMEPLAY,
    TOURNAMENT,
    MULTIPLAYER,
    TEAM_BUILDER,
    CAREER_AND_SETTINGS
}

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

class ApexCricketViewModel(
    private val currentUserId: String,
    private val userDisplayName: String,
    private val cloudRepo: CloudSyncRepository,
    private val multiplayerRepo: MultiplayerRepository,
    private val localDb: ApexCricketDatabase,
    private val prefsRepo: GamePreferencesRepository,
    private val audioEngine: CricketAudioEngine,
    private val vibrator: Vibrator?
) : ViewModel() {

    private val _currentScreen = MutableStateFlow(AppScreen.DASHBOARD)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val settings: StateFlow<GameSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GameSettings())

    val careerState: StateFlow<CloudUiState<CareerProfile>> = cloudRepo.observeCareerProfile(currentUserId)
        .map<CareerProfile?, CloudUiState<CareerProfile>> { profile ->
            val resolved = profile ?: CareerProfile(userId = currentUserId, displayName = userDisplayName)
            localDb.dao().upsertCareer(
                LocalCareerEntity(
                    userId = currentUserId,
                    displayName = resolved.displayName,
                    matchesPlayed = resolved.matchesPlayed,
                    matchesWon = resolved.matchesWon,
                    totalRuns = resolved.totalRuns,
                    totalWickets = resolved.totalWickets,
                    highScore = resolved.highScore,
                    sixesHit = resolved.sixesHit,
                    foursHit = resolved.foursHit,
                    xp = resolved.xp,
                    level = resolved.level,
                    skillBatting = resolved.skillBatting,
                    skillBowling = resolved.skillBowling,
                    skillFielding = resolved.skillFielding,
                    trophiesWon = resolved.trophiesWon
                )
            )
            CloudUiState.Success(resolved)
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing career", fsError ?: error)
            emit(CloudUiState.Error((fsError ?: error).message ?: "Offline mode active"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)

    val customTeamsState: StateFlow<CloudUiState<List<CricketTeam>>> = cloudRepo.observeCustomTeams(currentUserId)
        .map<List<CricketTeam>, CloudUiState<List<CricketTeam>>> { CloudUiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(CloudUiState.Error((fsError ?: error).message ?: "Failed to load custom teams"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)

    val savedMatchesState: StateFlow<CloudUiState<List<SavedMatchDoc>>> = cloudRepo.observeSavedMatches(currentUserId)
        .map<List<SavedMatchDoc>, CloudUiState<List<SavedMatchDoc>>> { CloudUiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(CloudUiState.Error((fsError ?: error).message ?: "Failed to load saved matches"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)

    val tournamentsState: StateFlow<CloudUiState<List<TournamentDoc>>> = cloudRepo.observeTournaments(currentUserId)
        .map<List<TournamentDoc>, CloudUiState<List<TournamentDoc>>> { CloudUiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(CloudUiState.Error((fsError ?: error).message ?: "Failed to load tournaments"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)

    val localHighlights: StateFlow<List<LocalHighlightEntity>> = localDb.dao().observeHighlights(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val localSavedMatches: StateFlow<List<LocalSavedMatchEntity>> = localDb.dao().observeSavedMatches(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val waitingLobbiesState: StateFlow<CloudUiState<List<MultiplayerRoomDoc>>> = multiplayerRepo.observeWaitingLobbies()
        .map<List<MultiplayerRoomDoc>, CloudUiState<List<MultiplayerRoomDoc>>> { CloudUiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(CloudUiState.Error((fsError ?: error).message ?: "Lobby unavailable"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)

    val myMultiplayerMatchesState: StateFlow<CloudUiState<List<MultiplayerRoomDoc>>> = multiplayerRepo.observeMyMatches(currentUserId)
        .map<List<MultiplayerRoomDoc>, CloudUiState<List<MultiplayerRoomDoc>>> { CloudUiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(CloudUiState.Error((fsError ?: error).message ?: "My matches unavailable"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)

    private val _activeRoomId = MutableStateFlow<String?>(null)
    private val _activeMultiplayerRoom = MutableStateFlow<MultiplayerRoomDoc?>(null)
    val activeMultiplayerRoom: StateFlow<MultiplayerRoomDoc?> = _activeMultiplayerRoom.asStateFlow()
    private var roomObserverJob: Job? = null

    private val _matchState = MutableStateFlow<LiveMatchState?>(null)
    val matchState: StateFlow<LiveMatchState?> = _matchState.asStateFlow()

    private val _weatherTick = MutableStateFlow(0f)
    val weatherTick: StateFlow<Float> = _weatherTick.asStateFlow()

    private val _drsVerdictBanner = MutableStateFlow<String?>(null)
    val drsVerdictBanner: StateFlow<String?> = _drsVerdictBanner.asStateFlow()

    private var animationLoopJob: Job? = null
    private var pendingMultiplayerSpeedBonus: Float = 1.0f
    private val playoutAudioSync = DeliveryAudioSync()
    private val replayAudioSync = DeliveryAudioSync()
    private var activePlayoutCues: List<ScheduledAudioCue> = emptyList()
    private var activeReplayCues: List<ScheduledAudioCue> = emptyList()
    private var lastFootstepLegPhase: Float = 0f

    init {
        viewModelScope.launch {
            cloudRepo.ensureOrUpdateCareerProfile(displayName = userDisplayName)
        }
        viewModelScope.launch {
            settings.collect { s ->
                audioEngine.enabled = s.soundEnabled
                audioEngine.effectsVolume = s.effectsVolume
                audioEngine.crowdVolume = s.crowdVolume
                val resolvedPaths = buildMap {
                    for ((cueName, path) in s.customSoundPaths) {
                        SoundCue.entries.firstOrNull { it.name == cueName }?.let { cue ->
                            put(cue, path)
                        }
                    }
                }
                audioEngine.setCustomSoundPaths(resolvedPaths)
            }
        }
        startAmbientLoop()
    }

    private fun startAmbientLoop() {
        animationLoopJob?.cancel()
        animationLoopJob = viewModelScope.launch {
            var lastSpeedSweepDir = 1f
            var lastBounceAudioFired = false
            while (true) {
                val fps = settings.value.targetFps.coerceIn(30, 60)
                val dt = 1f / fps
                delay((1000L / fps))
                _weatherTick.value = (_weatherTick.value + dt) % 1000f

                val cur = _matchState.value ?: continue
                when (cur.phase) {
                    MatchPhase.PRE_DELIVERY -> {
                        if (!cur.userBattingNow) {
                            var nextMeter = cur.speedMeterProgress + lastSpeedSweepDir * dt * 1.35f
                            if (nextMeter >= 1.0f) {
                                nextMeter = 1.0f
                                lastSpeedSweepDir = -1f
                            } else if (nextMeter <= 0.25f) {
                                nextMeter = 0.25f
                                lastSpeedSweepDir = 1f
                            }
                            _matchState.value = cur.copy(speedMeterProgress = nextMeter)
                        }
                    }
                    MatchPhase.BOWLER_RUN_UP -> {
                        val nextT = cur.animTimeSec + dt
                        if (nextT >= 0.80f) {
                            val speedFactor = if (cur.userBattingNow) 1.0f else (0.85f + cur.speedMeterProgress * 0.30f)
                            val bowlBonus = ((careerState.value as? CloudUiState.Success)?.data?.skillBowling?.toInt() ?: 65) - 65
                            val prepared = CricketMatchEngine.prepareIncomingDelivery(
                                state = cur,
                                speedVarianceFactor = speedFactor,
                                userBowlingBonus = bowlBonus
                            )
                            lastBounceAudioFired = false
                            _matchState.value = prepared.copy(
                                phase = MatchPhase.TIMING_WINDOW,
                                animTimeSec = 0f,
                                timingProgress = 0f
                            )
                        } else {
                            _matchState.value = cur.copy(animTimeSec = nextT)
                        }
                    }
                    MatchPhase.TIMING_WINDOW, MatchPhase.BALL_IN_FLIGHT -> {
                        val simHitSec = cur.activePreImpact?.hitTimeSec ?: 0.56f
                        val diffScale = (cur.difficulty.playerTimingWindowMs / 240f).coerceIn(0.85f, 1.55f)
                        val duration = (simHitSec * 1.45f * diffScale).coerceIn(0.55f, 1.25f)
                        val nextT = cur.animTimeSec + dt
                        val prog = (nextT / duration)
                        val pre = cur.activePreImpact
                        if (!lastBounceAudioFired && pre != null && pre.bounceCountBeforeCrease > 0) {
                            val bounceFrac = ((19.4f - pre.pitchPoint.z) / (19.4f - 1.22f)).coerceIn(0.32f, 0.90f)
                            if (prog >= bounceFrac) {
                                lastBounceAudioFired = true
                                audioEngine.playPitchBounce(pre.deliveryType.isSpinner)
                            }
                        }
                        if (!cur.userBattingNow && prog >= 0.84f) {
                            triggerDeliveryResolution(
                                cur,
                                timingAccuracy = 0.65f,
                                speedFactor = 0.85f + cur.speedMeterProgress * 0.30f
                            )
                        } else if (cur.userBattingNow && prog >= 1.15f) {
                            triggerDeliveryResolution(cur, timingAccuracy = 0.06f, speedFactor = 1.0f)
                        } else {
                            _matchState.value = cur.copy(animTimeSec = nextT, timingProgress = prog)
                        }
                    }
                    MatchPhase.BALL_PLAYOUT -> {
                        val sim = cur.activeSimulation
                        if (sim == null) {
                            _matchState.value = cur.copy(phase = MatchPhase.PRE_DELIVERY)
                        } else {
                            val nextT = cur.animTimeSec + dt
                            var nextRunning = cur.isRunningActive
                            var nextWantAnother = cur.wantAnotherRun
                            var nextCompletedRuns = cur.completedRunsThisBall
                            var nextLegProg = cur.runLegProgress
                            var nextRunOut = cur.isRunOutOnLivePlay

                            // Dispatch exact action-moment foley & crowd cues synced to ball/fielder timeline
                            for (evt in playoutAudioSync.collectDue(activePlayoutCues, nextT)) {
                                audioEngine.dispatchDeliveryEvent(evt)
                            }

                            // Advance batter sprint leg if running between wickets
                            if (nextRunning && !nextRunOut && nextT >= sim.ballHitTimeSec) {
                                nextLegProg += dt / 2.15f
                                // Play turf footsteps at stride beats (0.22, 0.52, 0.80) across the pitch
                                if ((lastFootstepLegPhase < 0.22f && nextLegProg >= 0.22f) ||
                                    (lastFootstepLegPhase < 0.52f && nextLegProg >= 0.52f) ||
                                    (lastFootstepLegPhase < 0.80f && nextLegProg >= 0.80f)
                                ) {
                                    audioEngine.playRunFootstep()
                                }
                                lastFootstepLegPhase = nextLegProg
                                if (nextLegProg >= 1.0f) {
                                    nextCompletedRuns += 1
                                    lastFootstepLegPhase = 0f
                                    if (nextWantAnother && nextCompletedRuns < 3) {
                                        nextLegProg = 0f
                                        nextWantAnother = false
                                    } else {
                                        nextLegProg = 0f
                                        nextRunning = false
                                    }
                                }
                            } else if (!nextRunning) {
                                lastFootstepLegPhase = 0f
                            }

                            // Check throw arrival at stumps -> Run Out if batter stranded mid-pitch!
                            if (!nextRunOut && sim.canRunBetweenWickets && nextT >= sim.throwArrivalTimeSec) {
                                if (nextRunning && nextLegProg in 0.08f..0.94f) {
                                    nextRunOut = true
                                    nextRunning = false
                                    audioEngine.playStumpCrash()
                                    audioEngine.playWicketCelebration()
                                    vibrateImpact(95L)
                                }
                            }

                            val ballFlightEnd = (sim.postImpactFrames.lastOrNull()?.timeSec ?: sim.ballHitTimeSec) + 0.45f
                            val maxT = when {
                                nextRunOut -> sim.throwArrivalTimeSec + 0.70f
                                sim.canRunBetweenWickets && cur.userBattingNow ->
                                    maxOf(ballFlightEnd, sim.throwArrivalTimeSec + 0.35f)
                                else -> ballFlightEnd
                            }

                            val updated = cur.copy(
                                animTimeSec = nextT,
                                isRunningActive = nextRunning,
                                wantAnotherRun = nextWantAnother,
                                completedRunsThisBall = nextCompletedRuns,
                                runLegProgress = nextLegProg,
                                isRunOutOnLivePlay = nextRunOut
                            )
                            if (nextT >= maxT) {
                                finishBallPlayout(updated, sim)
                            } else {
                                _matchState.value = updated
                            }
                        }
                    }
                    MatchPhase.REPLAY_PLAYBACK -> {
                        val sim = cur.activeSimulation
                        if (sim == null) {
                            _matchState.value = cur.copy(
                                phase = cur.replayReturnPhase ?: MatchPhase.PRE_DELIVERY,
                                isAutoReplay = false,
                                replayReturnPhase = null
                            )
                        } else {
                            val nextT = cur.animTimeSec + dt * cur.replaySpeedMultiplier
                            for (evt in replayAudioSync.collectDue(activeReplayCues, nextT)) {
                                audioEngine.dispatchDeliveryEvent(evt)
                            }
                            val maxT = (sim.postImpactFrames.lastOrNull()?.timeSec ?: sim.ballHitTimeSec) + 0.55f
                            _matchState.value = if (nextT >= maxT) {
                                if (cur.isAutoReplay) {
                                    cur.copy(
                                        phase = cur.replayReturnPhase ?: MatchPhase.PRE_DELIVERY,
                                        isAutoReplay = false,
                                        replayReturnPhase = null
                                    )
                                } else {
                                    val loopStart = (sim.ballHitTimeSec - 0.35f).coerceAtLeast(0f)
                                    replayAudioSync.seedAlreadyPassed(activeReplayCues, loopStart)
                                    cur.copy(
                                        animTimeSec = loopStart,
                                        replayCameraIndex = (cur.replayCameraIndex + 1) % 3
                                    )
                                }
                            } else {
                                cur.copy(animTimeSec = nextT)
                            }
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    fun navigateTo(screen: AppScreen) {
        audioEngine.playUiClick()
        audioEngine.setAmbientCrowdActive(screen == AppScreen.GAMEPLAY)
        _currentScreen.value = screen
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun startQuickMatch() {
        val teams = availableTeams()
        val home = teams.first()
        val away = teams.getOrElse(1) { teams.first() }
        launchNewMatch(
            format = MatchFormat.QUICK,
            oversLimit = 5,
            userTeam = home,
            opponentTeam = away,
            venue = DefaultTeamsAndVenues.stadiums.first(),
            weather = WeatherCondition.NIGHT_LIGHTS,
            difficulty = DifficultyLevel.PRO
        )
    }

    fun launchNewMatch(
        format: MatchFormat,
        oversLimit: Int,
        userTeam: CricketTeam,
        opponentTeam: CricketTeam,
        venue: StadiumVenue,
        weather: WeatherCondition,
        difficulty: DifficultyLevel,
        tournamentId: String? = null
    ) {
        audioEngine.playUiClick()
        val state = CricketMatchEngine.createNewMatch(
            matchId = "match_${System.currentTimeMillis()}",
            format = format,
            oversLimit = oversLimit,
            userTeam = userTeam,
            opponentTeam = opponentTeam,
            venue = venue,
            weather = weather,
            difficulty = difficulty,
            cameraAngle = settings.value.defaultCamera,
            tournamentId = tournamentId
        )
        _matchState.value = state
        _drsVerdictBanner.value = null
        audioEngine.setAmbientCrowdActive(true)
        _currentScreen.value = AppScreen.GAMEPLAY
    }

    fun callToss(userCalledHeads: Boolean) {
        val cur = _matchState.value ?: return
        audioEngine.playUiClick()
        _matchState.value = CricketMatchEngine.performToss(cur, userCalledHeads)
    }

    fun chooseTossOption(batFirst: Boolean) {
        val cur = _matchState.value ?: return
        audioEngine.playUiClick()
        _matchState.value = CricketMatchEngine.chooseTossDecision(cur, batFirst)
    }

    fun selectShotType(shot: ShotType) {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(selectedShotType = shot)
    }

    fun selectShotAngle(angleDeg: Float) {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(selectedShotAngleDeg = angleDeg.coerceIn(-165f, 165f))
    }

    fun selectDeliveryType(delivery: DeliveryType) {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(selectedDeliveryType = delivery)
    }

    fun selectPitchTarget(pitchX: Float, zone: PitchZone) {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(selectedPitchX = pitchX.coerceIn(-0.45f, 0.45f), selectedPitchZone = zone)
    }

    fun selectFieldPreset(preset: FieldPreset) {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(fieldPreset = preset, customFielders = null)
    }

    fun moveCustomFielder(index: Int, worldX: Float, worldZ: Float) {
        val cur = _matchState.value ?: return
        val base = cur.customFielders ?: CricketPhysicsEngine.fieldersForPreset(cur.fieldPreset)
        if (index !in base.indices) return
        val clamped = CricketPhysicsEngine.clampFielderPosition(
            worldX, worldZ, cur.venue.boundaryRadiusMeters
        )
        val updated = base.mapIndexed { idx, f ->
            if (idx == index) f.copy(basePos = clamped, interceptPos = clamped) else f
        }
        _matchState.value = cur.copy(customFielders = updated)
    }

    fun resetCustomField() {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(customFielders = null)
    }

    fun cycleCameraAngle() {
        val cur = _matchState.value ?: return
        val angles = CameraAngle.entries
        val next = angles[(angles.indexOf(cur.cameraAngle) + 1) % angles.size]
        _matchState.value = cur.copy(cameraAngle = next)
    }

    fun startDelivery() {
        val cur = _matchState.value ?: return
        if (cur.phase != MatchPhase.PRE_DELIVERY) return
        audioEngine.playUiClick()
        _matchState.value = cur.copy(
            phase = MatchPhase.BOWLER_RUN_UP,
            animTimeSec = 0f,
            outcomeBanner = null
        )
    }

    fun onUserSwingPressed() {
        val cur = _matchState.value ?: return
        if (!cur.userBattingNow) return
        if (cur.phase != MatchPhase.TIMING_WINDOW && cur.phase != MatchPhase.BALL_IN_FLIGHT) return
        val sweetSpot = 0.80f
        val dist = abs(cur.timingProgress - sweetSpot)
        val careerBonus = (careerState.value as? CloudUiState.Success)?.data?.skillBatting?.toInt() ?: 68
        val windowScale = 1.0f + ((careerBonus - 65) * 0.008f)
        val accuracy = (1.0f - (dist / (0.48f * windowScale))).coerceIn(0.05f, 1.0f)
        triggerDeliveryResolution(cur, timingAccuracy = accuracy, speedFactor = 1.0f)
    }

    fun callRunBetweenWickets() {
        val cur = _matchState.value ?: return
        if (!cur.canCallRunNow) return
        audioEngine.playUiClick()
        _matchState.value = if (!cur.isRunningActive) {
            cur.copy(isRunningActive = true, wantAnotherRun = false)
        } else {
            cur.copy(wantAnotherRun = true)
        }
    }

    fun cancelRunBetweenWickets() {
        val cur = _matchState.value ?: return
        if (cur.phase != MatchPhase.BALL_PLAYOUT || !cur.isRunningActive) return
        audioEngine.playUiClick()
        // If under halfway across pitch, turn back safely to crease; otherwise finish leg & stop
        _matchState.value = if (cur.runLegProgress < 0.45f) {
            cur.copy(isRunningActive = false, wantAnotherRun = false, runLegProgress = 0f)
        } else {
            cur.copy(wantAnotherRun = false)
        }
    }

    private fun triggerDeliveryResolution(
        cur: LiveMatchState,
        timingAccuracy: Float,
        speedFactor: Float
    ) {
        val career = (careerState.value as? CloudUiState.Success)?.data
        val batBonus = (career?.skillBatting?.toInt() ?: 68) - 65
        val bowlBonus = (career?.skillBowling?.toInt() ?: 65) - 65
        val resolved = CricketMatchEngine.resolveDelivery(
            state = cur,
            timingAccuracy01 = timingAccuracy,
            speedVarianceFactor = speedFactor,
            userBattingBonus = batBonus,
            userBowlingBonus = bowlBonus
        )
        val sim = resolved.activeSimulation
        if (sim != null) {
            activePlayoutCues = DeliveryAudioTimeline.buildForSimulation(sim)
            playoutAudioSync.reset()
            // Pitch bounce already played during pre-impact flight
            playoutAudioSync.markFired(DeliveryAudioEvent.PITCH_BOUNCE)
            lastFootstepLegPhase = 0f

            // Fire immediate tactile contact sound right on swing & mark it fired in timeline
            when (sim.contactQuality) {
                com.example.engine.ContactQuality.SWEET_SPOT -> {
                    audioEngine.playBatHit(sweetSpot = true)
                    playoutAudioSync.markFired(DeliveryAudioEvent.BAT_SWEET_SPOT)
                    vibrateImpact(if (sim.isSix || sim.isFour) 55L else 28L)
                }
                com.example.engine.ContactQuality.GOOD -> {
                    audioEngine.playBatHit(sweetSpot = false)
                    playoutAudioSync.markFired(DeliveryAudioEvent.BAT_MISHIT)
                    vibrateImpact(if (sim.isSix || sim.isFour) 45L else 22L)
                }
                com.example.engine.ContactQuality.THICK_EDGE,
                com.example.engine.ContactQuality.OUTSIDE_EDGE -> {
                    audioEngine.playBatEdge()
                    playoutAudioSync.markFired(DeliveryAudioEvent.BAT_EDGE)
                    vibrateImpact(18L)
                }
                com.example.engine.ContactQuality.MISSED -> {
                    if (sim.stumpsHit) {
                        audioEngine.playStumpCrash()
                        playoutAudioSync.markFired(DeliveryAudioEvent.STUMP_CRASH)
                        vibrateImpact(90L)
                    } else if (sim.dismissalType != DismissalType.LBW && sim.dismissalType != DismissalType.STUMPED) {
                        audioEngine.playCrowdOoh()
                        playoutAudioSync.markFired(DeliveryAudioEvent.NEAR_MISS_OOH)
                    }
                }
            }
        }
        _matchState.value = resolved
    }

    private fun finishBallPlayout(cur: LiveMatchState, sim: com.example.engine.SimulatedDelivery) {
        if ((sim.dismissalType == DismissalType.LBW || sim.dismissalType == DismissalType.CAUGHT_BEHIND || sim.drsData != null) &&
            ((cur.userBattingNow && sim.onFieldOutDecision && cur.userDrsRemaining > 0) ||
                (!cur.userBattingNow && !sim.onFieldOutDecision && sim.drsData != null && cur.userDrsRemaining > 0))
        ) {
            audioEngine.playAppealHorn()
            _matchState.value = cur.copy(phase = MatchPhase.DRS_APPEAL_PROMPT)
            return
        }
        commitDeliveryOutcome(cur, sim, drsOverturned = false)
    }

    fun acceptOnFieldDecision() {
        val cur = _matchState.value ?: return
        val sim = cur.activeSimulation ?: return
        commitDeliveryOutcome(cur, sim, drsOverturned = false)
    }

    fun triggerDrsReview() {
        val cur = _matchState.value ?: return
        val sim = cur.activeSimulation ?: return
        val drs = sim.drsData ?: return
        audioEngine.playAppealHorn()
        val verdictText = CricketCommentaryEngine.generateDrsCommentary(drs)
        _drsVerdictBanner.value = verdictText
        _matchState.value = cur.copy(
            phase = MatchPhase.DRS_REVIEW,
            commentary = verdictText
        )
    }

    fun completeDrsReview() {
        val cur = _matchState.value ?: return
        val sim = cur.activeSimulation ?: return
        val drs = sim.drsData
        val reviewRetained = drs?.isUmpiresCall == true || (drs != null && drs.isOut != sim.onFieldOutDecision)
        val nextDrsLeft = if (reviewRetained) cur.userDrsRemaining else (cur.userDrsRemaining - 1).coerceAtLeast(0)
        val overturnedToNotOut = sim.onFieldOutDecision && (drs?.isOut == false && drs.isUmpiresCall == false)
        val overturnedToOut = !sim.onFieldOutDecision && (drs?.isOut == true)
        val effectiveSim = if (overturnedToOut) {
            sim.copy(dismissalType = DismissalType.LBW)
        } else sim

        _drsVerdictBanner.value = null
        commitDeliveryOutcome(
            cur.copy(userDrsRemaining = nextDrsLeft),
            effectiveSim,
            drsOverturned = overturnedToNotOut
        )
    }

    private fun commitDeliveryOutcome(
        cur: LiveMatchState,
        sim: com.example.engine.SimulatedDelivery,
        drsOverturned: Boolean
    ) {
        val wasRunOut = cur.isRunOutOnLivePlay
        // Ensure any remaining crowd cues fire if playout ended before their timestamp (e.g., short flight)
        for (evt in playoutAudioSync.collectDue(activePlayoutCues, Float.MAX_VALUE)) {
            if (evt == DeliveryAudioEvent.FOUR_APPLAUSE ||
                evt == DeliveryAudioEvent.SIX_ROAR ||
                (evt == DeliveryAudioEvent.WICKET_CELEBRATION && !drsOverturned)
            ) {
                audioEngine.dispatchDeliveryEvent(evt)
            }
        }
        val runningRuns = if (cur.userBattingNow) cur.completedRunsThisBall else sim.possibleRunningRuns
        val next = CricketMatchEngine.applySimulationResult(
            state = cur,
            sim = sim,
            drsOverturnedToNotOut = drsOverturned,
            completedRunningRuns = runningRuns,
            wasRunOut = wasRunOut
        )
        _matchState.value = next

        // Persist highlight locally if boundary or wicket
        val latestHighlight = next.highlights.firstOrNull()
        if (latestHighlight != null && next.highlights.size > cur.highlights.size) {
            viewModelScope.launch {
                localDb.dao().insertHighlight(
                    LocalHighlightEntity(
                        id = latestHighlight.id,
                        userId = currentUserId,
                        matchTitle = next.title,
                        overBallLabel = latestHighlight.overBall,
                        title = latestHighlight.title,
                        commentary = latestHighlight.commentary,
                        runsScored = latestHighlight.runsScored,
                        isWicket = latestHighlight.isWicket,
                        ballSpeedKph = latestHighlight.speedKph,
                        keyframesSerialized = "",
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }
        }

        // Handle match completion: update career, cloud save, and tournament
        if (next.phase == MatchPhase.MATCH_OVER) {
            onMatchCompleted(next)
        }

        // Launch brief auto slow-mo highlight replay on fours, sixes, and wickets
        val isBigMoment = sim.isSix || sim.isFour || wasRunOut || (sim.dismissalType != DismissalType.NONE && !drsOverturned)
        if (isBigMoment && next.phase != MatchPhase.MATCH_OVER) {
            val startT = if (wasRunOut) {
                (sim.throwArrivalTimeSec - 0.45f).coerceAtLeast(0f)
            } else {
                (sim.ballHitTimeSec - 0.35f).coerceAtLeast(0f)
            }
            activeReplayCues = DeliveryAudioTimeline.buildForSimulation(
                if (wasRunOut) sim.copy(dismissalType = DismissalType.RUN_OUT) else sim
            )
            replayAudioSync.seedAlreadyPassed(activeReplayCues, startT)
            _matchState.value = next.copy(
                phase = MatchPhase.REPLAY_PLAYBACK,
                animTimeSec = startT,
                replaySpeedMultiplier = 0.45f,
                replayCameraIndex = if (sim.stumpsHit || wasRunOut) 0 else if (sim.isSix) 2 else 1,
                isAutoReplay = true,
                replayReturnPhase = next.phase
            )
        }
    }

    fun startInstantReplay(speedMultiplier: Float = 0.5f) {
        val cur = _matchState.value ?: return
        val sim = cur.activeSimulation ?: return
        activeReplayCues = DeliveryAudioTimeline.buildForSimulation(
            if (cur.isRunOutOnLivePlay) sim.copy(dismissalType = DismissalType.RUN_OUT) else sim
        )
        replayAudioSync.reset()
        _matchState.value = cur.copy(
            phase = MatchPhase.REPLAY_PLAYBACK,
            animTimeSec = 0f,
            replaySpeedMultiplier = speedMultiplier,
            replayCameraIndex = 0,
            isAutoReplay = false,
            replayReturnPhase = if (cur.phase == MatchPhase.REPLAY_PLAYBACK) cur.replayReturnPhase else cur.phase
        )
    }

    fun setReplaySpeed(speed: Float) {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(replaySpeedMultiplier = speed)
    }

    fun cycleReplayCamera() {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(replayCameraIndex = (cur.replayCameraIndex + 1) % 3)
    }

    fun exitReplay() {
        val cur = _matchState.value ?: return
        _matchState.value = cur.copy(
            phase = cur.replayReturnPhase ?: MatchPhase.PRE_DELIVERY,
            isAutoReplay = false,
            replayReturnPhase = null
        )
    }

    fun proceedToNextInnings() {
        val cur = _matchState.value ?: return
        _matchState.value = CricketMatchEngine.startNextInnings(cur)
    }

    fun declareTestInnings() {
        val cur = _matchState.value ?: return
        _matchState.value = CricketMatchEngine.declareTestInnings(cur)
    }

    fun simulateOvers(count: Int) {
        val cur = _matchState.value ?: return
        val next = CricketMatchEngine.simulateRemainingOvers(cur, oversToSim = count)
        _matchState.value = next
        if (next.phase == MatchPhase.MATCH_OVER) {
            onMatchCompleted(next)
        }
    }

    fun saveCurrentMatch() {
        val cur = _matchState.value ?: return
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            localDb.dao().upsertSavedMatch(
                LocalSavedMatchEntity(
                    id = cur.matchId,
                    userId = currentUserId,
                    title = cur.title,
                    format = cur.format.name,
                    homeTeamName = cur.userTeam.name,
                    awayTeamName = cur.opponentTeam.name,
                    innings = cur.inningsNumber,
                    runs = cur.currentRuns,
                    wickets = cur.currentWickets,
                    ballsBowled = cur.legalBallsBowled,
                    targetScore = cur.targetScore,
                    difficulty = cur.difficulty.name,
                    weather = cur.weather.name,
                    stadiumName = cur.venue.name,
                    completed = cur.phase == MatchPhase.MATCH_OVER,
                    resultSummary = cur.resultHeadline.ifBlank { "${cur.currentRuns}/${cur.currentWickets} (${cur.oversString})" },
                    updatedAtMs = nowMs
                )
            )
            cloudRepo.saveMatchProgress(
                SavedMatchDoc(
                    id = cur.matchId,
                    userId = currentUserId,
                    title = cur.title,
                    format = cur.format.name,
                    homeTeamName = cur.userTeam.name,
                    awayTeamName = cur.opponentTeam.name,
                    innings = cur.inningsNumber.toLong(),
                    runs = cur.currentRuns.toLong(),
                    wickets = cur.currentWickets.toLong(),
                    ballsBowled = cur.legalBallsBowled.toLong(),
                    targetScore = cur.targetScore.toLong(),
                    difficulty = cur.difficulty.name,
                    weather = cur.weather.name,
                    stadiumName = cur.venue.name,
                    completed = cur.phase == MatchPhase.MATCH_OVER,
                    resultSummary = cur.resultHeadline.ifBlank { "${cur.currentRuns}/${cur.currentWickets} (${cur.oversString})" }
                )
            )
            _statusMessage.value = "Match progress saved to device & cloud"
        }
    }

    private fun onMatchCompleted(state: LiveMatchState) {
        val userWon = state.userTotalRunsInMatch > state.opponentTotalRunsInMatch
        val xpEarned = 80L + state.userMatchRuns * 2L + state.userMatchWickets * 25L + if (userWon) 120L else 20L
        viewModelScope.launch {
            cloudRepo.ensureOrUpdateCareerProfile(
                displayName = userDisplayName,
                matchesPlayedDelta = 1L,
                matchesWonDelta = if (userWon) 1L else 0L,
                runsDelta = state.userMatchRuns.toLong(),
                wicketsDelta = state.userMatchWickets.toLong(),
                candidateHighScore = state.userMatchRuns.toLong(),
                sixesDelta = state.userSixes.toLong(),
                foursDelta = state.userFours.toLong(),
                xpDelta = xpEarned
            )
            saveCurrentMatch()
            state.tournamentId?.let { tid ->
                advanceTournamentRecord(tid, userWon, state.userTotalRunsInMatch - state.opponentTotalRunsInMatch)
            }
        }
    }

    private suspend fun advanceTournamentRecord(tournamentId: String, userWon: Boolean, runMargin: Int) {
        val currentList = (tournamentsState.value as? CloudUiState.Success)?.data ?: return
        val tour = currentList.firstOrNull { it.id == tournamentId } ?: return
        val played = tour.matchesPlayed + 1L
        val won = tour.matchesWon + if (userWon) 1L else 0L
        val pts = tour.points + if (userWon) 2L else 0L
        val nextStage = when (tour.stage) {
            "GROUP" -> if (played >= 3L) (if (pts >= 4L) "SEMI_FINAL" else "ELIMINATED") else "GROUP"
            "QUARTER_FINAL" -> if (userWon) "SEMI_FINAL" else "ELIMINATED"
            "SEMI_FINAL" -> if (userWon) "FINAL" else "ELIMINATED"
            "FINAL" -> if (userWon) "CHAMPION" else "ELIMINATED"
            else -> tour.stage
        }
        val nrr = (tour.netRunRate + (runMargin / 40.0)).coerceIn(-4.0, 4.0)
        cloudRepo.saveTournament(
            tour.copy(
                stage = nextStage,
                matchesPlayed = played,
                matchesWon = won,
                points = pts,
                netRunRate = nrr
            )
        )
        if (nextStage == "CHAMPION") {
            cloudRepo.ensureOrUpdateCareerProfile(displayName = userDisplayName, trophiesDelta = 1L, xpDelta = 400L)
        }
    }

    fun startTournament(name: String, mode: String, team: CricketTeam) {
        viewModelScope.launch {
            val res = cloudRepo.saveTournament(
                TournamentDoc(
                    userId = currentUserId,
                    name = name,
                    mode = mode,
                    userTeamName = team.name,
                    stage = "GROUP",
                    matchesPlayed = 0L,
                    matchesWon = 0L,
                    points = 0L,
                    netRunRate = 0.0
                )
            )
            _statusMessage.value = if (res.isSuccess) "$name started with ${team.name}!" else "Could not create tournament"
        }
    }

    fun playNextTournamentMatch(tournament: TournamentDoc) {
        val teams = availableTeams()
        val userTeam = teams.firstOrNull { it.name == tournament.userTeamName } ?: teams.first()
        val opponent = teams.filter { it.id != userTeam.id }.random()
        val format = when (tournament.mode) {
            "TEST_SERIES" -> MatchFormat.TEST
            "CHAMPIONS_TROPHY" -> MatchFormat.ODI
            else -> MatchFormat.T20
        }
        launchNewMatch(
            format = format,
            oversLimit = if (format == MatchFormat.T20) 10 else if (format == MatchFormat.ODI) 20 else 30,
            userTeam = userTeam,
            opponentTeam = opponent,
            venue = DefaultTeamsAndVenues.stadiums.random(),
            weather = WeatherCondition.entries.random(),
            difficulty = DifficultyLevel.PRO,
            tournamentId = tournament.id
        )
    }

    fun saveCustomTeam(team: CricketTeam) {
        viewModelScope.launch {
            val res = cloudRepo.saveCustomTeam(team)
            _statusMessage.value = if (res.isSuccess) "Team '${team.name}' saved!" else (res.exceptionOrNull()?.message ?: "Save failed")
        }
    }

    fun deleteCustomTeam(teamId: String) {
        viewModelScope.launch {
            cloudRepo.deleteCustomTeam(teamId)
        }
    }

    fun upgradeSkill(skillType: String) {
        val profile = (careerState.value as? CloudUiState.Success)?.data ?: return
        if (profile.xp < 100L) {
            _statusMessage.value = "Need at least 100 XP to train a skill"
            return
        }
        viewModelScope.launch {
            val res = when (skillType) {
                "BAT" -> cloudRepo.ensureOrUpdateCareerProfile(
                    displayName = profile.displayName,
                    xpDelta = -100L,
                    skillBatting = (profile.skillBatting + 2L).coerceAtMost(99L)
                )
                "BOWL" -> cloudRepo.ensureOrUpdateCareerProfile(
                    displayName = profile.displayName,
                    xpDelta = -100L,
                    skillBowling = (profile.skillBowling + 2L).coerceAtMost(99L)
                )
                else -> cloudRepo.ensureOrUpdateCareerProfile(
                    displayName = profile.displayName,
                    xpDelta = -100L,
                    skillFielding = (profile.skillFielding + 2L).coerceAtMost(99L)
                )
            }
            if (res.isSuccess) {
                audioEngine.playUiClick()
                _statusMessage.value = "Training complete! Attribute boosted +2"
            }
        }
    }

    // --- Online Multiplayer ---

    fun createMultiplayerRoom(hostTeam: CricketTeam, format: String, overs: Int) {
        viewModelScope.launch {
            val res = multiplayerRepo.createRoom(userDisplayName, hostTeam.name, format, overs)
            res.onSuccess { code ->
                observeMultiplayerRoom(code)
                _statusMessage.value = "Room $code created! Share code with opponent."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to create room"
            }
        }
    }

    fun joinMultiplayerRoom(roomCode: String, guestTeam: CricketTeam) {
        viewModelScope.launch {
            val res = multiplayerRepo.joinRoom(roomCode, userDisplayName, guestTeam.name)
            res.onSuccess { code ->
                observeMultiplayerRoom(code)
                _statusMessage.value = "Joined match $code!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to join room"
            }
        }
    }

    fun observeMultiplayerRoom(roomId: String) {
        _activeRoomId.value = roomId
        roomObserverJob?.cancel()
        roomObserverJob = viewModelScope.launch {
            multiplayerRepo.observeRoom(roomId)
                .catch { err ->
                    _statusMessage.value = err.message ?: "Room sync error"
                }
                .collect { room ->
                    _activeMultiplayerRoom.value = room
                }
        }
    }

    fun leaveMultiplayerRoomView() {
        roomObserverJob?.cancel()
        _activeRoomId.value = null
        _activeMultiplayerRoom.value = null
    }

    fun playMultiplayerBall(room: MultiplayerRoomDoc, shotType: ShotType, timingAccuracy: Float) {
        viewModelScope.launch {
            val sim = com.example.engine.CricketPhysicsEngine.simulateDelivery(
                deliveryType = DeliveryType.entries.random(),
                targetPitchX = (-15..15).random() / 100f,
                targetPitchZ = PitchZone.GOOD_LENGTH.targetZ,
                speedVarianceFactor = pendingMultiplayerSpeedBonus,
                venue = DefaultTeamsAndVenues.stadiums.first(),
                weather = WeatherCondition.NIGHT_LIGHTS,
                fieldPreset = FieldPreset.BALANCED,
                shotType = shotType,
                shotAngleDeg = (-75..75).random().toFloat(),
                timingAccuracy01 = timingAccuracy,
                batsmanSkill = 82,
                bowlerSkill = 80,
                difficulty = DifficultyLevel.PRO,
                isFreeHit = false
            )
            val isWicket = sim.dismissalType != DismissalType.NONE && !sim.isNoBall
            val isExtra = sim.isWide || sim.isNoBall
            val runs = when {
                sim.isWide -> 1
                sim.isNoBall -> 1 + sim.runsOffBat + sim.possibleRunningRuns
                isWicket -> 0
                else -> sim.runsOffBat + sim.possibleRunningRuns
            }
            if (isWicket) audioEngine.playStumpCrash() else if (runs >= 4) audioEngine.playCrowdRoar() else audioEngine.playBatHit(true)
            val summary = CricketCommentaryEngine.generateDeliveryCommentary(
                bowlerName = if (room.battingUid == room.hostId) (room.guestName ?: "Bowler") else room.hostName,
                batsmanName = if (room.battingUid == room.hostId) room.hostName else (room.guestName ?: "Batter"),
                sim = sim,
                weather = WeatherCondition.NIGHT_LIGHTS
            )
            multiplayerRepo.submitDeliveryOutcome(
                room = room,
                runsScored = runs,
                isWicket = isWicket,
                isExtra = isExtra,
                summary = summary,
                isWideOrNoBall = sim.isWide || sim.isNoBall
            )
        }
    }

    fun cancelWaitingMultiplayerRoom(roomId: String) {
        viewModelScope.launch {
            multiplayerRepo.cancelWaitingRoom(roomId)
            leaveMultiplayerRoomView()
        }
    }

    // --- Settings ---
    fun setGraphicsQuality(quality: GraphicsQuality) = viewModelScope.launch { prefsRepo.setGraphicsQuality(quality) }
    fun setTargetFps(fps: Int) = viewModelScope.launch { prefsRepo.setTargetFps(fps) }
    fun setSoundEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSoundEnabled(enabled) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHapticsEnabled(enabled) }
    fun setCommentaryEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setCommentaryEnabled(enabled) }
    fun setDefaultCamera(cam: CameraAngle) = viewModelScope.launch { prefsRepo.setDefaultCamera(cam) }
    fun setEffectsVolume(volume: Float) {
        audioEngine.effectsVolume = volume
        viewModelScope.launch { prefsRepo.setEffectsVolume(volume) }
    }
    fun setCrowdVolume(volume: Float) {
        audioEngine.crowdVolume = volume
        viewModelScope.launch { prefsRepo.setCrowdVolume(volume) }
    }

    fun getSoundSourceKind(cue: SoundCue): SoundSourceKind = audioEngine.getSoundSourceKind(cue)

    fun previewSound(cue: SoundCue) {
        if (!settings.value.soundEnabled) {
            _statusMessage.value = "Turn on Stadium Sound Effects to preview audio."
            return
        }
        audioEngine.playCue(cue)
    }

    fun importCustomSound(context: Context, cue: SoundCue, uri: Uri) {
        val appCtx = context.applicationContext
        val previousPath = settings.value.customSoundPaths[cue.name]
        viewModelScope.launch {
            when (val res = CustomAudioImporter.importFromUri(appCtx, cue, uri, previousPath)) {
                is AudioImportResult.Success -> {
                    prefsRepo.setCustomSoundPath(cue.name, res.savedPath)
                    _statusMessage.value = "Imported '${res.displayName}' for ${cue.displayLabel}."
                }
                is AudioImportResult.Failure -> {
                    _statusMessage.value = res.reason
                }
            }
        }
    }

    fun resetCustomSound(cue: SoundCue) {
        val existingPath = settings.value.customSoundPaths[cue.name]
        viewModelScope.launch {
            CustomAudioImporter.deleteFileSafely(existingPath)
            prefsRepo.setCustomSoundPath(cue.name, null)
            _statusMessage.value = "Reset ${cue.displayLabel} to default."
        }
    }

    fun resetAllCustomSounds(context: Context) {
        val appCtx = context.applicationContext
        viewModelScope.launch {
            CustomAudioImporter.deleteAllCustomFiles(appCtx)
            prefsRepo.clearAllCustomSounds()
            _statusMessage.value = "All custom sounds cleared."
        }
    }

    fun availableTeams(): List<CricketTeam> {
        val custom = (customTeamsState.value as? CloudUiState.Success)?.data ?: emptyList()
        return DefaultTeamsAndVenues.builtInTeams + custom
    }

    private fun vibrateImpact(ms: Long) {
        if (!settings.value.hapticsEnabled) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(ms)
            }
        } catch (_: Throwable) {}
    }

    fun onAppLifecyclePaused(paused: Boolean) {
        audioEngine.setLifecyclePaused(paused)
    }

    override fun onCleared() {
        super.onCleared()
        animationLoopJob?.cancel()
        roomObserverJob?.cancel()
        audioEngine.release()
    }

    companion object {
        private const val TAG = "ApexCricketVM"
    }
}
