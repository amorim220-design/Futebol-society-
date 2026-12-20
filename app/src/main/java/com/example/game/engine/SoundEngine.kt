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
 * Lightweight zero-asset procedural sound synthesizer for soccer match effects:
 * kick thump, power shot boom, referee whistle, goalpost clang, and stadium crowd goal roar.
 */
class SoundEngine {
    @Volatile
    var enabled: Boolean = true

    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050

    private val kickPcm: ShortArray by lazy { synthKick(power = 0.7f) }
    private val shotPcm: ShortArray by lazy { synthKick(power = 1.0f) }
    private val whistlePcm: ShortArray by lazy { synthWhistle() }
    private val postPcm: ShortArray by lazy { synthPostClang() }
    private val goalRoarPcm: ShortArray by lazy { synthCrowdRoar() }

    fun playPass() = playAsync(kickPcm, 0.75f)
    fun playShot() = playAsync(shotPcm, 0.95f)
    fun playWhistle() = playAsync(whistlePcm, 0.65f)
    fun playPostClang() = playAsync(postPcm, 0.85f)
    fun playGoalRoar() = playAsync(goalRoarPcm, 0.90f)

    private fun playAsync(pcm: ShortArray, volume: Float) {
        if (!enabled) return
        executor.execute {
            try {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val byteLen = pcm.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(byteLen)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.setVolume(volume)
                track.play()
                val durationMs = (pcm.size * 1000L) / sampleRate + 60L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Gracefully ignore audio errors on headless or muted virtual environments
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
            val sample = (body * 0.85f + slap) * env * power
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
            val sample = tone * peaMod * attack * release * 0.55f
            out[i] = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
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

    private fun synthCrowdRoar(): ShortArray {
        val len = (sampleRate * 1.15f).toInt()
        val out = ShortArray(len)
        val rng = Random(77)
        var lp1 = 0f
        var lp2 = 0f
        for (i in 0 until len) {
            val t = i.toFloat() / sampleRate
            val env = (t / 0.16f).coerceAtMost(1f) * exp(-((t - 0.25f).coerceAtLeast(0f)) * 1.6f)
            val noise = rng.nextFloat() * 2f - 1f
            // Simple band-pass crowd murmur filter
            lp1 += (noise - lp1) * 0.22f
            lp2 += (lp1 - lp2) * 0.06f
            val band = (lp1 - lp2 * 0.65f) * 2.4f
            val cheerMod = 0.85f + 0.15f * sin(2.0 * PI * 7.5 * t).toFloat()
            val sample = band * env * cheerMod * 0.75f
            out[i] = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    fun release() {
        executor.shutdownNow()
    }
}
