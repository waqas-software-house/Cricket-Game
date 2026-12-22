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

        // Pelvis / Cricket Trousers Hips + Belt Seam
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.32f, 0.15f, 0.21f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), style.pantsRgb[0], style.pantsRgb[1], style.pantsRgb[2], 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
        popMatrix()
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, 0.055f, 0f)
        Matrix.scaleM(current(), 0, 0.325f, 0.032f, 0.215f)
        drawPart(meshes.cylMesh, vpMatrix, current(), style.accentRgb[0], style.accentRgb[1], style.accentRgb[2], 1f, 0.55f, 0.08f, 0.25f, 0, posH, normH, uvH)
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

        // Athletic V-tapered jersey torso (0 -> +0.58m)
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.45f, 0.58f, 0.40f)
        drawPart(meshes.torsoMesh, vpMatrix, current(), style.jerseyRgb[0], style.jerseyRgb[1], style.jerseyRgb[2], 1f, 0.74f, 0.03f, 0.26f, 0, posH, normH, uvH)
        popMatrix()

        // Team chest accent stripe + shoulder yoke + crisp collar band
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, 0.35f, 0.008f)
        Matrix.scaleM(current(), 0, 0.42f, 0.085f, 0.265f)
        drawPart(meshes.cylMesh, vpMatrix, current(), style.accentRgb[0], style.accentRgb[1], style.accentRgb[2], 1f, 0.62f, 0.06f, 0.30f, 0, posH, normH, uvH)
        popMatrix()
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, 0.555f, 0f)
        Matrix.scaleM(current(), 0, 0.21f, 0.045f, 0.19f)
        drawPart(meshes.cylMesh, vpMatrix, current(), style.accentRgb[0], style.accentRgb[1], style.accentRgb[2], 1f, 0.60f, 0.05f, 0.25f, 0, posH, normH, uvH)
        popMatrix()

        // --- NECK & SCULPTED HEAD / FACE / HELMET ---
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, 0.56f, 0f)
        // Neck
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, 0.05f, 0f)
        Matrix.scaleM(current(), 0, 0.105f, 0.125f, 0.105f)
        drawPart(meshes.cylMesh, vpMatrix, current(), style.skinRgb[0], style.skinRgb[1], style.skinRgb[2], 1f, 0.70f, 0f, 0.18f, 0, posH, normH, uvH)
        popMatrix()

        // Head pivot (better athletic 1:7.8 body-to-head proportion)
        Matrix.translateM(current(), 0, 0f, 0.165f, 0f)
        Matrix.rotateM(current(), 0, pose.headYawDeg, 0f, 1f, 0f)
        Matrix.rotateM(current(), 0, pose.headPitchDeg, 1f, 0f, 0f)

        pushMatrix()
        Matrix.scaleM(current(), 0, 0.175f, 0.205f, 0.188f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), style.skinRgb[0], style.skinRgb[1], style.skinRgb[2], 1f, 0.64f, 0f, 0.24f, 0, posH, normH, uvH)
        popMatrix()

        // Subtle face sculpt: ears, nose bridge, brow/eyes shading, chin/beard contour
        for (earSide in floatArrayOf(-0.088f, 0.088f)) {
            pushMatrix()
            Matrix.translateM(current(), 0, earSide, -0.004f, -0.006f)
            Matrix.scaleM(current(), 0, 0.022f, 0.044f, 0.026f)
            drawPart(meshes.sphereMesh, vpMatrix, current(), style.skinRgb[0] * 0.92f, style.skinRgb[1] * 0.90f, style.skinRgb[2] * 0.88f, 1f, 0.68f, 0f, 0.18f, 0, posH, normH, uvH)
            popMatrix()
        }
        // Nose bridge
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, -0.010f, 0.095f)
        Matrix.scaleM(current(), 0, 0.024f, 0.044f, 0.032f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), style.skinRgb[0] * 0.96f, style.skinRgb[1] * 0.93f, style.skinRgb[2] * 0.90f, 1f, 0.62f, 0f, 0.22f, 0, posH, normH, uvH)
        popMatrix()
        // Eyes + brow line
        for (eyeX in floatArrayOf(-0.034f, 0.034f)) {
            pushMatrix()
            Matrix.translateM(current(), 0, eyeX, 0.018f, 0.086f)
            Matrix.scaleM(current(), 0, 0.020f, 0.012f, 0.016f)
            drawPart(meshes.sphereMesh, vpMatrix, current(), 0.11f, 0.09f, 0.08f, 1f, 0.28f, 0f, 0.55f, 0, posH, normH, uvH)
            popMatrix()
        }
        // Subtle jawline / mouth shadow for clear facing readability
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, -0.056f, 0.080f)
        Matrix.scaleM(current(), 0, 0.058f, 0.016f, 0.022f)
        drawPart(meshes.boxMesh, vpMatrix, current(), style.skinRgb[0] * 0.56f, style.skinRgb[1] * 0.45f, style.skinRgb[2] * 0.40f, 1f, 0.78f, 0f, 0.12f, 0, posH, normH, uvH)
        popMatrix()

        if (style.hasHelmet) {
            // Glossy curved batting helmet + peak
            pushMatrix()
            Matrix.translateM(current(), 0, 0f, 0.020f, 0f)
            Matrix.scaleM(current(), 0, 0.205f, 0.195f, 0.215f)
            drawPart(meshes.helmetMesh, vpMatrix, current(), style.helmetRgb[0], style.helmetRgb[1], style.helmetRgb[2], 1f, 0.22f, 0.22f, 0.82f, 0, posH, normH, uvH)
            popMatrix()

            // Metallic titanium face-guard grille + chin strap
            for (barY in floatArrayOf(-0.042f, -0.072f)) {
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, barY, 0.105f)
                Matrix.scaleM(current(), 0, 0.15f, 0.011f, 0.040f)
                drawPart(meshes.boxMesh, vpMatrix, current(), 0.78f, 0.82f, 0.88f, 1f, 0.22f, 0.88f, 0.92f, 0, posH, normH, uvH)
                popMatrix()
            }
            for (sideBarX in floatArrayOf(-0.066f, 0f, 0.066f)) {
                pushMatrix()
                Matrix.translateM(current(), 0, sideBarX, -0.042f, 0.114f)
                Matrix.scaleM(current(), 0, 0.010f, 0.068f, 0.014f)
                drawPart(meshes.boxMesh, vpMatrix, current(), 0.78f, 0.82f, 0.88f, 1f, 0.22f, 0.88f, 0.92f, 0, posH, normH, uvH)
                popMatrix()
            }
        } else if (style.hasCapOrHat) {
            if (style.isUmpireHat) {
                // Wide-brim crisp white Panama hat + dark ribbon band
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, 0.076f, 0f)
                Matrix.scaleM(current(), 0, 0.34f, 0.022f, 0.34f)
                drawPart(meshes.cylMesh, vpMatrix, current(), 0.97f, 0.97f, 0.98f, 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
                popMatrix()
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, 0.095f, 0f)
                Matrix.scaleM(current(), 0, 0.195f, 0.026f, 0.195f)
                drawPart(meshes.cylMesh, vpMatrix, current(), 0.10f, 0.14f, 0.22f, 1f, 0.78f, 0f, 0.18f, 0, posH, normH, uvH)
                popMatrix()
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, 0.12f, 0f)
                Matrix.scaleM(current(), 0, 0.185f, 0.080f, 0.185f)
                drawPart(meshes.cylMesh, vpMatrix, current(), 0.96f, 0.97f, 0.98f, 1f, 0.85f, 0f, 0.15f, 0, posH, normH, uvH)
                popMatrix()
            } else {
                // Team fielding baseball cap + peak
                pushMatrix()
                Matrix.translateM(current(), 0, 0f, 0.048f, 0f)
                Matrix.scaleM(current(), 0, 0.195f, 0.125f, 0.200f)
                drawPart(meshes.helmetMesh, vpMatrix, current(), style.helmetRgb[0], style.helmetRgb[1], style.helmetRgb[2], 1f, 0.72f, 0f, 0.22f, 0, posH, normH, uvH)
                popMatrix()
            }
        } else {
            // Natural sculpted athlete hair cap
            pushMatrix()
            Matrix.translateM(current(), 0, 0f, 0.040f, -0.012f)
            Matrix.scaleM(current(), 0, 0.182f, 0.148f, 0.190f)
            drawPart(meshes.sphereMesh, vpMatrix, current(), 0.12f, 0.09f, 0.08f, 1f, 0.82f, 0f, 0.18f, 0, posH, normH, uvH)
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
        Matrix.translateM(current(), 0, sideSign * 0.105f, -0.02f, 0f)
        Matrix.rotateM(current(), 0, hipPitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(current(), 0, hipRollDeg, 0f, 0f, 1f)

        // Thigh (length 0.43m) + outer trouser accent stripe
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.155f, 0.43f, 0.155f)
        drawPart(meshes.limbUpperMesh, vpMatrix, current(), style.pantsRgb[0], style.pantsRgb[1], style.pantsRgb[2], 1f, 0.84f, 0f, 0.16f, 0, posH, normH, uvH)
        popMatrix()
        pushMatrix()
        Matrix.translateM(current(), 0, sideSign * 0.080f, -0.21f, 0f)
        Matrix.scaleM(current(), 0, 0.018f, 0.36f, 0.042f)
        drawPart(meshes.boxMesh, vpMatrix, current(), style.accentRgb[0], style.accentRgb[1], style.accentRgb[2], 1f, 0.65f, 0.04f, 0.22f, 0, posH, normH, uvH)
        popMatrix()

        // Knee joint -> Shin / Contoured Batting Leg Pads (length 0.42m)
        Matrix.translateM(current(), 0, 0f, -0.43f, 0f)
        Matrix.rotateM(current(), 0, kneeBendDeg, 1f, 0f, 0f)

        pushMatrix()
        if (style.hasLegPads) {
            // Pro white molded batting pads + top knee-roll bolster accent
            Matrix.translateM(current(), 0, 0f, 0f, 0.022f)
            Matrix.scaleM(current(), 0, 0.162f, 0.44f, 0.168f)
            drawPart(meshes.limbLowerMesh, vpMatrix, current(), 0.96f, 0.97f, 0.99f, 1f, 0.40f, 0.05f, 0.48f, 0, posH, normH, uvH)
            popMatrix()
            pushMatrix()
            Matrix.translateM(current(), 0, 0f, -0.025f, 0.085f)
            Matrix.scaleM(current(), 0, 0.155f, 0.068f, 0.050f)
            drawPart(meshes.boxMesh, vpMatrix, current(), style.accentRgb[0], style.accentRgb[1], style.accentRgb[2], 1f, 0.42f, 0.08f, 0.42f, 0, posH, normH, uvH)
        } else {
            Matrix.scaleM(current(), 0, 0.128f, 0.42f, 0.128f)
            drawPart(meshes.limbLowerMesh, vpMatrix, current(), style.pantsRgb[0], style.pantsRgb[1], style.pantsRgb[2], 1f, 0.84f, 0f, 0.16f, 0, posH, normH, uvH)
        }
        popMatrix()

        // Ankle -> Two-Tone Spiked Cricket Boot (upper + accent sole)
        Matrix.translateM(current(), 0, 0f, -0.42f, 0.05f)
        pushMatrix()
        Matrix.scaleM(current(), 0, 0.104f, 0.070f, 0.215f)
        drawPart(meshes.sphereMesh, vpMatrix, current(), 0.95f, 0.96f, 0.98f, 1f, 0.36f, 0.06f, 0.48f, 0, posH, normH, uvH)
        popMatrix()
        pushMatrix()
        Matrix.translateM(current(), 0, 0f, -0.026f, 0.005f)
        Matrix.scaleM(current(), 0, 0.106f, 0.024f, 0.205f)
        drawPart(meshes.boxMesh, vpMatrix, current(), style.accentRgb[0], style.accentRgb[1], style.accentRgb[2], 1f, 0.55f, 0.1f, 0.30f, 0, posH, normH, uvH)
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

    private val h = shader.handles
    var drawCallCount: Int = 0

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
        GLES20.glUniformMatrix4fv(h.uMVPMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(h.uModelMatrix, 1, false, drawMatrix, 0)
        GLES20.glUniform4f(h.uColor, r, g, b, a)
        GLES20.glUniform1f(h.uRoughness, roughness)
        GLES20.glUniform1f(h.uMetallic, metallic)
        GLES20.glUniform1f(h.uSpecIntensity, spec)
        GLES20.glUniform1i(h.uUseTexture, 0)
        GLES20.glUniform1i(h.uMode, mode)
        mesh.draw(posH, normH, uvH)
        drawCallCount++
    }

    companion object {
        private fun smoothstep(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

        fun lerpPose(a: RigPose, b: RigPose, rawT: Float): RigPose {
            val t = rawT.coerceIn(0f, 1f)
            return RigPose(
                pelvisOffsetY = lerpF(a.pelvisOffsetY, b.pelvisOffsetY, t),
                spineLeanDeg = lerpF(a.spineLeanDeg, b.spineLeanDeg, t),
                torsoYawDeg = lerpF(a.torsoYawDeg, b.torsoYawDeg, t),
                headYawDeg = lerpF(a.headYawDeg, b.headYawDeg, t),
                headPitchDeg = lerpF(a.headPitchDeg, b.headPitchDeg, t),
                lHipPitchDeg = lerpF(a.lHipPitchDeg, b.lHipPitchDeg, t),
                lHipRollDeg = lerpF(a.lHipRollDeg, b.lHipRollDeg, t),
                lKneeBendDeg = lerpF(a.lKneeBendDeg, b.lKneeBendDeg, t),
                rHipPitchDeg = lerpF(a.rHipPitchDeg, b.rHipPitchDeg, t),
                rHipRollDeg = lerpF(a.rHipRollDeg, b.rHipRollDeg, t),
                rKneeBendDeg = lerpF(a.rKneeBendDeg, b.rKneeBendDeg, t),
                lShoulderPitchDeg = lerpF(a.lShoulderPitchDeg, b.lShoulderPitchDeg, t),
                lShoulderRollDeg = lerpF(a.lShoulderRollDeg, b.lShoulderRollDeg, t),
                lElbowBendDeg = lerpF(a.lElbowBendDeg, b.lElbowBendDeg, t),
                rShoulderPitchDeg = lerpF(a.rShoulderPitchDeg, b.rShoulderPitchDeg, t),
                rShoulderRollDeg = lerpF(a.rShoulderRollDeg, b.rShoulderRollDeg, t),
                rElbowBendDeg = lerpF(a.rElbowBendDeg, b.rElbowBendDeg, t),
                batPitchDeg = lerpF(a.batPitchDeg, b.batPitchDeg, t),
                batRollDeg = lerpF(a.batRollDeg, b.batRollDeg, t)
            )
        }

        fun battingStancePose(isLeftHanded: Boolean, idleTick: Float = 0f): RigPose {
            val s = if (isLeftHanded) -1f else 1f
            val tap = sin(idleTick * 4.2f) * 3.5f
            val breath = sin(idleTick * 2.1f) * 0.012f
            return RigPose(
                pelvisOffsetY = -0.08f + breath,
                spineLeanDeg = 22f + sin(idleTick * 2.1f) * 1.5f,
                torsoYawDeg = -18f * s,
                headYawDeg = -56f * s,
                headPitchDeg = 6f,
                lHipPitchDeg = -24f,
                lHipRollDeg = -11f,
                lKneeBendDeg = 32f,
                rHipPitchDeg = -20f,
                rHipRollDeg = 11f,
                rKneeBendDeg = 28f,
                lShoulderPitchDeg = -32f + tap * 0.6f,
                lShoulderRollDeg = -20f,
                lElbowBendDeg = -58f,
                rShoulderPitchDeg = -44f + tap,
                rShoulderRollDeg = 26f,
                rElbowBendDeg = -64f,
                batPitchDeg = -18f + tap * 1.6f,
                batRollDeg = 12f * s
            )
        }

        fun battingBackliftPose(isLeftHanded: Boolean, chargeFrac: Float): RigPose {
            val c = smoothstep(chargeFrac)
            val s = if (isLeftHanded) -1f else 1f
            val stance = battingStancePose(isLeftHanded, 0f)
            val coiled = stance.copy(
                pelvisOffsetY = -0.10f,
                spineLeanDeg = 20f,
                torsoYawDeg = -30f * s,
                lHipPitchDeg = -28f,
                lKneeBendDeg = 36f,
                rShoulderPitchDeg = -18f,
                rShoulderRollDeg = 30f,
                lShoulderPitchDeg = -16f,
                rElbowBendDeg = -84f,
                lElbowBendDeg = -76f,
                batPitchDeg = 34f,
                batRollDeg = 16f * s
            )
            return lerpPose(stance, coiled, c)
        }

        fun battingStrokePose(shotType: ShotType, shotAngleDeg: Float, swingFrac: Float, isLeftHanded: Boolean): RigPose {
            val p = smoothstep(swingFrac)
            val s = if (isLeftHanded) -1f else 1f
            val base = battingStancePose(isLeftHanded, 0f)
            val backlift = battingBackliftPose(isLeftHanded, 1f)
            val dirSwing = (shotAngleDeg / 90f).coerceIn(-1f, 1f)
            val target = when (shotType) {
                ShotType.LEAVE -> base.copy(
                    pelvisOffsetY = -0.04f,
                    spineLeanDeg = 10f,
                    torsoYawDeg = -34f * s,
                    headYawDeg = -62f * s,
                    headPitchDeg = -6f,
                    lHipPitchDeg = -16f,
                    lKneeBendDeg = 22f,
                    rHipPitchDeg = -28f,
                    rKneeBendDeg = 34f,
                    rShoulderPitchDeg = -138f,
                    rShoulderRollDeg = 34f * s,
                    rElbowBendDeg = -68f,
                    lShoulderPitchDeg = -126f,
                    lShoulderRollDeg = -26f * s,
                    lElbowBendDeg = -74f,
                    batPitchDeg = 52f,
                    batRollDeg = 28f * s
                )
                ShotType.DEFEND -> base.copy(
                    pelvisOffsetY = -0.11f,
                    spineLeanDeg = 30f,
                    torsoYawDeg = -10f * s,
                    lHipPitchDeg = -40f,
                    lKneeBendDeg = 46f,
                    rShoulderPitchDeg = -82f,
                    lShoulderPitchDeg = -70f,
                    rElbowBendDeg = -22f,
                    lElbowBendDeg = -28f,
                    batPitchDeg = 16f,
                    batRollDeg = dirSwing * 14f
                )
                ShotType.GROUND_DRIVE -> base.copy(
                    pelvisOffsetY = -0.12f,
                    spineLeanDeg = 24f,
                    torsoYawDeg = 28f * s,
                    lHipPitchDeg = -56f,
                    lKneeBendDeg = 48f,
                    rHipPitchDeg = 14f,
                    rKneeBendDeg = 22f,
                    rShoulderPitchDeg = -138f,
                    lShoulderPitchDeg = -124f,
                    rElbowBendDeg = -16f,
                    lElbowBendDeg = -22f,
                    batPitchDeg = -72f,
                    batRollDeg = dirSwing * 28f
                )
                ShotType.CUT -> base.copy(
                    pelvisOffsetY = -0.10f,
                    spineLeanDeg = 16f,
                    torsoYawDeg = -42f * s,
                    headYawDeg = -48f * s,
                    lHipPitchDeg = -18f,
                    lKneeBendDeg = 24f,
                    rHipPitchDeg = -44f,
                    rKneeBendDeg = 46f,
                    rShoulderPitchDeg = -92f,
                    rShoulderRollDeg = 58f * s,
                    rElbowBendDeg = -18f,
                    lShoulderPitchDeg = -82f,
                    lShoulderRollDeg = -16f * s,
                    lElbowBendDeg = -34f,
                    batPitchDeg = -28f,
                    batRollDeg = (-82f) * s
                )
                ShotType.LOFTED_HIT -> base.copy(
                    pelvisOffsetY = -0.12f,
                    spineLeanDeg = 6f,
                    torsoYawDeg = 58f * s,
                    lHipPitchDeg = -38f,
                    lKneeBendDeg = 38f,
                    rShoulderPitchDeg = -164f,
                    lShoulderPitchDeg = -152f,
                    rElbowBendDeg = -14f,
                    lElbowBendDeg = -20f,
                    batPitchDeg = -98f,
                    batRollDeg = dirSwing * 38f
                )
                ShotType.PULL_HOOK -> base.copy(
                    pelvisOffsetY = -0.06f,
                    spineLeanDeg = 10f,
                    torsoYawDeg = -64f * s,
                    rHipPitchDeg = -32f,
                    rKneeBendDeg = 36f,
                    rShoulderPitchDeg = -112f,
                    rShoulderRollDeg = 80f * s,
                    lShoulderPitchDeg = -102f,
                    rElbowBendDeg = -24f,
                    batPitchDeg = -56f,
                    batRollDeg = 62f * s
                )
                ShotType.SWEEP_SLOG -> base.copy(
                    pelvisOffsetY = -0.28f,
                    spineLeanDeg = 34f,
                    torsoYawDeg = -82f * s,
                    lHipPitchDeg = -58f,
                    lKneeBendDeg = 76f,
                    rHipPitchDeg = -18f,
                    rKneeBendDeg = 84f,
                    rShoulderPitchDeg = -98f,
                    lShoulderPitchDeg = -90f,
                    batPitchDeg = -38f,
                    batRollDeg = 68f * s
                )
            }
            return if (shotType == ShotType.LEAVE) {
                lerpPose(base, target, p)
            } else {
                lerpPose(backlift, target, p)
            }
        }

        fun bowlingActionPose(runProg: Float, isRunningUp: Boolean, isSpinner: Boolean = false): RigPose {
            return if (isSpinner) spinBowlingPose(runProg, isRunningUp) else paceBowlingPose(runProg, isRunningUp)
        }

        private fun paceBowlingPose(runProg: Float, isRunningUp: Boolean): RigPose {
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
            return when {
                runProg < 0.68f -> runningSprintPose(runProg * 18f)
                runProg < 0.84f -> {
                    // Athletic gather & bound leap blended out of sprint
                    val gp = smoothstep((runProg - 0.68f) / 0.16f)
                    val endSprint = runningSprintPose(0.68f * 18f)
                    val gather = RigPose(
                        pelvisOffsetY = 0.22f * sin(gp * PI.toFloat()),
                        spineLeanDeg = 14f,
                        torsoYawDeg = 46f,
                        lHipPitchDeg = -48f,
                        lKneeBendDeg = 58f,
                        rHipPitchDeg = 22f,
                        rKneeBendDeg = 32f,
                        lShoulderPitchDeg = -146f,
                        lElbowBendDeg = -16f,
                        rShoulderPitchDeg = 58f,
                        rElbowBendDeg = -48f
                    )
                    lerpPose(endSprint, gather, gp)
                }
                else -> {
                    // Explosive overarm windmill release + follow-through brace
                    val rp = smoothstep((runProg - 0.84f) / 0.16f)
                    val armAngle = 58f - 295f * rp
                    RigPose(
                        pelvisOffsetY = -0.07f * rp,
                        spineLeanDeg = 14f + 28f * rp,
                        torsoYawDeg = 46f - 82f * rp,
                        lHipPitchDeg = -44f,
                        lKneeBendDeg = 12f,
                        rHipPitchDeg = 30f * rp,
                        rKneeBendDeg = 26f,
                        lShoulderPitchDeg = -146f + 170f * rp,
                        lElbowBendDeg = -68f * rp,
                        rShoulderPitchDeg = armAngle,
                        rElbowBendDeg = -8f
                    )
                }
            }
        }

        private fun spinBowlingPose(runProg: Float, isRunningUp: Boolean): RigPose {
            if (!isRunningUp) {
                return RigPose(
                    pelvisOffsetY = -0.02f,
                    spineLeanDeg = 6f,
                    torsoYawDeg = 10f,
                    lKneeBendDeg = 8f,
                    rKneeBendDeg = 8f,
                    lShoulderPitchDeg = -28f,
                    rShoulderPitchDeg = -34f,
                    lElbowBendDeg = -48f,
                    rElbowBendDeg = -54f
                )
            }
            return when {
                runProg < 0.62f -> {
                    // Measured upright rhythmic spin approach jog
                    val ph = runProg * 11.5f
                    val s = sin(ph)
                    val c = cos(ph)
                    RigPose(
                        pelvisOffsetY = -0.02f + 0.025f * kotlin.math.abs(s),
                        spineLeanDeg = 9f,
                        torsoYawDeg = s * 8f,
                        lHipPitchDeg = -24f * s,
                        lKneeBendDeg = (22f + 20f * c).coerceIn(8f, 52f),
                        rHipPitchDeg = 24f * s,
                        rKneeBendDeg = (22f - 20f * c).coerceIn(8f, 52f),
                        lShoulderPitchDeg = 22f * s - 16f,
                        lElbowBendDeg = -58f,
                        rShoulderPitchDeg = -22f * s - 22f,
                        rElbowBendDeg = -62f
                    )
                }
                runProg < 0.80f -> {
                    // Smooth side-on pivot & high non-bowling arm coil
                    val gp = smoothstep((runProg - 0.62f) / 0.18f)
                    val approachEnd = RigPose(
                        pelvisOffsetY = -0.01f,
                        spineLeanDeg = 9f,
                        lHipPitchDeg = -18f,
                        lKneeBendDeg = 24f,
                        rHipPitchDeg = 16f,
                        rKneeBendDeg = 22f,
                        lShoulderPitchDeg = -18f,
                        lElbowBendDeg = -58f,
                        rShoulderPitchDeg = -24f,
                        rElbowBendDeg = -62f
                    )
                    val coil = RigPose(
                        pelvisOffsetY = 0.05f,
                        spineLeanDeg = 8f,
                        torsoYawDeg = 64f,
                        lHipPitchDeg = -32f,
                        lKneeBendDeg = 32f,
                        rHipPitchDeg = 14f,
                        rKneeBendDeg = 26f,
                        lShoulderPitchDeg = -132f,
                        lShoulderRollDeg = -18f,
                        lElbowBendDeg = -22f,
                        rShoulderPitchDeg = 38f,
                        rShoulderRollDeg = 26f,
                        rElbowBendDeg = -46f
                    )
                    lerpPose(approachEnd, coil, gp)
                }
                else -> {
                    // Looped classical spin flight release with crisp wrist snap
                    val rp = smoothstep((runProg - 0.80f) / 0.20f)
                    RigPose(
                        pelvisOffsetY = -0.04f * rp,
                        spineLeanDeg = 8f + 16f * rp,
                        torsoYawDeg = 64f - 88f * rp,
                        lHipPitchDeg = -34f,
                        lKneeBendDeg = 22f,
                        rHipPitchDeg = 20f * rp,
                        rKneeBendDeg = 28f,
                        lShoulderPitchDeg = -132f + 128f * rp,
                        lElbowBendDeg = -52f * rp,
                        rShoulderPitchDeg = 38f - 235f * rp,
                        rShoulderRollDeg = 26f - 18f * rp,
                        rElbowBendDeg = -28f + 14f * rp
                    )
                }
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

        fun fielderPickupThrowPose(throwProg: Float): RigPose {
            val p = smoothstep(throwProg)
            return if (p < 0.45f) {
                val c = smoothstep(p / 0.45f)
                val scoop = RigPose(
                    pelvisOffsetY = -0.28f,
                    spineLeanDeg = 46f,
                    torsoYawDeg = -22f,
                    lHipPitchDeg = -58f,
                    lKneeBendDeg = 76f,
                    rHipPitchDeg = -50f,
                    rKneeBendDeg = 68f,
                    rShoulderPitchDeg = -64f,
                    rElbowBendDeg = -18f,
                    lShoulderPitchDeg = -52f,
                    lElbowBendDeg = -32f
                )
                lerpPose(runningSprintPose(0f), scoop, c)
            } else {
                val t = smoothstep((p - 0.45f) / 0.55f)
                RigPose(
                    pelvisOffsetY = -0.06f,
                    spineLeanDeg = 12f + 16f * t,
                    torsoYawDeg = 44f - 82f * t,
                    lHipPitchDeg = -38f,
                    lKneeBendDeg = 28f,
                    rHipPitchDeg = 22f * t,
                    rKneeBendDeg = 22f,
                    lShoulderPitchDeg = -96f + 108f * t,
                    lElbowBendDeg = -58f,
                    rShoulderPitchDeg = 48f - 220f * t,
                    rShoulderRollDeg = 24f,
                    rElbowBendDeg = -24f + 14f * t
                )
            }
        }

        fun batGroundingPose(reachFrac: Float): RigPose {
            val r = smoothstep(reachFrac)
            return lerpPose(
                runningSprintPose(1.1f),
                RigPose(
                    pelvisOffsetY = -0.22f,
                    spineLeanDeg = 46f,
                    torsoYawDeg = 12f,
                    headPitchDeg = 8f,
                    lHipPitchDeg = -54f,
                    lKneeBendDeg = 64f,
                    rHipPitchDeg = 28f,
                    rKneeBendDeg = 24f,
                    lShoulderPitchDeg = -32f,
                    lElbowBendDeg = -44f,
                    rShoulderPitchDeg = -112f,
                    rElbowBendDeg = -14f,
                    batPitchDeg = -78f,
                    batRollDeg = 6f
                ),
                r
            )
        }

        fun fielderCatchPose(catchProg: Float): RigPose {
            val p = smoothstep(catchProg)
            val reach = RigPose(
                pelvisOffsetY = -0.08f,
                spineLeanDeg = 10f,
                headPitchDeg = -18f,
                lHipPitchDeg = -22f,
                lKneeBendDeg = 28f,
                rHipPitchDeg = -18f,
                rKneeBendDeg = 24f,
                lShoulderPitchDeg = -126f,
                lShoulderRollDeg = -12f,
                lElbowBendDeg = -28f,
                rShoulderPitchDeg = -126f,
                rShoulderRollDeg = 12f,
                rElbowBendDeg = -28f
            )
            val cushion = reach.copy(
                pelvisOffsetY = -0.18f,
                spineLeanDeg = 18f,
                headPitchDeg = -6f,
                lHipPitchDeg = -34f,
                lKneeBendDeg = 46f,
                rHipPitchDeg = -30f,
                rKneeBendDeg = 42f,
                lShoulderPitchDeg = -78f,
                lElbowBendDeg = -62f,
                rShoulderPitchDeg = -78f,
                rElbowBendDeg = -62f
            )
            return if (p < 0.45f) lerpPose(runningSprintPose(0f), reach, p / 0.45f)
            else lerpPose(reach, cushion, (p - 0.45f) / 0.55f)
        }

        fun fielderDivePose(diveProg: Float): RigPose {
            val p = smoothstep(diveProg)
            val airborne = RigPose(
                pelvisOffsetY = -0.34f + 0.14f * sin(p * PI.toFloat()),
                spineLeanDeg = 76f,
                headPitchDeg = -32f,
                lHipPitchDeg = -16f,
                lKneeBendDeg = 22f,
                rHipPitchDeg = 18f,
                rKneeBendDeg = 28f,
                lShoulderPitchDeg = -152f,
                lShoulderRollDeg = -16f,
                lElbowBendDeg = -12f,
                rShoulderPitchDeg = -158f,
                rShoulderRollDeg = 14f,
                rElbowBendDeg = -10f
            )
            return if (p < 0.35f) lerpPose(runningSprintPose(0.5f), airborne, p / 0.35f)
            else if (p > 0.78f) lerpPose(airborne, runningSprintPose(0f).copy(pelvisOffsetY = -0.30f, spineLeanDeg = 40f), (p - 0.78f) / 0.22f)
            else airborne
        }

        fun celebrationPose(tick: Float): RigPose {
            val hop = kotlin.math.abs(sin(tick * 8.5f)) * 0.14f
            val wave = sin(tick * 10.5f) * 14f
            return RigPose(
                pelvisOffsetY = hop,
                spineLeanDeg = -6f,
                torsoYawDeg = sin(tick * 5f) * 12f,
                lHipPitchDeg = -12f,
                lKneeBendDeg = 18f,
                rHipPitchDeg = -12f,
                rKneeBendDeg = 18f,
                lShoulderPitchDeg = -156f + wave,
                lShoulderRollDeg = -24f,
                lElbowBendDeg = -16f,
                rShoulderPitchDeg = -156f - wave,
                rShoulderRollDeg = 24f,
                rElbowBendDeg = -16f
            )
        }

        fun wicketkeeperPose(
            isCrouched: Boolean,
            appealRise: Boolean = false,
            isTakingBall: Boolean = false,
            takeSideSign: Float = 0f
        ): RigPose {
            if (appealRise) {
                return RigPose(
                    pelvisOffsetY = -0.04f,
                    spineLeanDeg = 8f,
                    lHipPitchDeg = -16f,
                    lKneeBendDeg = 22f,
                    rHipPitchDeg = -16f,
                    rKneeBendDeg = 22f,
                    lShoulderPitchDeg = -142f,
                    lShoulderRollDeg = -20f,
                    lElbowBendDeg = -24f,
                    rShoulderPitchDeg = -148f,
                    rShoulderRollDeg = 20f,
                    rElbowBendDeg = -22f
                )
            }
            if (isTakingBall) {
                val sideTilt = takeSideSign.coerceIn(-1f, 1f)
                return RigPose(
                    pelvisOffsetY = -0.26f,
                    spineLeanDeg = 32f,
                    torsoYawDeg = sideTilt * 22f,
                    lHipPitchDeg = -58f,
                    lHipRollDeg = -18f,
                    lKneeBendDeg = 76f,
                    rHipPitchDeg = -58f,
                    rHipRollDeg = 18f,
                    rKneeBendDeg = 76f,
                    lShoulderPitchDeg = -84f,
                    lShoulderRollDeg = -4f + sideTilt * 14f,
                    lElbowBendDeg = -42f,
                    rShoulderPitchDeg = -84f,
                    rShoulderRollDeg = 4f + sideTilt * 14f,
                    rElbowBendDeg = -42f
                )
            }
            return RigPose(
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
        }

        fun umpirePose(signal: com.example.engine.UmpireSignal, tick: Float = 0f): RigPose {
            val base = RigPose(
                pelvisOffsetY = 0f,
                spineLeanDeg = 4f,
                lShoulderPitchDeg = 6f,
                lShoulderRollDeg = -10f,
                lElbowBendDeg = -16f,
                rShoulderPitchDeg = 6f,
                rShoulderRollDeg = 10f,
                rElbowBendDeg = -16f
            )
            return when (signal) {
                com.example.engine.UmpireSignal.NONE -> base
                com.example.engine.UmpireSignal.OUT -> base.copy(
                    rShoulderPitchDeg = -172f,
                    rShoulderRollDeg = 8f,
                    rElbowBendDeg = -6f
                )
                com.example.engine.UmpireSignal.WIDE -> base.copy(
                    lShoulderPitchDeg = 0f,
                    lShoulderRollDeg = -88f,
                    lElbowBendDeg = -4f,
                    rShoulderPitchDeg = 0f,
                    rShoulderRollDeg = 88f,
                    rElbowBendDeg = -4f
                )
                com.example.engine.UmpireSignal.NO_BALL -> base.copy(
                    rShoulderPitchDeg = 0f,
                    rShoulderRollDeg = 90f,
                    rElbowBendDeg = -4f
                )
                com.example.engine.UmpireSignal.FOUR -> {
                    val wave = sin(tick * 11f) * 32f
                    base.copy(
                        rShoulderPitchDeg = -74f,
                        rShoulderRollDeg = 18f + wave,
                        rElbowBendDeg = -28f
                    )
                }
                com.example.engine.UmpireSignal.SIX -> base.copy(
                    lShoulderPitchDeg = -170f,
                    lShoulderRollDeg = -10f,
                    lElbowBendDeg = -6f,
                    rShoulderPitchDeg = -170f,
                    rShoulderRollDeg = 10f,
                    rElbowBendDeg = -6f
                )
                com.example.engine.UmpireSignal.BYE -> base.copy(
                    rShoulderPitchDeg = -166f,
                    rShoulderRollDeg = 18f,
                    rElbowBendDeg = -8f,
                    spineLeanDeg = 2f
                )
                com.example.engine.UmpireSignal.LEG_BYE -> base.copy(
                    lHipPitchDeg = -78f,
                    lKneeBendDeg = 88f,
                    lShoulderPitchDeg = -58f,
                    lShoulderRollDeg = -14f,
                    lElbowBendDeg = -32f,
                    rShoulderPitchDeg = 10f
                )
                com.example.engine.UmpireSignal.THIRD_UMPIRE_DRS -> {
                    val trace = sin(tick * 7f) * 18f
                    base.copy(
                        lShoulderPitchDeg = -86f,
                        lShoulderRollDeg = -22f + trace * 0.5f,
                        lElbowBendDeg = -72f,
                        rShoulderPitchDeg = -86f,
                        rShoulderRollDeg = 22f - trace * 0.5f,
                        rElbowBendDeg = -72f
                    )
                }
                com.example.engine.UmpireSignal.DEAD_BALL -> {
                    val cross = sin(tick * 9f) * 24f
                    base.copy(
                        lShoulderPitchDeg = -36f,
                        lShoulderRollDeg = 24f - cross,
                        lElbowBendDeg = -24f,
                        rShoulderPitchDeg = -36f,
                        rShoulderRollDeg = -24f + cross,
                        rElbowBendDeg = -24f
                    )
                }
            }
        }
    }
}

/**
 * Per-actor exponential pose blender preventing abrupt snapping between animations.
 */
class ActorPoseSmoother(private val maxActors: Int = 16) {
    private val current = arrayOfNulls<RigPose>(maxActors)

    fun blend(actorSlot: Int, target: RigPose, dtSec: Float, speed: Float = 14f): RigPose {
        val slot = actorSlot.coerceIn(0, maxActors - 1)
        val prev = current[slot]
        val next = if (prev == null) {
            target
        } else {
            val alpha = (1f - kotlin.math.exp(-dtSec.coerceIn(0.001f, 0.08f) * speed)).coerceIn(0.05f, 1f)
            SkeletalCricketRenderer.lerpPose(prev, target, alpha)
        }
        current[slot] = next
        return next
    }
}
