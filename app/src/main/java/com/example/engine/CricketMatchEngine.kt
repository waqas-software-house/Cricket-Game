package com.example.engine

import com.example.data.model.CameraAngle
import com.example.data.model.CricketPlayer
import com.example.data.model.CricketTeam
import com.example.data.model.DeliveryType
import com.example.data.model.DifficultyLevel
import com.example.data.model.FieldPreset
import com.example.data.model.MatchFormat
import com.example.data.model.PitchZone
import com.example.data.model.PlayerRole
import com.example.data.model.ShotType
import com.example.data.model.StadiumVenue
import com.example.data.model.WeatherCondition
import kotlin.math.abs
import kotlin.random.Random

enum class MatchPhase {
    TOSS,
    PRE_DELIVERY,
    BOWLER_RUN_UP,
    BALL_IN_FLIGHT,
    TIMING_WINDOW,
    BALL_PLAYOUT,
    DRS_APPEAL_PROMPT,
    DRS_REVIEW,
    REPLAY_PLAYBACK,
    INNINGS_BREAK,
    MATCH_OVER
}

data class BatterMatchStat(
    val player: CricketPlayer,
    val runs: Int = 0,
    val balls: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val isOut: Boolean = false,
    val dismissalText: String = "not out"
) {
    val strikeRate: Float get() = if (balls == 0) 0f else (runs * 100f) / balls
}

data class BowlerMatchStat(
    val player: CricketPlayer,
    val legalBalls: Int = 0,
    val runsConceded: Int = 0,
    val wickets: Int = 0,
    val maidens: Int = 0,
    val currentOverRuns: Int = 0
) {
    val oversFormatted: String get() = "${legalBalls / 6}.${legalBalls % 6}"
    val economy: Float get() = if (legalBalls == 0) 0f else runsConceded / (legalBalls / 6f)
}

data class HighlightClip(
    val id: String,
    val overBall: String,
    val title: String,
    val commentary: String,
    val runsScored: Int,
    val isWicket: Boolean,
    val speedKph: Float,
    val simulation: SimulatedDelivery
)

