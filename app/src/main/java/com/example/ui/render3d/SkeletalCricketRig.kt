package com.example.ui.render3d

import android.opengl.GLES20
import android.opengl.Matrix
import com.example.data.model.ShotType
import com.example.engine.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class RigPose(
    val pelvisOffsetY: Float = 0f,
    val spineLeanDeg: Float = 8f,
    val torsoYawDeg: Float = 0f,
    val headYawDeg: Float = 0f,
    val headPitchDeg: Float = 0f,
    val lHipPitchDeg: Float = 0f,
    val lHipRollDeg: Float = -5f,
    val lKneeBendDeg: Float = 6f,
    val rHipPitchDeg: Float = 0f,
    val rHipRollDeg: Float = 5f,
    val rKneeBendDeg: Float = 6f,
    val lShoulderPitchDeg: Float = 10f,
    val lShoulderRollDeg: Float = -14f,
    val lElbowBendDeg: Float = -18f,
    val rShoulderPitchDeg: Float = 10f,
    val rShoulderRollDeg: Float = 14f,
    val rElbowBendDeg: Float = -18f,
    val batPitchDeg: Float = -12f,
    val batRollDeg: Float = 0f
)

data class PlayerStyleConfig(
    val jerseyRgb: FloatArray,
    val accentRgb: FloatArray,
    val pantsRgb: FloatArray,
    val skinRgb: FloatArray,
    val helmetRgb: FloatArray,
    val hasHelmet: Boolean,
    val hasCapOrHat: Boolean,
    val isUmpireHat: Boolean,
    val hasLegPads: Boolean,
    val hasGloves: Boolean,
    val hasBat: Boolean,
    val isLeftHanded: Boolean = false
)

class CricketSkeletonMeshes(
    val torsoMesh: GlMesh,
    val limbUpperMesh: GlMesh,
    val limbLowerMesh: GlMesh,
    val sphereMesh: GlMesh,
    val cylMesh: GlMesh,
    val boxMesh: GlMesh,
    val helmetMesh: GlMesh,
    val batMesh: GlMesh,
    val discMesh: GlMesh
)

