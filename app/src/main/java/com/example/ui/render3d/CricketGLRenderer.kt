package com.example.ui.render3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.model.CameraAngle
import com.example.data.model.GraphicsQuality
import com.example.data.model.MatchFormat
import com.example.data.model.WeatherCondition
import com.example.engine.CricketPhysicsEngine
import com.example.engine.LiveMatchState
import com.example.engine.MatchPhase
import com.example.engine.Vec3
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class CricketGLRenderer : GLSurfaceView.Renderer {

    @Volatile
    var matchState: LiveMatchState? = null
    @Volatile
    var graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH
    @Volatile
    var targetFps: Int = 60
    @Volatile
    var weatherTick: Float = 0f

    @Volatile
    var measuredFps: Float = 60f

    private lateinit var shader: GlShaderProgram
    private lateinit var skeletalRenderer: SkeletalCricketRenderer
    private lateinit var boxMesh: GlMesh
    private lateinit var cylMesh: GlMesh
    private lateinit var sphereMesh: GlMesh
    private lateinit var discMesh: GlMesh
    private lateinit var coneMesh: GlMesh
    private lateinit var cushionMesh: GlMesh
    private lateinit var ledRibbonMesh: GlMesh
    private lateinit var lowerStandMesh: GlMesh
    private lateinit var upperStandMesh: GlMesh
    private lateinit var fasciaRingMesh: GlMesh
    private lateinit var roofCanopyMesh: GlMesh

    private var turfTexId: Int = 0
    private var pitchTexId: Int = 0
    private var stadiumTexId: Int = 0
    private var ledTexId: Int = 0
    private var whiteBallTexId: Int = 0
    private var redBallTexId: Int = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var camPos = floatArrayOf(0.55f, 6.2f, 33.8f)
    private var camLook = floatArrayOf(0f, 0.90f, 2.0f)
    private var aspectRatio = 16f / 9f
    private var currentFov = 33f
    private var lastFrameNs: Long = 0L
    private var fpsSampleStartNs: Long = 0L
    private var fpsFrameCounter: Int = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        shader = GlShaderProgram(GlShaderProgram.VERTEX_SHADER, GlShaderProgram.FRAGMENT_SHADER)
        boxMesh = CricketMeshFactory.createBox()
        cylMesh = CricketMeshFactory.createCylinder(16)
        sphereMesh = CricketMeshFactory.createSphere(12, 18)
        discMesh = CricketMeshFactory.createDisc(56)
        coneMesh = CricketMeshFactory.createCone(14)
        cushionMesh = CricketMeshFactory.createBoundaryCushion()

        val limbUpper = CricketMeshFactory.createSkeletalLimbSegment(0.52f, 0.56f, 0.38f, 14)
        val limbLower = CricketMeshFactory.createSkeletalLimbSegment(0.40f, 0.44f, 0.32f, 14)
        val torsoMesh = CricketMeshFactory.createAthleticTorso(18)
        val helmetMesh = CricketMeshFactory.createHelmetWithPeak(8, 14)
        val batMesh = CricketMeshFactory.createCricketBatMesh()

        skeletalRenderer = SkeletalCricketRenderer(
            shader = shader,
            meshes = CricketSkeletonMeshes(
                torsoMesh = torsoMesh,
                limbUpperMesh = limbUpper,
                limbLowerMesh = limbLower,
                sphereMesh = sphereMesh,
                cylMesh = cylMesh,
                boxMesh = boxMesh,
                helmetMesh = helmetMesh,
                batMesh = batMesh,
                discMesh = discMesh
            )
        )

        ledRibbonMesh = CricketMeshFactory.createStadiumTierRing(76.2f, 76.6f, 0.0f, 1.55f, 48, steps = 1)
        lowerStandMesh = CricketMeshFactory.createStadiumTierRing(76.8f, 97.0f, 1.55f, 14.0f, 48, steps = 6)
        fasciaRingMesh = CricketMeshFactory.createStadiumTierRing(95.8f, 98.2f, 14.0f, 15.6f, 48, steps = 1)
        upperStandMesh = CricketMeshFactory.createStadiumTierRing(98.0f, 118.0f, 15.6f, 29.5f, 48, steps = 6)
        roofCanopyMesh = CricketMeshFactory.createStadiumTierRing(88.0f, 121.0f, 30.8f, 33.0f, 48, steps = 1)

        turfTexId = GlProceduralTextures.createOutfieldTurfTexture()
        pitchTexId = GlProceduralTextures.createPitchTexture()
        stadiumTexId = GlProceduralTextures.createStadiumTierTexture()
        ledTexId = GlProceduralTextures.createPerimeterLedTexture()
        whiteBallTexId = GlProceduralTextures.createCricketBallTexture(isRedBall = false)
        redBallTexId = GlProceduralTextures.createCricketBallTexture(isRedBall = true)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspectRatio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, currentFov, aspectRatio, 0.35f, 420f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val frameNow = System.nanoTime()
        if (targetFps <= 30) {
            val elapsedMs = (frameNow - lastFrameNs) / 1_000_000L
            if (lastFrameNs != 0L && elapsedMs < 31L) {
                try {
                    Thread.sleep((31L - elapsedMs).coerceIn(1L, 30L))
                } catch (_: InterruptedException) {}
            }
        }
        val afterSleepNs = System.nanoTime()
        lastFrameNs = afterSleepNs
        fpsFrameCounter++
        if (fpsSampleStartNs == 0L) fpsSampleStartNs = afterSleepNs
        val fpsElapsedNs = afterSleepNs - fpsSampleStartNs
        if (fpsElapsedNs >= 500_000_000L) {
            measuredFps = (fpsFrameCounter * 1_000_000_000f) / fpsElapsedNs.toFloat()
            fpsFrameCounter = 0
            fpsSampleStartNs = afterSleepNs
        }

        val state = matchState ?: return
        val quality = graphicsQuality
        val tick = weatherTick

        val atm = when (state.weather) {
            WeatherCondition.CLEAR_DAY -> Atmosphere(
                skyZenith = floatArrayOf(0.11f, 0.42f, 0.86f),
                skyHorizon = floatArrayOf(0.56f, 0.78f, 0.96f),
                fogColor = floatArrayOf(0.52f, 0.74f, 0.92f),
                fogDensity = 0.0018f,
                lightDir = floatArrayOf(0.55f, 0.78f, -0.32f),
                lightColor = floatArrayOf(1.0f, 0.96f, 0.88f)
            )
            WeatherCondition.OVERCAST -> Atmosphere(
                skyZenith = floatArrayOf(0.24f, 0.30f, 0.38f),
                skyHorizon = floatArrayOf(0.46f, 0.52f, 0.59f),
                fogColor = floatArrayOf(0.42f, 0.48f, 0.54f),
                fogDensity = 0.0034f,
                lightDir = floatArrayOf(0.35f, 0.88f, 0.32f),
                lightColor = floatArrayOf(0.82f, 0.86f, 0.92f)
            )
            WeatherCondition.NIGHT_LIGHTS -> Atmosphere(
                skyZenith = floatArrayOf(0.02f, 0.05f, 0.13f),
                skyHorizon = floatArrayOf(0.08f, 0.16f, 0.32f),
                fogColor = floatArrayOf(0.06f, 0.12f, 0.24f),
                fogDensity = 0.0024f,
                lightDir = floatArrayOf(0.45f, 0.82f, 0.35f),
                lightColor = floatArrayOf(1.05f, 1.02f, 0.95f)
            )
            WeatherCondition.DRIZZLE -> Atmosphere(
                skyZenith = floatArrayOf(0.14f, 0.20f, 0.28f),
                skyHorizon = floatArrayOf(0.28f, 0.35f, 0.44f),
                fogColor = floatArrayOf(0.24f, 0.31f, 0.39f),
                fogDensity = 0.0045f,
                lightDir = floatArrayOf(0.38f, 0.86f, 0.34f),
                lightColor = floatArrayOf(0.85f, 0.90f, 0.96f)
            )
        }

        GLES20.glClearColor(atm.skyHorizon[0], atm.skyHorizon[1], atm.skyHorizon[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        shader.use()
        val posH = shader.attr("aPosition")
        val normH = shader.attr("aNormal")
        val uvH = shader.attr("aTexCoord")

        val ballFrame = computeBallFrame(state)
        val ballPos = ballFrame.first
        val ballSeamDeg = ballFrame.second
        updateCinematicCamera(state, ballPos, tick)

        Matrix.perspectiveM(projMatrix, 0, currentFov, aspectRatio, 0.35f, 420f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            camPos[0], camPos[1], camPos[2],
            camLook[0], camLook[1], camLook[2],
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUniform3fv(shader.uni("uLightDir"), 1, atm.lightDir, 0)
        GLES20.glUniform3fv(shader.uni("uLightColor"), 1, atm.lightColor, 0)
        GLES20.glUniform3fv(shader.uni("uViewPos"), 1, camPos, 0)
        GLES20.glUniform3fv(shader.uni("uFogColor"), 1, atm.fogColor, 0)
        GLES20.glUniform3fv(shader.uni("uSkyZenith"), 1, atm.skyZenith, 0)
        GLES20.glUniform3fv(shader.uni("uSkyHorizon"), 1, atm.skyHorizon, 0)
        GLES20.glUniform1f(shader.uni("uFogDensity"), atm.fogDensity)

        // 0. Atmospheric Gradient Sky Dome (drawn behind scene without depth mask)
        GLES20.glDepthMask(false)
        drawPbrMeshRotated(
            mesh = sphereMesh, texId = 0, useTexture = false, mode = 2,
            tx = camPos[0], ty = camPos[1], tz = camPos[2],
            rx = 0f, ry = 0f, rz = 0f,
            sx = 320f, sy = 320f, sz = 320f,
            r = 1f, g = 1f, b = 1f, a = 1f,
            roughness = 1f, metallic = 0f, spec = 0f,
            posH = posH, normH = normH, uvH = uvH
        )
        GLES20.glDepthMask(true)

        // 1a. Outer Stadium Apron Track (closes gap cleanly between outfield oval & stand wall)
        drawPbrMeshRotated(
            mesh = discMesh, texId = 0, useTexture = false, mode = 0,
            tx = 0f, ty = -0.02f, tz = 10f,
            rx = 0f, ry = 0f, rz = 0f,
            sx = 80f, sy = 1f, sz = 80f,
            r = 0.09f, g = 0.30f, b = 0.14f, a = 1f,
            roughness = 0.88f, metallic = 0f, spec = 0.06f,
            posH = posH, normH = normH, uvH = uvH
        )

        // 1b. Outfield Oval (PBR mowed turf sheen)
        val fieldScale = (state.venue.boundaryRadiusMeters / 0.91f).coerceAtLeast(70f)
        drawPbrMeshRotated(
            mesh = discMesh, texId = turfTexId, useTexture = true, mode = 0,
            tx = 0f, ty = 0f, tz = 10f,
            rx = 0f, ry = 0f, rz = 0f,
            sx = fieldScale, sy = 1f, sz = fieldScale,
            r = 1f, g = 1f, b = 1f, a = 1f,
            roughness = 0.78f, metallic = 0f, spec = 0.14f,
            posH = posH, normH = normH, uvH = uvH
        )

        // 2. 22-Yard 3D Pitch Strip
        drawPbrMeshRotated(
            mesh = boxMesh, texId = pitchTexId, useTexture = true, mode = 0,
            tx = 0f, ty = 0.015f, tz = 10.06f,
            rx = 0f, ry = 0f, rz = 0f,
            sx = 3.05f, sy = 0.03f, sz = 23.8f,
            r = 1f, g = 1f, b = 1f, a = 1f,
            roughness = 0.88f, metallic = 0f, spec = 0.08f,
            posH = posH, normH = normH, uvH = uvH
        )

        // 3. 3D Stadium Bowl, Cushions, Floodlights, Sight Screen & Crowd
        drawStadiumEnvironment(state, quality, tick, posH, normH, uvH)

        // 4. Pitch Bowling Target Reticle when user is bowling
        if (!state.userBattingNow && state.phase == MatchPhase.PRE_DELIVERY) {
            GLES20.glDepthMask(false)
            drawPbrMeshRotated(
                mesh = discMesh, texId = 0, useTexture = false, mode = 1,
                tx = state.selectedPitchX, ty = 0.042f, tz = state.selectedPitchZone.targetZ,
                rx = 0f, ry = 0f, rz = 0f,
                sx = 0.44f, sy = 1f, sz = 0.44f,
                r = 0f, g = 0.92f, b = 0.46f, a = 0.58f,
                roughness = 1f, metallic = 0f, spec = 0f,
                posH = posH, normH = normH, uvH = uvH
            )
            drawPbrMeshRotated(
                mesh = discMesh, texId = 0, useTexture = false, mode = 1,
                tx = state.selectedPitchX, ty = 0.048f, tz = state.selectedPitchZone.targetZ,
                rx = 0f, ry = 0f, rz = 0f,
                sx = 0.13f, sy = 1f, sz = 0.13f,
                r = 1f, g = 0.84f, b = 0.25f, a = 1f,
                roughness = 1f, metallic = 0f, spec = 0f,
                posH = posH, normH = normH, uvH = uvH
            )
            GLES20.glDepthMask(true)
        }

        // 5. 3D Stumps & LED Zing Bails
        val sim = state.activeSimulation
        val bowledStumpsBroken = sim?.stumpsHit == true &&
            (state.phase == MatchPhase.BALL_PLAYOUT || state.phase == MatchPhase.REPLAY_PLAYBACK) &&
            state.animTimeSec >= sim.ballHitTimeSec
        val runOutStrikerEnd = state.isRunOutOnLivePlay && sim != null && sim.throwTargetZ < 10f
        val runOutBowlerEnd = state.isRunOutOnLivePlay && sim != null && sim.throwTargetZ >= 10f
        drawWickets(
            z = 0f,
            broken = bowledStumpsBroken || runOutStrikerEnd,
            animT = if (runOutStrikerEnd && sim != null) state.animTimeSec - sim.throwArrivalTimeSec else state.animTimeSec - (sim?.ballHitTimeSec ?: 0f),
            posH, normH, uvH
        )
        drawWickets(
            z = 20.12f,
            broken = runOutBowlerEnd,
            animT = if (runOutBowlerEnd && sim != null) state.animTimeSec - sim.throwArrivalTimeSec else 0f,
            posH, normH, uvH
        )

        // 6. Articulated Skeletal Cricketers (Umpires, Bowler, Keeper, Batsmen, 9 Fielders)
        drawAllRiggedActors(state, quality, tick, posH, normH, uvH)

        // 7. PBR Glossy Leather Cricket Ball, Shadow, Trail & DRS Hawk-Eye
        drawBallAndDrs(state, ballPos, ballSeamDeg, quality, posH, normH, uvH)

        // 8. 3D Rain Streaks if weather has rain
        if (state.weather.hasRain) {
            drawRain3D(quality.particleCount, tick, posH, normH, uvH)
        }
    }

    private fun updateCinematicCamera(state: LiveMatchState, ballPos: Vec3, tick: Float) {
        val sim = state.activeSimulation
        val desiredPos: FloatArray
        val desiredLook: FloatArray
        var desiredFov = 34f

        when (state.phase) {
            MatchPhase.DRS_REVIEW -> {
                desiredPos = floatArrayOf(0.28f, 1.18f, -5.2f)
                desiredLook = floatArrayOf(0f, 0.46f, 6.2f)
                desiredFov = 35f
            }
            MatchPhase.REPLAY_PLAYBACK -> {
                val hitT = sim?.ballHitTimeSec ?: 0.55f
                if (state.animTimeSec <= hitT + 0.08f) {
                    desiredPos = floatArrayOf(3.6f, 1.38f, (ballPos.z * 0.45f).coerceIn(-1.5f, 10f))
                    desiredLook = floatArrayOf(ballPos.x, ballPos.y * 0.8f + 0.25f, ballPos.z)
                    desiredFov = 33f
                } else {
                    desiredPos = floatArrayOf(ballPos.x * 0.35f + 4.8f, (3.2f + ballPos.y * 0.25f).coerceAtMost(14f), (ballPos.z - 6.8f).coerceAtMost(14f))
                    desiredLook = floatArrayOf(ballPos.x * 0.85f, ballPos.y * 0.65f + 0.35f, ballPos.z)
                    desiredFov = 38f
                }
            }
            MatchPhase.BALL_PLAYOUT -> {
                if (sim != null && state.animTimeSec > sim.ballHitTimeSec && (ballPos.z > 4.5f || abs(ballPos.x) > 4.5f)) {
                    desiredPos = floatArrayOf(ballPos.x * 0.16f, (11.5f + ballPos.y * 0.38f).coerceAtMost(22f), -13.5f)
                    desiredLook = floatArrayOf(ballPos.x * 0.72f, ballPos.y * 0.55f + 0.45f, ballPos.z * 0.78f)
                    desiredFov = 42f
                } else {
                    val base = baseCameraPose(state.cameraAngle, tick)
                    desiredPos = base.first
                    desiredLook = base.second
                    desiredFov = base.third
                }
            }
            else -> {
                val base = baseCameraPose(state.cameraAngle, tick)
                desiredPos = base.first
                desiredLook = base.second
                desiredFov = base.third
            }
        }

        val smooth = 0.14f
        for (i in 0..2) {
            camPos[i] += (desiredPos[i] - camPos[i]) * smooth
            camLook[i] += (desiredLook[i] - camLook[i]) * smooth
        }
        currentFov += (desiredFov - currentFov) * 0.16f
    }

    private fun baseCameraPose(angle: CameraAngle, tick: Float): Triple<FloatArray, FloatArray, Float> = when (angle) {
        // High TV broadcast behind bowler so bowler run-up never clips lens
        CameraAngle.BROADCAST -> Triple(floatArrayOf(0.55f, 6.2f, 33.8f), floatArrayOf(0f, 0.90f, 2.0f), 33f)
        CameraAngle.ACTION_STRIKER -> Triple(floatArrayOf(-0.65f, 1.85f, -4.6f), floatArrayOf(0f, 1.05f, 16.0f), 44f)
        CameraAngle.SPIDER_AERIAL -> Triple(floatArrayOf(14f * sin(tick * 0.22f), 19.5f, -10.5f + 8f * cos(tick * 0.16f)), floatArrayOf(0f, 0.50f, 9.5f), 45f)
        CameraAngle.BOWLING_END -> Triple(floatArrayOf(0.90f, 2.25f, 24.8f), floatArrayOf(0f, 0.85f, 1.2f), 38f)
    }

    private fun computeBallFrame(state: LiveMatchState): Pair<Vec3, Float> {
        val t = state.animTimeSec
        if (state.phase == MatchPhase.BOWLER_RUN_UP) {
            val p = (t / 0.80f).coerceIn(0f, 1f)
            val bowlerZ = 27.2f - 7.8f * p
            if (p < 0.72f) {
                return Vec3(0.58f, 1.25f + 0.08f * sin(p * 18f), bowlerZ - 0.18f) to (p * 90f)
            } else {
                val rel = ((p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val bx = 0.58f + (0.28f - 0.58f) * rel
                val by = 1.28f + (2.08f - 1.28f) * sin(rel * PI.toFloat() * 0.5f)
                return Vec3(bx, by, bowlerZ.coerceAtLeast(19.4f)) to (90f + rel * 180f)
            }
        }
        if (state.phase == MatchPhase.TIMING_WINDOW || state.phase == MatchPhase.BALL_IN_FLIGHT) {
            val pre = state.activePreImpact
            if (pre != null && pre.preImpactFrames.isNotEmpty()) {
                val normP = state.timingProgress.coerceIn(0f, 1.0f)
                val targetT = normP * pre.hitTimeSec
                val kf = pre.preImpactFrames.firstOrNull { it.timeSec >= targetT } ?: pre.preImpactFrames.last()
                return kf.pos to kf.seamAngleDeg
            }
            val p = state.timingProgress.coerceIn(0f, 1.05f)
            val pitchZ = state.selectedPitchZone.targetZ
            val pitchX = if (state.userBattingNow) 0.04f else state.selectedPitchX
            val pitchFrac = ((19.4f - pitchZ) / (19.4f - 1.22f)).coerceIn(0.35f, 0.92f)
            return if (p < pitchFrac) {
                val u = (p / pitchFrac).coerceIn(0f, 1f)
                val x = 0.28f + (pitchX - 0.28f) * u
                val z = 19.4f + (pitchZ - 19.4f) * u
                val y = (2.08f * (1f - u) + 0.044f * u + 0.42f * sin(u * PI.toFloat())).coerceAtLeast(0.044f)
                Vec3(x, y, z) to (p * 540f)
            } else {
                val u = ((p - pitchFrac) / (1f - pitchFrac).coerceAtLeast(0.15f)).coerceIn(0f, 1.15f)
                val z = pitchZ + (1.22f - pitchZ) * u
                val y = (0.044f + 0.78f * sin((u.coerceAtMost(1f)) * PI.toFloat() * 0.65f)).coerceAtLeast(0.044f)
                Vec3(pitchX, y, z) to (p * 540f)
            }
        }
        val sim = state.activeSimulation ?: return Vec3(0.58f, 1.26f, 27.0f) to 0f
        if (state.phase == MatchPhase.BALL_PLAYOUT && sim.canRunBetweenWickets && t >= sim.fielderPickupTimeSec) {
            val throwDur = (sim.throwArrivalTimeSec - sim.fielderPickupTimeSec).coerceAtLeast(0.25f)
            val u = ((t - sim.fielderPickupTimeSec) / throwDur).coerceIn(0f, 1f)
            val start = sim.pickupPos
            val tx = start.x * (1f - u)
            val tz = start.z + (sim.throwTargetZ - start.z) * u
            val ty = (0.9f * (1f - u) + 0.45f * u + 1.85f * sin(u * PI.toFloat())).coerceAtLeast(0.05f)
            return Vec3(tx, ty, tz) to (t * 480f)
        }
        val all = sim.preImpactFrames + sim.postImpactFrames
        if (all.isEmpty()) return Vec3(0f, 0.5f, 1.22f) to 0f
        val frame = all.firstOrNull { it.timeSec >= t } ?: all.last()
        return frame.pos to frame.seamAngleDeg
    }

    private fun drawStadiumEnvironment(
        state: LiveMatchState,
        quality: GraphicsQuality,
        tick: Float,
        posH: Int,
        normH: Int,
        uvH: Int
    ) {
        val seatRgb = colorLongToRgb(state.venue.seatColorHex)
        // LED Advertising Perimeter Wall + Stepped Concrete Spectator Stands + Roof Canopy
        drawPbrMeshRotated(
            ledRibbonMesh, ledTexId, true, 1,
            0f, 0f, 10f, 0f, 0f, 0f, 1f, 1f, 1f,
            1f, 1f, 1f, 1f, 0.35f, 0f, 0.25f, posH, normH, uvH
        )
        drawPbrMeshRotated(
            lowerStandMesh, stadiumTexId, true, 0,
            0f, 0f, 10f, 0f, 0f, 0f, 1f, 1f, 1f,
            (seatRgb[0] + 0.45f).coerceAtMost(1f), (seatRgb[1] + 0.45f).coerceAtMost(1f), (seatRgb[2] + 0.45f).coerceAtMost(1f), 1f,
            0.88f, 0f, 0.08f, posH, normH, uvH
        )
        drawPbrMeshRotated(
            fasciaRingMesh, 0, false, 0,
            0f, 0f, 10f, 0f, 0f, 0f, 1f, 1f, 1f,
            0.09f, 0.14f, 0.24f, 1f,
            0.55f, 0.1f, 0.25f, posH, normH, uvH
        )
        drawPbrMeshRotated(
            upperStandMesh, stadiumTexId, true, 0,
            0f, 0f, 10f, 0f, 0f, 0f, 1f, 1f, 1f,
            (seatRgb[0] + 0.35f).coerceAtMost(1f), (seatRgb[1] + 0.35f).coerceAtMost(1f), (seatRgb[2] + 0.35f).coerceAtMost(1f), 1f,
            0.88f, 0f, 0.08f, posH, normH, uvH
        )
        drawPbrMeshRotated(
            roofCanopyMesh, 0, false, 0,
            0f, 0f, 10f, 0f, 0f, 0f, 1f, 1f, 1f,
            0.84f, 0.88f, 0.94f, 1f,
            0.35f, 0.45f, 0.50f, posH, normH, uvH
        )

        // Sight screen behind bowler (matte white with dark border frame)
        drawPbrMeshRotated(
            boxMesh, 0, false, 0,
            0f, 3.8f, 74.2f, 0f, 0f, 0f, 15.5f, 7.6f, 0.7f,
            0.94f, 0.96f, 0.98f, 1f, 0.90f, 0f, 0.05f, posH, normH, uvH
        )
        drawPbrMeshRotated(
            boxMesh, 0, false, 0,
            0f, 3.8f, 74.7f, 0f, 0f, 0f, 16.4f, 8.2f, 0.4f,
            0.10f, 0.14f, 0.22f, 1f, 0.65f, 0.2f, 0.25f, posH, normH, uvH
        )

        // Triangular Toblerone Padded Boundary Cushions seated cleanly on turf
        val cushionCount = 36
        val boundaryR = state.venue.boundaryRadiusMeters + 0.6f
        for (i in 0 until cushionCount) {
            val ang = (i.toFloat() / cushionCount) * 2f * PI.toFloat()
            val bx = boundaryR * cos(ang)
            val bz = 10f + boundaryR * sin(ang)
            val rotY = -(ang * 180f / PI.toFloat()) + 90f
            val col = when (i % 3) {
                0 -> floatArrayOf(0.05f, 0.68f, 0.96f)
                1 -> floatArrayOf(0.02f, 0.85f, 0.46f)
                else -> floatArrayOf(0.98f, 0.74f, 0.14f)
            }
            drawPbrMeshRotated(
                cushionMesh, 0, false, 0,
                bx, 0.24f, bz, 0f, rotY, 0f,
                (2f * PI.toFloat() * boundaryR / cushionCount) * 0.88f, 0.48f, 0.48f,
                col[0], col[1], col[2], 1f,
                0.45f, 0f, 0.3f, posH, normH, uvH
            )
        }

        // 4 Towering Floodlight Pylons positioned outside upper bowl
        val towerCoords = listOf(
            Vec3(-84f, 0f, -62f),
            Vec3(84f, 0f, -62f),
            Vec3(-84f, 0f, 82f),
            Vec3(84f, 0f, 82f)
        )
        towerCoords.forEach { tc ->
            drawPbrMeshRotated(
                cylMesh, 0, false, 0,
                tc.x, 26f, tc.z, 0f, 0f, 0f, 2.2f, 52f, 2.2f,
                0.56f, 0.62f, 0.70f, 1f, 0.38f, 0.78f, 0.65f, posH, normH, uvH
            )
            val yaw = (atan2(-tc.x, 10f - tc.z) * 180f / PI.toFloat())
            val glow = state.weather.floodlightsOn
            drawPbrMeshRotated(
                boxMesh, 0, false, if (glow) 1 else 0,
                tc.x, 52.5f, tc.z, 22f, yaw, 0f,
                11.5f, 5.8f, 1.3f,
                if (glow) 1f else 0.72f, if (glow) 0.98f else 0.75f, if (glow) 0.90f else 0.78f, 1f,
                0.2f, 0.6f, 0.8f, posH, normH, uvH
            )
            if (glow && quality.showFloodlightBeams) {
                GLES20.glDepthMask(false)
                drawPbrMeshRotated(
                    coneMesh, 0, false, 1,
                    tc.x * 0.74f, 28f, tc.z * 0.74f + 2f, 28f, yaw, 0f,
                    20f, 44f, 20f,
                    1f, 0.98f, 0.85f, 0.055f,
                    1f, 0f, 0f, posH, normH, uvH
                )
                GLES20.glDepthMask(true)
            }
        }

        // Properly anchored two-piece seated spectators directly on lower & upper stepped tiers (zero floating)
        val crowdCount = quality.crowdCount.coerceAtMost(144)
        val cheerBoost = if (state.outcomeBanner?.contains("SIX") == true || state.outcomeBanner?.contains("OUT") == true) 0.35f else 0.10f
        for (i in 0 until crowdCount) {
            val ang = (i.toFloat() / crowdCount) * 2f * PI.toFloat()
            val step = i % 12
            val (r, stepSurfaceY) = if (step < 6) {
                val frac = (step + 0.5f) / 6f
                (76.8f + frac * 20.2f) to (1.55f + frac * 12.45f)
            } else {
                val frac = ((step - 6) + 0.5f) / 6f
                (98.0f + frac * 20.0f) to (15.6f + frac * 13.9f)
            }
            val wave = abs(sin(tick * 5.0f + i * 0.7f)) * cheerBoost
            val cx = r * cos(ang)
            val cz = 10f + r * sin(ang)
            val cRgb = when (i % 4) {
                0 -> floatArrayOf(0.98f, 0.82f, 0.22f)
                1 -> floatArrayOf(0.22f, 0.74f, 0.97f)
                2 -> floatArrayOf(0.97f, 0.28f, 0.36f)
                else -> floatArrayOf(0.95f, 0.97f, 0.99f)
            }
            // Seated shirt torso anchored flush to concrete step
            drawPbrMeshRotated(
                boxMesh, 0, false, 0,
                cx, stepSurfaceY + 0.28f + wave, cz, 0f, -ang * 180f / PI.toFloat(), 0f, 0.58f, 0.52f, 0.38f,
                cRgb[0], cRgb[1], cRgb[2], 1f, 0.85f, 0f, 0.1f, posH, normH, uvH
            )
            // Spectator head
            drawPbrMeshRotated(
                sphereMesh, 0, false, 0,
                cx, stepSurfaceY + 0.66f + wave, cz, 0f, 0f, 0f, 0.28f, 0.30f, 0.28f,
                0.76f, 0.58f, 0.44f, 1f, 0.75f, 0f, 0.1f, posH, normH, uvH
            )
        }
    }

    private fun drawWickets(z: Float, broken: Boolean, animT: Float, posH: Int, normH: Int, uvH: Int) {
        val xs = listOf(-0.105f, 0f, 0.105f)
        val tFly = animT.coerceIn(0f, 0.6f)
        xs.forEachIndexed { idx, x ->
            val tilt = if (broken) (idx - 1) * 26f * (tFly * 2.2f).coerceAtMost(1f) else 0f
            val fallBack = if (broken) -34f * (tFly * 2.2f).coerceAtMost(1f) else 0f
            val r = if (broken && idx == 1) 1.0f else 0.94f
            val g = if (broken && idx == 1) 0.25f else 0.84f
            val b = if (broken && idx == 1) 0.25f else 0.52f
            drawPbrMeshRotated(
                cylMesh, 0, false, 0,
                x + (if (broken) (idx - 1) * 0.14f else 0f), 0.385f, z - (if (broken) 0.12f else 0f),
                fallBack, 0f, tilt,
                0.044f, 0.711f, 0.044f,
                r, g, b, 1f, 0.42f, 0f, 0.40f, posH, normH, uvH
            )
        }
        val bailY = if (broken) 0.76f + 1.8f * tFly - 3.6f * tFly * tFly else 0.755f
        val bailCol = if (broken) floatArrayOf(1f, 0.22f, 0.1f) else floatArrayOf(0.96f, 0.72f, 0.2f)
        drawPbrMeshRotated(
            cylMesh, 0, false, if (broken) 1 else 0,
            -0.052f - (if (broken) tFly * 0.5f else 0f), bailY.coerceAtLeast(0.05f), z,
            0f, 0f, if (broken) 48f else 90f,
            0.03f, 0.105f, 0.03f,
            bailCol[0], bailCol[1], bailCol[2], 1f, 0.35f, 0f, 0.45f, posH, normH, uvH
        )
        drawPbrMeshRotated(
            cylMesh, 0, false, if (broken) 1 else 0,
            0.052f + (if (broken) tFly * 0.5f else 0f), bailY.coerceAtLeast(0.05f), z,
            0f, 0f, if (broken) -48f else 90f,
            0.03f, 0.105f, 0.03f,
            bailCol[0], bailCol[1], bailCol[2], 1f, 0.35f, 0f, 0.45f, posH, normH, uvH
        )
    }

    private fun drawAllRiggedActors(
        state: LiveMatchState,
        quality: GraphicsQuality,
        tick: Float,
        posH: Int,
        normH: Int,
        uvH: Int
    ) {
        val batCol = colorLongToRgb(state.battingTeam.primaryColorHex)
        val batAcc = colorLongToRgb(state.battingTeam.secondaryColorHex)
        val bowlCol = colorLongToRgb(state.bowlingTeam.primaryColorHex)
        val bowlAcc = colorLongToRgb(state.bowlingTeam.secondaryColorHex)
        val whiteKit = floatArrayOf(0.96f, 0.97f, 0.98f)
        val skinTone = floatArrayOf(0.76f, 0.58f, 0.44f)

        val effectiveBatKit = if (state.format == MatchFormat.TEST) whiteKit else batCol
        val effectiveBowlKit = if (state.format == MatchFormat.TEST) whiteKit else bowlCol

        val sim = state.activeSimulation
        val fielders = sim?.fielders ?: CricketPhysicsEngine.fieldersForPreset(state.fieldPreset)

        // 1. Main Bowler-End Umpire & Square-Leg Umpire
        val umpireStyle = PlayerStyleConfig(
            jerseyRgb = floatArrayOf(0.95f, 0.96f, 0.98f),
            accentRgb = floatArrayOf(0.12f, 0.18f, 0.28f),
            pantsRgb = floatArrayOf(0.14f, 0.17f, 0.24f),
            skinRgb = skinTone,
            helmetRgb = floatArrayOf(0.96f, 0.97f, 0.98f),
            hasHelmet = false, hasCapOrHat = true, isUmpireHat = true,
            hasLegPads = false, hasGloves = false, hasBat = false
        )
        val umpireOutSignal = sim?.onFieldOutDecision == true &&
            (state.phase == MatchPhase.DRS_APPEAL_PROMPT || state.phase == MatchPhase.BALL_PLAYOUT)
        val umpireWideSignal = sim?.isWide == true && state.phase == MatchPhase.BALL_PLAYOUT

        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(-0.35f, 0f, 21.8f),
            yawDeg = 180f,
            pose = SkeletalCricketRenderer.umpirePose(umpireOutSignal, umpireWideSignal),
            style = umpireStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(-19.5f, 0f, 1.22f),
            yawDeg = 90f,
            pose = SkeletalCricketRenderer.umpirePose(false, false),
            style = umpireStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )

        // 2. 9 Articulated Fielders in athletic crouch or sprint chase
        val postProg = if (sim != null && (state.phase == MatchPhase.BALL_PLAYOUT || state.phase == MatchPhase.REPLAY_PLAYBACK) && state.animTimeSec > sim.ballHitTimeSec) {
            ((state.animTimeSec - sim.ballHitTimeSec) / 1.65f).coerceIn(0f, 1f)
        } else 0f

        val fielderStyle = PlayerStyleConfig(
            jerseyRgb = effectiveBowlKit,
            accentRgb = bowlAcc,
            pantsRgb = effectiveBowlKit,
            skinRgb = skinTone,
            helmetRgb = bowlCol,
            hasHelmet = false, hasCapOrHat = true, isUmpireHat = false,
            hasLegPads = false, hasGloves = false, hasBat = false
        )
        fielders.forEachIndexed { idx, f ->
            val fx = f.basePos.x + (f.interceptPos.x - f.basePos.x) * postProg
            val fz = f.basePos.z + (f.interceptPos.z - f.basePos.z) * postProg
            val isMoving = (f.interceptPos - f.basePos).length() > 0.5f && postProg in 0.01f..0.99f
            val yaw = if (isMoving) {
                atan2(f.interceptPos.x - f.basePos.x, f.interceptPos.z - f.basePos.z) * 180f / PI.toFloat()
            } else {
                atan2(-fx, 1.22f - fz) * 180f / PI.toFloat()
            }
            val pose = if (isMoving) {
                SkeletalCricketRenderer.runningSprintPose(tick * 15f + idx)
            } else {
                RigPose(pelvisOffsetY = -0.05f, spineLeanDeg = 16f, lKneeBendDeg = 22f, rKneeBendDeg = 22f, lShoulderPitchDeg = -22f, rShoulderPitchDeg = -22f, lElbowBendDeg = -32f, rElbowBendDeg = -32f)
            }
            skeletalRenderer.drawRiggedPlayer(
                vpMatrix = vpMatrix,
                worldPos = Vec3(fx, 0f, fz),
                yawDeg = yaw,
                pose = pose,
                style = fielderStyle,
                showShadow = quality.showShadows,
                posH = posH, normH = normH, uvH = uvH
            )
        }

        // 3. Wicketkeeper crouched behind stumps
        val keeperStyle = PlayerStyleConfig(
            jerseyRgb = effectiveBowlKit,
            accentRgb = bowlAcc,
            pantsRgb = effectiveBowlKit,
            skinRgb = skinTone,
            helmetRgb = bowlCol,
            hasHelmet = true, hasCapOrHat = false, isUmpireHat = false,
            hasLegPads = true, hasGloves = true, hasBat = false
        )
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(0f, 0f, -2.25f),
            yawDeg = 0f,
            pose = SkeletalCricketRenderer.wicketkeeperPose(isCrouched = state.phase != MatchPhase.PRE_DELIVERY),
            style = keeperStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )

        // 4. Bowler with Biomechanical Run-up, Gather Leap & Overarm Release
        val runProg = when (state.phase) {
            MatchPhase.BOWLER_RUN_UP -> (state.animTimeSec / 0.80f).coerceIn(0f, 1f)
            MatchPhase.PRE_DELIVERY -> 0f
            else -> 1f
        }
        val bowlerZ = 27.2f - 7.8f * runProg
        val bowlerStyle = PlayerStyleConfig(
            jerseyRgb = effectiveBowlKit,
            accentRgb = bowlAcc,
            pantsRgb = effectiveBowlKit,
            skinRgb = skinTone,
            helmetRgb = bowlCol,
            hasHelmet = false, hasCapOrHat = false, isUmpireHat = false,
            hasLegPads = false, hasGloves = false, hasBat = false
        )
        val bowlerActivePose = state.phase == MatchPhase.BOWLER_RUN_UP ||
            state.phase == MatchPhase.TIMING_WINDOW ||
            state.phase == MatchPhase.BALL_IN_FLIGHT ||
            state.phase == MatchPhase.BALL_PLAYOUT ||
            state.phase == MatchPhase.REPLAY_PLAYBACK
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(0.45f, 0f, bowlerZ),
            yawDeg = 180f,
            pose = SkeletalCricketRenderer.bowlingActionPose(runProg, bowlerActivePose),
            style = bowlerStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )

        // 5. Striker & Non-Striker with Articulated Batting Stance, Stroke Swing & Live Running
        val (strikerZ, nonStrikerZ, runningNow) = if (state.phase == MatchPhase.BALL_PLAYOUT && sim != null && sim.canRunBetweenWickets) {
            if (state.userBattingNow) {
                val legFlip = (state.completedRunsThisBall % 2 == 1)
                val p = if (state.isRunningActive) state.runLegProgress else 0f
                val sBase = if (legFlip) 18.8f else 1.22f
                val sTarget = if (legFlip) 1.22f else 18.8f
                val nsBase = if (legFlip) 1.22f else 18.8f
                val nsTarget = if (legFlip) 18.8f else 1.22f
                Triple(sBase + (sTarget - sBase) * p, nsBase + (nsTarget - nsBase) * p, state.isRunningActive)
            } else if (sim.possibleRunningRuns > 0 && state.animTimeSec > sim.ballHitTimeSec) {
                val runFrac = ((state.animTimeSec - sim.ballHitTimeSec) / 1.5f).coerceIn(0f, 1f)
                val s = sin(runFrac * PI.toFloat() * 0.5f)
                Triple(1.22f + 17.6f * s, 18.8f - 17.6f * s, true)
            } else {
                Triple(1.22f, 18.8f, false)
            }
        } else {
            Triple(1.22f, 18.8f, false)
        }

        val isLeftHand = state.striker?.player?.isLeftHanded == true
        val strikerPose = when {
            runningNow -> SkeletalCricketRenderer.runningSprintPose(tick * 16f)
            (state.phase == MatchPhase.BALL_PLAYOUT || state.phase == MatchPhase.REPLAY_PLAYBACK) && sim != null -> {
                val swingFrac = ((state.animTimeSec - (sim.ballHitTimeSec - 0.14f)) / 0.30f).coerceIn(0f, 1f)
                SkeletalCricketRenderer.battingStrokePose(sim.shotType, sim.shotAngleDeg, swingFrac, isLeftHand)
            }
            else -> SkeletalCricketRenderer.battingStancePose(isLeftHand)
        }

        val strikerStyle = PlayerStyleConfig(
            jerseyRgb = effectiveBatKit,
            accentRgb = batAcc,
            pantsRgb = effectiveBatKit,
            skinRgb = skinTone,
            helmetRgb = batCol,
            hasHelmet = true, hasCapOrHat = false, isUmpireHat = false,
            hasLegPads = true, hasGloves = true, hasBat = true,
            isLeftHanded = isLeftHand
        )

        val strikerX = if (isLeftHand) 0.24f else -0.24f
        val strikerYaw = when {
            runningNow -> 0f
            isLeftHand -> -74f
            else -> 74f
        }
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(strikerX, 0f, strikerZ),
            yawDeg = strikerYaw,
            pose = strikerPose,
            style = strikerStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )

        val nonStrikerPose = if (runningNow) {
            SkeletalCricketRenderer.runningSprintPose(tick * 16f + 1.5f)
        } else {
            RigPose(spineLeanDeg = 6f, lKneeBendDeg = 12f, rKneeBendDeg = 12f, rShoulderPitchDeg = -20f, rElbowBendDeg = -25f, batPitchDeg = -18f)
        }
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(-0.76f, 0f, nonStrikerZ),
            yawDeg = if (runningNow) 180f else 170f,
            pose = nonStrikerPose,
            style = strikerStyle.copy(isLeftHanded = false),
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )
    }

    private fun drawBallAndDrs(
        state: LiveMatchState,
        ballPos: Vec3,
        seamDeg: Float,
        quality: GraphicsQuality,
        posH: Int,
        normH: Int,
        uvH: Int
    ) {
        val sim = state.activeSimulation

        if (state.phase == MatchPhase.DRS_REVIEW && sim != null) {
            val pts = sim.hawkEyePath
            val isOut = sim.drsData?.isOut == true
            val rCol = if (isOut) 1f else 0f
            val gCol = if (isOut) 0.22f else 0.92f
            val bCol = if (isOut) 0.34f else 0.46f
            for (i in 0 until (pts.size - 1) step 2) {
                val a = pts[i]
                val b = pts[(i + 2).coerceAtMost(pts.lastIndex)]
                val mid = Vec3((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f, (a.z + b.z) * 0.5f)
                val len = (b - a).length().coerceAtLeast(0.05f)
                drawPbrMeshRotated(
                    sphereMesh, 0, false, 1,
                    mid.x, mid.y, mid.z, 0f, 0f, 0f,
                    0.09f, 0.09f, len * 1.15f, rCol, gCol, bCol, 0.92f,
                    1f, 0f, 0f, posH, normH, uvH
                )
            }
            drawPbrMeshRotated(
                discMesh, 0, false, 1,
                sim.pitchPoint.x, 0.04f, sim.pitchPoint.z, 0f, 0f, 0f,
                0.34f, 1f, 0.34f, 1f, 0.84f, 0.25f, 0.9f,
                1f, 0f, 0f, posH, normH, uvH
            )
            return
        }

        if (quality.showShadows) {
            GLES20.glDepthMask(false)
            val shScale = (0.068f + ballPos.y * 0.015f).coerceIn(0.058f, 0.20f)
            drawPbrMeshRotated(
                discMesh, 0, false, 1,
                ballPos.x, 0.033f, ballPos.z, 0f, 0f, 0f,
                shScale, 1f, shScale, 0f, 0f, 0f, 0.45f,
                1f, 0f, 0f, posH, normH, uvH
            )
            GLES20.glDepthMask(true)
        }

        if (sim != null && (state.phase == MatchPhase.BALL_IN_FLIGHT || state.phase == MatchPhase.TIMING_WINDOW || state.phase == MatchPhase.BALL_PLAYOUT || state.phase == MatchPhase.REPLAY_PLAYBACK)) {
            GLES20.glDepthMask(false)
            val trail = (sim.preImpactFrames + sim.postImpactFrames)
                .filter { it.timeSec in (state.animTimeSec - 0.18f)..state.animTimeSec }
            trail.forEachIndexed { idx, kf ->
                val alpha = ((idx + 1f) / trail.size.coerceAtLeast(1)) * 0.40f
                drawPbrMeshRotated(
                    sphereMesh, 0, false, 1,
                    kf.pos.x, kf.pos.y, kf.pos.z, 0f, 0f, 0f,
                    0.034f, 0.034f, 0.034f, 1f, 0.85f, 0.3f, alpha,
                    1f, 0f, 0f, posH, normH, uvH
                )
            }
            GLES20.glDepthMask(true)
        }

        val texId = if (state.format == MatchFormat.TEST) redBallTexId else whiteBallTexId
        drawPbrMeshRotated(
            mesh = sphereMesh, texId = texId, useTexture = true, mode = 0,
            tx = ballPos.x, ty = ballPos.y.coerceAtLeast(0.044f), tz = ballPos.z,
            rx = seamDeg, ry = seamDeg * 0.4f, rz = 0f,
            sx = 0.088f, sy = 0.088f, sz = 0.088f,
            r = 1f, g = 1f, b = 1f, a = 1f,
            roughness = 0.18f, metallic = 0.05f, spec = 0.85f,
            posH = posH, normH = normH, uvH = uvH
        )
    }

    private fun drawRain3D(count: Int, tick: Float, posH: Int, normH: Int, uvH: Int) {
        GLES20.glDepthMask(false)
        for (i in 0 until count.coerceAtMost(80)) {
            val rx = ((i * 7.3f) % 42f) - 21f
            val rz = ((i * 11.7f) % 52f) - 10f
            val ry = 18f - ((tick * 24f + i * 1.3f) % 18f)
            drawPbrMeshRotated(
                cylMesh, 0, false, 1,
                rx, ry, rz, 0f, 0f, 0f,
                0.025f, 0.9f, 0.025f, 0.72f, 0.88f, 0.98f, 0.42f,
                1f, 0f, 0f, posH, normH, uvH
            )
        }
        GLES20.glDepthMask(true)
    }

    private fun drawPbrMeshRotated(
        mesh: GlMesh, texId: Int, useTexture: Boolean, mode: Int,
        tx: Float, ty: Float, tz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float,
        roughness: Float, metallic: Float, spec: Float,
        posH: Int, normH: Int, uvH: Int
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, tx, ty, tz)
        if (ry != 0f) Matrix.rotateM(modelMatrix, 0, ry, 0f, 1f, 0f)
        if (rx != 0f) Matrix.rotateM(modelMatrix, 0, rx, 1f, 0f, 0f)
        if (rz != 0f) Matrix.rotateM(modelMatrix, 0, rz, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(shader.uni("uMVPMatrix"), 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uni("uModelMatrix"), 1, false, modelMatrix, 0)
        GLES20.glUniform4f(shader.uni("uColor"), r, g, b, a)
        GLES20.glUniform1f(shader.uni("uRoughness"), roughness)
        GLES20.glUniform1f(shader.uni("uMetallic"), metallic)
        GLES20.glUniform1f(shader.uni("uSpecIntensity"), spec)
        GLES20.glUniform1i(shader.uni("uUseTexture"), if (useTexture) 1 else 0)
        GLES20.glUniform1i(shader.uni("uMode"), mode)

        if (useTexture) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glUniform1i(shader.uni("uTexture"), 0)
        }
        mesh.draw(posH, normH, uvH)
    }

    private fun colorLongToRgb(argb: Long): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return floatArrayOf(r, g, b)
    }

    private class Atmosphere(
        val skyZenith: FloatArray,
        val skyHorizon: FloatArray,
        val fogColor: FloatArray,
        val fogDensity: Float,
        val lightDir: FloatArray,
        val lightColor: FloatArray
    )
}
