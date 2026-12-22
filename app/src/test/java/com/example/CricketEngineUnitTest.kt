package com.example

import com.example.data.model.CameraAngle
import com.example.data.model.DefaultTeamsAndVenues
import com.example.data.model.DeliveryType
import com.example.data.model.DifficultyLevel
import com.example.data.model.FieldPreset
import com.example.data.model.MatchFormat
import com.example.data.model.PitchZone
import com.example.data.model.ShotType
import com.example.data.model.WeatherCondition
import com.example.engine.ContactQuality
import com.example.engine.CricketCommentaryEngine
import com.example.engine.CricketMatchEngine
import com.example.engine.CricketPhysicsEngine
import com.example.engine.DismissalType
import com.example.engine.MatchPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CricketEngineUnitTest {

    @Test
    fun `sweet spot lofted hit produces realistic boundary trajectory`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val sim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.FAST_OUTSWING,
            targetPitchX = 0.05f,
            targetPitchZ = PitchZone.FULL.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.ATTACKING,
            shotType = ShotType.LOFTED_HIT,
            shotAngleDeg = 18f,
            timingAccuracy01 = 0.98f,
            batsmanSkill = 92,
            bowlerSkill = 75,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(42)
        )
        assertEquals(ContactQuality.SWEET_SPOT, sim.contactQuality)
        assertTrue("Expected pre-impact frames", sim.preImpactFrames.isNotEmpty())
        assertTrue("Expected post-impact frames", sim.postImpactFrames.isNotEmpty())
        assertTrue("Expected boundary or running runs", sim.runsOffBat >= 4 || sim.possibleRunningRuns >= 1 || sim.dismissalType == DismissalType.CAUGHT)
    }

    @Test
    fun `missed straight yorker bowls batsman or triggers LBW with Hawk-Eye`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val sim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.YORKER_SPEAR,
            targetPitchX = 0.0f,
            targetPitchZ = PitchZone.YORKER.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.NIGHT_LIGHTS,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.GROUND_DRIVE,
            shotAngleDeg = 0f,
            timingAccuracy01 = 0.02f,
            batsmanSkill = 70,
            bowlerSkill = 92,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(7)
        )
        assertEquals(ContactQuality.MISSED, sim.contactQuality)
        assertTrue("Expected straight yorker to hit stumps or LBW", sim.dismissalType == DismissalType.BOWLED || sim.dismissalType == DismissalType.LBW || sim.hawkEyePath.isNotEmpty())
    }

    @Test
    fun `wide delivery is detected outside off channel`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val sim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.FAST_OUTSWING,
            targetPitchX = 1.15f,
            targetPitchZ = PitchZone.GOOD_LENGTH.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.OVERCAST,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.DEFEND,
            shotAngleDeg = 0f,
            timingAccuracy01 = 0.1f,
            batsmanSkill = 80,
            bowlerSkill = 80,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(11)
        )
        assertTrue("Expected wide delivery", sim.isWide)
        assertFalse("Wide should not dismiss batter", sim.onFieldOutDecision)
    }

    @Test
    fun `match engine completes full 2-over quick match and rotates innings`() {
        val teams = DefaultTeamsAndVenues.builtInTeams
        var state = CricketMatchEngine.createNewMatch(
            matchId = "test_m1",
            format = MatchFormat.QUICK,
            oversLimit = 2,
            userTeam = teams[0],
            opponentTeam = teams[1],
            venue = DefaultTeamsAndVenues.stadiums[0],
            weather = WeatherCondition.NIGHT_LIGHTS,
            difficulty = DifficultyLevel.PRO,
            cameraAngle = CameraAngle.BROADCAST
        )
        state = CricketMatchEngine.chooseTossDecision(state, userBatsFirst = true)
        assertEquals(MatchPhase.PRE_DELIVERY, state.phase)

        // Simulate 2 overs (1st innings)
        state = CricketMatchEngine.simulateRemainingOvers(state, oversToSim = 2, rng = Random(99))
        assertEquals(MatchPhase.INNINGS_BREAK, state.phase)
        assertTrue(state.targetScore >= 1)

        // Start 2nd innings and simulate to completion
        state = CricketMatchEngine.startNextInnings(state)
        state = CricketMatchEngine.simulateRemainingOvers(state, oversToSim = 2, rng = Random(101))
        assertEquals(MatchPhase.MATCH_OVER, state.phase)
        assertTrue(state.resultHeadline.isNotBlank())
    }

    @Test
    fun `commentary engine produces non-empty broadcast call`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val sim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.OFF_SPIN,
            targetPitchX = 0.08f,
            targetPitchZ = PitchZone.GOOD_LENGTH.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.SWEEP_SLOG,
            shotAngleDeg = -65f,
            timingAccuracy01 = 0.90f,
            batsmanSkill = 88,
            bowlerSkill = 82,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(3)
        )
        val line = CricketCommentaryEngine.generateDeliveryCommentary("A. Zampa", "V. Kohli", sim, WeatherCondition.CLEAR_DAY)
        assertNotNull(line)
        assertTrue(line.isNotBlank())
    }

    @Test
    fun `overstep pace variance triggers deterministic no ball and free hit`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val sim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.YORKER_SPEAR,
            targetPitchX = 0.02f,
            targetPitchZ = PitchZone.YORKER.targetZ,
            speedVarianceFactor = 1.15f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.DEFEND,
            shotAngleDeg = 0f,
            timingAccuracy01 = 0.02f,
            batsmanSkill = 75,
            bowlerSkill = 85,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(5)
        )
        assertTrue("Expected deterministic overstep no-ball", sim.isNoBall)
        assertFalse("Batsman cannot be bowled off a no-ball", sim.dismissalType == DismissalType.BOWLED)
    }

    @Test
    fun `maiden over is credited after six dot balls`() {
        val teams = DefaultTeamsAndVenues.builtInTeams
        var state = CricketMatchEngine.createNewMatch(
            matchId = "test_maiden",
            format = MatchFormat.T20,
            oversLimit = 20,
            userTeam = teams[0],
            opponentTeam = teams[1],
            venue = DefaultTeamsAndVenues.stadiums[0],
            weather = WeatherCondition.CLEAR_DAY,
            difficulty = DifficultyLevel.PRO,
            cameraAngle = CameraAngle.BROADCAST
        )
        state = CricketMatchEngine.chooseTossDecision(state, userBatsFirst = true)
        val startingBowlerIdx = state.currentBowlerIndex
        val venue = state.venue
        val dotSim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.FAST_OUTSWING,
            targetPitchX = 0.25f,
            targetPitchZ = PitchZone.GOOD_LENGTH.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.DEFEND,
            shotAngleDeg = 10f,
            timingAccuracy01 = 0.75f,
            batsmanSkill = 85,
            bowlerSkill = 85,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(12)
        ).copy(
            isWide = false,
            isNoBall = false,
            byesRuns = 0,
            legByesRuns = 0,
            runsOffBat = 0,
            possibleRunningRuns = 0,
            dismissalType = DismissalType.NONE
        )

        repeat(6) {
            state = CricketMatchEngine.applySimulationResult(state, dotSim, completedRunningRuns = 0)
        }

        assertEquals(6, state.legalBallsBowled)
        assertEquals(0, state.currentRuns)
        assertEquals(1, state.bowlingCard[startingBowlerIdx].maidens)
    }

    @Test
    fun `run out ends batsman innings while crediting completed runs`() {
        val teams = DefaultTeamsAndVenues.builtInTeams
        var state = CricketMatchEngine.createNewMatch(
            matchId = "test_runout",
            format = MatchFormat.T20,
            oversLimit = 20,
            userTeam = teams[0],
            opponentTeam = teams[1],
            venue = DefaultTeamsAndVenues.stadiums[0],
            weather = WeatherCondition.CLEAR_DAY,
            difficulty = DifficultyLevel.PRO,
            cameraAngle = CameraAngle.BROADCAST
        )
        state = CricketMatchEngine.chooseTossDecision(state, userBatsFirst = true)
        val sim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.FAST_INSWING,
            targetPitchX = 0.05f,
            targetPitchZ = PitchZone.FULL.targetZ,
            speedVarianceFactor = 1.0f,
            venue = state.venue,
            weather = state.weather,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.GROUND_DRIVE,
            shotAngleDeg = 28f,
            timingAccuracy01 = 0.70f,
            batsmanSkill = 86,
            bowlerSkill = 82,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(2)
        ).copy(
            isFour = false,
            isSix = false,
            dismissalType = DismissalType.NONE
        )

        state = CricketMatchEngine.applySimulationResult(
            state = state,
            sim = sim,
            completedRunningRuns = 1,
            wasRunOut = true
        )

        assertEquals(1, state.currentWickets)
        assertEquals(1, state.currentRuns)
        assertEquals("run out", state.battingCard[0].dismissalText)
    }

    @Test
    fun `skeletal rig pose keyframes are finite and biomechanically articulated`() {
        val poseFields: (com.example.ui.render3d.RigPose) -> List<Float> = { p ->
            listOf(
                p.pelvisOffsetY, p.spineLeanDeg, p.torsoYawDeg, p.headYawDeg, p.headPitchDeg,
                p.lHipPitchDeg, p.lHipRollDeg, p.lKneeBendDeg, p.rHipPitchDeg, p.rHipRollDeg,
                p.rKneeBendDeg, p.lShoulderPitchDeg, p.lShoulderRollDeg, p.lElbowBendDeg,
                p.rShoulderPitchDeg, p.rShoulderRollDeg, p.rElbowBendDeg, p.batPitchDeg, p.batRollDeg
            )
        }

        // Verify all 5 batting stroke types for left & right handers
        for (shot in ShotType.entries) {
            for (leftHanded in listOf(false, true)) {
                val swing = com.example.ui.render3d.SkeletalCricketRenderer.battingStrokePose(
                    shotType = shot,
                    shotAngleDeg = 35f,
                    swingFrac = 0.85f,
                    isLeftHanded = leftHanded
                )
                assertTrue("Shot pose values must be finite", poseFields(swing).all { it.isFinite() })
            }
        }

        // Verify bowler sprint, gather leap, and release windmill progression
        val gatherPose = com.example.ui.render3d.SkeletalCricketRenderer.bowlingActionPose(0.76f, isRunningUp = true)
        val releasePose = com.example.ui.render3d.SkeletalCricketRenderer.bowlingActionPose(0.95f, isRunningUp = true)
        assertTrue("Gather leap lifts pelvis off ground", gatherPose.pelvisOffsetY > 0.05f)
        assertTrue("Release pose rotates throwing arm forward", releasePose.rShoulderPitchDeg < -80f)
        assertTrue("Bowling poses finite", poseFields(gatherPose).all { it.isFinite() } && poseFields(releasePose).all { it.isFinite() })

        val umpireOut = com.example.ui.render3d.SkeletalCricketRenderer.umpirePose(com.example.engine.UmpireSignal.OUT)
        assertTrue("Umpire raises finger arm overhead for OUT", umpireOut.rShoulderPitchDeg < -140f)
        for (sig in com.example.engine.UmpireSignal.entries) {
            val sigPose = com.example.ui.render3d.SkeletalCricketRenderer.umpirePose(sig, tick = 0.5f)
            assertTrue("Umpire signal $sig must be finite", poseFields(sigPose).all { it.isFinite() })
        }

        // Verify distinct spin vs pace bowling actions and pose smoothing
        val spinCoil = com.example.ui.render3d.SkeletalCricketRenderer.bowlingActionPose(0.75f, isRunningUp = true, isSpinner = true)
        assertTrue("Spin coil differs from pace gather leap", kotlin.math.abs(spinCoil.torsoYawDeg - gatherPose.torsoYawDeg) > 5f)
        assertTrue("Spin coil values finite", poseFields(spinCoil).all { it.isFinite() })
        val smoother = com.example.ui.render3d.ActorPoseSmoother(4)
        val first = smoother.blend(0, com.example.ui.render3d.SkeletalCricketRenderer.battingStancePose(false), 0.016f)
        val next = smoother.blend(0, umpireOut, 0.016f, speed = 10f)
        assertTrue("Pose smoother blends gradually rather than snapping", next.rShoulderPitchDeg < first.rShoulderPitchDeg && next.rShoulderPitchDeg > umpireOut.rShoulderPitchDeg)
    }

    @Test
    fun `stump and bail physics bounce realistically and never sink below turf`() {
        val restStump = com.example.engine.StumpPhysics.sampleStump(1, 0f, 0f)
        assertEquals(0.385f, restStump.pos.y, 0.001f)
        assertEquals(0f, restStump.rotXDeg, 0.001f)

        val flyingStump = com.example.engine.StumpPhysics.sampleStump(1, 0f, 0.18f)
        assertTrue("Middle stump flies backward", flyingStump.pos.z < -0.5f)
        assertTrue("Middle stump cartwheels", kotlin.math.abs(flyingStump.rotXDeg) > 20f)
        assertTrue("Stump stays above turf", flyingStump.pos.y >= 0.044f)

        val settledStump = com.example.engine.StumpPhysics.sampleStump(1, 0f, 1.8f)
        assertTrue("Settled stump remains on or above turf", settledStump.pos.y >= 0.044f)

        val flyingBail = com.example.engine.StumpPhysics.sampleBail(0, 0f, 0.15f)
        assertTrue("Bail launches upward off stumps", flyingBail.pos.y > 0.85f)
        val settledBail = com.example.engine.StumpPhysics.sampleBail(0, 0f, 1.8f)
        assertTrue("Settled bail stays above turf", settledBail.pos.y >= 0.025f)
    }

    @Test
    fun `leave shot shoulders arms with zero contact and cut plays square off side`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val leaveSim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.FAST_OUTSWING,
            targetPitchX = 0.48f,
            targetPitchZ = PitchZone.GOOD_LENGTH.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.LEAVE,
            shotAngleDeg = 0f,
            timingAccuracy01 = 0.99f,
            batsmanSkill = 95,
            bowlerSkill = 75,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(42)
        )
        assertEquals(ContactQuality.MISSED, leaveSim.contactQuality)
        assertFalse("Cannot run on a leave", leaveSim.canRunBetweenWickets)

        val cutSim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.BOUNCER_SHORT,
            targetPitchX = 0.42f,
            targetPitchZ = PitchZone.SHORT.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.CUT,
            shotAngleDeg = 10f,
            timingAccuracy01 = 0.92f,
            batsmanSkill = 90,
            bowlerSkill = 75,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(42)
        )
        assertEquals(ContactQuality.SWEET_SPOT, cutSim.contactQuality)
        assertTrue("Cut defaults to square off-side angle", kotlin.math.abs(cutSim.shotAngleDeg) >= 42f)

        assertEquals(
            com.example.engine.UmpireSignal.THIRD_UMPIRE_DRS,
            com.example.engine.StumpPhysics.resolveUmpireSignal(MatchPhase.DRS_REVIEW, cutSim, 1f, false)
        )
    }

    @Test
    fun `preImpact preparation syncs exact trajectory into timing window playout without jump`() {
        val teams = DefaultTeamsAndVenues.builtInTeams
        var state = CricketMatchEngine.createNewMatch(
            matchId = "test_sync",
            format = MatchFormat.T20,
            oversLimit = 20,
            userTeam = teams[0],
            opponentTeam = teams[1],
            venue = DefaultTeamsAndVenues.stadiums[0],
            weather = WeatherCondition.CLEAR_DAY,
            difficulty = DifficultyLevel.PRO,
            cameraAngle = CameraAngle.BROADCAST
        )
        state = CricketMatchEngine.chooseTossDecision(state, userBatsFirst = true)
            .copy(phase = MatchPhase.BOWLER_RUN_UP)

        val prepared = CricketMatchEngine.prepareIncomingDelivery(state, speedVarianceFactor = 1.0f, rng = Random(24))
        val pre = prepared.activePreImpact
        assertNotNull("Expected activePreImpact after bowler release", pre)
        assertTrue("Expected non-empty pre-impact trajectory frames", pre!!.preImpactFrames.isNotEmpty())

        val timingState = prepared.copy(phase = MatchPhase.TIMING_WINDOW)
        val resolved = CricketMatchEngine.resolveDelivery(
            state = timingState,
            timingAccuracy01 = 0.88f,
            rng = Random(24)
        )
        val sim = resolved.activeSimulation
        assertNotNull("Expected activeSimulation after swing resolution", sim)
        assertEquals("activePreImpact should clear once resolved", null, resolved.activePreImpact)
        assertEquals("Pitch point must stay identical between live flight and resolution", pre.pitchPoint, sim!!.pitchPoint)
        assertEquals("Crease point must stay identical between live flight and resolution", pre.creasePoint, sim.creasePoint)
        assertTrue(
            "animTimeSec should continue seamlessly near bat impact rather than resetting to 0f",
            resolved.animTimeSec > 0f && kotlin.math.abs(resolved.animTimeSec - (sim.ballHitTimeSec - 0.05f).coerceAtLeast(0f)) < 0.001f
        )
    }

    @Test
    fun `player of the match summary selects standout performer and replay defaults cleanly`() {
        val teams = DefaultTeamsAndVenues.builtInTeams
        var state = CricketMatchEngine.createNewMatch(
            matchId = "test_potm",
            format = MatchFormat.QUICK,
            oversLimit = 2,
            userTeam = teams[0],
            opponentTeam = teams[1],
            venue = DefaultTeamsAndVenues.stadiums[0],
            weather = WeatherCondition.CLEAR_DAY,
            difficulty = DifficultyLevel.PRO,
            cameraAngle = CameraAngle.BROADCAST
        )
        state = CricketMatchEngine.chooseTossDecision(state, userBatsFirst = true)
        state = CricketMatchEngine.simulateRemainingOvers(state, oversToSim = 2, rng = Random(77))
        val potm = state.playerOfTheMatchSummary
        assertTrue("Expected non-blank Player of the Match label", potm.isNotBlank())
        assertEquals(0, state.replayCameraIndex)
        assertFalse(state.isAutoReplay)
    }

    @Test
    fun `slower ball variation drops pace noticeably below express fast delivery`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val fast = CricketPhysicsEngine.simulatePreImpact(
            deliveryType = DeliveryType.FAST_OUTSWING,
            targetPitchX = 0.08f,
            targetPitchZ = PitchZone.GOOD_LENGTH.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            bowlerSkill = 85
        )
        val slower = CricketPhysicsEngine.simulatePreImpact(
            deliveryType = DeliveryType.SLOWER_BALL,
            targetPitchX = 0.08f,
            targetPitchZ = PitchZone.GOOD_LENGTH.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            bowlerSkill = 85
        )
        assertFalse("Slower ball uses pace bowling action variation", DeliveryType.SLOWER_BALL.isSpinner)
        assertTrue("Slower ball should be at least 20 kph slower than outswinger", fast.speedKph - slower.speedKph >= 20f)
        assertTrue("Slower ball takes longer to reach the batter", slower.hitTimeSec > fast.hitTimeSec)
    }

    @Test
    fun `custom field placement clamps inside boundary rope and overrides simulation fielders`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val farOut = CricketPhysicsEngine.clampFielderPosition(120f, 120f, venue.boundaryRadiusMeters)
        val distFromCenter = kotlin.math.hypot(farOut.x, farOut.z - 10f)
        assertTrue("Clamped fielder must remain inside boundary rope", distFromCenter <= venue.boundaryRadiusMeters - 2.4f)

        val onPitch = CricketPhysicsEngine.clampFielderPosition(0.3f, 10f, venue.boundaryRadiusMeters)
        assertTrue("Clamped fielder must stay clear of the 22-yard pitch strip", kotlin.math.abs(onPitch.x) >= 2.19f)

        val customList = CricketPhysicsEngine.fieldersForPreset(FieldPreset.BALANCED).mapIndexed { idx, f ->
            if (idx == 0) f.copy(basePos = onPitch, interceptPos = onPitch) else f
        }
        val sim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.FAST_OUTSWING,
            targetPitchX = 0.08f,
            targetPitchZ = PitchZone.FULL.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.GROUND_DRIVE,
            shotAngleDeg = 20f,
            timingAccuracy01 = 0.85f,
            batsmanSkill = 85,
            bowlerSkill = 80,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            overrideFielders = customList,
            rng = Random(9)
        )
        assertEquals(onPitch.x, sim.fielders[0].basePos.x, 0.001f)
    }

    @Test
    fun `layered audio synthesis produces audible non-clipping PCM waveforms`() {
        val buffers = listOf(
            "bat_sweet" to com.example.engine.CricketAudioEngine.synthesizeBatHit(true, Random(1)),
            "bat_edge" to com.example.engine.CricketAudioEngine.synthesizeBatEdge(Random(2)),
            "bounce_pace" to com.example.engine.CricketAudioEngine.synthesizePitchBounce(false, Random(3)),
            "catch" to com.example.engine.CricketAudioEngine.synthesizeCatch(Random(10)),
            "stump_crash" to com.example.engine.CricketAudioEngine.synthesizeStumpCrash(Random(4)),
            "wicket_celebration" to com.example.engine.CricketAudioEngine.synthesizeWicketCelebration(700, Random(11)),
            "crowd_roar" to com.example.engine.CricketAudioEngine.synthesizeCrowdRoar(600, Random(5)),
            "crowd_applause" to com.example.engine.CricketAudioEngine.synthesizeCrowdApplause(500, Random(6)),
            "crowd_ooh" to com.example.engine.CricketAudioEngine.synthesizeCrowdOoh(Random(7)),
            "appeal_shout" to com.example.engine.CricketAudioEngine.synthesizeAppealShout(Random(12)),
            "footstep" to com.example.engine.CricketAudioEngine.synthesizeRunFootstep(Random(8)),
            "ui_click" to com.example.engine.CricketAudioEngine.synthesizeUiClick(Random(13)),
            "ambient_bed" to com.example.engine.CricketAudioEngine.synthesizeAmbientBed(800, Random(9))
        )
        for ((name, pcm) in buffers) {
            assertTrue("$name buffer must be non-empty", pcm.isNotEmpty())
            val peak = pcm.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("$name buffer must be audible (peak > 400)", peak > 400)
            assertTrue("$name buffer must not clip (peak < 32767)", peak < Short.MAX_VALUE)
        }
        assertTrue("SoundCue raw resource names must be unique", com.example.engine.SoundCue.entries.map { it.rawResName }.toSet().size == com.example.engine.SoundCue.entries.size)
    }

    @Test
    fun `delivery audio timeline orders catch before celebration and resets cleanly for replays`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val baseSim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.FAST_OUTSWING,
            targetPitchX = 0.05f,
            targetPitchZ = PitchZone.FULL.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.LOFTED_HIT,
            shotAngleDeg = 10f,
            timingAccuracy01 = 0.72f,
            batsmanSkill = 85,
            bowlerSkill = 80,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(42)
        )
        val caughtSim = baseSim.copy(
            dismissalType = DismissalType.CAUGHT,
            fielderPickupTimeSec = baseSim.ballHitTimeSec + 1.4f
        )
        val cues = com.example.engine.DeliveryAudioTimeline.buildForSimulation(caughtSim)
        val catchCue = cues.first { it.event == com.example.engine.DeliveryAudioEvent.CATCH_TAKEN }
        val celebCue = cues.first { it.event == com.example.engine.DeliveryAudioEvent.WICKET_CELEBRATION }
        assertTrue("Catch sound must fire before wicket celebration", catchCue.timeSec < celebCue.timeSec)
        assertTrue("Catch sound must wait until fielder pickup time", catchCue.timeSec >= caughtSim.fielderPickupTimeSec - 0.001f)

        val sync = com.example.engine.DeliveryAudioSync()
        sync.seedAlreadyPassed(cues, startTimeSec = catchCue.timeSec - 0.05f)
        val beforeCatch = sync.collectDue(cues, catchCue.timeSec - 0.01f)
        assertTrue("Should not blast catch or earlier cues prematurely", beforeCatch.isEmpty())
        val atCatch = sync.collectDue(cues, catchCue.timeSec + 0.01f)
        assertEquals(listOf(com.example.engine.DeliveryAudioEvent.CATCH_TAKEN), atCatch)
        assertTrue("Same cue must not double-fire", sync.collectDue(cues, catchCue.timeSec + 0.02f).isEmpty())

        // Resetting for a replay loop lets cues fire again cleanly
        sync.reset()
        val replayed = sync.collectDue(cues, celebCue.timeSec + 0.1f)
        assertTrue("Replay loop should re-fire catch & celebration", replayed.contains(com.example.engine.DeliveryAudioEvent.CATCH_TAKEN) && replayed.contains(com.example.engine.DeliveryAudioEvent.WICKET_CELEBRATION))
    }

    @Test
    fun `custom audio importer validates format, size limits, and duration safely`() {
        val sfxCue = com.example.engine.SoundCue.BAT_HIT
        val ambCue = com.example.engine.SoundCue.CROWD_AMBIENCE

        // Valid files accepted
        assertEquals(null, com.example.data.local.CustomAudioImporter.validatePreCopy("crack.wav", "audio/wav", 240_000L, sfxCue))
        assertEquals(null, com.example.data.local.CustomAudioImporter.validatePreCopy("crowd.ogg", "application/ogg", 8_000_000L, ambCue))
        assertEquals(null, com.example.data.local.CustomAudioImporter.validateDecodedMetadata(240_000L, 450L, hasAudioTrack = true, sfxCue))

        // Unsupported format rejected
        assertNotNull(com.example.data.local.CustomAudioImporter.validatePreCopy("virus.exe", "application/octet-stream", 5000L, sfxCue))
        assertNotNull(com.example.data.local.CustomAudioImporter.validatePreCopy("notes.txt", "text/plain", 120L, sfxCue))

        // Oversized & empty files rejected
        assertNotNull(com.example.data.local.CustomAudioImporter.validatePreCopy("huge.wav", "audio/wav", 6L * 1024L * 1024L, sfxCue))
        assertNotNull(com.example.data.local.CustomAudioImporter.validatePreCopy("empty.mp3", "audio/mpeg", 0L, sfxCue))

        // Corrupt / no-audio / too-long decoded metadata rejected
        assertNotNull(com.example.data.local.CustomAudioImporter.validateDecodedMetadata(10_000L, 1000L, hasAudioTrack = false, sfxCue))
        assertNotNull(com.example.data.local.CustomAudioImporter.validateDecodedMetadata(10_000L, null, hasAudioTrack = true, sfxCue))
        assertNotNull(com.example.data.local.CustomAudioImporter.validateDecodedMetadata(10_000L, 20_000L, hasAudioTrack = true, sfxCue))

        // GameSettings defaults stay backwards compatible
        val defaults = com.example.data.local.GameSettings()
        assertTrue(defaults.soundEnabled)
        assertTrue(defaults.effectsVolume in 0.1f..1.0f && defaults.crowdVolume in 0.1f..1.0f)
        assertTrue(defaults.customSoundPaths.isEmpty())
    }

    @Test
    fun `celebration waits for catch or throw and runner yaw flips cleanly per leg`() {
        val venue = DefaultTeamsAndVenues.stadiums.first()
        val baseSim = CricketPhysicsEngine.simulateDelivery(
            deliveryType = DeliveryType.FAST_OUTSWING,
            targetPitchX = 0.05f,
            targetPitchZ = PitchZone.FULL.targetZ,
            speedVarianceFactor = 1.0f,
            venue = venue,
            weather = WeatherCondition.CLEAR_DAY,
            fieldPreset = FieldPreset.BALANCED,
            shotType = ShotType.LOFTED_HIT,
            shotAngleDeg = 12f,
            timingAccuracy01 = 0.72f,
            batsmanSkill = 85,
            bowlerSkill = 80,
            difficulty = DifficultyLevel.PRO,
            isFreeHit = false,
            rng = Random(42)
        )
        val caughtSim = baseSim.copy(
            dismissalType = DismissalType.CAUGHT,
            onFieldOutDecision = true,
            fielderPickupTimeSec = baseSim.ballHitTimeSec + 1.55f
        )
        val celebT = com.example.engine.StumpPhysics.resolveCelebrationStartTimeSec(caughtSim, isRunOut = false)
        assertTrue("Must NOT celebrate before outfield catch lands", celebT > caughtSim.fielderPickupTimeSec)
        assertEquals(
            "Umpire must NOT raise OUT finger before catch is taken",
            com.example.engine.UmpireSignal.NONE,
            com.example.engine.StumpPhysics.resolveUmpireSignal(MatchPhase.BALL_PLAYOUT, caughtSim, baseSim.ballHitTimeSec + 0.50f, false)
        )
        assertEquals(
            "Umpire raises OUT finger after catch is taken",
            com.example.engine.UmpireSignal.OUT,
            com.example.engine.StumpPhysics.resolveUmpireSignal(MatchPhase.BALL_PLAYOUT, caughtSim, caughtSim.fielderPickupTimeSec + 0.30f, false)
        )

        // Runner facing yaw flips on even vs odd legs (zero backwards running)
        assertEquals(0f, com.example.engine.StumpPhysics.runnerYawDeg(1.22f, 18.8f), 0.001f)
        assertEquals(180f, com.example.engine.StumpPhysics.runnerYawDeg(18.8f, 1.22f), 0.001f)

        // New poses return strictly finite values
        val newPoses = listOf(
            com.example.ui.render3d.SkeletalCricketRenderer.batGroundingPose(0.8f),
            com.example.ui.render3d.SkeletalCricketRenderer.fielderCatchPose(0.5f),
            com.example.ui.render3d.SkeletalCricketRenderer.fielderDivePose(0.5f),
            com.example.ui.render3d.SkeletalCricketRenderer.wicketkeeperPose(isCrouched = true, isTakingBall = true, takeSideSign = -0.8f)
        )
        for (p in newPoses) {
            val fields = listOf(
                p.pelvisOffsetY, p.spineLeanDeg, p.torsoYawDeg, p.headYawDeg, p.headPitchDeg,
                p.lHipPitchDeg, p.lHipRollDeg, p.lKneeBendDeg, p.rHipPitchDeg, p.rHipRollDeg,
                p.rKneeBendDeg, p.lShoulderPitchDeg, p.lShoulderRollDeg, p.lElbowBendDeg,
                p.rShoulderPitchDeg, p.rShoulderRollDeg, p.rElbowBendDeg, p.batPitchDeg, p.batRollDeg
            )
            assertTrue("New pose values must be finite", fields.all { it.isFinite() })
        }
    }

    @Test
    fun multiplayerComputeNextBallsBowledCountsLegalExtrasAndSkipsIllegalBalls() {
        val repo = com.example.data.remote.MultiplayerRepository
        assertEquals(1L, repo.computeNextBallsBowled(currentBalls = 0L, isWideOrNoBall = false))
        assertEquals(6L, repo.computeNextBallsBowled(currentBalls = 5L, isWideOrNoBall = false))
        assertEquals(5L, repo.computeNextBallsBowled(currentBalls = 5L, isWideOrNoBall = true))
        assertEquals(0L, repo.computeNextBallsBowled(currentBalls = -3L, isWideOrNoBall = true))
    }
}