class SkeletalCricketRenderer(
    private val shader: GlShaderProgram,
    private val meshes: CricketSkeletonMeshes
) {
    private val matrixStack = Array(12) { FloatArray(16) }
    private var stackTop = 0
    private val mvpMatrix = FloatArray(16)
    private val drawMatrix = FloatArray(16)
    private val shadowMatrix = FloatArray(16)
    private val rootMatrix = FloatArray(16)
    private val gloveRgb = floatArrayOf(0.95f, 0.96f, 0.98f)

    private fun pushMatrix(base: FloatArray? = null) {
        if (base != null) {
            System.arraycopy(base, 0, matrixStack[stackTop], 0, 16)
        } else if (stackTop > 0) {
            System.arraycopy(matrixStack[stackTop - 1], 0, matrixStack[stackTop], 0, 16)
        } else {
            Matrix.setIdentityM(matrixStack[0], 0)
        }
        stackTop++
    }

    private fun popMatrix() {
        if (stackTop > 0) stackTop--
    }

    private fun current(): FloatArray = matrixStack[stackTop - 1]

    fun drawRiggedPlayer(
        vpMatrix: FloatArray,
        worldPos: Vec3,
        yawDeg: Float,
        pose: RigPose,
        style: PlayerStyleConfig,
        showShadow: Boolean,
        posH: Int,
        normH: Int,
        uvH: Int
    ) {
        if (showShadow) {
            GLES20.glDepthMask(false)
            Matrix.setIdentityM(shadowMatrix, 0)
            Matrix.translateM(shadowMatrix, 0, worldPos.x + 0.14f, 0.032f, worldPos.z - 0.10f)
            Matrix.scaleM(shadowMatrix, 0, 0.52f, 1f, 0.52f)
            drawPart(
                meshes.discMesh, vpMatrix, shadowMatrix,
                0f, 0f, 0f, 0.36f,
                roughness = 1f, metallic = 0f, spec = 0f, mode = 1,
                posH = posH, normH = normH, uvH = uvH
            )
            GLES20.glDepthMask(true)
        }

        stackTop = 0
        Matrix.setIdentityM(rootMatrix, 0)
        Matrix.translateM(rootMatrix, 0, worldPos.x, worldPos.y + 0.90f + pose.pelvisOffsetY, worldPos.z)
        Matrix.rotateM(rootMatrix, 0, yawDeg, 0f, 1f, 0f)
        pushMatrix(rootMatrix)

        // Pelvis / Cricket Trousers Hips
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.34f, 0.16f, 0.22f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), style.pantsRgb[0], style.pantsRgb[1], style.pantsRgb[2], 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
        popMatrix()

        // --- LEFT LEG (Hip -> Thigh -> Knee -> Shin/Pads -> Spiked Cricket Boot) ---
        drawLegChain(
            vpMatrix = vpMatrix,
            sideSign = -1f,
            hipPitchDeg = pose.lHipPitchDeg,
            hipRollDeg = pose.lHipRollDeg,
            kneeBendDeg = pose.lKneeBendDeg,
            style = style,
            posH = posH, normH = normH, uvH = uvH
        )

        // --- RIGHT LEG ---
        drawLegChain(
            vpMatrix = vpMatrix,
            sideSign = 1f,
            hipPitchDeg = pose.rHipPitchDeg,
            hipRollDeg = pose.rHipRollDeg,
            kneeBendDeg = pose.rKneeBendDeg,
            style = style,
            posH = posH, normH = normH, uvH = uvH
        )

        // --- SPINE / ATHLETIC TORSO ---
        pushMatrix()
        Matrix.rotateM(current(), 0, pose.spineLeanDeg, 1f, 0f, 0f)
        Matrix.rotateM(current(), 0, pose.torsoYawDeg, 0f, 1f, 0f)

        // Athletic V-tapered jersey torso (0 -> +0.56m)
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.44f, 0.56f, 0.42f)
        drawPart(meshes.torsoMesh, vpMatrix, current(), style.jerseyRgb[0], style.jerseyRgb[1], style.jerseyRgb[2], 1f, 0.78f, 0.02f, 0.22f, 0, posH, normH, uvH)
        popMatrix()

        // Team chest accent stripe & collar band
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, 0.34f, 0.005f)
        Matrix.scaleM(current(), 0, 0.41f, 0.09f, 0.27f)
        drawPart(meshes.cylMesh, vpMatrix, current(), style.accentRgb[0], style.accentRgb[1], style.accentRgb[2], 1f, 0.65f, 0.05f, 0.28f, 0, posH, normH, uvH)
        popMatrix()

        // --- NECK & HEAD / HELMET + FACE-GUARD GRILLE ---
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, 0.54f, 0f)
        // Neck
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, 0.05f, 0f)
        Matrix.scaleM(current(), 0, 0.11f, 0.12f, 0.11f)
        drawPart(meshes.cylMesh, vpMatrix, current(), style.skinRgb[0], style.skinRgb[1], style.skinRgb[2], 1f, 0.72f, 0f, 0.18f, 0, posH, normH, uvH)
        popMatrix()

        // Head pivot
        Matrix.translateM(current(), 0, 0f, 0.17f, 0f)
        Matrix.rotateM(current(), 0, pose.headYawDeg, 0f, 1f, 0f)
        Matrix.rotateM(current(), 0, pose.headPitchDeg, 1f, 0f, 0f)

        pushMatrix()
        Matrix.scaleM(current(), 0, 0.20f, 0.23f, 0.21f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), style.skinRgb[0], style.skinRgb[1], style.skinRgb[2], 1f, 0.68f, 0f, 0.22f, 0, posH, normH, uvH)
        popMatrix()

        if (style.hasHelmet) {
            // Glossy curved batting helmet + peak
            pushMatrix()
            Matrix.translateM(current(), 0, 0f, 0.02f, 0f)
            Matrix.scaleM(current(), 0, 0.23f, 0.22f, 0.24f)
            drawPart(meshes.helmetMesh, vpMatrix, current(), style.helmetRgb[0], style.helmetRgb[1], style.helmetRgb[2], 1f, 0.24f, 0.18f, 0.78f, 0, posH, normH, uvH)
            popMatrix()

            // Metallic titanium face-guard grille + chin strap
            for (barY in floatArrayOf(-0.045f, -0.078f)) {
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, barY, 0.115f)
                Matrix.scaleM(current(), 0, 0.17f, 0.012f, 0.045f)
                drawPart(meshes.boxMesh, vpMatrix, current(), 0.76f, 0.80f, 0.86f, 1f, 0.22f, 0.85f, 0.90f, 0, posH, normH, uvH)
                popMatrix()
            }
            for (sideBarX in floatArrayOf(-0.075f, 0f, 0.075f)) {
                pushMatrix()
                Matrix.translateM(current(), 0, sideBarX, -0.045f, 0.125f)
                Matrix.scaleM(current(), 0, 0.011f, 0.075f, 0.015f)
                drawPart(meshes.boxMesh, vpMatrix, current(), 0.76f, 0.80f, 0.86f, 1f, 0.22f, 0.85f, 0.90f, 0, posH, normH, uvH)
                popMatrix()
            }
        } else if (style.hasCapOrHat) {
            if (style.isUmpireHat) {
                // Wide-brim crisp white Panama hat
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, 0.08f, 0f)
                Matrix.scaleM(current(), 0, 0.36f, 0.025f, 0.36f)
                drawPart(meshes.cylMesh, vpMatrix, current(), 0.97f, 0.97f, 0.98f, 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
                popMatrix()
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, 0.12f, 0f)
                Matrix.scaleM(current(), 0, 0.20f, 0.09f, 0.20f)
                drawPart(meshes.cylMesh, vpMatrix, current(), 0.96f, 0.97f, 0.98f, 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
                popMatrix()
            } else {
                // Team fielding baseball cap + peak
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, 0.05f, 0f)
                Matrix.scaleM(current(), 0, 0.22f, 0.14f, 0.22f)
                drawPart(meshes.helmetMesh, vpMatrix, current(), style.helmetRgb[0], style.helmetRgb[1], style.helmetRgb[2], 1f, 0.75f, 0f, 0.20f, 0, posH, normH, uvH)
                popMatrix()
            }
        } else {
            // Natural sculpted athlete hair cap
            pushMatrix()
            Matrix.translateM(current(), 0, 0f, 0.04f, -0.01f)
            Matrix.scaleM(current(), 0, 0.205f, 0.17f, 0.21f)
            drawPart(meshes.sphereMesh, vpMatrix, current(), 0.11f, 0.09f, 0.08f, 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
            popMatrix()
        }
        popMatrix() // pop neck/head

        // --- LEFT & RIGHT ARMS + GLOVED HANDS + WILLOW CRICKET BAT ---
        drawArmChain(
            vpMatrix = vpMatrix,
            sideSign = -1f,
            shoulderPitchDeg = pose.lShoulderPitchDeg,
            shoulderRollDeg = pose.lShoulderRollDeg,
            elbowBendDeg = pose.lElbowBendDeg,
            carryBat = style.hasBat && style.isLeftHanded,
            batPitchDeg = pose.batPitchDeg,
            batRollDeg = pose.batRollDeg,
            style = style,
            posH = posH, normH = normH, uvH = uvH
        )
        drawArmChain(
            vpMatrix = vpMatrix,
            sideSign = 1f,
            shoulderPitchDeg = pose.rShoulderPitchDeg,
            shoulderRollDeg = pose.rShoulderRollDeg,
            elbowBendDeg = pose.rElbowBendDeg,
            carryBat = style.hasBat && !style.isLeftHanded,
            batPitchDeg = pose.batPitchDeg,
            batRollDeg = pose.batRollDeg,
            style = style,
            posH = posH, normH = normH, uvH = uvH
        )

        popMatrix() // pop spine
        popMatrix() // pop pelvis root
    }

    private fun drawLegChain(
        vpMatrix: FloatArray,
        sideSign: Float,
        hipPitchDeg: Float,
        hipRollDeg: Float,
        kneeBendDeg: Float,
        style: PlayerStyleConfig,
        posH: Int, normH: Int, uvH: Int
    ) {
        pushMatrix()
        Matrix.translateM(current(), 0, sideSign * 0.11f, -0.02f, 0f)
        Matrix.rotateM(current(), 0, hipPitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(current(), 0, hipRollDeg, 0f, 0f, 1f)

        // Thigh (length 0.43m)
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.16f, 0.43f, 0.16f)
        drawPart(meshes.limbUpperMesh, vpMatrix, current(), style.pantsRgb[0], style.pantsRgb[1], style.pantsRgb[2], 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
        popMatrix()

        // Knee joint -> Shin / Contoured Batting Leg Pads (length 0.42m)
        Matrix.translateM(current(), 0, 0f, -0.43f, 0f)
        Matrix.rotateM(current(), 0, kneeBendDeg, 1f, 0f, 0f)

        pushMatrix()
        if (style.hasLegPads) {
            // Pro white molded 3-bolster batting pads + top knee-roll
            Matrix.translateM(current(), 0, 0f, 0f, 0.022f)
            Matrix.scaleM(current(), 0, 0.165f, 0.44f, 0.17f)
            drawPart(meshes.limbLowerMesh, vpMatrix, current(), 0.96f, 0.97f, 0.99f, 1f, 0.42f, 0.05f, 0.45f, 0, posH, normH, uvH)
        } else {
            Matrix.scaleM(current(), 0, 0.13f, 0.42f, 0.13f)
            drawPart(meshes.limbLowerMesh, vpMatrix, current(), style.pantsRgb[0], style.pantsRgb[1], style.pantsRgb[2], 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
        }
        popMatrix()

        // Ankle -> Spiked Cricket Boot
        Matrix.translateM(current(), 0, 0f, -0.42f, 0.05f)
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.105f, 0.075f, 0.22f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), 0.95f, 0.96f, 0.98f, 1f, 0.38f, 0.05f, 0.45f, 0, posH, normH, uvH)
        popMatrix()

        popMatrix()
    }

    private fun drawArmChain(
        vpMatrix: FloatArray,
        sideSign: Float,
        shoulderPitchDeg: Float,
        shoulderRollDeg: Float,
        elbowBendDeg: Float,
        carryBat: Boolean,
        batPitchDeg: Float,
        batRollDeg: Float,
        style: PlayerStyleConfig,
        posH: Int, normH: Int, uvH: Int
    ) {
        pushMatrix()
        Matrix.translateM(current(), 0, sideSign * 0.22f, 0.49f, 0f)
        Matrix.rotateM(current(), 0, shoulderPitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(current(), 0, shoulderRollDeg, 0f, 0f, 1f)

        // Shoulder deltoid cap + Half-sleeve jersey upper arm (0.29m)
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.12f, 0.12f, 0.12f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), style.jerseyRgb[0], style.jerseyRgb[1], style.jerseyRgb[2], 1f, 0.78f, 0.02f, 0.20f, 0, posH, normH, uvH)
        popMatrix()

        pushMatrix()
        Matrix.scaleM(current(), 0, 0.11f, 0.29f, 0.11f)
        drawPart(meshes.limbUpperMesh, vpMatrix, current(), style.jerseyRgb[0], style.jerseyRgb[1], style.jerseyRgb[2], 1f, 0.78f, 0.02f, 0.20f, 0, posH, normH, uvH)
        popMatrix()

        // Elbow joint -> Forearm (0.27m)
        Matrix.translateM(current(), 0, 0f, -0.29f, 0f)
        Matrix.rotateM(current(), 0, elbowBendDeg, 1f, 0f, 0f)

        pushMatrix()
        Matrix.scaleM(current(), 0, 0.092f, 0.27f, 0.092f)
        drawPart(meshes.limbLowerMesh, vpMatrix, current(), style.skinRgb[0], style.skinRgb[1], style.skinRgb[2], 1f, 0.68f, 0f, 0.20f, 0, posH, normH, uvH)
        popMatrix()

        // Wrist -> Padded Batting / Keeping Glove or Hand
        Matrix.translateM(current(), 0, 0f, -0.27f, 0f)
        pushMatrix()
        val handCol = if (style.hasGloves) gloveRgb else style.skinRgb
        val handScale = if (style.hasGloves) 0.115f else 0.082f
        Matrix.scaleM(current(), 0, handScale, handScale * 1.15f, handScale * 1.1f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), handCol[0], handCol[1], handCol[2], 1f, if (style.hasGloves) 0.45f else 0.68f, 0f, 0.35f, 0, posH, normH, uvH)
        popMatrix()

        // Attached English-Willow Cricket Bat directly inside gloved hand transform!
        if (carryBat) {
            pushMatrix()
            Matrix.rotateM(current(), 0, batPitchDeg, 1f, 0f, 0f)
            Matrix.rotateM(current(), 0, batRollDeg, 0f, 0f, 1f)

            // Rubber spiral bat handle (-0.28 -> 0)
            pushMatrix()
            Matrix.translateM(current(), 0, 0f, -0.14f, 0f)
            Matrix.scaleM(current(), 0, 0.036f, 0.28f, 0.036f)
            drawPart(meshes.cylMesh, vpMatrix, current(), 0.14f, 0.18f, 0.24f, 1f, 0.88f, 0f, 0.12f, 0, posH, normH, uvH)
            popMatrix()

            // Natural Kashmir/English willow blade (0 -> -0.88m total length)
            pushMatrix()
            Matrix.scaleM(current(), 0, 1.0f, 0.88f, 1.0f)
            drawPart(meshes.batMesh, vpMatrix, current(), 0.94f, 0.82f, 0.60f, 1f, 0.46f, 0.04f, 0.36f, 0, posH, normH, uvH)
            popMatrix()

            // Bright team-colored bat sticker band
            pushMatrix()
            Matrix.translateM(current(), 0, 0f, -0.45f, 0.017f)
            Matrix.scaleM(current(), 0, 0.095f, 0.18f, 0.008f)
            drawPart(meshes.boxMesh, vpMatrix, current(), style.accentRgb[0], style.accentRgb[1], style.accentRgb[2], 1f, 0.35f, 0.15f, 0.55f, 0, posH, normH, uvH)
            popMatrix()

            popMatrix()
        }

        popMatrix()
    }

    private fun drawPart(
        mesh: GlMesh,
        vpMatrix: FloatArray,
        modelMatrix: FloatArray,
        r: Float, g: Float, b: Float, a: Float,
        roughness: Float,
        metallic: Float,
        spec: Float,
        mode: Int,
        posH: Int, normH: Int, uvH: Int
    ) {
        System.arraycopy(modelMatrix, 0, drawMatrix, 0, 16)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, drawMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uni("uMVPMatrix"), 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uni("uModelMatrix"), 1, false, drawMatrix, 0)
        GLES20.glUniform4f(shader.uni("uColor"), r, g, b, a)
        GLES20.glUniform1f(shader.uni("uRoughness"), roughness)
        GLES20.glUniform1f(shader.uni("uMetallic"), metallic)
        GLES20.glUniform1f(shader.uni("uSpecIntensity"), spec)
        GLES20.glUniform1i(shader.uni("uUseTexture"), 0)
        GLES20.glUniform1i(shader.uni("uMode"), mode)
        mesh.draw(posH, normH, uvH)
    }

    companion object {
        fun battingStancePose(isLeftHanded: Boolean): RigPose {
            val s = if (isLeftHanded) -1f else 1f
            return RigPose(
                pelvisOffsetY = -0.08f,
                spineLeanDeg = 22f,
                torsoYawDeg = -18f * s,
                headYawDeg = -56f * s,
                headPitchDeg = 6f,
                lHipPitchDeg = -24f,
                lHipRollDeg = -11f,
                lKneeBendDeg = 32f,
                rHipPitchDeg = -20f,
                rHipRollDeg = 11f,
                rKneeBendDeg = 28f,
                lShoulderPitchDeg = -32f,
                lShoulderRollDeg = -20f,
                lElbowBendDeg = -58f,
                rShoulderPitchDeg = -44f,
                rShoulderRollDeg = 26f,
                rElbowBendDeg = -64f,
                batPitchDeg = -18f,
                batRollDeg = 12f * s
            )
        }

        fun battingStrokePose(shotType: ShotType, shotAngleDeg: Float, swingFrac: Float, isLeftHanded: Boolean): RigPose {
            val p = swingFrac.coerceIn(0f, 1f)
            val s = if (isLeftHanded) -1f else 1f
            val base = battingStancePose(isLeftHanded)
            val dirSwing = (shotAngleDeg / 90f).coerceIn(-1f, 1f)
            return when (shotType) {
                ShotType.DEFEND -> base.copy(
                    pelvisOffsetY = -0.10f,
                    spineLeanDeg = 28f,
                    lHipPitchDeg = -38f,
                    lKneeBendDeg = 42f,
                    rShoulderPitchDeg = -58f - 28f * p,
                    lShoulderPitchDeg = -48f - 22f * p,
                    rElbowBendDeg = -42f + 22f * p,
                    batPitchDeg = 12f * p,
                    batRollDeg = dirSwing * 14f
                )
                ShotType.GROUND_DRIVE -> base.copy(
                    pelvisOffsetY = -0.11f,
                    spineLeanDeg = 24f,
                    torsoYawDeg = (-18f + 44f * p) * s,
                    lHipPitchDeg = -42f * p - 18f,
                    lKneeBendDeg = 44f,
                    rShoulderPitchDeg = -35f - 105f * p,
                    lShoulderPitchDeg = -30f - 95f * p,
                    rElbowBendDeg = -45f + 30f * p,
                    batPitchDeg = -10f - 58f * p,
                    batRollDeg = dirSwing * 28f
                )
                ShotType.LOFTED_HIT -> base.copy(
                    pelvisOffsetY = -0.12f,
                    spineLeanDeg = 14f - 8f * p,
                    torsoYawDeg = (-22f + 78f * p) * s,
                    lHipPitchDeg = -36f,
                    lKneeBendDeg = 38f,
                    rShoulderPitchDeg = -28f - 135f * p,
                    lShoulderPitchDeg = -25f - 125f * p,
                    rElbowBendDeg = -40f + 25f * p,
                    batPitchDeg = -15f - 82f * p,
                    batRollDeg = dirSwing * 36f
                )
                ShotType.PULL_HOOK -> base.copy(
                    pelvisOffsetY = -0.06f,
                    spineLeanDeg = 12f,
                    torsoYawDeg = (24f - 86f * p) * s,
                    rHipPitchDeg = -30f,
                    rKneeBendDeg = 36f,
                    rShoulderPitchDeg = -85f - 25f * p,
                    rShoulderRollDeg = 35f + 45f * p,
                    lShoulderPitchDeg = -78f - 25f * p,
                    rElbowBendDeg = -65f + 40f * p,
                    batPitchDeg = -55f,
                    batRollDeg = (-55f + 115f * p) * s
                )
                ShotType.SWEEP_SLOG -> base.copy(
                    pelvisOffsetY = -0.26f,
                    spineLeanDeg = 32f,
                    torsoYawDeg = (-10f - 70f * p) * s,
                    lHipPitchDeg = -54f,
                    lKneeBendDeg = 72f,
                    rShoulderPitchDeg = -72f - 25f * p,
                    lShoulderPitchDeg = -65f - 25f * p,
                    batPitchDeg = -35f,
                    batRollDeg = (-45f + 110f * p) * s
                )
            }
        }

        fun bowlingActionPose(runProg: Float, isRunningUp: Boolean): RigPose {
            if (!isRunningUp) {
                return RigPose(
                    pelvisOffsetY = -0.03f,
                    spineLeanDeg = 10f,
                    lKneeBendDeg = 12f,
                    rKneeBendDeg = 12f,
                    lShoulderPitchDeg = -18f,
                    rShoulderPitchDeg = -18f,
                    lElbowBendDeg = -36f,
                    rElbowBendDeg = -36f
                )
            }
            if (runProg < 0.68f) {
                val stride = runProg * 18f
                return runningSprintPose(stride)
            } else if (runProg < 0.84f) {
                // Athletic gather & bound leap
                val gp = ((runProg - 0.68f) / 0.16f).coerceIn(0f, 1f)
                return RigPose(
                    pelvisOffsetY = 0.20f * sin(gp * PI.toFloat()),
                    spineLeanDeg = 14f,
                    torsoYawDeg = 42f * gp,
                    lHipPitchDeg = -46f * gp,
                    lKneeBendDeg = 55f * gp,
                    rHipPitchDeg = 22f * gp,
                    rKneeBendDeg = 30f,
                    lShoulderPitchDeg = -142f * gp,
                    lElbowBendDeg = -18f,
                    rShoulderPitchDeg = 55f * gp,
                    rElbowBendDeg = -52f
                )
            } else {
                // Explosive overarm windmill release + follow-through brace
                val rp = ((runProg - 0.84f) / 0.16f).coerceIn(0f, 1f)
                val armAngle = 55f - 285f * rp
                return RigPose(
                    pelvisOffsetY = -0.06f * rp,
                    spineLeanDeg = 14f + 24f * rp,
                    torsoYawDeg = 42f - 74f * rp,
                    lHipPitchDeg = -40f,
                    lKneeBendDeg = 14f,
                    rHipPitchDeg = 28f * rp,
                    rKneeBendDeg = 24f,
                    lShoulderPitchDeg = -142f + 165f * rp,
                    lElbowBendDeg = -65f * rp,
                    rShoulderPitchDeg = armAngle,
                    rElbowBendDeg = -10f
                )
            }
        }

        fun runningSprintPose(phase: Float): RigPose {
            val s = sin(phase)
            val c = cos(phase)
            return RigPose(
                pelvisOffsetY = -0.04f + 0.045f * kotlin.math.abs(s),
                spineLeanDeg = 18f,
                torsoYawDeg = s * 14f,
                lHipPitchDeg = -42f * s,
                lKneeBendDeg = (36f + 34f * c).coerceIn(8f, 82f),
                rHipPitchDeg = 42f * s,
                rKneeBendDeg = (36f - 34f * c).coerceIn(8f, 82f),
                lShoulderPitchDeg = 44f * s - 12f,
                lElbowBendDeg = -72f,
                rShoulderPitchDeg = -44f * s - 12f,
                rElbowBendDeg = -72f,
                batPitchDeg = -35f
            )
        }

        fun wicketkeeperPose(isCrouched: Boolean): RigPose = RigPose(
            pelvisOffsetY = if (isCrouched) -0.34f else -0.18f,
            spineLeanDeg = if (isCrouched) 42f else 24f,
            lHipPitchDeg = if (isCrouched) -76f else -42f,
            lHipRollDeg = -16f,
            lKneeBendDeg = if (isCrouched) 98f else 54f,
            rHipPitchDeg = if (isCrouched) -76f else -42f,
            rHipRollDeg = 16f,
            rKneeBendDeg = if (isCrouched) 98f else 54f,
            lShoulderPitchDeg = -58f,
            lShoulderRollDeg = -10f,
            lElbowBendDeg = -36f,
            rShoulderPitchDeg = -58f,
            rShoulderRollDeg = 10f,
            rElbowBendDeg = -36f
        )

        fun umpirePose(isOutSignal: Boolean, isWideSignal: Boolean): RigPose = RigPose(
            pelvisOffsetY = 0f,
            spineLeanDeg = 4f,
            rShoulderPitchDeg = if (isOutSignal) -172f else 6f,
            rShoulderRollDeg = if (isWideSignal) 86f else 10f,
            rElbowBendDeg = if (isOutSignal || isWideSignal) -8f else -16f,
            lShoulderPitchDeg = 6f,
            lShoulderRollDeg = if (isWideSignal) -86f else -10f,
            lElbowBendDeg = if (isWideSignal) -8f else -16f
        )
    }
}