data class LiveMatchState(
    val matchId: String,
    val title: String,
    val format: MatchFormat,
    val oversLimit: Int,
    val difficulty: DifficultyLevel,
    val weather: WeatherCondition,
    val venue: StadiumVenue,
    val userTeam: CricketTeam,
    val opponentTeam: CricketTeam,
    val isMultiplayer: Boolean = false,
    val multiplayerRoomId: String? = null,
    val tournamentId: String? = null,
    val phase: MatchPhase = MatchPhase.TOSS,
    val tossWinnerUser: Boolean = true,
    val userBattingNow: Boolean = true,
    val inningsNumber: Int = 1,
    val userTotalRunsInMatch: Int = 0,
    val opponentTotalRunsInMatch: Int = 0,
    val currentRuns: Int = 0,
    val currentWickets: Int = 0,
    val legalBallsBowled: Int = 0,
    val targetScore: Int = 0,
    val firstInningsScore: Int = 0,
    val isFreeHit: Boolean = false,
    val extrasWides: Int = 0,
    val extrasNoBalls: Int = 0,
    val extrasByes: Int = 0,
    val extrasLegByes: Int = 0,
    val userDrsRemaining: Int = 2,
    val aiDrsRemaining: Int = 2,
    val strikerIndex: Int = 0,
    val nonStrikerIndex: Int = 1,
    val nextBatterIndex: Int = 2,
    val currentBowlerIndex: Int = 7,
    val lastBowlerIndex: Int = -1,
    val battingCard: List<BatterMatchStat> = emptyList(),
    val bowlingCard: List<BowlerMatchStat> = emptyList(),
    val recentBalls: List<String> = emptyList(),
    val commentary: String = "Welcome to the stadium! Pitch report looks lively.",
    val outcomeBanner: String? = null,
    val selectedShotType: ShotType = ShotType.GROUND_DRIVE,
    val selectedShotAngleDeg: Float = 22f,
    val selectedDeliveryType: DeliveryType = DeliveryType.FAST_OUTSWING,
    val selectedPitchX: Float = 0.08f,
    val selectedPitchZone: PitchZone = PitchZone.GOOD_LENGTH,
    val fieldPreset: FieldPreset = FieldPreset.BALANCED,
    val customFielders: List<FielderState>? = null,
    val cameraAngle: CameraAngle = CameraAngle.ACTION_STRIKER,
    val activePreImpact: PreImpactTrajectory? = null,
    val activeSimulation: SimulatedDelivery? = null,
    val animTimeSec: Float = 0f,
    val timingProgress: Float = 0f,
    val speedMeterProgress: Float = 0.85f,
    val replaySpeedMultiplier: Float = 0.5f,
    val replayCameraIndex: Int = 0,
    val isAutoReplay: Boolean = false,
    val replayReturnPhase: MatchPhase? = null,
    val isRunningActive: Boolean = false,
    val wantAnotherRun: Boolean = false,
    val completedRunsThisBall: Int = 0,
    val runLegProgress: Float = 0f,
    val isRunOutOnLivePlay: Boolean = false,
    val highlights: List<HighlightClip> = emptyList(),
    val userMatchRuns: Int = 0,
    val userMatchWickets: Int = 0,
    val userSixes: Int = 0,
    val userFours: Int = 0,
    val resultHeadline: String = ""
) {
    val oversString: String get() = "${legalBallsBowled / 6}.${legalBallsBowled % 6}"
    val currentRunRate: Float get() = if (legalBallsBowled == 0) 0f else currentRuns / (legalBallsBowled / 6f)
    val requiredRunRate: Float get() {
        if (targetScore <= 0) return 0f
        val remainingRuns = (targetScore - currentRuns).coerceAtLeast(0)
        val remainingBalls = (oversLimit * 6 - legalBallsBowled).coerceAtLeast(1)
        return remainingRuns / (remainingBalls / 6f)
    }
    val battingTeam: CricketTeam get() = if (userBattingNow) userTeam else opponentTeam
    val bowlingTeam: CricketTeam get() = if (userBattingNow) opponentTeam else userTeam
    val striker: BatterMatchStat? get() = battingCard.getOrNull(strikerIndex)
    val nonStriker: BatterMatchStat? get() = battingCard.getOrNull(nonStrikerIndex)
    val currentBowler: BowlerMatchStat? get() = bowlingCard.getOrNull(currentBowlerIndex)
    val totalExtras: Int get() = extrasWides + extrasNoBalls + extrasByes + extrasLegByes
    val playerOfTheMatchSummary: String get() {
        val bestBat = battingCard.maxByOrNull { it.runs + it.fours * 2 + it.sixes * 4 }
        val bestBowl = bowlingCard.maxByOrNull { it.wickets * 24 - it.runsConceded / 4 }
        val batScore = (bestBat?.runs ?: 0) + (bestBat?.fours ?: 0) * 2 + (bestBat?.sixes ?: 0) * 4
        val bowlScore = (bestBowl?.wickets ?: 0) * 24
        return if (bowlScore > batScore && bestBowl != null && bestBowl.wickets > 0) {
            "${bestBowl.player.name} (${bestBowl.wickets}/${bestBowl.runsConceded})"
        } else if (bestBat != null) {
            "${bestBat.player.name} (${bestBat.runs} off ${bestBat.balls})"
        } else {
            "Team Effort"
        }
    }
    val canCallRunNow: Boolean get() {
        val sim = activeSimulation ?: return false
        return phase == MatchPhase.BALL_PLAYOUT &&
            userBattingNow &&
            sim.canRunBetweenWickets &&
            !isRunOutOnLivePlay &&
            animTimeSec >= sim.ballHitTimeSec &&
            animTimeSec < sim.throwArrivalTimeSec - 0.1f
    }
}

object CricketMatchEngine {

