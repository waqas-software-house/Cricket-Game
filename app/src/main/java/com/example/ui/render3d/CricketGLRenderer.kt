package com.example.ui.render3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.model.CameraAngle
import com.example.data.model.GraphicsQuality
import com.example.data.model.MatchFormat
import com.example.data.model.WeatherCondition
import com.example.engine.BallKeyframe
import com.example.engine.CricketPhysicsEngine
import com.example.engine.DismissalType
import com.example.engine.LiveMatchState
import com.example.engine.MatchPhase
import com.example.engine.StumpPhysics
import com.example.engine.UmpireSignal
import com.example.engine.Vec3
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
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
    @Volatile
    var lastFrameDrawCalls: Int = 0
    @Volatile
    var lastFrameTimeMs: Float = 16.6f

    private lateinit var shader: GlShaderProgram
    private lateinit var h: ShaderHandles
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

    // Static batched VBOs (rebuilt only when venue boundary radius or graphics quality changes)
    private var cachedBoundaryRadius: Float = -1f
    private var cushionBatches: Array<GlMesh>? = null
    private var cachedCrowdCount: Int = -1
    private var crowdShirtBatches: Array<GlMesh>? = null
    private var crowdHeadBatches: Array<GlMesh>? = null

    private var turfTexId: Int = 0
    private var pitchTexId: Int = 0
    private var stadiumTexId: Int = 0
    private var ledTexId: Int = 0
    private var whiteBallTexId: Int = 0
    private var redBallTexId: Int = 0

    // Pre-allocated math buffers (zero GC allocation per frame)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private val camPos = floatArrayOf(-0.78f, 2.45f, -4.2f)
    private val camLook = floatArrayOf(0f, 1.05f, 16.5f)
    private val desiredCamPos = floatArrayOf(-0.78f, 2.45f, -4.2f)
    private val desiredCamLook = floatArrayOf(0f, 1.05f, 16.5f)
    private var desiredCamFov = 38f
    private var aspectRatio = 16f / 9f
    private var currentFov = 38f

    private var lastFrameNs: Long = 0L
    private var fpsSampleStartNs: Long = 0L
    private var fpsFrameCounter: Int = 0
    private var drawCallsThisFrame: Int = 0
    private var lastBallSeamDeg: Float = 0f
    private var frameDeltaSec: Float = 1f / 60f
    private val poseSmoother = ActorPoseSmoother(16)
    private var shakeIntensity: Float = 0f
    private var shakeTimeLeft: Float = 0f
    private var lastShakeSimRef: com.example.engine.SimulatedDelivery? = null
    private var lastStumpShakeFired: Boolean = false

    // Pre-allocated constant scene data (high-contrast warm key / cool sky shadow lighting)
    private val atmClearDay = Atmosphere(
        skyZenith = floatArrayOf(0.06f, 0.34f, 0.86f),
        skyHorizon = floatArrayOf(0.66f, 0.84f, 0.99f),
        fogColor = floatArrayOf(0.62f, 0.80f, 0.95f),
        fogDensity = 0.0014f,
        lightDir = floatArrayOf(0.62f, 0.72f, -0.32f),
        lightColor = floatArrayOf(1.12f, 1.01f, 0.84f)
    )
    private val atmOvercast = Atmosphere(
        skyZenith = floatArrayOf(0.20f, 0.27f, 0.36f),
        skyHorizon = floatArrayOf(0.45f, 0.52f, 0.60f),
        fogColor = floatArrayOf(0.41f, 0.47f, 0.55f),
        fogDensity = 0.0030f,
        lightDir = floatArrayOf(0.35f, 0.86f, 0.36f),
        lightColor = floatArrayOf(0.88f, 0.92f, 0.98f)
    )
    private val atmNight = Atmosphere(
        skyZenith = floatArrayOf(0.012f, 0.032f, 0.095f),
        skyHorizon = floatArrayOf(0.08f, 0.17f, 0.38f),
        fogColor = floatArrayOf(0.055f, 0.12f, 0.28f),
        fogDensity = 0.0020f,
        lightDir = floatArrayOf(0.48f, 0.78f, 0.39f),
        lightColor = floatArrayOf(1.14f, 1.08f, 0.94f)
    )
    private val atmDrizzle = Atmosphere(
        skyZenith = floatArrayOf(0.12f, 0.19f, 0.28f),
        skyHorizon = floatArrayOf(0.28f, 0.36f, 0.46f),
        fogColor = floatArrayOf(0.23f, 0.31f, 0.40f),
        fogDensity = 0.0042f,
        lightDir = floatArrayOf(0.38f, 0.84f, 0.38f),
        lightColor = floatArrayOf(0.90f, 0.94f, 1.00f)
    )

    private val cushionColors = arrayOf(
        floatArrayOf(0.04f, 0.66f, 0.96f),
        floatArrayOf(0.02f, 0.84f, 0.45f),
        floatArrayOf(0.98f, 0.72f, 0.12f)
    )
    private val crowdShirtColors = arrayOf(
        floatArrayOf(0.96f, 0.78f, 0.20f),
        floatArrayOf(0.16f, 0.68f, 0.95f),
        floatArrayOf(0.92f, 0.24f, 0.34f),
        floatArrayOf(0.92f, 0.94f, 0.98f)
    )
    private val towerCoords = arrayOf(
        Vec3(-84f, 0f, -62f),
        Vec3(84f, 0f, -62f),
        Vec3(-84f, 0f, 82f),
        Vec3(84f, 0f, 82f)
    )
    private val stumpXs = floatArrayOf(-0.105f, 0f, 0.105f)
    private val bailRedRgb = floatArrayOf(1f, 0.22f, 0.1f)
    private val bailGoldRgb = floatArrayOf(0.96f, 0.72f, 0.2f)

    // Pre-allocated mutable RGB & PlayerStyleConfig caches (zero allocation per frame)
    private val seatRgb = FloatArray(3)
    private val batColRgb = FloatArray(3)
    private val batAccRgb = FloatArray(3)
    private val bowlColRgb = FloatArray(3)
    private val bowlAccRgb = FloatArray(3)
    private val whiteKitRgb = floatArrayOf(0.96f, 0.97f, 0.98f)
    private val skinToneRgb = floatArrayOf(0.76f, 0.58f, 0.44f)

    private val umpireStyle = PlayerStyleConfig(
        jerseyRgb = floatArrayOf(0.95f, 0.96f, 0.98f),
        accentRgb = floatArrayOf(0.12f, 0.18f, 0.28f),
        pantsRgb = floatArrayOf(0.14f, 0.17f, 0.24f),
        skinRgb = skinToneRgb,
        helmetRgb = floatArrayOf(0.96f, 0.97f, 0.98f),
        hasHelmet = false, hasCapOrHat = true, isUmpireHat = true,
        hasLegPads = false, hasGloves = false, hasBat = false
    )
    private val fielderStyle = PlayerStyleConfig(
        jerseyRgb = FloatArray(3), accentRgb = bowlAccRgb, pantsRgb = FloatArray(3),
        skinRgb = skinToneRgb, helmetRgb = bowlColRgb,
        hasHelmet = false, hasCapOrHat = true, isUmpireHat = false,
        hasLegPads = false, hasGloves = false, hasBat = false
    )
    private val keeperStyle = PlayerStyleConfig(
        jerseyRgb = FloatArray(3), accentRgb = bowlAccRgb, pantsRgb = FloatArray(3),
        skinRgb = skinToneRgb, helmetRgb = bowlColRgb,
        hasHelmet = true, hasCapOrHat = false, isUmpireHat = false,
        hasLegPads = true, hasGloves = true, hasBat = false
    )
    private val bowlerStyle = PlayerStyleConfig(
        jerseyRgb = FloatArray(3), accentRgb = bowlAccRgb, pantsRgb = FloatArray(3),
        skinRgb = skinToneRgb, helmetRgb = bowlColRgb,
        hasHelmet = false, hasCapOrHat = false, isUmpireHat = false,
        hasLegPads = false, hasGloves = false, hasBat = false
    )
    private val strikerStyleBase = PlayerStyleConfig(
        jerseyRgb = FloatArray(3), accentRgb = batAccRgb, pantsRgb = FloatArray(3),
        skinRgb = skinToneRgb, helmetRgb = batColRgb,
        hasHelmet = true, hasCapOrHat = false, isUmpireHat = false,
        hasLegPads = true, hasGloves = true, hasBat = true, isLeftHanded = false
    )
    private val strikerStyleLeft = strikerStyleBase.copy(isLeftHanded = true)
    private val fielderIdlePose = RigPose(
        pelvisOffsetY = -0.05f, spineLeanDeg = 16f,
        lKneeBendDeg = 22f, rKneeBendDeg = 22f,
        lShoulderPitchDeg = -22f, rShoulderPitchDeg = -22f,
        lElbowBendDeg = -32f, rElbowBendDeg = -32f
    )
    private val nonStrikerIdlePose = RigPose(
        spineLeanDeg = 6f, lKneeBendDeg = 12f, rKneeBendDeg = 12f,
        rShoulderPitchDeg = -20f, rElbowBendDeg = -25f, batPitchDeg = -18f
    )

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        GlMesh.resetBindCache()
        cachedBoundaryRadius = -1f
        cachedCrowdCount = -1
        cushionBatches = null
        crowdShirtBatches = null
        crowdHeadBatches = null

        shader = GlShaderProgram(GlShaderProgram.VERTEX_SHADER, GlShaderProgram.FRAGMENT_SHADER)
        h = shader.handles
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
        val frameStartNs = System.nanoTime()
        if (targetFps <= 30) {
            val elapsedMs = (frameStartNs - lastFrameNs) / 1_000_000L
            if (lastFrameNs != 0L && elapsedMs < 31L) {
                try {
                    Thread.sleep((31L - elapsedMs).coerceIn(1L, 30L))
                } catch (_: InterruptedException) {}
            }
        }
        val afterSleepNs = System.nanoTime()
        if (lastFrameNs != 0L) {
            val dtMs = (afterSleepNs - lastFrameNs) / 1_000_000f
            lastFrameTimeMs = dtMs
            frameDeltaSec = (dtMs / 1000f).coerceIn(0.001f, 0.06f)
        }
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

        ensureStaticBatches(state.venue.boundaryRadiusMeters, quality.crowdCount)

        val atm = when (state.weather) {
            WeatherCondition.CLEAR_DAY -> atmClearDay
            WeatherCondition.OVERCAST -> atmOvercast
            WeatherCondition.NIGHT_LIGHTS -> atmNight
            WeatherCondition.DRIZZLE -> atmDrizzle
        }

        GLES20.glClearColor(atm.skyHorizon[0], atm.skyHorizon[1], atm.skyHorizon[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        shader.use()
        GlMesh.resetBindCache()
        drawCallsThisFrame = 0
        skeletalRenderer.drawCallCount = 0

        val posH = h.aPosition
        val normH = h.aNormal
        val uvH = h.aTexCoord
        GLES20.glEnableVertexAttribArray(posH)
        GLES20.glEnableVertexAttribArray(normH)
        GLES20.glEnableVertexAttribArray(uvH)

        val ballPos = computeBallPos(state)
        val ballSeamDeg = lastBallSeamDeg
        updateCinematicCamera(state, ballPos, tick)

        Matrix.perspectiveM(projMatrix, 0, currentFov, aspectRatio, 0.35f, 420f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            camPos[0], camPos[1], camPos[2],
            camLook[0], camLook[1], camLook[2],
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUniform3fv(h.uLightDir, 1, atm.lightDir, 0)
        GLES20.glUniform3fv(h.uLightColor, 1, atm.lightColor, 0)
        GLES20.glUniform3fv(h.uViewPos, 1, camPos, 0)
        GLES20.glUniform3fv(h.uFogColor, 1, atm.fogColor, 0)
        GLES20.glUniform3fv(h.uSkyZenith, 1, atm.skyZenith, 0)
        GLES20.glUniform3fv(h.uSkyHorizon, 1, atm.skyHorizon, 0)
        GLES20.glUniform1f(h.uFogDensity, atm.fogDensity)
        GLES20.glUniform1i(h.uTexture, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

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

        // 1a. Outer Stadium Apron Track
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

        // 3. 3D Stadium Bowl, Batched Cushions, Floodlights, Sight Screen & Batched Animated Crowd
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

        lastFrameDrawCalls = drawCallsThisFrame + skeletalRenderer.drawCallCount
    }

    private fun ensureStaticBatches(boundaryRadiusMeters: Float, crowdCount: Int) {
        if (cushionBatches == null || abs(cachedBoundaryRadius - boundaryRadiusMeters) > 0.05f) {
            cushionBatches?.forEach { it.release() }
            cushionBatches = CricketMeshFactory.createBatchedBoundaryCushions(cushionMesh, boundaryRadiusMeters, 36)
            cachedBoundaryRadius = boundaryRadiusMeters
        }
        val clampedCrowd = crowdCount.coerceIn(0, 200)
        if (crowdShirtBatches == null || cachedCrowdCount != clampedCrowd) {
            crowdShirtBatches?.forEach { it.release() }
            crowdHeadBatches?.forEach { it.release() }
            val (shirts, heads) = CricketMeshFactory.createBatchedCrowdMeshes(boxMesh, sphereMesh, clampedCrowd)
            crowdShirtBatches = shirts
            crowdHeadBatches = heads
            cachedCrowdCount = clampedCrowd
        }
    }

    private fun updateCinematicCamera(state: LiveMatchState, ballPos: Vec3, tick: Float) {
        val sim = state.activeSimulation
        when (state.phase) {
            MatchPhase.TOSS -> {
                // Match intro stadium helicopter flyover orbiting floodlights & pitch
                val orbit = tick * 0.22f
                setDesiredCamera(
                    52f * sin(orbit),
                    19.5f + 2.5f * sin(tick * 0.35f),
                    10f + 56f * cos(orbit),
                    0f, 1.4f, 10f,
                    44f
                )
            }
            MatchPhase.INNINGS_BREAK -> {
                // Calm panoramic sweep along the 22-yard pitch strip
                val sweep = tick * 0.16f
                setDesiredCamera(
                    32f * sin(sweep),
                    13.5f,
                    10f + 36f * cos(sweep),
                    0f, 1.0f, 10f,
                    40f
                )
            }
            MatchPhase.MATCH_OVER -> {
                // Victory celebration orbit around center pitch
                val orb = tick * 0.36f
                setDesiredCamera(
                    16f * sin(orb),
                    6.8f + 1.4f * sin(tick * 0.7f),
                    10f + 20f * cos(orb),
                    0f, 1.3f, 8f,
                    38f
                )
            }
            MatchPhase.DRS_REVIEW -> {
                setDesiredCamera(0.28f, 1.18f, -5.2f, 0f, 0.46f, 6.2f, 35f)
            }
            MatchPhase.REPLAY_PLAYBACK -> {
                val hitT = sim?.ballHitTimeSec ?: 0.55f
                when (state.replayCameraIndex % 3) {
                    0 -> {
                        // Angle 0: Tight Side/Stump Action Cam tracking ball & impact
                        if (state.animTimeSec <= hitT + 0.12f) {
                            setDesiredCamera(
                                3.4f, 1.28f, (ballPos.z * 0.42f).coerceIn(-1.6f, 10f),
                                ballPos.x, ballPos.y * 0.8f + 0.25f, ballPos.z,
                                32f
                            )
                        } else {
                            setDesiredCamera(
                                ballPos.x * 0.35f + 4.4f,
                                (2.8f + ballPos.y * 0.24f).coerceAtMost(13f),
                                (ballPos.z - 6.4f).coerceAtMost(13f),
                                ballPos.x * 0.85f, ballPos.y * 0.65f + 0.35f, ballPos.z,
                                36f
                            )
                        }
                    }
                    1 -> {
                        // Angle 1: Low Behind-Batter Chase Cam
                        setDesiredCamera(
                            ballPos.x * 0.22f,
                            (2.4f + ballPos.y * 0.22f).coerceAtMost(9.5f),
                            -5.4f,
                            ballPos.x * 0.82f, (ballPos.y * 0.70f + 0.35f).coerceAtLeast(0.45f), ballPos.z.coerceAtLeast(4f),
                            38f
                        )
                    }
                    else -> {
                        // Angle 2: Sweeping Spidercam Overhead
                        setDesiredCamera(
                            13f * sin(tick * 0.35f) + ballPos.x * 0.2f,
                            18.5f,
                            (ballPos.z * 0.35f - 8.5f).coerceIn(-18f, 22f),
                            ballPos.x * 0.65f, 0.5f, ballPos.z * 0.65f + 4f,
                            44f
                        )
                    }
                }
            }
            MatchPhase.BOWLER_RUN_UP -> {
                // Honor the active camera angle with a subtle dramatic push-in during run-up
                val push = (state.animTimeSec / 0.80f).coerceIn(0f, 1f)
                val leftHand = state.striker?.player?.isLeftHanded == true
                when (state.cameraAngle) {
                    CameraAngle.ACTION_STRIKER -> {
                        val sideX = if (leftHand) 0.78f else -0.78f
                        setDesiredCamera(
                            sideX, 2.45f - 0.18f * push, -4.2f + 0.55f * push,
                            0f, 1.05f, 17.5f - 1.5f * push,
                            38f - 3.5f * push
                        )
                    }
                    CameraAngle.BROADCAST -> setDesiredCamera(
                        0.55f, 6.2f - 0.55f * push, 33.8f - 3.2f * push,
                        0f, 0.92f, 2.0f, 33f - 2f * push
                    )
                    CameraAngle.BOWLING_END -> setDesiredCamera(
                        0.90f, 2.25f - 0.12f * push, 24.8f - 2.6f * push,
                        0f, 0.90f, 1.2f, 38f - 2f * push
                    )
                    CameraAngle.SPIDER_AERIAL -> applyBaseCameraPose(state.cameraAngle, tick, leftHand)
                }
            }
            MatchPhase.BALL_PLAYOUT -> {
                if (sim != null && state.animTimeSec > sim.ballHitTimeSec && (ballPos.z > 4.5f || abs(ballPos.x) > 4.5f)) {
                    setDesiredCamera(
                        ballPos.x * 0.18f,
                        (7.8f + ballPos.y * 0.36f).coerceAtMost(20f),
                        -9.8f,
                        ballPos.x * 0.78f, ballPos.y * 0.55f + 0.45f, ballPos.z * 0.80f,
                        41f
                    )
                } else {
                    applyBaseCameraPose(state.cameraAngle, tick, state.striker?.player?.isLeftHanded == true)
                }
            }
            else -> applyBaseCameraPose(state.cameraAngle, tick, state.striker?.player?.isLeftHanded == true)
        }

        // Trigger sparing impact camera shake once on sweet-spot/boundaries or stump crashes
        if (state.phase == MatchPhase.BALL_PLAYOUT && sim != null) {
            if (sim !== lastShakeSimRef && state.animTimeSec >= sim.ballHitTimeSec) {
                lastShakeSimRef = sim
                lastStumpShakeFired = false
                if (sim.stumpsHit) {
                    shakeIntensity = 0.22f
                    shakeTimeLeft = 0.28f
                } else if (sim.isSix) {
                    shakeIntensity = 0.16f
                    shakeTimeLeft = 0.24f
                } else if (sim.isFour) {
                    shakeIntensity = 0.10f
                    shakeTimeLeft = 0.18f
                }
            }
            if (!lastStumpShakeFired && state.isRunOutOnLivePlay && state.animTimeSec >= sim.throwArrivalTimeSec) {
                lastStumpShakeFired = true
                shakeIntensity = 0.20f
                shakeTimeLeft = 0.26f
            }
        }

        // Frame-rate-independent exponential damping so 30/60/90/120 Hz cameras feel equally smooth
        val camRate = if (state.phase == MatchPhase.REPLAY_PLAYBACK) 12.0f else 9.0f
        val smooth = (1f - exp(-frameDeltaSec * camRate)).coerceIn(0f, 1f)
        for (i in 0..2) {
            camPos[i] += (desiredCamPos[i] - camPos[i]) * smooth
            camLook[i] += (desiredCamLook[i] - camLook[i]) * smooth
        }
        if (shakeTimeLeft > 0f) {
            shakeTimeLeft = (shakeTimeLeft - frameDeltaSec).coerceAtLeast(0f)
            val env = (shakeTimeLeft / 0.28f).coerceIn(0f, 1f)
            val amp = shakeIntensity * env * env
            camPos[0] += sin(tick * 67f) * amp
            camPos[1] += cos(tick * 53f) * amp * 0.75f
        }
        val fovSmooth = (1f - exp(-frameDeltaSec * 10.5f)).coerceIn(0f, 1f)
        currentFov += (desiredCamFov - currentFov) * fovSmooth
    }

    private fun setDesiredCamera(
        px: Float, py: Float, pz: Float,
        lx: Float, ly: Float, lz: Float,
        fov: Float
    ) {
        desiredCamPos[0] = px; desiredCamPos[1] = py; desiredCamPos[2] = pz
        desiredCamLook[0] = lx; desiredCamLook[1] = ly; desiredCamLook[2] = lz
        desiredCamFov = fov
    }

    private fun applyBaseCameraPose(angle: CameraAngle, tick: Float, isLeftHanded: Boolean = false) = when (angle) {
        CameraAngle.ACTION_STRIKER -> {
            // Over-the-shoulder behind-batter framing so batter, stumps, pitch, bowler and ball are large and clear
            val sideX = if (isLeftHanded) 0.78f else -0.78f
            setDesiredCamera(sideX, 2.45f, -4.2f, 0f, 1.05f, 16.5f, 38f)
        }
        CameraAngle.BROADCAST -> setDesiredCamera(0.55f, 6.2f, 33.8f, 0f, 0.90f, 2.0f, 33f)
        CameraAngle.SPIDER_AERIAL -> setDesiredCamera(
            14f * sin(tick * 0.22f), 19.5f, -10.5f + 8f * cos(tick * 0.16f),
            0f, 0.50f, 9.5f, 45f
        )
        CameraAngle.BOWLING_END -> setDesiredCamera(0.90f, 2.25f, 24.8f, 0f, 0.85f, 1.2f, 38f)
    }

    private fun computeBallPos(state: LiveMatchState): Vec3 {
        val t = state.animTimeSec
        if (state.phase == MatchPhase.BOWLER_RUN_UP) {
            val p = (t / 0.80f).coerceIn(0f, 1f)
            val isSpinner = state.activePreImpact?.deliveryType?.isSpinner
                ?: state.selectedDeliveryType.isSpinner
            val startZ = if (isSpinner) 24.4f else 27.2f
            val bowlerZ = startZ - (startZ - 19.4f) * p
            if (p < 0.72f) {
                lastBallSeamDeg = p * (if (isSpinner) 160f else 90f)
                val bounceAmp = if (isSpinner) 0.03f else 0.08f
                return Vec3(0.58f, 1.25f + bounceAmp * sin(p * (if (isSpinner) 11.5f else 18f)), bowlerZ - 0.18f)
            } else {
                val rel = ((p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val bx = 0.58f + (0.28f - 0.58f) * rel
                val by = 1.28f + (2.08f - 1.28f) * sin(rel * PI.toFloat() * 0.5f)
                lastBallSeamDeg = 90f + rel * 180f
                return Vec3(bx, by, bowlerZ.coerceAtLeast(19.4f))
            }
        }
        if (state.phase == MatchPhase.TIMING_WINDOW || state.phase == MatchPhase.BALL_IN_FLIGHT) {
            val pre = state.activePreImpact
            if (pre != null && pre.preImpactFrames.isNotEmpty()) {
                val normP = state.timingProgress.coerceIn(0f, 1.0f)
                val targetT = normP * pre.hitTimeSec
                val kf = findKeyframeAtOrAfter(pre.preImpactFrames, targetT)
                lastBallSeamDeg = kf.seamAngleDeg
                return kf.pos
            }
            val p = state.timingProgress.coerceIn(0f, 1.05f)
            val pitchZ = state.selectedPitchZone.targetZ
            val pitchX = if (state.userBattingNow) 0.04f else state.selectedPitchX
            val pitchFrac = ((19.4f - pitchZ) / (19.4f - 1.22f)).coerceIn(0.35f, 0.92f)
            lastBallSeamDeg = p * 540f
            return if (p < pitchFrac) {
                val u = (p / pitchFrac).coerceIn(0f, 1f)
                val x = 0.28f + (pitchX - 0.28f) * u
                val z = 19.4f + (pitchZ - 19.4f) * u
                val y = (2.08f * (1f - u) + 0.044f * u + 0.42f * sin(u * PI.toFloat())).coerceAtLeast(0.044f)
                Vec3(x, y, z)
            } else {
                val u = ((p - pitchFrac) / (1f - pitchFrac).coerceAtLeast(0.15f)).coerceIn(0f, 1.15f)
                val z = pitchZ + (1.22f - pitchZ) * u
                val y = (0.044f + 0.78f * sin((u.coerceAtMost(1f)) * PI.toFloat() * 0.65f)).coerceAtLeast(0.044f)
                Vec3(pitchX, y, z)
            }
        }
        val sim = state.activeSimulation ?: run {
            lastBallSeamDeg = 0f
            return Vec3(0.58f, 1.26f, 27.0f)
        }
        if (state.phase == MatchPhase.BALL_PLAYOUT && sim.canRunBetweenWickets && t >= sim.fielderPickupTimeSec) {
            val throwDur = (sim.throwArrivalTimeSec - sim.fielderPickupTimeSec).coerceAtLeast(0.25f)
            val u = ((t - sim.fielderPickupTimeSec) / throwDur).coerceIn(0f, 1f)
            val start = sim.pickupPos
            val tx = start.x * (1f - u)
            val tz = start.z + (sim.throwTargetZ - start.z) * u
            val ty = (0.9f * (1f - u) + 0.45f * u + 1.85f * sin(u * PI.toFloat())).coerceAtLeast(0.05f)
            lastBallSeamDeg = t * 480f
            return Vec3(tx, ty, tz)
        }
        val pre = sim.preImpactFrames
        val post = sim.postImpactFrames
        if (pre.isEmpty() && post.isEmpty()) {
            lastBallSeamDeg = 0f
            return Vec3(0f, 0.5f, 1.22f)
        }
        val kf = if (pre.isNotEmpty() && t <= pre.last().timeSec) {
            findKeyframeAtOrAfter(pre, t)
        } else if (post.isNotEmpty()) {
            findKeyframeAtOrAfter(post, t)
        } else {
            pre.last()
        }
        lastBallSeamDeg = kf.seamAngleDeg
        return kf.pos
    }

    private fun findKeyframeAtOrAfter(frames: List<BallKeyframe>, targetT: Float): BallKeyframe {
        var i = 0
        val n = frames.size
        while (i < n) {
            val kf = frames[i]
            if (kf.timeSec >= targetT) return kf
            i++
        }
        return frames[n - 1]
    }

    private fun drawStadiumEnvironment(
        state: LiveMatchState,
        quality: GraphicsQuality,
        tick: Float,
        posH: Int,
        normH: Int,
        uvH: Int
    ) {
        fillRgb(state.venue.seatColorHex, seatRgb)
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

        // Sight screen behind bowler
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

        // Batched Boundary Cushions (3 VBO draw calls instead of 36!)
        val cBatches = cushionBatches
        if (cBatches != null) {
            for (b in 0..2) {
                val col = cushionColors[b]
                drawBatchedMesh(
                    mesh = cBatches[b], ty = 0f,
                    r = col[0], g = col[1], b = col[2], a = 1f,
                    roughness = 0.45f, metallic = 0f, spec = 0.3f,
                    posH = posH, normH = normH, uvH = uvH
                )
            }
        }

        // 4 Towering Floodlight Pylons
        val glow = state.weather.floodlightsOn
        for (i in towerCoords.indices) {
            val tc = towerCoords[i]
            drawPbrMeshRotated(
                cylMesh, 0, false, 0,
                tc.x, 26f, tc.z, 0f, 0f, 0f, 2.2f, 52f, 2.2f,
                0.56f, 0.62f, 0.70f, 1f, 0.38f, 0.78f, 0.65f, posH, normH, uvH
            )
            val yaw = (atan2(-tc.x, 10f - tc.z) * 180f / PI.toFloat())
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

        // Batched Animated Spectator Waves (8 VBO draw calls total for up to 200 spectators!)
        val shirts = crowdShirtBatches
        val heads = crowdHeadBatches
        if (shirts != null && heads != null) {
            val banner = state.outcomeBanner
            val cheerBoost = if (banner != null && (banner.contains("SIX") || banner.contains("OUT") || banner.contains("FOUR"))) 0.35f else 0.10f
            for (b in 0..3) {
                val waveY = abs(sin(tick * 5.2f + b * 1.15f)) * cheerBoost
                val cRgb = crowdShirtColors[b]
                drawBatchedMesh(
                    mesh = shirts[b], ty = waveY,
                    r = cRgb[0], g = cRgb[1], b = cRgb[2], a = 1f,
                    roughness = 0.85f, metallic = 0f, spec = 0.1f,
                    posH = posH, normH = normH, uvH = uvH
                )
                drawBatchedMesh(
                    mesh = heads[b], ty = waveY,
                    r = 0.76f, g = 0.58f, b = 0.44f, a = 1f,
                    roughness = 0.75f, metallic = 0f, spec = 0.1f,
                    posH = posH, normH = normH, uvH = uvH
                )
            }
        }
    }

    private fun drawWickets(z: Float, broken: Boolean, animT: Float, posH: Int, normH: Int, uvH: Int) {
        val activeT = if (broken) animT.coerceAtLeast(0.01f) else 0f
        for (idx in 0..2) {
            val s = StumpPhysics.sampleStump(idx, z, activeT)
            val r = if (broken && idx == 1) 1.0f else 0.94f
            val g = if (broken && idx == 1) 0.28f else 0.84f
            val b = if (broken && idx == 1) 0.22f else 0.52f
            drawPbrMeshRotated(
                cylMesh, 0, false, 0,
                s.pos.x, s.pos.y, s.pos.z,
                s.rotXDeg, s.rotYDeg, s.rotZDeg,
                0.044f, 0.711f, 0.044f,
                r, g, b, 1f, 0.42f, 0f, 0.40f, posH, normH, uvH
            )
        }
        val bailCol = if (broken) bailRedRgb else bailGoldRgb
        val bailMode = if (broken) 1 else 0
        for (bailIdx in 0..1) {
            val bSample = StumpPhysics.sampleBail(bailIdx, z, activeT)
            drawPbrMeshRotated(
                cylMesh, 0, false, bailMode,
                bSample.pos.x, bSample.pos.y, bSample.pos.z,
                bSample.rotXDeg, bSample.rotYDeg, bSample.rotZDeg,
                0.03f, 0.105f, 0.03f,
                bailCol[0], bailCol[1], bailCol[2], 1f, 0.35f, 0f, 0.45f, posH, normH, uvH
            )
        }
    }

    private fun drawAllRiggedActors(
        state: LiveMatchState,
        quality: GraphicsQuality,
        tick: Float,
        posH: Int,
        normH: Int,
        uvH: Int
    ) {
        fillRgb(state.battingTeam.primaryColorHex, batColRgb)
        fillRgb(state.battingTeam.secondaryColorHex, batAccRgb)
        fillRgb(state.bowlingTeam.primaryColorHex, bowlColRgb)
        fillRgb(state.bowlingTeam.secondaryColorHex, bowlAccRgb)

        val effectiveBatKit = if (state.format == MatchFormat.TEST) whiteKitRgb else batColRgb
        val effectiveBowlKit = if (state.format == MatchFormat.TEST) whiteKitRgb else bowlColRgb

        copyRgb(effectiveBowlKit, fielderStyle.jerseyRgb)
        copyRgb(effectiveBowlKit, fielderStyle.pantsRgb)
        copyRgb(effectiveBowlKit, keeperStyle.jerseyRgb)
        copyRgb(effectiveBowlKit, keeperStyle.pantsRgb)
        copyRgb(effectiveBowlKit, bowlerStyle.jerseyRgb)
        copyRgb(effectiveBowlKit, bowlerStyle.pantsRgb)
        copyRgb(effectiveBatKit, strikerStyleBase.jerseyRgb)
        copyRgb(effectiveBatKit, strikerStyleBase.pantsRgb)
        copyRgb(effectiveBatKit, strikerStyleLeft.jerseyRgb)
        copyRgb(effectiveBatKit, strikerStyleLeft.pantsRgb)

        val sim = state.activeSimulation
        val fielders = sim?.fielders
            ?: state.customFielders?.takeIf { it.isNotEmpty() }
            ?: CricketPhysicsEngine.fieldersForPreset(state.fieldPreset)
        val dt = frameDeltaSec
        val isPlayout = state.phase == MatchPhase.BALL_PLAYOUT || state.phase == MatchPhase.REPLAY_PLAYBACK
        val celebrationStartT = if (sim != null) {
            StumpPhysics.resolveCelebrationStartTimeSec(sim, state.isRunOutOnLivePlay)
        } else Float.POSITIVE_INFINITY
        val wicketCelebration = state.phase == MatchPhase.MATCH_OVER ||
            (isPlayout && sim != null &&
                (sim.onFieldOutDecision || state.isRunOutOnLivePlay) &&
                state.animTimeSec >= celebrationStartT)

        // 1. Main Bowler-End Umpire (all 10 official signals) & Square-Leg Umpire
        val mainSignal = StumpPhysics.resolveUmpireSignal(
            phase = state.phase,
            sim = sim,
            animTimeSec = state.animTimeSec,
            isRunOut = state.isRunOutOnLivePlay
        )
        val mainUmpirePose = poseSmoother.blend(
            0, SkeletalCricketRenderer.umpirePose(mainSignal, tick), dt, speed = 11f
        )
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(-0.35f, 0f, 21.8f),
            yawDeg = 180f,
            pose = mainUmpirePose,
            style = umpireStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )
        val sqSignal = if (mainSignal == UmpireSignal.THIRD_UMPIRE_DRS) UmpireSignal.THIRD_UMPIRE_DRS else UmpireSignal.NONE
        val sqUmpirePose = poseSmoother.blend(
            1, SkeletalCricketRenderer.umpirePose(sqSignal, tick), dt, speed = 10f
        )
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(-19.5f, 0f, 1.22f),
            yawDeg = 90f,
            pose = sqUmpirePose,
            style = umpireStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )

        // 2. 9 Articulated Fielders (speed-matched pursuit, zero foot sliding, dive/catch/scoop/throw -> celebration)
        val chaseElapsed = if (sim != null && isPlayout && state.animTimeSec > sim.ballHitTimeSec) {
            (state.animTimeSec - sim.ballHitTimeSec).coerceAtLeast(0f)
        } else 0f

        for (idx in fielders.indices) {
            val f = fielders[idx]
            val dx = f.interceptPos.x - f.basePos.x
            val dz = f.interceptPos.z - f.basePos.z
            val totalDist = hypot(dx, dz)
            // Move by actual fielder speedMps so boots stay grounded at the real sprint stride rate
            val maxSpeed = f.speedMps.coerceIn(5.5f, 11.5f)
            val traveled = if (totalDist > 0.01f && chaseElapsed > 0f) {
                (maxSpeed * chaseElapsed).coerceAtMost(totalDist)
            } else 0f
            val frac = if (totalDist > 0.01f) (traveled / totalDist).coerceIn(0f, 1f) else 0f
            val fx = f.basePos.x + dx * frac
            val fz = f.basePos.z + dz * frac
            val isMoving = totalDist > 0.45f && frac in 0.005f..0.995f
            val isInterceptor = isPlayout && sim != null && idx == sim.interceptingFielderIndex
            val isCatching = isInterceptor && sim != null &&
                sim.dismissalType == DismissalType.CAUGHT &&
                state.animTimeSec in (sim.fielderPickupTimeSec - 0.28f)..(sim.fielderPickupTimeSec + 0.26f)
            val isDiving = isInterceptor && sim != null &&
                !isCatching &&
                (totalDist >= 6.5f || sim.isFour) &&
                state.animTimeSec in (sim.fielderPickupTimeSec - 0.34f)..(sim.fielderPickupTimeSec + 0.14f)
            val isCollecting = isInterceptor && sim != null &&
                !isCatching && !isDiving &&
                sim.canRunBetweenWickets &&
                state.animTimeSec in (sim.fielderPickupTimeSec - 0.18f)..(sim.fielderPickupTimeSec + 0.38f)
            val yaw = when {
                isCollecting -> atan2(-fx, (sim?.throwTargetZ ?: 0f) - fz) * 180f / PI.toFloat()
                isCatching -> atan2(-fx, 1.22f - fz) * 180f / PI.toFloat()
                isMoving || isDiving -> atan2(dx, dz) * 180f / PI.toFloat()
                else -> atan2(-fx, 1.22f - fz) * 180f / PI.toFloat()
            }
            val targetPose = when {
                wicketCelebration -> SkeletalCricketRenderer.celebrationPose(tick + idx * 0.45f)
                isCatching && sim != null -> {
                    val cp = ((state.animTimeSec - (sim.fielderPickupTimeSec - 0.28f)) / 0.54f).coerceIn(0f, 1f)
                    SkeletalCricketRenderer.fielderCatchPose(cp)
                }
                isDiving && sim != null -> {
                    val dp = ((state.animTimeSec - (sim.fielderPickupTimeSec - 0.34f)) / 0.48f).coerceIn(0f, 1f)
                    SkeletalCricketRenderer.fielderDivePose(dp)
                }
                isCollecting && sim != null -> {
                    val tp = ((state.animTimeSec - (sim.fielderPickupTimeSec - 0.18f)) / 0.56f).coerceIn(0f, 1f)
                    SkeletalCricketRenderer.fielderPickupThrowPose(tp)
                }
                isMoving -> SkeletalCricketRenderer.runningSprintPose(traveled * 2.15f + idx * 0.7f)
                else -> fielderIdlePose
            }
            val blendedFielder = poseSmoother.blend(2 + idx, targetPose, dt, speed = 13f)
            skeletalRenderer.drawRiggedPlayer(
                vpMatrix = vpMatrix,
                worldPos = Vec3(fx, 0f, fz),
                yawDeg = yaw,
                pose = blendedFielder,
                style = fielderStyle,
                showShadow = quality.showShadows,
                posH = posH, normH = normH, uvH = uvH
            )
        }

        // 3. Wicketkeeper crouched behind stumps (tracks ball laterally & snaps glove take before appealing)
        val ballBehindCrease = isPlayout && sim != null &&
            (sim.contactQuality == com.example.engine.ContactQuality.MISSED ||
                sim.dismissalType == DismissalType.CAUGHT_BEHIND ||
                sim.dismissalType == DismissalType.STUMPED ||
                sim.isWide)
        val keeperTargetX = if (sim != null && (state.phase == MatchPhase.TIMING_WINDOW || state.phase == MatchPhase.BALL_IN_FLIGHT || ballBehindCrease)) {
            sim.creasePoint.x.coerceIn(-0.95f, 0.95f)
        } else 0f
        val keeperTakeWindow = ballBehindCrease && sim != null &&
            state.animTimeSec in (sim.ballHitTimeSec + 0.02f)..(sim.ballHitTimeSec + 0.28f)
        val keeperAppeal = (wicketCelebration || state.phase == MatchPhase.DRS_APPEAL_PROMPT) &&
            (sim?.onFieldOutDecision == true || state.isRunOutOnLivePlay) && !keeperTakeWindow
        val keeperPose = poseSmoother.blend(
            11,
            SkeletalCricketRenderer.wicketkeeperPose(
                isCrouched = state.phase != MatchPhase.PRE_DELIVERY && !keeperAppeal,
                appealRise = keeperAppeal,
                isTakingBall = keeperTakeWindow,
                takeSideSign = (keeperTargetX / 0.65f).coerceIn(-1f, 1f)
            ),
            dt,
            speed = 14f
        )
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(keeperTargetX, 0f, -2.25f),
            yawDeg = 0f,
            pose = keeperPose,
            style = keeperStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )

        // 4. Bowler with Eased Run-up, Distance-Locked Stride, Distinct Pace/Spin Action & Celebration
        val isSpinner = state.activePreImpact?.deliveryType?.isSpinner
            ?: sim?.deliveryType?.isSpinner
            ?: state.selectedDeliveryType.isSpinner
        val rawRunProg = when (state.phase) {
            MatchPhase.BOWLER_RUN_UP -> (state.animTimeSec / 0.80f).coerceIn(0f, 1f)
            MatchPhase.PRE_DELIVERY -> 0f
            else -> 1f
        }
        // Subtle ease-in acceleration for pace bowlers so start mark doesn't snap to full speed
        val runProg = if (!isSpinner && state.phase == MatchPhase.BOWLER_RUN_UP) {
            val s = rawRunProg * rawRunProg * (3f - 2f * rawRunProg)
            rawRunProg * 0.45f + s * 0.55f
        } else rawRunProg
        val startBowlerZ = if (isSpinner) 24.4f else 27.6f
        val bowlerZ = startBowlerZ - (startBowlerZ - 19.4f) * runProg
        val bowlerActivePose = state.phase == MatchPhase.BOWLER_RUN_UP ||
            state.phase == MatchPhase.TIMING_WINDOW ||
            state.phase == MatchPhase.BALL_IN_FLIGHT ||
            state.phase == MatchPhase.BALL_PLAYOUT ||
            state.phase == MatchPhase.REPLAY_PLAYBACK
        val targetBowlerPose = if (wicketCelebration) {
            SkeletalCricketRenderer.celebrationPose(tick)
        } else {
            SkeletalCricketRenderer.bowlingActionPose(runProg, bowlerActivePose, isSpinner)
        }
        val bowlerPose = poseSmoother.blend(12, targetBowlerPose, dt, speed = 15f)
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(0.45f, 0f, bowlerZ),
            yawDeg = 180f,
            pose = bowlerPose,
            style = bowlerStyle,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )

        // 5. Striker & Non-Striker (guard tap -> backlift -> eased stroke -> correctly oriented running + bat grounding)
        val strikerZ: Float
        val nonStrikerZ: Float
        val strikerRunStartZ: Float
        val strikerRunTargetZ: Float
        val nonStrikerRunStartZ: Float
        val nonStrikerRunTargetZ: Float
        val runProgress01: Float
        val runningNow: Boolean
        if (state.phase == MatchPhase.BALL_PLAYOUT && sim != null && sim.canRunBetweenWickets) {
            if (state.userBattingNow) {
                val legFlip = (state.completedRunsThisBall % 2 == 1)
                val p = if (state.isRunningActive) state.runLegProgress else 0f
                strikerRunStartZ = if (legFlip) 18.8f else 1.22f
                strikerRunTargetZ = if (legFlip) 1.22f else 18.8f
                nonStrikerRunStartZ = if (legFlip) 1.22f else 18.8f
                nonStrikerRunTargetZ = if (legFlip) 18.8f else 1.22f
                strikerZ = strikerRunStartZ + (strikerRunTargetZ - strikerRunStartZ) * p
                nonStrikerZ = nonStrikerRunStartZ + (nonStrikerRunTargetZ - nonStrikerRunStartZ) * p
                runProgress01 = p
                runningNow = state.isRunningActive
            } else if (sim.possibleRunningRuns > 0 && state.animTimeSec > sim.ballHitTimeSec) {
                val runFrac = ((state.animTimeSec - sim.ballHitTimeSec) / 1.5f).coerceIn(0f, 1f)
                val s = sin(runFrac * PI.toFloat() * 0.5f)
                strikerRunStartZ = 1.22f
                strikerRunTargetZ = 18.8f
                nonStrikerRunStartZ = 18.8f
                nonStrikerRunTargetZ = 1.22f
                strikerZ = 1.22f + 17.58f * s
                nonStrikerZ = 18.8f - 17.58f * s
                runProgress01 = s
                runningNow = runFrac < 0.99f
            } else {
                strikerRunStartZ = 1.22f; strikerRunTargetZ = 18.8f
                nonStrikerRunStartZ = 18.8f; nonStrikerRunTargetZ = 1.22f
                strikerZ = 1.22f; nonStrikerZ = 18.8f
                runProgress01 = 0f; runningNow = false
            }
        } else {
            strikerRunStartZ = 1.22f; strikerRunTargetZ = 18.8f
            nonStrikerRunStartZ = 18.8f; nonStrikerRunTargetZ = 1.22f
            strikerZ = 1.22f; nonStrikerZ = 18.8f
            runProgress01 = 0f; runningNow = false
        }

        val strikerDist = abs(strikerZ - strikerRunStartZ)
        val nonStrikerDist = abs(nonStrikerZ - nonStrikerRunStartZ)
        val isGrounding = runningNow && runProgress01 >= 0.86f
        val groundReach = ((runProgress01 - 0.86f) / 0.14f).coerceIn(0f, 1f)

        val isLeftHand = state.striker?.player?.isLeftHanded == true
        val targetStrikerPose = when {
            isGrounding -> SkeletalCricketRenderer.batGroundingPose(groundReach)
            runningNow -> SkeletalCricketRenderer.runningSprintPose(strikerDist * 2.05f)
            isPlayout && sim != null -> {
                val swingFrac = ((state.animTimeSec - (sim.ballHitTimeSec - 0.14f)) / 0.28f).coerceIn(0f, 1f)
                SkeletalCricketRenderer.battingStrokePose(sim.shotType, sim.shotAngleDeg, swingFrac, isLeftHand)
            }
            state.phase == MatchPhase.BOWLER_RUN_UP -> {
                val charge = (state.animTimeSec / 0.72f).coerceIn(0f, 0.75f)
                SkeletalCricketRenderer.battingBackliftPose(isLeftHand, charge)
            }
            state.phase == MatchPhase.TIMING_WINDOW || state.phase == MatchPhase.BALL_IN_FLIGHT -> {
                val charge = (0.75f + 0.25f * state.timingProgress).coerceIn(0f, 1f)
                SkeletalCricketRenderer.battingBackliftPose(isLeftHand, charge)
            }
            else -> SkeletalCricketRenderer.battingStancePose(isLeftHand, tick)
        }
        val strikerPose = poseSmoother.blend(13, targetStrikerPose, dt, speed = 18f)

        val strikerX = if (runningNow) -0.45f else if (isLeftHand) 0.24f else -0.24f
        val strikerYaw = when {
            runningNow -> StumpPhysics.runnerYawDeg(strikerRunStartZ, strikerRunTargetZ)
            isLeftHand -> -74f
            else -> 74f
        }
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(strikerX, 0f, strikerZ),
            yawDeg = strikerYaw,
            pose = strikerPose,
            style = if (isLeftHand) strikerStyleLeft else strikerStyleBase,
            showShadow = quality.showShadows,
            posH = posH, normH = normH, uvH = uvH
        )

        val targetNonStrikerPose = when {
            isGrounding -> SkeletalCricketRenderer.batGroundingPose(groundReach)
            runningNow -> SkeletalCricketRenderer.runningSprintPose(nonStrikerDist * 2.05f + 1.4f)
            else -> nonStrikerIdlePose
        }
        val nonStrikerPose = poseSmoother.blend(14, targetNonStrikerPose, dt, speed = 14f)
        val nonStrikerX = if (runningNow) 0.45f else -0.76f
        val nonStrikerYaw = if (runningNow) {
            StumpPhysics.runnerYawDeg(nonStrikerRunStartZ, nonStrikerRunTargetZ)
        } else 170f
        skeletalRenderer.drawRiggedPlayer(
            vpMatrix = vpMatrix,
            worldPos = Vec3(nonStrikerX, 0f, nonStrikerZ),
            yawDeg = nonStrikerYaw,
            pose = nonStrikerPose,
            style = strikerStyleBase,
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
            var i = 0
            while (i < pts.size - 1) {
                val a = pts[i]
                val b = pts[(i + 2).coerceAtMost(pts.lastIndex)]
                val mx = (a.x + b.x) * 0.5f
                val my = (a.y + b.y) * 0.5f
                val mz = (a.z + b.z) * 0.5f
                val dx = b.x - a.x; val dy = b.y - a.y; val dz = b.z - a.z
                val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.05f)
                drawPbrMeshRotated(
                    sphereMesh, 0, false, 1,
                    mx, my, mz, 0f, 0f, 0f,
                    0.09f, 0.09f, len * 1.15f, rCol, gCol, bCol, 0.92f,
                    1f, 0f, 0f, posH, normH, uvH
                )
                i += 2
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

        // Zero-allocation ball trail across pre/post impact lists
        if (sim != null && (state.phase == MatchPhase.BALL_IN_FLIGHT || state.phase == MatchPhase.TIMING_WINDOW || state.phase == MatchPhase.BALL_PLAYOUT || state.phase == MatchPhase.REPLAY_PLAYBACK)) {
            val minT = state.animTimeSec - 0.18f
            val maxT = state.animTimeSec
            GLES20.glDepthMask(false)
            drawTrailList(sim.preImpactFrames, minT, maxT, posH, normH, uvH)
            drawTrailList(sim.postImpactFrames, minT, maxT, posH, normH, uvH)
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

    private fun drawTrailList(
        frames: List<BallKeyframe>,
        minT: Float,
        maxT: Float,
        posH: Int,
        normH: Int,
        uvH: Int
    ) {
        val window = (maxT - minT).coerceAtLeast(0.001f)
        for (i in frames.indices) {
            val kf = frames[i]
            val t = kf.timeSec
            if (t < minT) continue
            if (t > maxT) break
            val alpha = ((t - minT) / window) * 0.40f
            drawPbrMeshRotated(
                sphereMesh, 0, false, 1,
                kf.pos.x, kf.pos.y, kf.pos.z, 0f, 0f, 0f,
                0.034f, 0.034f, 0.034f, 1f, 0.85f, 0.3f, alpha,
                1f, 0f, 0f, posH, normH, uvH
            )
        }
    }

    private fun drawRain3D(count: Int, tick: Float, posH: Int, normH: Int, uvH: Int) {
        GLES20.glDepthMask(false)
        val n = count.coerceAtMost(80)
        for (i in 0 until n) {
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

    private fun drawBatchedMesh(
        mesh: GlMesh,
        ty: Float,
        r: Float, g: Float, b: Float, a: Float,
        roughness: Float, metallic: Float, spec: Float,
        posH: Int, normH: Int, uvH: Int
    ) {
        if (mesh.vertexCount <= 0) return
        Matrix.setIdentityM(modelMatrix, 0)
        if (ty != 0f) Matrix.translateM(modelMatrix, 0, 0f, ty, 0f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(h.uMVPMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(h.uModelMatrix, 1, false, modelMatrix, 0)
        GLES20.glUniform4f(h.uColor, r, g, b, a)
        GLES20.glUniform1f(h.uRoughness, roughness)
        GLES20.glUniform1f(h.uMetallic, metallic)
        GLES20.glUniform1f(h.uSpecIntensity, spec)
        GLES20.glUniform1i(h.uUseTexture, 0)
        GLES20.glUniform1i(h.uMode, 0)
        mesh.draw(posH, normH, uvH)
        drawCallsThisFrame++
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

        GLES20.glUniformMatrix4fv(h.uMVPMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(h.uModelMatrix, 1, false, modelMatrix, 0)
        GLES20.glUniform4f(h.uColor, r, g, b, a)
        GLES20.glUniform1f(h.uRoughness, roughness)
        GLES20.glUniform1f(h.uMetallic, metallic)
        GLES20.glUniform1f(h.uSpecIntensity, spec)
        GLES20.glUniform1i(h.uUseTexture, if (useTexture) 1 else 0)
        GLES20.glUniform1i(h.uMode, mode)

        if (useTexture) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        }
        mesh.draw(posH, normH, uvH)
        drawCallsThisFrame++
    }

    private fun fillRgb(argb: Long, out: FloatArray) {
        out[0] = ((argb shr 16) and 0xFF) / 255f
        out[1] = ((argb shr 8) and 0xFF) / 255f
        out[2] = (argb and 0xFF) / 255f
    }

    private fun copyRgb(src: FloatArray, dst: FloatArray) {
        dst[0] = src[0]
        dst[1] = src[1]
        dst[2] = src[2]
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
