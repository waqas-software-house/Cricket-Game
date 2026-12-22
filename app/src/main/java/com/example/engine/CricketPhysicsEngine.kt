package com.example.engine

import com.example.data.model.DeliveryType
import com.example.data.model.DifficultyLevel
import com.example.data.model.FieldPreset
import com.example.data.model.PitchZone
import com.example.data.model.ShotType
import com.example.data.model.StadiumVenue
import com.example.data.model.WeatherCondition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun length(): Float = sqrt(x * x + y * y + z * z)
}

data class BallKeyframe(
    val timeSec: Float,
    val pos: Vec3,
    val seamAngleDeg: Float
)

data class FielderState(
    val id: Int,
    val label: String,
    val basePos: Vec3,
    val interceptPos: Vec3,
    val speedMps: Float
)

enum class ContactQuality(val label: String) {
    SWEET_SPOT("MIDDLED!"),
    GOOD("TIMED WELL"),
    THICK_EDGE("THICK EDGE"),
    OUTSIDE_EDGE("OUTSIDE EDGE"),
    MISSED("BEATEN")
}

enum class DismissalType(val label: String) {
    NONE("Not Out"),
    BOWLED("Bowled"),
    CAUGHT("Caught"),
    CAUGHT_BEHIND("Caught Behind"),
    LBW("LBW"),
    STUMPED("Stumped"),
    RUN_OUT("Run Out")
}

data class DrsHawkEyeData(
    val pitchingZone: String,
    val impactZone: String,
    val wicketsVerdict: String,
    val isOut: Boolean,
    val isUmpiresCall: Boolean,
    val ultraEdgeSpike: Float,
    val predictedStumpPos: Vec3,
    val projectedPath: List<Vec3>
)

data class PreImpactTrajectory(
    val deliveryType: DeliveryType,
    val speedKph: Float,
    val speedVarianceFactor: Float,
    val targetPitchX: Float,
    val targetPitchZ: Float,
    val pitchPoint: Vec3,
    val creasePoint: Vec3,
    val velAtCrease: Vec3,
    val bounceCountBeforeCrease: Int,
    val seamAngleAtCrease: Float,
    val isWide: Boolean,
    val isNoBall: Boolean,
    val hitTimeSec: Float,
    val preImpactFrames: List<BallKeyframe>,
    val hawkEyePath: List<Vec3>,
    val predictedStumpPos: Vec3
)

data class SimulatedDelivery(
    val deliveryType: DeliveryType,
    val speedKph: Float,
    val pitchPoint: Vec3,
    val creasePoint: Vec3,
    val isWide: Boolean,
    val isNoBall: Boolean,
    val byesRuns: Int = 0,
    val legByesRuns: Int = 0,
    val bounceCountBeforeCrease: Int,
    val preImpactFrames: List<BallKeyframe>,
    val postImpactFrames: List<BallKeyframe>,
    val hawkEyePath: List<Vec3>,
    val contactQuality: ContactQuality,
    val dismissalType: DismissalType,
    val onFieldOutDecision: Boolean,
    val drsData: DrsHawkEyeData?,
    val runsOffBat: Int,
    val possibleRunningRuns: Int,
    val isFour: Boolean,
    val isSix: Boolean,
    val stumpsHit: Boolean,
    val interceptingFielderIndex: Int,
    val fielders: List<FielderState>,
    val shotAngleDeg: Float,
    val shotType: ShotType,
    val ballHitTimeSec: Float,
    val fielderPickupTimeSec: Float = ballHitTimeSec + 1.2f,
    val throwArrivalTimeSec: Float = ballHitTimeSec + 2.4f,
    val throwTargetZ: Float = 0f,
    val pickupPos: Vec3 = Vec3(0f, 0.04f, 10f)
) {
    val canRunBetweenWickets: Boolean
        get() = !isWide && !isFour && !isSix && dismissalType == DismissalType.NONE &&
            contactQuality != ContactQuality.MISSED && shotType != ShotType.DEFEND && shotType != ShotType.LEAVE
}

object CricketPhysicsEngine {

    private const val GRAVITY = 9.81f
    private const val BALL_RADIUS = 0.036f
    private const val STUMP_HALF_WIDTH = 0.114f
    private const val STUMP_HEIGHT = 0.711f
    private const val CREASE_Z = 1.22f
    private const val RELEASE_Z = 19.4f
    private const val RELEASE_Y = 2.08f
    private const val DT = 1f / 60f

