package com.example.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Every audio cue supported by Apex Cricket.
 * Drop real royalty-free WAV/OGG/MP3 recordings into app/src/main/res/raw/ using [rawResName]
 * (without extension) and the engine automatically upgrades from built-in fallback foley
 * to real SoundPool / MediaPlayer playback.
 */
enum class SoundCue(
    val rawResName: String,
    val displayLabel: String,
    val isCrowdOrAmbience: Boolean,
    val isLoopingBed: Boolean = false
) {
    BAT_HIT("sfx_bat_hit", "Bat Hit (Sweet Spot)", isCrowdOrAmbience = false),
    BAT_HIT_MISHIT("sfx_bat_hit_mishit", "Bat Hit (Off-Center)", isCrowdOrAmbience = false),
    BAT_EDGE("sfx_bat_edge", "Bat Edge / Nick", isCrowdOrAmbience = false),
    BALL_BOUNCE("sfx_ball_bounce", "Ball Bounce (Pace)", isCrowdOrAmbience = false),
    BALL_BOUNCE_SPIN("sfx_ball_bounce_spin", "Ball Bounce (Spin)", isCrowdOrAmbience = false),
    CATCH("sfx_catch", "Catch Taken", isCrowdOrAmbience = false),
    STUMPS("sfx_stumps", "Stumps Shatter", isCrowdOrAmbience = false),
    WICKET_CELEBRATION("sfx_wicket_celebration", "Wicket Celebration", isCrowdOrAmbience = true),
    APPEAL("sfx_appeal", "Appeal / Howzat", isCrowdOrAmbience = false),
    FOOTSTEPS("sfx_footsteps", "Running Footsteps", isCrowdOrAmbience = false),
    APPLAUSE("sfx_applause", "Crowd Applause (Four)", isCrowdOrAmbience = true),
    CROWD_ROAR("sfx_crowd_roar", "Crowd Roar (Six)", isCrowdOrAmbience = true),
    CROWD_OOH("sfx_crowd_ooh", "Crowd Ooh (Near Miss)", isCrowdOrAmbience = true),
    CROWD_AMBIENCE("sfx_crowd_ambience", "Stadium Crowd Ambience", isCrowdOrAmbience = true, isLoopingBed = true),
    UI_CLICK("sfx_ui_click", "UI Tap", isCrowdOrAmbience = false)
}

enum class SoundSourceKind(val label: String) {
    CUSTOM("Custom"),
    BUNDLED_RECORDING("Bundled"),
    SYNTHESIZED_FALLBACK("Built-in Fallback")
}

/**
 * Hybrid cricket audio engine:
 * 1. User-imported custom audio file (Item 3) — highest priority
 * 2. Real bundled recording in res/raw/<rawResName>.* via SoundPool / MediaPlayer
 * 3. Improved procedural foley fallback (when running without real recordings)
 *
 * Also supports independent Effects & Crowd volumes and safe ON_PAUSE/ON_RESUME handling.
 */
