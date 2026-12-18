package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class CricketAudioEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile
    var enabled: Boolean = true

    fun playBatHit(sweetSpot: Boolean) {
        if (!enabled) return
        playBuffer(durationMs = 120) { t ->
            val decay = exp(-t * 36.0)
            val freq = if (sweetSpot) 410.0 else 680.0
            val click = sin(2.0 * PI * freq * t) + 0.5 * sin(2.0 * PI * (freq * 2.1) * t)
            val crack = (Random.nextDouble() * 2.0 - 1.0) * exp(-t * 80.0)
            ((click * 0.65 + crack * 0.55) * decay * 0.85)
        }
    }

    fun playStumpCrash() {
        if (!enabled) return
        playBuffer(durationMs = 260) { t ->
            val decay = exp(-t * 14.0)
            val wood1 = sin(2.0 * PI * 920.0 * t)
            val wood2 = sin(2.0 * PI * 1420.0 * t)
            val rattle = (Random.nextDouble() * 2.0 - 1.0) * exp(-t * 18.0)
            ((wood1 * 0.4 + wood2 * 0.35 + rattle * 0.5) * decay * 0.85)
        }
    }

    fun playCrowdRoar(durationMs: Int = 550) {
        if (!enabled) return
        playBuffer(durationMs = durationMs) { t ->
            val env = sin(PI * (t / (durationMs / 1000.0))).coerceIn(0.0, 1.0)
            val noise = Random.nextDouble() * 2.0 - 1.0
            val hum = sin(2.0 * PI * 165.0 * t) * 0.25
            ((noise * 0.55 + hum) * env * 0.45)
        }
    }

    fun playAppealHorn() {
        if (!enabled) return
        playBuffer(durationMs = 210) { t ->
            val env = exp(-t * 9.0)
            (sin(2.0 * PI * 540.0 * t) * 0.45 + sin(2.0 * PI * 810.0 * t) * 0.3) * env
        }
    }

    fun playUiClick() {
        if (!enabled) return
        playBuffer(durationMs = 35) { t ->
            sin(2.0 * PI * 880.0 * t) * exp(-t * 95.0) * 0.35
        }
    }

    private fun playBuffer(durationMs: Int, sampleAt: (Double) -> Double) {
        scope.launch {
            try {
                val sampleRate = 22050
                val count = (sampleRate * durationMs) / 1000
                val pcm = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val s = (sampleAt(t).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
                    pcm[i] = s
                }
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(pcm.size * 2)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                kotlinx.coroutines.delay(durationMs.toLong() + 80L)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Safe no-op on headless test environments without audio HAL
            }
        }
    }
}
