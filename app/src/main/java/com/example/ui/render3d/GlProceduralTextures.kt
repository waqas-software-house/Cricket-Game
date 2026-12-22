package com.example.ui.render3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.random.Random

object GlProceduralTextures {

    fun createOutfieldTurfTexture(): Int {
        val size = 1024
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size / 2f, size / 2f, size / 2f,
                intArrayOf(
                    Color.rgb(54, 148, 62),
                    Color.rgb(34, 118, 48),
                    Color.rgb(18, 82, 34)
                ),
                floatArrayOf(0f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), basePaint)

        // Broadcast radial mowing rings + higher-contrast alternating turf bands
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 28f
            color = Color.argb(34, 198, 245, 142)
        }
        for (rStep in 1..10) {
            c.drawCircle(size / 2f, size / 2f, size * (0.045f * rStep), ringPaint)
        }

        val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(32, 206, 248, 152)
        }
        val darkStripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(28, 6, 42, 16)
        }
        val bandH = size / 24f
        for (i in 0 until 24) {
            val top = i * bandH
            c.drawRect(0f, top, size.toFloat(), top + bandH, if (i % 2 == 0) stripePaint else darkStripePaint)
        }

        // Subtle warm turf-square apron around the 22-yard pitch for realistic broadcast contrast
        val squarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 178, 198, 112)
        }
        c.drawRoundRect(size * 0.44f, size * 0.42f, size * 0.56f, size * 0.58f, 18f, 18f, squarePaint)

        // Dense organic blade & soil micro-texture (breaks up flatness up close)
        val rng = Random(101)
        val speckPaint = Paint()
        for (i in 0 until 18000) {
            speckPaint.color = when (i % 3) {
                0 -> Color.argb(30, 210, 250, 160)
                1 -> Color.argb(28, 8, 42, 16)
                else -> Color.argb(18, 128, 176, 84)
            }
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            c.drawRect(x, y, x + 2.4f, y + 3.8f, speckPaint)
        }

        // 30-yard dashed inner fielding restriction oval
        val innerCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            color = Color.argb(215, 255, 255, 255)
            pathEffect = DashPathEffect(floatArrayOf(18f, 14f), 0f)
        }
        c.drawCircle(size / 2f, size / 2f, size * 0.205f, innerCirclePaint)

        // Wide & boundary chalk perimeter ring
        val boundaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f
            color = Color.rgb(56, 189, 248)
        }
        c.drawCircle(size / 2f, size / 2f, size * 0.455f, boundaryPaint)
        val ropeGold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            color = Color.rgb(255, 213, 79)
        }
        c.drawCircle(size / 2f, size / 2f, size * 0.455f, ropeGold)

        return uploadBitmap(bmp)
    }

    fun createPitchTexture(): Int {
        val w = 512
        val h = 1024
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val pitchGrad = Paint().apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), 0f,
                intArrayOf(
                    Color.rgb(168, 146, 98),
                    Color.rgb(212, 189, 134),
                    Color.rgb(226, 206, 154),
                    Color.rgb(212, 189, 134),
                    Color.rgb(168, 146, 98)
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), pitchGrad)

        // Rolled soil, stubble grass tufts & dry hairline pitch cracks
        val rng = Random(202)
        val p = Paint()
        for (i in 0 until 7500) {
            p.color = when {
                i % 11 == 0 -> Color.argb(42, 68, 122, 54) // short rolled grass
                i % 3 == 0 -> Color.argb(38, 110, 92, 58)
                else -> Color.argb(28, 245, 232, 196)
            }
            val x = rng.nextFloat() * w
            val y = rng.nextFloat() * h
            c.drawRect(x, y, x + 2.5f, y + 4f, p)
        }

        val crackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 92, 74, 46)
            strokeWidth = 1.6f
        }
        for (i in 0 until 32) {
            val cx = w * (0.22f + rng.nextFloat() * 0.56f)
            val cy = h * (0.18f + rng.nextFloat() * 0.64f)
            c.drawLine(cx, cy, cx + (rng.nextFloat() - 0.5f) * 28f, cy + (rng.nextFloat() - 0.5f) * 34f, crackPaint)
        }

        // Soft turf-fringe border blending pitch strip naturally into square
        val fringePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(92, 54, 128, 52)
        }
        c.drawRect(0f, 0f, w * 0.045f, h.toFloat(), fringePaint)
        c.drawRect(w * 0.955f, 0f, w.toFloat(), h.toFloat(), fringePaint)

        // Bowler follow-through rough & batting guard footmarks (layered for depth)
        val wearOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 126, 102, 62)
        }
        val wearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 96, 76, 46)
        }
        c.drawOval(w * 0.21f, h * 0.045f, w * 0.47f, h * 0.185f, wearOuter)
        c.drawOval(w * 0.24f, h * 0.06f, w * 0.44f, h * 0.17f, wearPaint)
        c.drawOval(w * 0.53f, h * 0.815f, w * 0.79f, h * 0.955f, wearOuter)
        c.drawOval(w * 0.56f, h * 0.83f, w * 0.76f, h * 0.94f, wearPaint)
        c.drawOval(w * 0.34f, h * 0.69f, w * 0.66f, h * 0.81f, wearOuter)
        c.drawOval(w * 0.38f, h * 0.71f, w * 0.62f, h * 0.79f, wearPaint)

        // Broadcast pitch sponsor decal (subtle center-pitch watermark)
        val decalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 15, 23, 42)
            textAlign = Paint.Align.CENTER
            textSize = 44f
            isFakeBoldText = true
        }
        c.drawText("APEX", w * 0.5f, h * 0.48f, decalPaint)
        c.drawText("CRICKET", w * 0.5f, h * 0.525f, decalPaint)

        // Crisp white cricket creases & wide guidelines mathematically aligned with z = 0, 1.22, 18.90, 20.12m
        val creasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 6.5f
        }
        val topStumpY = h * 0.07731f
        val topPopY = h * 0.12857f
        c.drawLine(w * 0.15f, topStumpY, w * 0.85f, topStumpY, creasePaint)
        c.drawLine(w * 0.03f, topPopY, w * 0.97f, topPopY, creasePaint)
        c.drawLine(w * 0.15f, topStumpY - 32f, w * 0.15f, topPopY, creasePaint)
        c.drawLine(w * 0.85f, topStumpY - 32f, w * 0.85f, topPopY, creasePaint)

        val botStumpY = h * 0.92269f
        val botPopY = h * 0.87143f
        c.drawLine(w * 0.15f, botStumpY, w * 0.85f, botStumpY, creasePaint)
        c.drawLine(w * 0.03f, botPopY, w * 0.97f, botPopY, creasePaint)
        c.drawLine(w * 0.15f, botPopY, w * 0.15f, botStumpY + 32f, creasePaint)
        c.drawLine(w * 0.85f, botPopY, w * 0.85f, botStumpY + 32f, creasePaint)

        // Wide channel return markers
        val widePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(205, 255, 255, 255)
            strokeWidth = 4f
        }
        c.drawLine(w * 0.24f, botPopY, w * 0.24f, botStumpY + 28f, widePaint)
        c.drawLine(w * 0.76f, botPopY, w * 0.76f, botStumpY + 28f, widePaint)

        return uploadBitmap(bmp)
    }

    fun createPerimeterLedTexture(): Int {
        val w = 1024
        val h = 128
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        c.drawColor(Color.rgb(10, 18, 34))
        val panelPaint = Paint()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 46f
            isFakeBoldText = true
        }
        val labels = listOf("APEX CRICKET", "WORLD SERIES", "LIVE 3D BROADCAST", "STADIUM ULTRA")
        val segW = w / 4f
        for (i in 0 until 4) {
            panelPaint.color = when (i % 3) {
                0 -> Color.rgb(0, 150, 88)
                1 -> Color.rgb(14, 116, 168)
                else -> Color.rgb(180, 120, 18)
            }
            c.drawRect(i * segW + 6f, 10f, (i + 1) * segW - 6f, h - 10f, panelPaint)
            c.drawText(labels[i], i * segW + segW * 0.5f, h * 0.65f, textPaint)
        }
        return uploadBitmap(bmp, wrapRepeat = true)
    }

    fun createStadiumTierTexture(): Int {
        val w = 512
        val h = 256
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        c.drawColor(Color.rgb(24, 31, 44))
        val concreteStep = Paint().apply { color = Color.rgb(46, 56, 72) }
        val shadowStrip = Paint().apply { color = Color.argb(115, 6, 10, 18) }
        val aislePaint = Paint().apply { color = Color.rgb(98, 110, 128) }
        val seatPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(303)

        val rows = 14
        val rowH = h.toFloat() / rows
        val colW = w / 64f
        for (r in 0 until rows) {
            val yTop = r * rowH
            // Stepped concrete riser + deep contact shadow beneath each row
            c.drawRect(0f, yTop, w.toFloat(), yTop + rowH * 0.34f, concreteStep)
            c.drawRect(0f, yTop + rowH * 0.34f, w.toFloat(), yTop + rowH * 0.50f, shadowStrip)
            for (col in 0 until 64) {
                if (col % 16 == 0) continue // Staircase aisle
                val x = col * colW
                val occupied = rng.nextFloat() < 0.88f
                if (occupied) {
                    val jitter = rng.nextInt(-18, 18)
                    seatPaint.color = when (rng.nextInt(6)) {
                        0 -> Color.rgb((236 + jitter).coerceIn(0, 255), (240 + jitter).coerceIn(0, 255), 248)
                        1 -> Color.rgb(42, (168 + jitter).coerceIn(0, 255), (235 + jitter).coerceIn(0, 255))
                        2 -> Color.rgb((242 + jitter).coerceIn(0, 255), (192 + jitter).coerceIn(0, 255), 32)
                        3 -> Color.rgb((222 + jitter).coerceIn(0, 255), 58, 66)
                        4 -> Color.rgb(28, (176 + jitter).coerceIn(0, 255), 88)
                        else -> Color.rgb(96, 118, 162)
                    }
                    // Rounded shoulders + distinct head silhouette per fan
                    c.drawRoundRect(x + 0.8f, yTop + rowH * 0.52f, x + colW - 0.8f, yTop + rowH * 0.96f, 2f, 2f, seatPaint)
                    headPaint.color = when (rng.nextInt(3)) {
                        0 -> Color.rgb(198, 152, 118)
                        1 -> Color.rgb(142, 102, 74)
                        else -> Color.rgb(228, 188, 154)
                    }
                    c.drawCircle(x + colW * 0.5f, yTop + rowH * 0.44f, colW * 0.28f, headPaint)
                } else {
                    seatPaint.color = Color.rgb(54, 68, 88)
                    c.drawRect(x + 1f, yTop + rowH * 0.58f, x + colW - 1.5f, yTop + rowH * 0.92f, seatPaint)
                }
            }
        }
        // Bright concrete stairways + handrails
        val railPaint = Paint().apply { color = Color.argb(170, 226, 232, 240); strokeWidth = 2f }
        for (aisle in 0 until 4) {
            val ax = aisle * (w / 4f)
            c.drawRect(ax, 0f, ax + 11f, h.toFloat(), aislePaint)
            c.drawLine(ax + 5.5f, 0f, ax + 5.5f, h.toFloat(), railPaint)
        }
        return uploadBitmap(bmp, wrapRepeat = true)
    }

    fun createCricketBallTexture(isRedBall: Boolean): Int {
        val w = 256
        val h = 128
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        c.drawColor(if (isRedBall) Color.rgb(174, 20, 24) else Color.rgb(246, 248, 252))

        val shine = Paint().apply {
            color = if (isRedBall) Color.argb(65, 255, 125, 125) else Color.argb(95, 255, 255, 255)
        }
        c.drawRect(0f, 0f, w * 0.5f, h.toFloat(), shine)

        val seamBand = Paint().apply {
            color = if (isRedBall) Color.rgb(248, 248, 238) else Color.rgb(26, 36, 48)
            strokeWidth = 6f
        }
        c.drawLine(0f, h * 0.5f, w.toFloat(), h * 0.5f, seamBand)
        val stitch = Paint().apply {
            color = if (isRedBall) Color.rgb(212, 212, 202) else Color.rgb(71, 85, 105)
            strokeWidth = 2.5f
            pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
        }
        c.drawLine(0f, h * 0.44f, w.toFloat(), h * 0.44f, stitch)
        c.drawLine(0f, h * 0.56f, w.toFloat(), h * 0.56f, stitch)

        return uploadBitmap(bmp)
    }

    private fun uploadBitmap(bitmap: Bitmap, wrapRepeat: Boolean = false): Int {
        val ids = IntArray(1)
        val wrapMode = if (wrapRepeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrapMode)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrapMode)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bitmap.recycle()
        return ids[0]
    }
}
