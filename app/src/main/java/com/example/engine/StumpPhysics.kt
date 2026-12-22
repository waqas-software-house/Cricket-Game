package com.example.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class UmpireSignal {
    NONE,
    OUT,
    WIDE,
    NO_BALL,
    FOUR,
    SIX,
    BYE,
    LEG_BYE,
    THIRD_UMPIRE_DRS,
    DEAD_BALL
}

data class RigidBodySample(
    val pos: Vec3,
    val rotXDeg: Float,
    val rotYDeg: Float,
    val rotZDeg: Float
)

object StumpPhysics {
    private const val GRAVITY = 9.81f
    private const val STUMP_HALF_LEN = 0.3555f
    private const val STUMP_REST_Y = 0.044f
    private const val BAIL_REST_Y = 0.025f
    private const val DT = 1f / 60f

    private val stumpXs = floatArrayOf(-0.105f, 0f, 0.105f)

    /**
     * Pure deterministic ballistic + ground-bounce kinematics for a broken wicket stump.
     * Index 0 = leg stump, 1 = middle stump, 2 = off stump.
     */
    fun sampleStump(idx: Int, wicketZ: Float, animT: Float): RigidBodySample {
        val baseX = stumpXs[idx.coerceIn(0, 2)]
        val baseY = 0.385f
        if (animT <= 0f) {
            return RigidBodySample(Vec3(baseX, baseY, wicketZ), 0f, 0f, 0f)
        }
        val t = animT.coerceIn(0f, 2.2f)
        val vx = when (idx) {
            0 -> -0.95f
            1 -> 0.18f
            else -> 1.10f
        }
        val vy0 = when (idx) {
            0 -> 1.95f
            1 -> 3.65f
            else -> 2.15f
        }
        val vz = when (idx) {
            0 -> -2.85f
            1 -> -5.45f
            else -> -3.10f
        }
        val spinX = when (idx) {
            0 -> -210f
            1 -> -390f
            else -> -235f
        }
        val spinZ = when (idx) {
            0 -> 155f
            1 -> 42f
            else -> -165f
        }
        val spinY = when (idx) {
            0 -> 80f
            1 -> 125f
            else -> -95f
        }

        // Fixed-step ballistic bounce integration (very fast: <= 132 tiny ops max)
        var x = baseX
        var y = baseY
        var z = wicketZ
        var curVx = vx
        var curVy = vy0
        var curVz = vz
        var rx = 0f
        var ry = 0f
        var rz = 0f
        var groundBounces = 0

        var elapsed = 0f
        while (elapsed < t) {
            val step = (t - elapsed).coerceAtMost(DT)
            if (groundBounces < 3) {
                curVy -= GRAVITY * step
                x += curVx * step
                y += curVy * step
                z += curVz * step

                // Effective height of rotated stump center above ground
                val tiltFrac = abs(sin((rx * PI / 180.0))).toFloat()
                val minCenterY = STUMP_REST_Y + STUMP_HALF_LEN * (1f - tiltFrac) * 0.55f
                if (y <= minCenterY && curVy < 0f) {
                    y = minCenterY
                    groundBounces++
                    if (abs(curVy) > 0.7f && groundBounces < 3) {
                        curVy = abs(curVy) * 0.42f
                        curVx *= 0.62f
                        curVz *= 0.60f
                    } else {
                        curVy = 0f
                        curVx *= 0.3f
                        curVz *= 0.3f
                        groundBounces = 3
                    }
                }
                val spinDamp = if (groundBounces == 0) 1f else if (groundBounces == 1) 0.55f else 0.25f
                rx += spinX * step * spinDamp
                ry += spinY * step * spinDamp
                rz += spinZ * step * spinDamp
            } else {
                // Sliding to rest flat on turf
                curVx *= 0.85f
                curVz *= 0.85f
                x += curVx * step
                z += curVz * step
                y += (STUMP_REST_Y - y) * 0.25f
                val targetFlat = if (rx < 0f) -90f else 90f
                rx += (targetFlat - rx) * 0.18f
            }
            elapsed += step
        }

        return RigidBodySample(
            pos = Vec3(x, y.coerceAtLeast(STUMP_REST_Y), z),
            rotXDeg = rx,
            rotYDeg = ry,
            rotZDeg = rz
        )
    }