    fun fieldersForPreset(preset: FieldPreset): List<FielderState> {
        return when (preset) {
            FieldPreset.ATTACKING -> listOf(
                FielderState(0, "1st Slip", Vec3(1.4f, 0f, -2.6f), Vec3(1.4f, 0f, -2.6f), 7.6f),
                FielderState(1, "Gully", Vec3(4.5f, 0f, -1.2f), Vec3(4.5f, 0f, -1.2f), 8.2f),
                FielderState(2, "Cover", Vec3(18f, 0f, 8f), Vec3(18f, 0f, 8f), 8.6f),
                FielderState(3, "Mid-Off", Vec3(11f, 0f, 22f), Vec3(11f, 0f, 22f), 8.3f),
                FielderState(4, "Mid-On", Vec3(-10f, 0f, 23f), Vec3(-10f, 0f, 23f), 8.3f),
                FielderState(5, "Mid-Wicket", Vec3(-21f, 0f, 11f), Vec3(-21f, 0f, 11f), 8.7f),
                FielderState(6, "Square Leg", Vec3(-22f, 0f, 1f), Vec3(-22f, 0f, 1f), 8.4f),
                FielderState(7, "Fine Leg", Vec3(-24f, 0f, -24f), Vec3(-24f, 0f, -24f), 8.1f),
                FielderState(8, "Third Man", Vec3(26f, 0f, -26f), Vec3(26f, 0f, -26f), 8.1f)
            )
            FieldPreset.BALANCED -> listOf(
                FielderState(0, "Slip", Vec3(1.5f, 0f, -2.8f), Vec3(1.5f, 0f, -2.8f), 7.8f),
                FielderState(1, "Point", Vec3(24f, 0f, 2f), Vec3(24f, 0f, 2f), 8.6f),
                FielderState(2, "Extra Cover", Vec3(30f, 0f, 18f), Vec3(30f, 0f, 18f), 8.7f),
                FielderState(3, "Long-Off", Vec3(19f, 0f, 52f), Vec3(19f, 0f, 52f), 8.5f),
                FielderState(4, "Long-On", Vec3(-20f, 0f, 54f), Vec3(-20f, 0f, 54f), 8.5f),
                FielderState(5, "Deep Mid-Wkt", Vec3(-42f, 0f, 24f), Vec3(-42f, 0f, 24f), 8.8f),
                FielderState(6, "Square Leg", Vec3(-26f, 0f, 1f), Vec3(-26f, 0f, 1f), 8.3f),
                FielderState(7, "Fine Leg", Vec3(-34f, 0f, -32f), Vec3(-34f, 0f, -32f), 8.1f),
                FielderState(8, "Third Man", Vec3(36f, 0f, -32f), Vec3(36f, 0f, -32f), 8.1f)
            )
            FieldPreset.DEFENSIVE -> listOf(
                FielderState(0, "Deep Point", Vec3(54f, 0f, 6f), Vec3(54f, 0f, 6f), 8.6f),
                FielderState(1, "Deep Cover", Vec3(48f, 0f, 28f), Vec3(48f, 0f, 28f), 8.7f),
                FielderState(2, "Long-Off", Vec3(22f, 0f, 62f), Vec3(22f, 0f, 62f), 8.6f),
                FielderState(3, "Long-On", Vec3(-22f, 0f, 62f), Vec3(-22f, 0f, 62f), 8.6f),
                FielderState(4, "Cow Corner", Vec3(-48f, 0f, 38f), Vec3(-48f, 0f, 38f), 8.8f),
                FielderState(5, "Deep Sq Leg", Vec3(-56f, 0f, 4f), Vec3(-56f, 0f, 4f), 8.5f),
                FielderState(6, "Mid-Wicket", Vec3(-22f, 0f, 14f), Vec3(-22f, 0f, 14f), 8.4f),
                FielderState(7, "Fine Leg", Vec3(-42f, 0f, -40f), Vec3(-42f, 0f, -40f), 8.2f),
                FielderState(8, "Third Man", Vec3(42f, 0f, -40f), Vec3(42f, 0f, -40f), 8.2f)
            )
            FieldPreset.DEATH -> listOf(
                FielderState(0, "Sweeper Cover", Vec3(58f, 0f, 16f), Vec3(58f, 0f, 16f), 8.9f),
                FielderState(1, "Long-Off", Vec3(18f, 0f, 65f), Vec3(18f, 0f, 65f), 8.8f),
                FielderState(2, "Straight Long", Vec3(-2f, 0f, 67f), Vec3(-2f, 0f, 67f), 8.8f),
                FielderState(3, "Long-On", Vec3(-22f, 0f, 64f), Vec3(-22f, 0f, 64f), 8.8f),
                FielderState(4, "Deep Mid-Wkt", Vec3(-54f, 0f, 26f), Vec3(-54f, 0f, 26f), 8.9f),
                FielderState(5, "Point Ring", Vec3(22f, 0f, 3f), Vec3(22f, 0f, 3f), 8.5f),
                FielderState(6, "Short Fine", Vec3(-18f, 0f, -14f), Vec3(-18f, 0f, -14f), 8.3f),
                FielderState(7, "Deep Fine", Vec3(-46f, 0f, -42f), Vec3(-46f, 0f, -42f), 8.4f),
                FielderState(8, "Deep Third", Vec3(46f, 0f, -42f), Vec3(46f, 0f, -42f), 8.4f)
            )
        }
    }

