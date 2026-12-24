package com.example.game.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural soccer stadium audio engine featuring:
 * - Continuous looping stadium crowd ambience during live matches
 * - Rhythmic chanting & shouting crowd ("OLÊ! OLÊ! OLÊ!" + stadium surdo drum)
 * - Excited crowd "UHHH!" gasp on powerful shots & near misses
 * - Explosive multi-voice "GOOOOOL!" stadium roar + celebration horn
 * - Crisp leather kicks, referee whistle, goalpost clang, and RPG level-up chime
 */
class SoundEngine {
    @Volatile
    var enabled: Boolean = true
        set(value) {
            field = value
            if (!value) stopCrowdAmbience()
        }

    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050
    private val ambienceLock = Any()
    private var ambienceTrack: AudioTrack? = null
    @Volatile private var ambienceActive = false

    private val kickPcm: ShortArray by lazy { synthKick(power = 0.72f) }
    private val shotPcm: ShortArray by lazy { synthKick(power = 1.0f) }
    private val powerShotPcm: ShortArray by lazy { synthPowerShot() }
    private val netSwishPcm: ShortArray by lazy { synthNetSwish() }
    private val whistlePcm: ShortArray by lazy { synthWhistle() }
    private val postPcm: ShortArray by lazy { synthPostClang() }
    private val goalRoarPcm: ShortArray by lazy { synthGoalEruption() }
    private val crowdChantPcm: ShortArray by lazy { synthCrowdChant() }
    private val crowdOohPcm: ShortArray by lazy { synthCrowdOoh() }
    private val levelUpPcm: ShortArray by lazy { synthLevelUpChime() }
    private val ambienceLoopPcm: ShortArray by lazy { synthCrowdAmbienceLoop() }

    fun playPass() = playAsync(kickPcm, 0.72f)
    fun playShot() = playAsync(shotPcm, 0.96f)
    fun playPowerShot() = playAsync(powerShotPcm, 1.0f)
    fun playNetSwish() = playAsync(netSwishPcm, 0.85f)
    fun playWhistle() = playAsync(whistlePcm, 0.65f)
    fun playPostClang() = playAsync(postPcm, 0.88f)
    fun playGoalRoar() = playAsync(goalRoarPcm, 0.98f)
    fun playCrowdChant() = playAsync(crowdChantPcm, 0.86f)
    fun playCrowdOoh() = playAsync(crowdOohPcm, 0.84f)
    fun playLevelUp() = playAsync(levelUpPcm, 0.75f)

    fun setCrowdAmbiencePlaying(playing: Boolean) {
        val shouldPlay = playing && enabled
        if (shouldPlay == ambienceActive) return
        if (shouldPlay) startCrowdAmbience() else stopCrowdAmbience()
    }

    private fun startCrowdAmbience() {
        executor.execute {
            synchronized(ambienceLock) {
                if (!enabled || ambienceActive) return@execute
                try {
                    val pcm = ambienceLoopPcm
                    val track = createStaticTrack(pcm)
                    track.setLoopPoints(0, pcm.size, -1)
                    track.setVolume(0.32f)
                    track.play()
                    ambienceTrack = track
                    ambienceActive = true
                } catch (_: Throwable) {
                    ambienceActive = false
                }
            }
        }
    }

    fun stopCrowdAmbience() {
        executor.execute {
            synchronized(ambienceLock) {
                ambienceActive = false
                try {
                    ambienceTrack?.stop()
                    ambienceTrack?.release()
                } catch (_: Throwable) {
                }
                ambienceTrack = null
            }
        }
    }

    private fun createStaticTrack(pcm: ShortArray): AudioTrack {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        return AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build().also {
                it.write(pcm, 0, pcm.size)
            }
    }