    /**
     * Pure deterministic ballistic + ground-bounce kinematics for a broken LED zing bail.
     * Index 0 = left bail, 1 = right bail.
     */
    fun sampleBail(idx: Int, wicketZ: Float, animT: Float): RigidBodySample {
        val side = if (idx == 0) -1f else 1f
        val baseX = side * 0.052f
        val baseY = 0.755f
        if (animT <= 0f) {
            return RigidBodySample(Vec3(baseX, baseY, wicketZ), 0f, 0f, 90f)
        }
        val t = animT.coerceIn(0f, 2.2f)
        var x = baseX
        var y = baseY
        var z = wicketZ
        var vx = side * (1.85f + if (idx == 0) 0.25f else 0.55f)
        var vy = if (idx == 0) 4.45f else 4.95f
        var vz = if (idx == 0) -4.15f else -3.65f
        var rx = 0f
        var ry = 0f
        var rz = 90f
        var bounces = 0

        var elapsed = 0f
        while (elapsed < t) {
            val step = (t - elapsed).coerceAtMost(DT)
            if (bounces < 3) {
                vy -= GRAVITY * step
                x += vx * step
                y += vy * step
                z += vz * step
                if (y <= BAIL_REST_Y && vy < 0f) {
                    y = BAIL_REST_Y
                    bounces++
                    if (abs(vy) > 0.6f && bounces < 3) {
                        vy = abs(vy) * 0.46f
                        vx *= 0.68f
                        vz *= 0.65f
                    } else {
                        vy = 0f
                        vx *= 0.25f
                        vz *= 0.25f
                        bounces = 3
                    }
                }
                val damp = if (bounces == 0) 1f else if (bounces == 1) 0.5f else 0.2f
                rx += (if (idx == 0) 520f else -490f) * step * damp
                ry += side * 340f * step * damp
                rz += side * 610f * step * damp
            } else {
                vx *= 0.84f
                vz *= 0.84f
                x += vx * step
                z += vz * step
                y = BAIL_REST_Y
            }
            elapsed += step
        }

        return RigidBodySample(
            pos = Vec3(x, y.coerceAtLeast(BAIL_REST_Y), z),
            rotXDeg = rx,
            rotYDeg = ry,
            rotZDeg = rz
        )
    }

    /**
     * Returns the exact simulation time at which fielders/bowler may begin celebrating
     * a dismissal — never early before an outfield catch lands or a throw hits the stumps.
     */
    fun resolveCelebrationStartTimeSec(sim: SimulatedDelivery, isRunOut: Boolean): Float {
        if (isRunOut) return sim.throwArrivalTimeSec + 0.16f
        return when (sim.dismissalType) {
            DismissalType.BOWLED -> sim.ballHitTimeSec + 0.30f
            DismissalType.CAUGHT -> sim.fielderPickupTimeSec.coerceAtLeast(sim.ballHitTimeSec + 0.30f) + 0.14f
            DismissalType.CAUGHT_BEHIND -> sim.ballHitTimeSec + 0.30f
            DismissalType.STUMPED -> sim.ballHitTimeSec + 0.32f
            DismissalType.LBW -> sim.ballHitTimeSec + 0.50f
            DismissalType.RUN_OUT -> sim.throwArrivalTimeSec + 0.16f
            DismissalType.NONE -> Float.POSITIVE_INFINITY
        }
    }

    /**
     * Pure helper returning facing yaw (degrees) for a batter sprinting along the Z axis.
     * Ensures neither batter runs backwards on odd or even run legs.
     */
    fun runnerYawDeg(startZ: Float, targetZ: Float): Float = if (targetZ >= startZ) 0f else 180f

    /**
     * Resolves the correct umpire signal for the current live match state.
     */
    fun resolveUmpireSignal(
        phase: MatchPhase,
        sim: SimulatedDelivery?,
        animTimeSec: Float,
        isRunOut: Boolean
    ): UmpireSignal {
        if (phase == MatchPhase.DRS_REVIEW) return UmpireSignal.THIRD_UMPIRE_DRS
        if (phase == MatchPhase.DRS_APPEAL_PROMPT && sim?.onFieldOutDecision == true) return UmpireSignal.OUT
        if (sim == null) return UmpireSignal.NONE
        if (phase != MatchPhase.BALL_PLAYOUT && phase != MatchPhase.REPLAY_PLAYBACK) return UmpireSignal.NONE

        val afterHit = animTimeSec >= sim.ballHitTimeSec + 0.12f
        val outVerdictTime = when (sim.dismissalType) {
            DismissalType.CAUGHT -> sim.fielderPickupTimeSec.coerceAtLeast(sim.ballHitTimeSec + 0.30f) + 0.18f
            DismissalType.LBW -> sim.ballHitTimeSec + 0.48f
            DismissalType.CAUGHT_BEHIND, DismissalType.STUMPED -> sim.ballHitTimeSec + 0.28f
            DismissalType.BOWLED -> sim.ballHitTimeSec + 0.22f
            DismissalType.RUN_OUT -> sim.throwArrivalTimeSec + 0.08f
            DismissalType.NONE -> Float.POSITIVE_INFINITY
        }
        return when {
            phase == MatchPhase.BALL_PLAYOUT && isRunOut && animTimeSec >= sim.throwArrivalTimeSec -> UmpireSignal.OUT
            sim.onFieldOutDecision && animTimeSec >= outVerdictTime -> UmpireSignal.OUT
            sim.isNoBall -> UmpireSignal.NO_BALL
            sim.isWide && afterHit -> UmpireSignal.WIDE
            sim.isSix && animTimeSec >= sim.ballHitTimeSec + 0.55f -> UmpireSignal.SIX
            sim.isFour && animTimeSec >= sim.ballHitTimeSec + 0.55f -> UmpireSignal.FOUR
            sim.legByesRuns > 0 && afterHit -> UmpireSignal.LEG_BYE
            sim.byesRuns > 0 && afterHit -> UmpireSignal.BYE
            else -> UmpireSignal.NONE
        }
    }
}