    fun createNewMatch(
        matchId: String,
        format: MatchFormat,
        oversLimit: Int,
        userTeam: CricketTeam,
        opponentTeam: CricketTeam,
        venue: StadiumVenue,
        weather: WeatherCondition,
        difficulty: DifficultyLevel,
        cameraAngle: CameraAngle,
        tournamentId: String? = null
    ): LiveMatchState {
        val drsCount = if (format == MatchFormat.TEST) 3 else 2
        val state = LiveMatchState(
            matchId = matchId,
            title = "${userTeam.shortCode} vs ${opponentTeam.shortCode} • ${format.displayName}",
            format = format,
            oversLimit = oversLimit,
            difficulty = difficulty,
            weather = weather,
            venue = venue,
            userTeam = userTeam,
            opponentTeam = opponentTeam,
            tournamentId = tournamentId,
            userDrsRemaining = drsCount,
            aiDrsRemaining = drsCount,
            cameraAngle = cameraAngle
        )
        return initInningsCards(state, userBat = true)
    }

    fun performToss(state: LiveMatchState, userCalledHeads: Boolean, rng: Random = Random.Default): LiveMatchState {
        val coinHeads = rng.nextBoolean()
        val userWon = coinHeads == userCalledHeads
        return if (userWon) {
            state.copy(
                tossWinnerUser = true,
                commentary = "You won the toss! Choose whether to bat or bowl first."
            )
        } else {
            val aiBatsFirst = state.weather != WeatherCondition.OVERCAST && rng.nextFloat() < 0.6f
            val userBatsFirst = !aiBatsFirst
            val next = initInningsCards(state, userBat = userBatsFirst)
            next.copy(
                tossWinnerUser = false,
                phase = MatchPhase.PRE_DELIVERY,
                commentary = "${state.opponentTeam.name} won the toss and elected to ${if (aiBatsFirst) "bat" else "bowl"} first."
            )
        }
    }

    fun chooseTossDecision(state: LiveMatchState, userBatsFirst: Boolean): LiveMatchState {
        val next = initInningsCards(state, userBat = userBatsFirst)
        return next.copy(
            phase = MatchPhase.PRE_DELIVERY,
            commentary = "Toss decided: ${if (userBatsFirst) state.userTeam.name else state.opponentTeam.name} will bat first!"
        )
    }

    private fun initInningsCards(state: LiveMatchState, userBat: Boolean): LiveMatchState {
        val batSquad = if (userBat) state.userTeam.players else state.opponentTeam.players
        val bowlSquad = if (userBat) state.opponentTeam.players else state.userTeam.players
        val firstBowlerIdx = bowlSquad.indexOfFirst { it.role == PlayerRole.PACE || it.role == PlayerRole.SPIN }
            .takeIf { it >= 0 } ?: (bowlSquad.size - 1).coerceAtLeast(0)
        return state.copy(
            userBattingNow = userBat,
            currentRuns = 0,
            currentWickets = 0,
            legalBallsBowled = 0,
            isFreeHit = false,
            extrasWides = 0,
            extrasNoBalls = 0,
            extrasByes = 0,
            extrasLegByes = 0,
            strikerIndex = 0,
            nonStrikerIndex = 1.coerceAtMost(batSquad.lastIndex),
            nextBatterIndex = 2,
            currentBowlerIndex = firstBowlerIdx,
            lastBowlerIndex = -1,
            battingCard = batSquad.map { BatterMatchStat(it) },
            bowlingCard = bowlSquad.map { BowlerMatchStat(it) },
            recentBalls = emptyList(),
            activePreImpact = null,
            activeSimulation = null,
            outcomeBanner = null,
            isRunningActive = false,
            wantAnotherRun = false,
            completedRunsThisBall = 0,
            runLegProgress = 0f,
            isRunOutOnLivePlay = false
        )
    }