    /**
     * Keeps a custom-placed fielder inside the stadium boundary rope and clear of the central pitch strip.
     */
    fun clampFielderPosition(x: Float, z: Float, boundaryRadius: Float): Vec3 {
        val centerZ = 10f
        var fx = x
        var fz = z - centerZ
        val maxR = (boundaryRadius - 2.5f).coerceAtLeast(30f)
        val dist = hypot(fx, fz)
        if (dist > maxR && dist > 0.001f) {
            val scale = maxR / dist
            fx *= scale
            fz *= scale
        }
        val finalZ = fz + centerZ
        var finalX = fx
        if (abs(finalX) < 2.2f && finalZ in -1.5f..21.5f) {
            finalX = if (finalX >= 0f) 2.2f else -2.2f
        }
        return Vec3(finalX, 0f, finalZ)
    }

    fun simulatePreImpact(
        deliveryType: DeliveryType,
        targetPitchX: Float,
        targetPitchZ: Float,
        speedVarianceFactor: Float,
        venue: StadiumVenue,
        weather: WeatherCondition,
        bowlerSkill: Int
    ): PreImpactTrajectory {
        val speedKph = (deliveryType.baseSpeedKph * speedVarianceFactor * (0.94f + bowlerSkill / 1200f))
            .coerceIn(72f, 158f)
        val speedMps = speedKph / 3.6f

        // Matches over-the-wicket bowler release hand in 3D scene
        val releaseX = 0.28f
        val startPos = Vec3(releaseX, RELEASE_Y, RELEASE_Z)

        // Deterministic front-foot overstep when bowler pushes meter past red threshold (>= 1.12f)
        val overstepNoBall = speedVarianceFactor >= 1.12f

        val distZ = (RELEASE_Z - targetPitchZ).coerceAtLeast(1.8f)
        val flightToPitchSec = distZ / speedMps
        val vz0 = -speedMps
        val vy0 = if (targetPitchZ < 1.25f && speedVarianceFactor >= 1.08f) {
            // Flat fast full toss
            (-RELEASE_Y + 1.22f + 0.5f * GRAVITY * flightToPitchSec * flightToPitchSec) / flightToPitchSec
        } else {
            (-RELEASE_Y + 0.5f * GRAVITY * flightToPitchSec * flightToPitchSec) / flightToPitchSec
        }
        val swingAccel = deliveryType.swingDir * weather.swingMultiplier * (if (deliveryType.isSpinner) 0.35f else 1.45f)
        val vx0 = ((targetPitchX - releaseX) - 0.5f * swingAccel * flightToPitchSec * flightToPitchSec) / flightToPitchSec

        var pos = startPos
        var vel = Vec3(vx0, vy0, vz0)
        var t = 0f
        var seamAngle = 0f
        var bounced = false
        var bounceCount = 0
        var actualPitchPoint = Vec3(targetPitchX, BALL_RADIUS, targetPitchZ)
        val preFrames = mutableListOf<BallKeyframe>()
        val hawkEyePath = mutableListOf<Vec3>()

        var creasePoint = Vec3(targetPitchX, 0.5f, CREASE_Z)
        var velAtCrease = vel
        var seamAtCrease = 0f
        var capturedCrease = false
        var hitTimeSec = 0.5f

        while (pos.z > -0.15f && t < 2.2f) {
            if (!capturedCrease) {
                preFrames.add(BallKeyframe(t, pos, seamAngle))
            }
            hawkEyePath.add(pos)

            val dragFactor = if (deliveryType.isSpinner) 0.045f else 0.06f
            val ax = if (!bounced) swingAccel else 0f
            vel = Vec3(
                vel.x + (ax - dragFactor * vel.x) * DT,
                vel.y - GRAVITY * DT,
                vel.z - dragFactor * vel.z * DT
            )
            pos = pos + vel * DT
            seamAngle = (seamAngle + (if (deliveryType.isSpinner) 28f else 16f)) % 360f
            t += DT

            if (pos.y <= BALL_RADIUS && vel.y < 0f) {
                pos = pos.copy(y = BALL_RADIUS)
                if (!bounced) {
                    actualPitchPoint = pos
                    bounced = true
                }
                bounceCount++
                val restitution = if (deliveryType.isSpinner) 0.72f else (0.76f * venue.pitchPaceFactor).coerceIn(0.66f, 0.86f)
                val turnImpulse = deliveryType.spinTurn * weather.spinMultiplier * venue.pitchSpinFactor *
                    (if (deliveryType.isSpinner) 2.2f else 0.85f) * (0.85f + bowlerSkill / 300f)
                vel = Vec3(
                    vel.x + turnImpulse,
                    abs(vel.y) * restitution,
                    vel.z * 0.94f
                )
            }

            if (!capturedCrease && pos.z <= CREASE_Z) {
                creasePoint = pos
                velAtCrease = vel
                seamAtCrease = seamAngle
                capturedCrease = true
                hitTimeSec = t
            }
        }

        val predictedStumpPos = hawkEyePath.lastOrNull() ?: Vec3(creasePoint.x, creasePoint.y, 0f)
        val waistHighNoBall = bounceCount == 0 && creasePoint.y > 1.15f
        val isNoBall = overstepNoBall || waistHighNoBall
        val wideThreshold = if (deliveryType == DeliveryType.BOUNCER_SHORT) 0.95f else 0.84f
        val isWide = !isNoBall && (abs(creasePoint.x) > wideThreshold || creasePoint.y > 1.88f)

        return PreImpactTrajectory(
            deliveryType = deliveryType,
            speedKph = speedKph,
            speedVarianceFactor = speedVarianceFactor,
            targetPitchX = targetPitchX,
            targetPitchZ = targetPitchZ,
            pitchPoint = actualPitchPoint,
            creasePoint = creasePoint,
            velAtCrease = velAtCrease,
            bounceCountBeforeCrease = bounceCount,
            seamAngleAtCrease = seamAtCrease,
            isWide = isWide,
            isNoBall = isNoBall,
            hitTimeSec = hitTimeSec,
            preImpactFrames = preFrames,
            hawkEyePath = hawkEyePath,
            predictedStumpPos = predictedStumpPos
        )
    }