class CricketAudioEngine(private val appContext: Context? = null) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ambientJob: Job? = null
    private var ambientMediaPlayer: MediaPlayer? = null
    private var soundPool: SoundPool? = null

    private val bundledRawIds = ConcurrentHashMap<SoundCue, Int>()
    private val bundledPoolIds = ConcurrentHashMap<SoundCue, Int>()
    private val customFilePaths = ConcurrentHashMap<SoundCue, String>()
    private val customPoolIds = ConcurrentHashMap<SoundCue, Int>()
    private val loadedPoolIds = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    private var ambientRequested: Boolean = false

    @Volatile
    private var lifecyclePaused: Boolean = false

    @Volatile
    var enabled: Boolean = true
        set(value) {
            field = value
            refreshAmbientState()
        }

    @Volatile
    var effectsVolume: Float = 0.90f
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    @Volatile
    var crowdVolume: Float = 0.65f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            field = clamped
            try {
                ambientMediaPlayer?.setVolume(clamped * 0.55f, clamped * 0.55f)
            } catch (_: Throwable) {}
        }

    init {
        if (appContext != null) {
            initAndroidAudio(appContext.applicationContext)
        }
    }

    private fun initAndroidAudio(ctx: Context) {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attrs)
                .build()
            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) loadedPoolIds.add(sampleId)
            }
            soundPool = pool

            for (cue in SoundCue.entries) {
                val resId = ctx.resources.getIdentifier(cue.rawResName, "raw", ctx.packageName)
                if (resId != 0) {
                    bundledRawIds[cue] = resId
                    if (!cue.isLoopingBed) {
                        val soundId = pool.load(ctx, resId, 1)
                        if (soundId != 0) bundledPoolIds[cue] = soundId
                    }
                }
            }
        } catch (_: Throwable) {
            // Safe no-op in headless unit tests without Android audio stack
        }
    }

    fun getSoundSourceKind(cue: SoundCue): SoundSourceKind {
        val customPath = customFilePaths[cue]
        if (customPath != null && File(customPath).isFile) return SoundSourceKind.CUSTOM
        if (bundledRawIds.containsKey(cue)) return SoundSourceKind.BUNDLED_RECORDING
        return SoundSourceKind.SYNTHESIZED_FALLBACK
    }

    fun setCustomSoundPaths(paths: Map<SoundCue, String>) {
        // Unload removed/changed custom sounds from SoundPool
        val pool = soundPool
        val toRemove = customFilePaths.keys.filter { paths[it] != customFilePaths[it] }
        for (cue in toRemove) {
            customFilePaths.remove(cue)
            customPoolIds.remove(cue)?.let { sid ->
                loadedPoolIds.remove(sid)
                try { pool?.unload(sid) } catch (_: Throwable) {}
            }
        }

        // Register/load new custom files
        for ((cue, rawPath) in paths) {
            if (rawPath.isBlank()) continue
            val file = File(rawPath)
            if (!file.isFile || file.length() <= 0L) continue
            if (customFilePaths[cue] == rawPath) continue
            customFilePaths[cue] = rawPath
            if (!cue.isLoopingBed && pool != null) {
                try {
                    val sid = pool.load(rawPath, 1)
                    if (sid != 0) customPoolIds[cue] = sid
                } catch (_: Throwable) {}
            }
        }

        // Restart ambience if its source changed
        if (toRemove.contains(SoundCue.CROWD_AMBIENCE) || paths.containsKey(SoundCue.CROWD_AMBIENCE)) {
            stopAmbientLoop()
            refreshAmbientState()
        }
    }

    fun setAmbientCrowdActive(active: Boolean) {
        ambientRequested = active
        refreshAmbientState()
    }

    fun setLifecyclePaused(paused: Boolean) {
        lifecyclePaused = paused
        refreshAmbientState()
    }

    private fun refreshAmbientState() {
        val shouldPlay = enabled && ambientRequested && !lifecyclePaused && crowdVolume > 0.01f
        if (shouldPlay) {
            startAmbientLoop()
        } else {
            stopAmbientLoop()
        }
    }

    fun playCue(cue: SoundCue, volumeScale: Float = 1.0f) {
        if (!enabled || lifecyclePaused) return
        val categoryVol = if (cue.isCrowdOrAmbience) crowdVolume else effectsVolume
        val finalVol = (categoryVol * volumeScale).coerceIn(0f, 1f)
        if (finalVol <= 0.005f) return

        if (cue.isLoopingBed) {
            playOneShotPreviewOfAmbience(finalVol)
            return
        }

        // 1. Try custom imported audio first (SoundPool, or MediaPlayer fallback if still loading/longer clip)
        val customSid = customPoolIds[cue]
        val pool = soundPool
        if (customSid != null && pool != null && loadedPoolIds.contains(customSid)) {
            val streamId = pool.play(customSid, finalVol, finalVol, 1, 0, 1.0f)
            if (streamId != 0) return
        }
        val customPath = customFilePaths[cue]
        if (customPath != null && File(customPath).isFile) {
            playFileViaMediaPlayer(customPath, finalVol)
            return
        }

        // 2. Try bundled res/raw recording
        val bundledSid = bundledPoolIds[cue]
        if (bundledSid != null && pool != null && loadedPoolIds.contains(bundledSid)) {
            val streamId = pool.play(bundledSid, finalVol, finalVol, 1, 0, 1.0f)
            if (streamId != 0) return
        }

        // 3. Built-in procedural foley fallback
        val pcm = when (cue) {
            SoundCue.BAT_HIT -> synthesizeBatHit(sweetSpot = true)
            SoundCue.BAT_HIT_MISHIT -> synthesizeBatHit(sweetSpot = false)
            SoundCue.BAT_EDGE -> synthesizeBatEdge()
            SoundCue.BALL_BOUNCE -> synthesizePitchBounce(isSpinner = false)
            SoundCue.BALL_BOUNCE_SPIN -> synthesizePitchBounce(isSpinner = true)
            SoundCue.CATCH -> synthesizeCatch()
            SoundCue.STUMPS -> synthesizeStumpCrash()
            SoundCue.WICKET_CELEBRATION -> synthesizeWicketCelebration()
            SoundCue.APPEAL -> synthesizeAppealShout()
            SoundCue.FOOTSTEPS -> synthesizeRunFootstep()
            SoundCue.APPLAUSE -> synthesizeCrowdApplause(durationMs = 880)
            SoundCue.CROWD_ROAR -> synthesizeCrowdRoar(durationMs = 1150)
            SoundCue.CROWD_OOH -> synthesizeCrowdOoh()
            SoundCue.CROWD_AMBIENCE -> synthesizeAmbientBed(durationMs = 1400)
            SoundCue.UI_CLICK -> synthesizeUiClick()
        }
        playPcm(pcm, finalVol)
    }

    fun playBatHit(sweetSpot: Boolean) = playCue(if (sweetSpot) SoundCue.BAT_HIT else SoundCue.BAT_HIT_MISHIT)
    fun playBatEdge() = playCue(SoundCue.BAT_EDGE)
    fun playPitchBounce(isSpinner: Boolean) = playCue(if (isSpinner) SoundCue.BALL_BOUNCE_SPIN else SoundCue.BALL_BOUNCE)
    fun playCatch() = playCue(SoundCue.CATCH)
    fun playStumpCrash() = playCue(SoundCue.STUMPS)
    fun playWicketCelebration() = playCue(SoundCue.WICKET_CELEBRATION)
    fun playCrowdRoar(durationMs: Int = 1150) {
        if (!enabled || lifecyclePaused) return
        if (getSoundSourceKind(SoundCue.CROWD_ROAR) != SoundSourceKind.SYNTHESIZED_FALLBACK) {
            playCue(SoundCue.CROWD_ROAR)
        } else {
            val vol = crowdVolume.coerceIn(0f, 1f)
            if (vol > 0.005f) playPcm(synthesizeCrowdRoar(durationMs.coerceIn(450, 1800)), vol)
        }
    }
    fun playCrowdApplause(durationMs: Int = 880) {
        if (!enabled || lifecyclePaused) return
        if (getSoundSourceKind(SoundCue.APPLAUSE) != SoundSourceKind.SYNTHESIZED_FALLBACK) {
            playCue(SoundCue.APPLAUSE)
        } else {
            val vol = crowdVolume.coerceIn(0f, 1f)
            if (vol > 0.005f) playPcm(synthesizeCrowdApplause(durationMs.coerceIn(400, 1600)), vol)
        }
    }
    fun playCrowdOoh() = playCue(SoundCue.CROWD_OOH)
    fun playAppealHorn() = playCue(SoundCue.APPEAL)
    fun playRunFootstep() = playCue(SoundCue.FOOTSTEPS)
    fun playUiClick() = playCue(SoundCue.UI_CLICK)

    fun dispatchDeliveryEvent(event: DeliveryAudioEvent) {
        when (event) {
            DeliveryAudioEvent.PITCH_BOUNCE -> playPitchBounce(isSpinner = false)
            DeliveryAudioEvent.BAT_SWEET_SPOT -> playBatHit(sweetSpot = true)
            DeliveryAudioEvent.BAT_MISHIT -> playBatHit(sweetSpot = false)
            DeliveryAudioEvent.BAT_EDGE -> playBatEdge()
            DeliveryAudioEvent.STUMP_CRASH -> playStumpCrash()
            DeliveryAudioEvent.CATCH_TAKEN -> playCatch()
            DeliveryAudioEvent.APPEAL -> playAppealHorn()
            DeliveryAudioEvent.NEAR_MISS_OOH -> playCrowdOoh()
            DeliveryAudioEvent.FOUR_APPLAUSE -> playCrowdApplause(920)
            DeliveryAudioEvent.SIX_ROAR -> playCrowdRoar(1250)
            DeliveryAudioEvent.WICKET_CELEBRATION -> playWicketCelebration()
        }
    }

    fun release() {
        ambientRequested = false
        stopAmbientLoop()
        try {
            soundPool?.release()
        } catch (_: Throwable) {}
        soundPool = null
        loadedPoolIds.clear()
        bundledPoolIds.clear()
        customPoolIds.clear()
        scope.cancel()
    }

    private fun startAmbientLoop() {
        if (ambientMediaPlayer != null || ambientJob?.isActive == true) return
        val ctx = appContext
        val customPath = customFilePaths[SoundCue.CROWD_AMBIENCE]
        val bundledId = bundledRawIds[SoundCue.CROWD_AMBIENCE]

        // Prefer real looping MediaPlayer (custom file or res/raw)
        if (ctx != null && (customPath != null || bundledId != null)) {
            try {
                val mp = when {
                    customPath != null && File(customPath).isFile ->
                        MediaPlayer.create(ctx, Uri.fromFile(File(customPath)))
                    bundledId != null ->
                        MediaPlayer.create(ctx, bundledId)
                    else -> null
                }
                if (mp != null) {
                    val v = (crowdVolume * 0.55f).coerceIn(0f, 1f)
                    mp.isLooping = true
                    mp.setVolume(v, v)
                    mp.start()
                    ambientMediaPlayer = mp
                    return
                }
            } catch (_: Throwable) {
                // Fall back to synthesized ambience below
            }
        }

        // Procedural ambience fallback
        ambientJob = scope.launch {
            var track: AudioTrack? = null
            try {
                val loopPcm = synthesizeAmbientBed(durationMs = 2400)
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(loopPcm.size * 2)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                val v = (crowdVolume * 0.72f).coerceIn(0f, 1f)
                track.setVolume(v)
                track.play()
                while (isActive && enabled && ambientRequested && !lifecyclePaused) {
                    val currentV = (crowdVolume * 0.72f).coerceIn(0f, 1f)
                    track.setVolume(currentV)
                    track.write(loopPcm, 0, loopPcm.size)
                }
            } catch (_: Throwable) {
                // Safe no-op on headless environments without audio HAL
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {}
            }
        }
    }

    private fun stopAmbientLoop() {
        ambientJob?.cancel()
        ambientJob = null
        try {
            ambientMediaPlayer?.stop()
            ambientMediaPlayer?.release()
        } catch (_: Throwable) {}
        ambientMediaPlayer = null
    }

    private fun playOneShotPreviewOfAmbience(vol: Float) {
        val customPath = customFilePaths[SoundCue.CROWD_AMBIENCE]
        if (customPath != null && File(customPath).isFile) {
            playFileViaMediaPlayer(customPath, vol, maxDurationMs = 2400L)
            return
        }
        val bundledId = bundledRawIds[SoundCue.CROWD_AMBIENCE]
        val ctx = appContext
        if (ctx != null && bundledId != null) {
            scope.launch {
                var mp: MediaPlayer? = null
                try {
                    mp = MediaPlayer.create(ctx, bundledId) ?: return@launch
                    mp.setVolume(vol, vol)
                    mp.start()
                    delay(2400L)
                } catch (_: Throwable) {
                } finally {
                    try {
                        mp?.stop()
                        mp?.release()
                    } catch (_: Throwable) {}
                }
            }
            return
        }
        playPcm(synthesizeAmbientBed(durationMs = 1500), vol)
    }

    private fun playFileViaMediaPlayer(path: String, vol: Float, maxDurationMs: Long = 5000L) {
        val ctx = appContext ?: return
        scope.launch {
            var mp: MediaPlayer? = null
            try {
                mp = MediaPlayer.create(ctx, Uri.fromFile(File(path))) ?: return@launch
                mp.setVolume(vol, vol)
                val playMs = mp.duration.toLong().coerceIn(250L, maxDurationMs)
                mp.start()
                delay(playMs + 80L)
            } catch (_: Throwable) {
            } finally {
                try {
                    mp?.stop()
                    mp?.release()
                } catch (_: Throwable) {}
            }
        }
    }

    private fun playPcm(pcm: ShortArray, volume: Float) {
        scope.launch {
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(pcm.size * 2)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.setVolume(volume.coerceIn(0f, 1f))
                track.write(pcm, 0, pcm.size)
                track.play()
                val waitMs = ((pcm.size * 1000L) / SAMPLE_RATE) + 70L
                delay(waitMs)
            } catch (_: Throwable) {
                // Safe no-op on headless environments without audio HAL
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {}
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 22050

        fun synthesizeBatHit(sweetSpot: Boolean, rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 155) / 1000
            val out = ShortArray(count)
            var lp = 0.0
            var hpPrev = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val rawNoise = rng.nextDouble() * 2.0 - 1.0
                lp += (rawNoise - lp) * (if (sweetSpot) 0.24 else 0.36)
                val transient = (rawNoise - hpPrev) * 0.45
                hpPrev = rawNoise
                // Warm damped willow cavity resonance + short dry leather crack
                val bodyFreq = if (sweetSpot) 235.0 else 390.0
                val overtone = if (sweetSpot) 510.0 else 780.0
                val cavity = (sin(2.0 * PI * bodyFreq * t) * 0.65 +
                    sin(2.0 * PI * overtone * t) * 0.24) * exp(-t * 34.0)
                val snap = (transient * exp(-t * 155.0) * 0.55) + (lp * exp(-t * 62.0) * 0.72)
                val sample = (cavity * 0.62 + snap * 0.58).coerceIn(-0.98, 0.98)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeBatEdge(rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 85) / 1000
            val out = ShortArray(count)
            var lp = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp += (raw - lp) * 0.42
                val woodTick = (raw - lp * 0.6) * exp(-t * 145.0) * 0.78
                val knock = sin(2.0 * PI * 980.0 * t) * exp(-t * 82.0) * 0.38
                val sample = (woodTick + knock).coerceIn(-0.95, 0.95)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizePitchBounce(isSpinner: Boolean, rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 78) / 1000
            val out = ShortArray(count)
            var lp = 0.0
            val baseFreq = if (isSpinner) 148.0 else 118.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val thump = sin(2.0 * PI * baseFreq * t) * exp(-t * 58.0)
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp += (raw - lp) * 0.14
                val turfGrit = lp * exp(-t * 76.0) * 0.62
                val sample = ((thump * 0.54 + turfGrit) * (if (isSpinner) 0.55 else 0.76)).coerceIn(-0.95, 0.95)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeCatch(rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 115) / 1000
            val out = ShortArray(count)
            var lp = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp += (raw - lp) * 0.28
                // Leather glove smack + cupped palm thump
                val palmThump = sin(2.0 * PI * 155.0 * t) * exp(-t * 48.0) * 0.55
                val smack = lp * exp(-t * 88.0) * 0.85
                val sample = (palmThump + smack).coerceIn(-0.96, 0.96)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeStumpCrash(rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 380) / 1000
            val out = ShortArray(count)
            val hits = doubleArrayOf(0.0, 0.062, 0.138, 0.220, 0.295)
            val amps = doubleArrayOf(1.0, 0.68, 0.48, 0.32, 0.20)
            val freqs = doubleArrayOf(780.0, 1140.0, 960.0, 1360.0, 1080.0)
            var lp = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                var timber = 0.0
                for (k in hits.indices) {
                    val dt = t - hits[k]
                    if (dt >= 0.0) {
                        val env = exp(-dt * (25.0 + k * 6.0)) * amps[k]
                        timber += (sin(2.0 * PI * freqs[k] * dt) * 0.46 +
                            sin(2.0 * PI * freqs[k] * 1.54 * dt) * 0.22) * env
                    }
                }
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp += (raw - lp) * 0.36
                val clatter = lp * exp(-t * 13.0) * 0.52
                val sample = ((timber * 0.54 + clatter) * 0.88).coerceIn(-0.98, 0.98)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeWicketCelebration(durationMs: Int = 1350, rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * durationMs) / 1000
            val durSec = durationMs / 1000.0
            val out = ShortArray(count)
            var lp1 = 0.0
            var lp2 = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val norm = (t / durSec).coerceIn(0.0, 1.0)
                val attack = (norm / 0.12).coerceAtMost(1.0)
                val release = ((1.0 - norm) / 0.30).coerceIn(0.0, 1.0)
                val env = (attack * release).coerceIn(0.0, 1.0)
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp1 += (raw - lp1) * 0.22
                lp2 += (lp1 - lp2) * 0.10
                val roar = (lp1 - lp2 * 0.45) * 1.25
                val claps = ((i % 920) < 55 || (i % 1370) < 50)
                val clapBurst = if (claps) raw * 0.48 else 0.0
                // Deep stadium drum pulse on wicket fall (no shrill beep chord)
                val drum = if (t < 0.28) sin(2.0 * PI * (92.0 - 38.0 * t) * t) * exp(-t * 11.0) * 0.36 else 0.0
                val swell = 0.80 + 0.20 * sin(2.0 * PI * 3.8 * t)
                val sample = ((roar + clapBurst) * env * swell * 0.56 + drum).coerceIn(-0.98, 0.98)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeCrowdRoar(durationMs: Int = 1150, rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * durationMs) / 1000
            val durSec = durationMs / 1000.0
            val out = ShortArray(count)
            var lp1 = 0.0
            var lp2 = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val norm = (t / durSec).coerceIn(0.0, 1.0)
                val attack = (norm / 0.14).coerceAtMost(1.0)
                val release = ((1.0 - norm) / 0.34).coerceIn(0.0, 1.0)
                val env = (attack * release).coerceIn(0.0, 1.0)
                val swell = 0.78 + 0.22 * sin(2.0 * PI * 3.0 * t)
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp1 += (raw - lp1) * 0.19
                lp2 += (lp1 - lp2) * 0.09
                val roarBand = lp1 - lp2 * 0.55
                val clapPulse = if ((i % 1750) < 88) (rng.nextDouble() * 2.0 - 1.0) * 0.35 else 0.0
                val sample = ((roarBand * 1.32 + clapPulse) * env * swell * 0.62).coerceIn(-0.98, 0.98)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeCrowdApplause(durationMs: Int = 880, rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * durationMs) / 1000
            val durSec = durationMs / 1000.0
            val out = ShortArray(count)
            var lp = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val norm = (t / durSec).coerceIn(0.0, 1.0)
                val env = sin(PI * norm).coerceIn(0.0, 1.0)
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp += (raw - lp) * 0.25
                val claps = ((i % 1040) < 58 || (i % 1490) < 50 || (i % 2110) < 42)
                val clapBurst = if (claps) raw * 0.48 else 0.0
                val cheer = lp * 0.68 + clapBurst
                val sample = (cheer * env * 0.50).coerceIn(-0.95, 0.95)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeCrowdOoh(rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 400) / 1000
            val durSec = 0.40
            val out = ShortArray(count)
            var lp1 = 0.0
            var lp2 = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = sin(PI * (t / durSec)).coerceIn(0.0, 1.0)
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp1 += (raw - lp1) * 0.14
                lp2 += (lp1 - lp2) * 0.06
                val murmur = (lp1 - lp2 * 0.35) * 1.1
                val breathFreq = 250.0 - 70.0 * (t / durSec)
                val sample = ((sin(2.0 * PI * breathFreq * t) * 0.18 + murmur * 0.72) * env * 0.46).coerceIn(-0.95, 0.95)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        /**
         * Natural crowd/fielder shout envelope instead of an electronic horn chord.
         */
        fun synthesizeAppealShout(rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 460) / 1000
            val durSec = 0.46
            val out = ShortArray(count)
            var lp1 = 0.0
            var lp2 = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val norm = (t / durSec).coerceIn(0.0, 1.0)
                val attack = (norm / 0.12).coerceAtMost(1.0)
                val decay = exp(-t * 3.8)
                val env = (attack * decay).coerceIn(0.0, 1.0)
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp1 += (raw - lp1) * 0.24
                lp2 += (lp1 - lp2) * 0.11
                val breath = (lp1 - lp2 * 0.5) * 1.15
                // Slight falling vocal cadence like a chorus "HOWZAT!" shout
                val formant1 = sin(2.0 * PI * (310.0 - 55.0 * norm) * t) * 0.16
                val formant2 = sin(2.0 * PI * (620.0 - 110.0 * norm) * t) * 0.09
                val sample = ((breath + formant1 + formant2) * env * 0.62).coerceIn(-0.95, 0.95)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        // Retained alias for existing tests/callers
        fun synthesizeAppealHorn(rng: Random = Random.Default): ShortArray = synthesizeAppealShout(rng)

        fun synthesizeRunFootstep(rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 72) / 1000
            val out = ShortArray(count)
            var lp = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = exp(-t * 62.0)
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp += (raw - lp) * 0.18
                val sample = ((sin(2.0 * PI * 102.0 * t) * 0.38 + lp * 0.68) * env * 0.52).coerceIn(-0.95, 0.95)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeUiClick(rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * 28) / 1000
            val out = ShortArray(count)
            var lp = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp += (raw - lp) * 0.32
                val sample = (lp * exp(-t * 140.0) * 0.30).coerceIn(-0.90, 0.90)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        fun synthesizeAmbientBed(durationMs: Int = 2400, rng: Random = Random.Default): ShortArray {
            val count = (SAMPLE_RATE * durationMs) / 1000
            val out = ShortArray(count)
            var lp1 = 0.0
            var lp2 = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val breath = 0.80 + 0.20 * sin(2.0 * PI * t / (durationMs / 1000.0))
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp1 += (raw - lp1) * 0.09
                lp2 += (lp1 - lp2) * 0.05
                val warmMurmur = (lp1 - lp2 * 0.38) * 0.72
                val sample = (warmMurmur * breath * 0.16).coerceIn(-0.5, 0.5)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }
    }
}