    fun prepareIncomingDelivery(
        state: LiveMatchState,
        speedVarianceFactor: Float = 1.0f,
        userBowlingBonus: Int = 0,
        rng: Random = Random.Default
    ): LiveMatchState {
        val bowlerStat = state.currentBowler ?: return state
        val isDeathOvers = state.format != MatchFormat.TEST && state.legalBallsBowled >= (state.oversLimit * 6 * 0.72f)
        val effectiveFieldPreset = if (state.userBattingNow) {
            when {
                isDeathOvers -> FieldPreset.DEATH
                state.currentWickets <= 1 && state.legalBallsBowled < 24 -> FieldPreset.ATTACKING
                else -> FieldPreset.BALANCED
            }
        } else {
            state.fieldPreset
        }

        val effectiveDelivery = if (state.userBattingNow) {
            if (bowlerStat.player.role == PlayerRole.SPIN) {
                listOf(DeliveryType.OFF_SPIN, DeliveryType.LEG_SPIN, DeliveryType.GOOGLY).random(rng)
            } else if (isDeathOvers) {
                listOf(DeliveryType.YORKER_SPEAR, DeliveryType.OFF_CUTTER, DeliveryType.SLOWER_BALL, DeliveryType.FAST_INSWING).random(rng)
            } else {
                listOf(
                    DeliveryType.FAST_OUTSWING,
                    DeliveryType.FAST_INSWING,
                    DeliveryType.YORKER_SPEAR,
                    DeliveryType.BOUNCER_SHORT,
                    DeliveryType.OFF_CUTTER,
                    DeliveryType.SLOWER_BALL
                ).random(rng)
            }
        } else {
            state.selectedDeliveryType
        }

        val targetX = if (state.userBattingNow) {
            val spread = 1.25f - state.difficulty.aiBowlingAccuracy * 0.55f
            (rng.nextFloat() * 0.40f - 0.14f) * spread
        } else {
            state.selectedPitchX
        }
        val targetZ = if (state.userBattingNow) {
            when {
                isDeathOvers && rng.nextFloat() < 0.55f -> PitchZone.YORKER.targetZ
                effectiveDelivery == DeliveryType.BOUNCER_SHORT -> PitchZone.SHORT.targetZ
                else -> listOf(PitchZone.FULL, PitchZone.GOOD_LENGTH, PitchZone.GOOD_LENGTH, PitchZone.SHORT).random(rng).targetZ
            }
        } else {
            state.selectedPitchZone.targetZ
        }

        val bowlSkill = (bowlerStat.player.bowlingSkill + if (!state.userBattingNow) userBowlingBonus / 4 else 0).coerceIn(40, 99)
        val pre = CricketPhysicsEngine.simulatePreImpact(
            deliveryType = effectiveDelivery,
            targetPitchX = targetX,
            targetPitchZ = targetZ,
            speedVarianceFactor = speedVarianceFactor,
            venue = state.venue,
            weather = state.weather,
            bowlerSkill = bowlSkill
        )

        return state.copy(
            fieldPreset = effectiveFieldPreset,
            activePreImpact = pre
        )
    }

    fun resolveDelivery(
        state: LiveMatchState,
        timingAccuracy01: Float,
        speedVarianceFactor: Float = 1.0f,
        userBattingBonus: Int = 0,
        userBowlingBonus: Int = 0,
        rng: Random = Random.Default
    ): LiveMatchState {
        val strikerStat = state.striker ?: return state
        val bowlerStat = state.currentBowler ?: return state

        val prepared = if (state.activePreImpact != null) {
            state
        } else {
            prepareIncomingDelivery(state, speedVarianceFactor, userBowlingBonus, rng)
        }
        val pre = prepared.activePreImpact ?: return state
        val effectiveFieldPreset = prepared.fieldPreset

        val shotType = if (prepared.userBattingNow) {
            prepared.selectedShotType
        } else {
            chooseAiShotType(prepared, pre.targetPitchZ, rng)
        }

        val shotAngle = if (prepared.userBattingNow) {
            prepared.selectedShotAngleDeg
        } else {
            when (shotType) {
                ShotType.PULL_HOOK -> -72f + (rng.nextFloat() * 18f - 9f)
                ShotType.CUT -> 92f + (rng.nextFloat() * 26f - 13f)
                ShotType.SWEEP_SLOG -> -65f + (rng.nextFloat() * 20f - 10f)
                ShotType.DEFEND, ShotType.LEAVE -> 10f
                else -> (rng.nextFloat() * 140f - 70f)
            }
        }

        val effectiveTiming = if (prepared.userBattingNow) {
            timingAccuracy01
        } else {
            val baseAi = prepared.difficulty.aiTimingSkill
            val jitter = (rng.nextFloat() - 0.5f) * 0.40f
            (baseAi + jitter - (userBowlingBonus * 0.002f)).coerceIn(0.08f, 0.96f)
        }

        val batSkill = (strikerStat.player.battingSkill + if (prepared.userBattingNow) userBattingBonus / 4 else 0).coerceIn(40, 99)
        val bowlSkill = (bowlerStat.player.bowlingSkill + if (!prepared.userBattingNow) userBowlingBonus / 4 else 0).coerceIn(40, 99)

        val sim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = pre.deliveryType,
            targetPitchX = pre.targetPitchX,
            targetPitchZ = pre.targetPitchZ,
            speedVarianceFactor = pre.speedVarianceFactor,
            venue = prepared.venue,
            weather = prepared.weather,
            fieldPreset = effectiveFieldPreset,
            shotType = shotType,
            shotAngleDeg = shotAngle,
            timingAccuracy01 = effectiveTiming,
            batsmanSkill = batSkill,
            bowlerSkill = bowlSkill,
            difficulty = prepared.difficulty,
            isFreeHit = prepared.isFreeHit,
            isLeftHandedBatsman = strikerStat.player.isLeftHanded,
            preComputedPreImpact = pre,
            overrideFielders = prepared.customFielders,
            rng = rng
        )