    fun simulateDelivery(
        deliveryType: DeliveryType,
        targetPitchX: Float,
        targetPitchZ: Float,
        speedVarianceFactor: Float,
        venue: StadiumVenue,
        weather: WeatherCondition,
        fieldPreset: FieldPreset,
        shotType: ShotType,
        shotAngleDeg: Float,
        timingAccuracy01: Float,
        batsmanSkill: Int,
        bowlerSkill: Int,
        difficulty: DifficultyLevel,
        isFreeHit: Boolean,
        isLeftHandedBatsman: Boolean = false,
        preComputedPreImpact: PreImpactTrajectory? = null,
        overrideFielders: List<FielderState>? = null,
        rng: Random = Random.Default
    ): SimulatedDelivery {
        val pre = preComputedPreImpact ?: simulatePreImpact(
            deliveryType = deliveryType,
            targetPitchX = targetPitchX,
            targetPitchZ = targetPitchZ,
            speedVarianceFactor = speedVarianceFactor,
            venue = venue,
            weather = weather,
            bowlerSkill = bowlerSkill
        )

        val speedKph = pre.speedKph
        val actualPitchPoint = pre.pitchPoint
        val creasePoint = pre.creasePoint
        val vel = pre.velAtCrease
        val seamAngleInit = pre.seamAngleAtCrease
        var seamAngle = seamAngleInit
        val bounceCount = pre.bounceCountBeforeCrease
        val preFrames = pre.preImpactFrames
        val hawkEyePath = pre.hawkEyePath
        val hitTimeSec = pre.hitTimeSec
        val predictedStumpPos = pre.predictedStumpPos
        val isNoBall = pre.isNoBall
        val isWide = pre.isWide

        val fielders = overrideFielders?.takeIf { it.isNotEmpty() } ?: fieldersForPreset(fieldPreset)

        if (isWide && timingAccuracy01 < 0.75f) {
            val postFrames = mutableListOf<BallKeyframe>()
            var p = creasePoint
            var v = vel
            var pt = hitTimeSec
            while (p.z > -2.6f && pt < hitTimeSec + 0.35f) {
                v = Vec3(v.x, v.y - GRAVITY * DT, v.z)
                p += v * DT
                if (p.y < BALL_RADIUS) p = p.copy(y = BALL_RADIUS)
                pt += DT
                postFrames.add(BallKeyframe(pt, p, seamAngle))
            }
            return SimulatedDelivery(
                deliveryType = deliveryType,
                speedKph = speedKph,
                pitchPoint = actualPitchPoint,
                creasePoint = creasePoint,
                isWide = true,
                isNoBall = false,
                bounceCountBeforeCrease = bounceCount,
                preImpactFrames = preFrames,
                postImpactFrames = postFrames,
                hawkEyePath = hawkEyePath,
                contactQuality = ContactQuality.MISSED,
                dismissalType = DismissalType.NONE,
                onFieldOutDecision = false,
                drsData = null,
                runsOffBat = 0,
                possibleRunningRuns = 0,
                isFour = false,
                isSix = false,
                stumpsHit = false,
                interceptingFielderIndex = -1,
                fielders = fielders,
                shotAngleDeg = shotAngleDeg,
                shotType = shotType,
                ballHitTimeSec = hitTimeSec
            )
        }

        // Contact quality driven by timing, pitch-length matchup, skill, and shot risk
        val skillFactor = (batsmanSkill - bowlerSkill * 0.45f) / 140f
        val effectiveTiming = (timingAccuracy01 + skillFactor * 0.14f - shotType.riskFactor * 0.10f).coerceIn(0f, 1f)

        // Deliberately leaving the ball shoulders arms (zero bat contact, still vulnerable to bowled/LBW)
        val contactQuality = if (shotType == ShotType.LEAVE) {
            ContactQuality.MISSED
        } else {
            when {
                effectiveTiming >= 0.78f -> ContactQuality.SWEET_SPOT
                effectiveTiming >= 0.54f -> ContactQuality.GOOD
                effectiveTiming >= 0.36f -> ContactQuality.THICK_EDGE
                effectiveTiming >= 0.22f -> ContactQuality.OUTSIDE_EDGE
                else -> ContactQuality.MISSED
            }
        }

        // Check missed ball -> Bowled, LBW, Stumped, or Byes/Leg-Byes
        if (contactQuality == ContactQuality.MISSED) {
            val hitsStumps = abs(predictedStumpPos.x) <= STUMP_HALF_WIDTH + 0.02f &&
                predictedStumpPos.y in 0f..(STUMP_HEIGHT + 0.03f)

            val padBlock = abs(creasePoint.x) <= 0.24f && creasePoint.y <= 0.92f && !hitsStumps
            val pitchedOutsideLeg = if (isLeftHandedBatsman) actualPitchPoint.x > 0.13f else actualPitchPoint.x < -0.13f
            val impactInLine = abs(creasePoint.x) <= 0.14f
            val projHitsStumps = abs(predictedStumpPos.x) <= STUMP_HALF_WIDTH + 0.015f &&
                predictedStumpPos.y in 0.02f..STUMP_HEIGHT

            val lbwTrueOut = padBlock && !pitchedOutsideLeg && impactInLine && projHitsStumps && !isNoBall && !isFreeHit
            val closeLbwAppeal = padBlock && !isNoBall && !isFreeHit && (projHitsStumps || abs(predictedStumpPos.x) <= 0.22f)

            val stumpedChance = deliveryType.isSpinner && (shotType == ShotType.SWEEP_SLOG || shotType == ShotType.LOFTED_HIT) &&
                !isNoBall && !isFreeHit && abs(creasePoint.x) > 0.24f && timingAccuracy01 < 0.14f
            val dismissal = when {
                hitsStumps && !isNoBall && !isFreeHit -> DismissalType.BOWLED
                lbwTrueOut -> DismissalType.LBW
                stumpedChance -> DismissalType.STUMPED
                else -> DismissalType.NONE
            }

            // Byes if ball beats keeper wide/high, Leg-Byes if deflected safely off pad
            val beatKeeper = dismissal == DismissalType.NONE && !hitsStumps && !padBlock &&
                (abs(creasePoint.x) > 0.52f || creasePoint.y > 1.52f)
            val byesRuns = if (beatKeeper) 1 else 0
            val legByesRuns = if (dismissal == DismissalType.NONE && padBlock && abs(vel.x) > 1.8f) 1 else 0

            val drsData = if (closeLbwAppeal || dismissal == DismissalType.LBW) {
                val pitchText = when {
                    pitchedOutsideLeg -> "OUTSIDE LEG"
                    abs(actualPitchPoint.x) <= 0.12f -> "IN LINE"
                    else -> "OUTSIDE OFF"
                }
                val impactText = if (impactInLine) "IN LINE" else "OUTSIDE OFF"
                val umpiresCall = abs(predictedStumpPos.x) in (STUMP_HALF_WIDTH - 0.025f)..(STUMP_HALF_WIDTH + 0.025f)
                val wicketsText = when {
                    projHitsStumps && umpiresCall -> "UMPIRE'S CALL"
                    projHitsStumps -> "HITTING"
                    else -> "MISSING"
                }
                DrsHawkEyeData(
                    pitchingZone = pitchText,
                    impactZone = impactText,
                    wicketsVerdict = wicketsText,
                    isOut = lbwTrueOut,
                    isUmpiresCall = umpiresCall,
                    ultraEdgeSpike = 0.08f,
                    predictedStumpPos = predictedStumpPos,
                    projectedPath = hawkEyePath
                )
            } else null

            val postFrames = mutableListOf<BallKeyframe>()
            var p = creasePoint
            var v = if (hitsStumps) Vec3(vel.x * 0.25f, 2.2f, -3.5f) else vel
            var pt = hitTimeSec
            val limitZ = if (hitsStumps) -1.2f else if (beatKeeper) -9.5f else -2.8f
            while (p.z > limitZ && pt < hitTimeSec + 0.55f) {
                v = Vec3(v.x, v.y - GRAVITY * DT, v.z)
                p += v * DT
                if (p.y < BALL_RADIUS) p = p.copy(y = BALL_RADIUS)
                pt += DT
                postFrames.add(BallKeyframe(pt, p, seamAngle))
            }

            return SimulatedDelivery(
                deliveryType = deliveryType,
                speedKph = speedKph,
                pitchPoint = actualPitchPoint,
                creasePoint = creasePoint,
                isWide = false,
                isNoBall = isNoBall,
                byesRuns = byesRuns,
                legByesRuns = legByesRuns,
                bounceCountBeforeCrease = bounceCount,
                preImpactFrames = preFrames,
                postImpactFrames = postFrames,
                hawkEyePath = hawkEyePath,
                contactQuality = ContactQuality.MISSED,
                dismissalType = dismissal,
                onFieldOutDecision = dismissal != DismissalType.NONE,
                drsData = drsData,
                runsOffBat = 0,
                possibleRunningRuns = 0,
                isFour = false,
                isSix = false,
                stumpsHit = hitsStumps && !isFreeHit && !isNoBall,
                interceptingFielderIndex = -1,
                fielders = fielders,
                shotAngleDeg = shotAngleDeg,
                shotType = shotType,
                ballHitTimeSec = hitTimeSec
            )
        }

        // Bat-ball collision kinematics
        val qualityScale = when (contactQuality) {
            ContactQuality.SWEET_SPOT -> 1.0f
            ContactQuality.GOOD -> 0.85f
            ContactQuality.THICK_EDGE -> 0.60f
            ContactQuality.OUTSIDE_EDGE -> 0.48f
            ContactQuality.MISSED -> 0f
        }
        val effectiveAngle = when {
            contactQuality == ContactQuality.OUTSIDE_EDGE -> if (isLeftHandedBatsman) -148f else 148f
            shotType == ShotType.CUT -> {
                val baseSign = if (isLeftHandedBatsman) -1f else 1f
                if (abs(shotAngleDeg) < 42f) baseSign * 92f else shotAngleDeg
            }
            else -> shotAngleDeg
        }
        val effectiveRad = (effectiveAngle * PI / 180.0).toFloat()

        val exitSpeed = (24.5f + batsmanSkill * 0.145f) * shotType.powerMultiplier * qualityScale
        val elevDeg = when (contactQuality) {
            ContactQuality.OUTSIDE_EDGE -> 18f + rng.nextFloat() * 14f
            ContactQuality.THICK_EDGE -> shotType.loftAngleDeg + 14f
            else -> shotType.loftAngleDeg + (if (shotType == ShotType.LOFTED_HIT) 4f else 0f)
        }.coerceIn(2f, 52f)
        val elevRad = (elevDeg * PI / 180.0).toFloat()

        var ballVel = Vec3(
            x = exitSpeed * cos(elevRad) * sin(effectiveRad),
            y = exitSpeed * sin(elevRad),
            z = exitSpeed * cos(elevRad) * cos(effectiveRad)
        )
        var ballPos = creasePoint.copy(y = creasePoint.y.coerceAtLeast(0.28f))
        var simT = hitTimeSec
        val postFrames = mutableListOf<BallKeyframe>()
        var bouncedAfterBat = false
        var maxDistFromCenter = 0f
        var caughtInAir = false
        var caughtFielderIdx = -1
        var interceptFielderIdx = -1
        var stoppedByFielder = false

        val boundaryR = venue.boundaryRadiusMeters
        val outfieldCenter = Vec3(0f, 0f, 10f)

        var steps = 0
        while (simT < hitTimeSec + 4.2f && steps < 260) {
            steps++
            postFrames.add(BallKeyframe(simT, ballPos, seamAngle))
            val airDrag = if (ballPos.y > BALL_RADIUS + 0.05f) 0.20f else 0.68f
            ballVel = Vec3(
                ballVel.x - airDrag * ballVel.x * DT,
                ballVel.y - GRAVITY * DT,
                ballVel.z - airDrag * ballVel.z * DT
            )
            ballPos += ballVel * DT
            seamAngle = (seamAngle + 22f) % 360f
            simT += DT

            if (ballPos.y <= BALL_RADIUS) {
                ballPos = ballPos.copy(y = BALL_RADIUS)
                bouncedAfterBat = true
                if (abs(ballVel.y) > 1.2f) {
                    ballVel = Vec3(ballVel.x * 0.85f, abs(ballVel.y) * 0.50f, ballVel.z * 0.85f)
                } else {
                    ballVel = Vec3(ballVel.x * 0.97f, 0f, ballVel.z * 0.97f)
                }
            }

            val distFromCenter = hypot(ballPos.x - outfieldCenter.x, ballPos.z - outfieldCenter.z)
            maxDistFromCenter = maxOf(maxDistFromCenter, distFromCenter)

            // Caught behind check
            if (!bouncedAfterBat && contactQuality == ContactQuality.OUTSIDE_EDGE &&
                ballPos.z < -1.4f && ballPos.y in 0.2f..1.9f && abs(ballPos.x) < 1.2f && !isFreeHit && !isNoBall
            ) {
                if (rng.nextFloat() < (0.48f + difficulty.aiTimingSkill * 0.34f)) {
                    caughtInAir = true
                    caughtFielderIdx = -2
                    break
                }
            }

            // Deterministic spatial fielder catch / ground stop
            val elapsedSinceHit = simT - hitTimeSec
            for ((idx, fielder) in fielders.withIndex()) {
                val distToBall = hypot(ballPos.x - fielder.basePos.x, ballPos.z - fielder.basePos.z)
                val maxFielderReach = fielder.speedMps * elapsedSinceHit + 1.25f
                if (distToBall <= maxFielderReach) {
                    if (!bouncedAfterBat && ballPos.y in 0.15f..2.22f && !isFreeHit && !isNoBall) {
                        val reachMargin = (maxFielderReach - distToBall).coerceIn(0f, 1.5f)
                        val speedPenalty = (ballVel.length() / 46f).coerceIn(0f, 0.35f)
                        val catchProb = (0.45f + reachMargin * 0.30f + difficulty.aiTimingSkill * 0.25f - speedPenalty).coerceIn(0.25f, 0.95f)
                        if (rng.nextFloat() < catchProb) {
                            caughtInAir = true
                            caughtFielderIdx = idx
                            interceptFielderIdx = idx
                            break
                        }
                    } else if (bouncedAfterBat && ballPos.y <= 0.65f && ballVel.length() < 22f) {
                        interceptFielderIdx = idx
                        stoppedByFielder = true
                        break
                    }
                }
            }
            if (caughtInAir || stoppedByFielder) break
            if (distFromCenter >= boundaryR) break
            if (bouncedAfterBat && ballVel.length() < 0.8f) break
        }

        val isSix = !caughtInAir && !bouncedAfterBat && maxDistFromCenter >= boundaryR
        val isFour = !caughtInAir && !isSix && maxDistFromCenter >= boundaryR

        val dismissal = when {
            caughtInAir && caughtFielderIdx == -2 -> DismissalType.CAUGHT_BEHIND
            caughtInAir -> DismissalType.CAUGHT
            else -> DismissalType.NONE
        }

        val drsData = if (dismissal == DismissalType.CAUGHT_BEHIND) {
            DrsHawkEyeData(
                pitchingZone = if (abs(actualPitchPoint.x) <= 0.12f) "IN LINE" else "OUTSIDE OFF",
                impactZone = "OUTSIDE EDGE",
                wicketsVerdict = "ULTRA-EDGE SPIKE",
                isOut = true,
                isUmpiresCall = false,
                ultraEdgeSpike = 0.88f,
                predictedStumpPos = predictedStumpPos,
                projectedPath = hawkEyePath
            )
        } else null

        val finalPos = postFrames.lastOrNull()?.pos ?: creasePoint
        val resolvedIdx = if (interceptFielderIdx >= 0) interceptFielderIdx else findNearestFielder(fielders, finalPos)
        val collector = fielders[resolvedIdx]
        val collectorDist = hypot(finalPos.x - collector.basePos.x, finalPos.z - collector.basePos.z)
        val timeForFielderToBall = collectorDist / collector.speedMps.coerceAtLeast(6.5f)
        val pickupTimeSec = maxOf(simT, hitTimeSec + timeForFielderToBall).coerceIn(hitTimeSec + 0.65f, hitTimeSec + 4.4f)

        val distToStrikerStumps = hypot(finalPos.x, finalPos.z - 0f)
        val distToBowlerStumps = hypot(finalPos.x, finalPos.z - 20.12f)
        val throwTargetZ = if (distToBowlerStumps < distToStrikerStumps) 20.12f else 0f
        val throwDist = minOf(distToStrikerStumps, distToBowlerStumps)
        val throwArrivalSec = pickupTimeSec + (throwDist / 28.5f).coerceIn(0.45f, 2.5f)

        val safeRunningWindowSec = (throwArrivalSec - hitTimeSec - 0.15f).coerceAtLeast(0f)
        val maxSafeRuns = when {
            dismissal != DismissalType.NONE -> 0
            isSix || isFour -> 0
            shotType == ShotType.DEFEND || shotType == ShotType.LEAVE -> 0
            else -> (safeRunningWindowSec / 2.25f).toInt().coerceIn(0, 3)
        }

        val updatedFielders = fielders.mapIndexed { idx, f ->
            if (idx == resolvedIdx) f.copy(interceptPos = finalPos.copy(y = 0f)) else f
        }

        val runsOffBat = when {
            dismissal != DismissalType.NONE -> 0
            isSix -> 6
            isFour -> 4
            else -> 0
        }

        return SimulatedDelivery(
            deliveryType = deliveryType,
            speedKph = speedKph,
            pitchPoint = actualPitchPoint,
            creasePoint = creasePoint,
            isWide = false,
            isNoBall = isNoBall,
            bounceCountBeforeCrease = bounceCount,
            preImpactFrames = preFrames,
            postImpactFrames = postFrames,
            hawkEyePath = hawkEyePath,
            contactQuality = contactQuality,
            dismissalType = dismissal,
            onFieldOutDecision = dismissal != DismissalType.NONE,
            drsData = drsData,
            runsOffBat = runsOffBat,
            possibleRunningRuns = maxSafeRuns,
            isFour = isFour,
            isSix = isSix,
            stumpsHit = false,
            interceptingFielderIndex = resolvedIdx,
            fielders = updatedFielders,
            shotAngleDeg = effectiveAngle,
            shotType = shotType,
            ballHitTimeSec = hitTimeSec,
            fielderPickupTimeSec = pickupTimeSec,
            throwArrivalTimeSec = throwArrivalSec,
            throwTargetZ = throwTargetZ,
            pickupPos = finalPos.copy(y = 0.04f)
        )
    }

    private fun findNearestFielder(fielders: List<FielderState>, pos: Vec3): Int {
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        fielders.forEachIndexed { idx, f ->
            val d = hypot(f.basePos.x - pos.x, f.basePos.z - pos.z)
            if (d < bestDist) {
                bestDist = d
                bestIdx = idx
            }
        }
        return bestIdx
    }
}
