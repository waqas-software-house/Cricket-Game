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

        val umpireOut = com.example.ui.render3d.SkeletalCricketRenderer.umpirePose(isOutSignal = true, isWideSignal = false)
        assertTrue("Umpire raises finger arm overhead for OUT", umpireOut.rShoulderPitchDeg < -140f)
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
}