        val commentary = CricketCommentaryEngine.generateDeliveryCommentary(
            bowlerName = bowlerStat.player.name,
            batsmanName = strikerStat.player.name,
            sim = sim,
            weather = prepared.weather
        )

        // Continue seamlessly from bat impact time when transitioning from TIMING_WINDOW
        val startAnimSec = if (prepared.phase == MatchPhase.TIMING_WINDOW || prepared.phase == MatchPhase.BALL_IN_FLIGHT) {
            (sim.ballHitTimeSec - 0.05f).coerceAtLeast(0f)
        } else {
            0f
        }

        return prepared.copy(
            phase = MatchPhase.BALL_PLAYOUT,
            fieldPreset = effectiveFieldPreset,
            activePreImpact = null,
            activeSimulation = sim,
            animTimeSec = startAnimSec,
            commentary = commentary,
            outcomeBanner = null,
            isRunningActive = false,
            wantAnotherRun = false,
            completedRunsThisBall = 0,
            runLegProgress = 0f,
            isRunOutOnLivePlay = false
        )
    }

    private fun chooseAiShotType(state: LiveMatchState, pitchZ: Float, rng: Random): ShotType {
        if (state.format == MatchFormat.TEST) {
            return when {
                pitchZ > 8.5f -> listOf(ShotType.PULL_HOOK, ShotType.CUT, ShotType.LEAVE, ShotType.DEFEND).random(rng)
                else -> listOf(ShotType.DEFEND, ShotType.DEFEND, ShotType.LEAVE, ShotType.GROUND_DRIVE, ShotType.CUT).random(rng)
            }
        }
        val aggressiveNeeded = state.targetScore > 0 && state.requiredRunRate > 8.5f
        return when {
            pitchZ >= PitchZone.SHORT.targetZ - 0.6f -> listOf(ShotType.PULL_HOOK, ShotType.CUT, ShotType.LOFTED_HIT).random(rng)
            aggressiveNeeded -> listOf(ShotType.LOFTED_HIT, ShotType.LOFTED_HIT, ShotType.GROUND_DRIVE, ShotType.SWEEP_SLOG, ShotType.CUT).random(rng)
            else -> listOf(ShotType.GROUND_DRIVE, ShotType.GROUND_DRIVE, ShotType.CUT, ShotType.LOFTED_HIT, ShotType.PULL_HOOK).random(rng)
        }
    }

    fun applySimulationResult(
        state: LiveMatchState,
        sim: SimulatedDelivery,
        drsOverturnedToNotOut: Boolean = false,
        completedRunningRuns: Int? = null,
        wasRunOut: Boolean = false
    ): LiveMatchState {
        val isExtra = sim.isWide || sim.isNoBall
        val nonRunOutWicket = !drsOverturnedToNotOut &&
            sim.dismissalType != DismissalType.NONE &&
            !sim.isNoBall &&
            (!state.isFreeHit || sim.dismissalType == DismissalType.RUN_OUT)
        val actualOut = wasRunOut || nonRunOutWicket
        val dismissalLabel = when {
            wasRunOut -> DismissalType.RUN_OUT.label
            nonRunOutWicket -> sim.dismissalType.label
            else -> ""
        }

        // Runs completed between wickets: if interactive user running provided count, honor it; else AI uses possibleRunningRuns
        val runBetweenCount = when {
            sim.isWide || sim.isFour || sim.isSix || nonRunOutWicket -> 0
            completedRunningRuns != null -> completedRunningRuns
            else -> sim.possibleRunningRuns
        }

        val batRuns = if (sim.isWide || nonRunOutWicket) 0 else (sim.runsOffBat + runBetweenCount)
        val extraRunsTotal = (if (sim.isWide || sim.isNoBall) 1 else 0) + sim.byesRuns + sim.legByesRuns
        val totalRunsThisBall = batRuns + extraRunsTotal
        // Byes/leg-byes do NOT count against bowler's conceded runs in cricket
        val bowlerConcededDelta = batRuns + (if (sim.isWide || sim.isNoBall) 1 else 0)

        val updatedBatCard = state.battingCard.mapIndexed { idx, stat ->
            if (idx == state.strikerIndex) {
                stat.copy(
                    runs = stat.runs + batRuns,
                    balls = stat.balls + if (sim.isWide) 0 else 1,
                    fours = stat.fours + if (sim.isFour && !sim.isWide) 1 else 0,
                    sixes = stat.sixes + if (sim.isSix && !sim.isWide) 1 else 0,
                    isOut = actualOut,
                    dismissalText = if (actualOut) {
                        if (wasRunOut) "run out" else "$dismissalLabel b ${state.currentBowler?.player?.name ?: ""}"
                    } else "not out"
                )
            } else stat
        }

        val nextLegalBalls = state.legalBallsBowled + if (isExtra) 0 else 1
        val overCompleted = !isExtra && nextLegalBalls > 0 && nextLegalBalls % 6 == 0

        val updatedBowlCard = state.bowlingCard.mapIndexed { idx, stat ->
            if (idx == state.currentBowlerIndex) {
                val newLegal = stat.legalBalls + if (isExtra) 0 else 1
                val newOverRuns = stat.currentOverRuns + bowlerConcededDelta
                val maidenEarned = !isExtra && newLegal % 6 == 0 && newOverRuns == 0
                stat.copy(
                    legalBalls = newLegal,
                    runsConceded = stat.runsConceded + bowlerConcededDelta,
                    wickets = stat.wickets + if (nonRunOutWicket) 1 else 0,
                    maidens = stat.maidens + if (maidenEarned) 1 else 0,
                    currentOverRuns = if (!isExtra && newLegal % 6 == 0) 0 else newOverRuns
                )
            } else stat
        }

        val nextRuns = state.currentRuns + totalRunsThisBall
        val nextWickets = state.currentWickets + if (actualOut) 1 else 0

        val ballTag = when {
            actualOut -> "W"
            sim.isWide -> "Wd"
            sim.isNoBall -> "Nb"
            sim.byesRuns > 0 -> "${sim.byesRuns}B"
            sim.legByesRuns > 0 -> "${sim.legByesRuns}LB"
            sim.isSix -> "6"
            sim.isFour -> "4"
            totalRunsThisBall == 0 -> "•"
            else -> totalRunsThisBall.toString()
        }
        val nextRecent = (state.recentBalls + ballTag).takeLast(12)

        // Strike rotation & Over completion
        var nextStriker = state.strikerIndex
        var nextNonStriker = state.nonStrikerIndex
        var nextBatter = state.nextBatterIndex
        var nextBowler = state.currentBowlerIndex
        var nextLastBowler = state.lastBowlerIndex

        val totalCrossings = batRuns + sim.byesRuns + sim.legByesRuns
        if (actualOut) {
            if (nextBatter < updatedBatCard.size) {
                nextStriker = nextBatter
                nextBatter++
            }
        } else if (totalCrossings % 2 == 1) {
            val tmp = nextStriker
            nextStriker = nextNonStriker
            nextNonStriker = tmp
        }

        if (overCompleted) {
            val tmp = nextStriker
            nextStriker = nextNonStriker
            nextNonStriker = tmp

            nextLastBowler = nextBowler
            val bowlers = updatedBowlCard.indices.filter { idx ->
                idx != nextLastBowler && (updatedBowlCard[idx].player.role == PlayerRole.PACE ||
                    updatedBowlCard[idx].player.role == PlayerRole.SPIN ||
                    updatedBowlCard[idx].player.role == PlayerRole.AR)
            }.ifEmpty { updatedBowlCard.indices.filter { it != nextLastBowler } }
            if (bowlers.isNotEmpty()) {
                nextBowler = bowlers[(nextLegalBalls / 6) % bowlers.size]
            }
        }

        val banner = when {
            wasRunOut -> "OUT! RUN OUT!"
            actualOut -> "OUT! ${sim.dismissalType.label.uppercase()}"
            sim.isSix -> "MAXIMUM SIX!"
            sim.isFour -> "BOUNDARY FOUR!"
            sim.isNoBall -> "NO BALL • FREE HIT NEXT!"
            sim.isWide -> "WIDE +1"
            sim.byesRuns > 0 -> "${sim.byesRuns} BYE"
            sim.legByesRuns > 0 -> "${sim.legByesRuns} LEG BYE"
            totalRunsThisBall > 0 -> "+$totalRunsThisBall RUN${if (totalRunsThisBall > 1) "S" else ""}"
            else -> "DOT BALL"
        }

        val nextHighlights = if (sim.isSix || sim.isFour || actualOut) {
            val clip = HighlightClip(
                id = "hl_${System.currentTimeMillis()}_${nextLegalBalls}",
                overBall = "${nextLegalBalls / 6}.${nextLegalBalls % 6}",
                title = banner,
                commentary = state.commentary,
                runsScored = totalRunsThisBall,
                isWicket = actualOut,
                speedKph = sim.speedKph,
                simulation = sim
            )
            (listOf(clip) + state.highlights).take(25)
        } else state.highlights

        val userRunsInc = if (state.userBattingNow) totalRunsThisBall else 0
        val userWktsInc = if (!state.userBattingNow && actualOut) 1 else 0
        val userSixInc = if (state.userBattingNow && sim.isSix) 1 else 0
        val userFourInc = if (state.userBattingNow && sim.isFour) 1 else 0

        val updatedUserTotal = state.userTotalRunsInMatch + if (state.userBattingNow) totalRunsThisBall else 0
        val updatedOppTotal = state.opponentTotalRunsInMatch + if (!state.userBattingNow) totalRunsThisBall else 0

        var updatedState = state.copy(
            currentRuns = nextRuns,
            currentWickets = nextWickets,
            legalBallsBowled = nextLegalBalls,
            isFreeHit = sim.isNoBall,
            extrasWides = state.extrasWides + if (sim.isWide) 1 else 0,
            extrasNoBalls = state.extrasNoBalls + if (sim.isNoBall) 1 else 0,
            extrasByes = state.extrasByes + sim.byesRuns,
            extrasLegByes = state.extrasLegByes + sim.legByesRuns,
            strikerIndex = nextStriker,
            nonStrikerIndex = nextNonStriker,
            nextBatterIndex = nextBatter,
            currentBowlerIndex = nextBowler,
            lastBowlerIndex = nextLastBowler,
            battingCard = updatedBatCard,
            bowlingCard = updatedBowlCard,
            recentBalls = nextRecent,
            outcomeBanner = banner,
            highlights = nextHighlights,
            isRunningActive = false,
            wantAnotherRun = false,
            completedRunsThisBall = 0,
            runLegProgress = 0f,
            isRunOutOnLivePlay = false,
            userTotalRunsInMatch = updatedUserTotal,
            opponentTotalRunsInMatch = updatedOppTotal,
            userMatchRuns = state.userMatchRuns + userRunsInc,
            userMatchWickets = state.userMatchWickets + userWktsInc,
            userSixes = state.userSixes + userSixInc,
            userFours = state.userFours + userFourInc
        )

        val maxBalls = state.oversLimit * 6
        val inningsEnded = nextWickets >= 10 || nextLegalBalls >= maxBalls ||
            (state.inningsNumber == state.format.maxInnings && state.targetScore > 0 && nextRuns >= state.targetScore)

        if (inningsEnded) {
            if (state.inningsNumber < state.format.maxInnings) {
                val nextTarget = if (state.inningsNumber == 1) nextRuns + 1 else (updatedOppTotal - updatedUserTotal + 1).coerceAtLeast(1)
                updatedState = updatedState.copy(
                    phase = MatchPhase.INNINGS_BREAK,
                    firstInningsScore = if (state.inningsNumber == 1) nextRuns else state.firstInningsScore,
                    targetScore = nextTarget,
                    commentary = "End of Innings ${state.inningsNumber}: ${state.battingTeam.name} finish on $nextRuns/$nextWickets."
                )
            } else {
                val headline = computeMatchResultHeadline(updatedState)
                updatedState = updatedState.copy(
                    phase = MatchPhase.MATCH_OVER,
                    resultHeadline = headline,
                    commentary = headline
                )
            }
        } else {
            updatedState = updatedState.copy(phase = MatchPhase.PRE_DELIVERY)
        }

        return updatedState
    }

    fun startNextInnings(state: LiveMatchState): LiveMatchState {
        val nextInningsNum = state.inningsNumber + 1
        val nextUserBat = !state.userBattingNow
        val reset = initInningsCards(state, userBat = nextUserBat)
        return reset.copy(
            inningsNumber = nextInningsNum,
            phase = MatchPhase.PRE_DELIVERY,
            commentary = "Innings $nextInningsNum underway! Target: ${state.targetScore} runs."
        )
    }

    fun declareTestInnings(state: LiveMatchState): LiveMatchState {
        if (state.format != MatchFormat.TEST) return state
        return if (state.inningsNumber < state.format.maxInnings) {
            val nextTarget = if (state.inningsNumber == 1) state.currentRuns + 1 else state.targetScore
            state.copy(
                phase = MatchPhase.INNINGS_BREAK,
                firstInningsScore = if (state.inningsNumber == 1) state.currentRuns else state.firstInningsScore,
                targetScore = nextTarget,
                commentary = "${state.battingTeam.name} declare on ${state.currentRuns}/${state.currentWickets}!"
            )
        } else {
            val headline = computeMatchResultHeadline(state)
            state.copy(
                phase = MatchPhase.MATCH_OVER,
                resultHeadline = headline
            )
        }
    }

    fun simulateRemainingOvers(state: LiveMatchState, oversToSim: Int = 1, rng: Random = Random.Default): LiveMatchState {
        var cur = state
        val startOver = cur.legalBallsBowled / 6
        val targetBalls = ((startOver + oversToSim) * 6).coerceAtMost(cur.oversLimit * 6)
        var safety = 0
        while (cur.phase == MatchPhase.PRE_DELIVERY && cur.legalBallsBowled < targetBalls && safety < 40) {
            safety++
            val timing = (0.45f + rng.nextFloat() * 0.45f).coerceIn(0.15f, 0.95f)
            val simmed = resolveDelivery(cur, timingAccuracy01 = timing, rng = rng)
            val sim = simmed.activeSimulation ?: break
            cur = applySimulationResult(simmed, sim)
        }
        return cur
    }

    private fun computeMatchResultHeadline(state: LiveMatchState): String {
        return when {
            state.userTotalRunsInMatch > state.opponentTotalRunsInMatch -> {
                val margin = state.userTotalRunsInMatch - state.opponentTotalRunsInMatch
                if (state.userBattingNow) {
                    "${state.userTeam.name} win by ${10 - state.currentWickets} wickets!"
                } else {
                    "${state.userTeam.name} win by $margin runs!"
                }
            }
            state.opponentTotalRunsInMatch > state.userTotalRunsInMatch -> {
                val margin = state.opponentTotalRunsInMatch - state.userTotalRunsInMatch
                if (!state.userBattingNow) {
                    "${state.opponentTeam.name} win by ${10 - state.currentWickets} wickets!"
                } else {
                    "${state.opponentTeam.name} win by $margin runs!"
                }
            }
            else -> "Match Tied! What a thriller!"
        }
    }
}