    private fun playAsync(pcm: ShortArray, volume: Float) {
        if (!enabled) return
        executor.execute {
            try {
                val track = createStaticTrack(pcm)
                track.setVolume(volume)
                track.play()
                val durationMs = (pcm.size * 1000L) / sampleRate + 60L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun synthKick(power: Float): ShortArray {
        val len = (sampleRate * 0.14f).toInt()
        val out = ShortArray(len)
        val rng = Random(42)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 34f)
            val freq = (135f * power) * exp(-t * 18f) + 42f
            val body = sin(2.0 * PI * freq * t).toFloat()
            val slap = (rng.nextFloat() * 2f - 1f) * exp(-t * 95f) * 0.45f
            out[i] = (((body * 0.85f + slap) * env * power).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Heavy console cannon power-shot: booming leather impact + sub-bass punch + air whoosh! */
    private fun synthPowerShot(): ShortArray {
        val dur = 0.28f
        val len = (sampleRate * dur).toInt()
        val out = ShortArray(len)
        val rng = Random(128)
        var lp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val punchEnv = exp(-t * 22f)
            val subFreq = 185f * exp(-t * 24f) + 36f
            val subBody = sin(2.0 * PI * subFreq * t).toFloat()
            val crack = (rng.nextFloat() * 2f - 1f) * exp(-t * 80f) * 0.72f
            val noise = rng.nextFloat() * 2f - 1f
            lp += (noise - lp) * (0.15f + 0.45f * exp(-t * 9f))
            val whooshEnv = (t / 0.025f).coerceAtMost(1f) * exp(-t * 10f)
            val whoosh = lp * whooshEnv * 0.55f
            val sample = (subBody * punchEnv * 0.92f + crack + whoosh).coerceIn(-1f, 1f)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Crisp woven net ripple sound when the ball hits the back of the goal. */
    private fun synthNetSwish(): ShortArray {
        val dur = 0.24f
        val len = (sampleRate * dur).toInt()
        val out = ShortArray(len)
        val rng = Random(256)
        var lp = 0f
        var hp = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = (t / 0.015f).coerceAtMost(1f) * exp(-t * 14f)
            val n = rng.nextFloat() * 2f - 1f
            lp += (n - lp) * 0.42f
            hp = n - lp
            val flutter = 0.72f + 0.28f * sin(2.0 * PI * 32.0 * t).toFloat()
            val sample = (hp * 0.65f + lp * 0.35f) * env * flutter * 0.78f
            out[i] = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthWhistle(): ShortArray {
        val len = (sampleRate * 0.36f).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val attack = (t / 0.02f).coerceAtMost(1f)
            val release = ((0.36f - t) / 0.05f).coerceIn(0f, 1f)
            val peaMod = 1f + 0.12f * sin(2.0 * PI * 36.0 * t).toFloat()
            val tone = sin(2.0 * PI * 2760.0 * t).toFloat() * 0.72f +
                sin(2.0 * PI * 2910.0 * t).toFloat() * 0.28f
            out[i] = ((tone * peaMod * attack * release * 0.55f).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthPostClang(): ShortArray {
        val len = (sampleRate * 0.32f).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 11f)
            val s = sin(2.0 * PI * 540.0 * t).toFloat() * 0.5f +
                sin(2.0 * PI * 1185.0 * t).toFloat() * 0.35f +
                sin(2.0 * PI * 1820.0 * t).toFloat() * 0.15f
            out[i] = ((s * env * 0.85f).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Seamless 2.4s night stadium crowd murmur + subtle distant stadium drum pulse. */
    private fun synthCrowdAmbienceLoop(): ShortArray {
        val dur = 2.4f
        val len = (sampleRate * dur).toInt()
        val out = ShortArray(len)
        val rng = Random(303)
        var lp1 = 0f
        var lp2 = 0f
        var lp3 = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val noise = rng.nextFloat() * 2f - 1f
            lp1 += (noise - lp1) * 0.18f
            lp2 += (lp1 - lp2) * 0.055f
            lp3 += (noise - lp3) * 0.38f
            val murmur = (lp1 - lp2 * 0.72f) * 2.2f + (lp3 - lp1) * 0.35f
            // Gentle cyclical crowd swell so the loop is seamlessly organic
            val swell = 0.82f + 0.18f * sin(2.0 * PI * t / dur).toFloat()
            // Subtle distant stadium surdo beat every 0.6s
            val beatPhase = t % 0.6f
            val drum = sin(2.0 * PI * 68.0 * beatPhase).toFloat() * exp(-beatPhase * 16f) * 0.14f
            val sample = (murmur * swell * 0.55f + drum).coerceIn(-1f, 1f)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Rhythmic stadium crowd shout & chant ("OLÊ! OLÊ! OLÊ!" + cheering chorus + surdo drum). */
    private fun synthCrowdChant(): ShortArray {
        val dur = 1.65f
        val len = (sampleRate * dur).toInt()
        val out = ShortArray(len)
        val rng = Random(515)
        var lp1 = 0f
        var lp2 = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val masterEnv = (t / 0.08f).coerceAtMost(1f) * ((dur - t) / 0.22f).coerceIn(0f, 1f)

            // 3 energetic chant syllables at t = 0.05, 0.55, 1.05
            val beat = (t % 0.52f)
            val syllableEnv = (beat / 0.05f).coerceAtMost(1f) * exp(-((beat - 0.08f).coerceAtLeast(0f)) * 5.5f)

            // Multi-voice crowd shout chorus (slightly detuned warm vocal harmonics)
            val pitch = if (t < 1.04f) 246f else 293f // rising energetic stadium chant pitch
            val voices =
                sin(2.0 * PI * pitch * t).toFloat() * 0.24f +
                sin(2.0 * PI * (pitch * 1.015f) * t + 0.7).toFloat() * 0.20f +
                sin(2.0 * PI * (pitch * 2.0f) * t + 1.4).toFloat() * 0.22f +
                sin(2.0 * PI * (pitch * 2.98f) * t + 2.1).toFloat() * 0.14f +
                sin(2.0 * PI * (pitch * 1.5f) * t + 0.3).toFloat() * 0.12f

            // Wide cheering crowd noise envelope synced with the chant
            val noise = rng.nextFloat() * 2f - 1f
            lp1 += (noise - lp1) * 0.28f
            lp2 += (lp1 - lp2) * 0.07f
            val crowdNoise = (lp1 - lp2 * 0.65f) * 2.4f

            // Stadium bass surdo drum hit on each chant beat
            val drum = sin(2.0 * PI * (78f * exp(-beat * 12f) + 46f) * beat).toFloat() * exp(-beat * 14f) * 0.35f

            val sample = ((voices * 0.55f + crowdNoise * 0.78f) * (0.35f + 0.65f * syllableEnv) + drum) * masterEnv * 0.85f
            out[i] = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Excited crowd "UHHH!" gasp & shout when a strong shot flies toward goal. */
    private fun synthCrowdOoh(): ShortArray {
        val dur = 0.78f
        val len = (sampleRate * dur).toInt()
        val out = ShortArray(len)
        val rng = Random(919)
        var lp1 = 0f
        var lp2 = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = (t / 0.12f).coerceAtMost(1f) * exp(-((t - 0.18f).coerceAtLeast(0f)) * 3.8f)
            val noise = rng.nextFloat() * 2f - 1f
            lp1 += (noise - lp1) * 0.24f
            lp2 += (lp1 - lp2) * 0.08f
            val gasp = (lp1 - lp2 * 0.7f) * 2.6f
            val vocalPitch = 340f - t * 110f
            val vocal = (sin(2.0 * PI * vocalPitch * t).toFloat() * 0.45f +
                sin(2.0 * PI * (vocalPitch * 1.49f) * t).toFloat() * 0.25f) * 0.42f
            out[i] = (((gasp * 0.72f + vocal) * env * 0.85f).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Massive "GOOOOOL!" stadium crowd eruption + cheering voices + celebration horn. */
    private fun synthGoalEruption(): ShortArray {
        val dur = 1.85f
        val len = (sampleRate * dur).toInt()
        val out = ShortArray(len)
        val rng = Random(77)
        var lp1 = 0f
        var lp2 = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = (t / 0.14f).coerceAtMost(1f) * exp(-((t - 0.45f).coerceAtLeast(0f)) * 1.15f)
            val noise = rng.nextFloat() * 2f - 1f
            lp1 += (noise - lp1) * 0.26f
            lp2 += (lp1 - lp2) * 0.055f
            val roar = (lp1 - lp2 * 0.62f) * 2.7f

            // Multi-voice euphoric shout chorus
            val shout = (sin(2.0 * PI * 330.0 * t).toFloat() * 0.22f +
                sin(2.0 * PI * 392.0 * t + 0.5).toFloat() * 0.18f +
                sin(2.0 * PI * 523.0 * t + 1.2).toFloat() * 0.14f) * exp(-t * 1.5f)

            // Festive stadium horn accent
            val hornEnv = ((t - 0.12f).coerceAtLeast(0f) / 0.05f).coerceAtMost(1f) *
                exp(-((t - 0.30f).coerceAtLeast(0f)) * 4.5f)
            val horn = (sin(2.0 * PI * 466.0 * t).toFloat() * 0.55f +
                sin(2.0 * PI * 932.0 * t).toFloat() * 0.25f) * hornEnv * 0.28f

            val wave = 0.85f + 0.15f * sin(2.0 * PI * 6.5 * t).toFloat()
            val sample = ((roar * 0.72f + shout) * wave + horn) * env * 0.88f
            out[i] = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Crisp bright major chord chime for leveling up & upgrading player attributes. */
    private fun synthLevelUpChime(): ShortArray {
        val dur = 0.52f
        val len = (sampleRate * dur).toInt()
        val out = ShortArray(len)
        val notes = floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f)
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            var s = 0f
            for ((idx, freq) in notes.withIndex()) {
                val start = idx * 0.075f
                if (t >= start) {
                    val nt = t - start
                    s += sin(2.0 * PI * freq * nt).toFloat() * exp(-nt * 9.5f) * 0.32f
                }
            }
            out[i] = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    fun release() {
        stopCrowdAmbience()
        executor.shutdownNow()
    }
}
