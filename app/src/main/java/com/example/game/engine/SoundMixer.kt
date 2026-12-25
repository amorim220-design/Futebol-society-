package com.example.game.engine

import kotlin.math.sqrt

/**
 * Mixes any number of overlapping clips plus two loops (crowd and music) into stereo frames.
 * Pure Kotlin, so it can be tested without an audio device.
 */
class SoundMixer {
    private class Voice(val clip: FloatArray, val gain: Float, val pan: Float, val duck: Boolean) { var at = 0 }

    private val voices = ArrayList<Voice>()
    private val lock = Any()

    @Volatile var ambience: FloatArray? = null
    @Volatile var music: FloatArray? = null
    @Volatile var ambienceTarget = 0f
    @Volatile var musicTarget = 0f
    @Volatile var master = 1f

    private var ambienceGain = 0f
    private var musicGain = 0f
    private var masterGain = 1f
    private var duckGain = 1f
    private var ambienceAt = 0
    private var musicAt = 0

    fun play(clip: FloatArray, gain: Float, pan: Float = 0f, duck: Boolean = false) {
        synchronized(lock) {
            if (voices.size >= MAX_VOICES) voices.removeAt(0)
            voices.add(Voice(clip, gain, pan.coerceIn(-0.8f, 0.8f), duck))
        }
    }

    fun stopVoices() = synchronized(lock) { voices.clear() }

    /** Fills [out] with interleaved stereo samples. */
    fun render(out: ShortArray) {
        val frames = out.size / 2
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        var ducking = false
        synchronized(lock) {
            val it = voices.iterator()
            while (it.hasNext()) {
                val v = it.next()
                val gl = v.gain * sqrt(0.5f * (1f - v.pan)) * 1.414f
                val gr = v.gain * sqrt(0.5f * (1f + v.pan)) * 1.414f
                val n = minOf(frames, v.clip.size - v.at)
                for (i in 0 until n) {
                    val s = v.clip[v.at + i]
                    left[i] += s * gl
                    right[i] += s * gr
                }
                if (v.duck) ducking = true
                v.at += n
                if (v.at >= v.clip.size) it.remove()
            }
        }
        val crowd = ambience
        val song = music
        for (i in 0 until frames) {
            ambienceGain += (ambienceTarget - ambienceGain) * 0.00006f
            musicGain += (musicTarget - musicGain) * 0.00008f
            masterGain += (master - masterGain) * 0.002f
            duckGain += ((if (ducking) 0.45f else 1f) - duckGain) * 0.0003f
            var l = left[i]
            var r = right[i]
            if (crowd != null && ambienceGain > 0.0005f) {
                // The right ear reads another part of the loop, which widens the stands.
                l += crowd[ambienceAt] * ambienceGain * duckGain
                r += crowd[(ambienceAt + crowd.size / 3) % crowd.size] * ambienceGain * duckGain
                ambienceAt = (ambienceAt + 1) % crowd.size
            }
            if (song != null && musicGain > 0.0005f) {
                val s = song[musicAt] * musicGain
                l += s
                r += s
                musicAt = (musicAt + 1) % song.size
            }
            out[i * 2] = limit(l * masterGain)
            out[i * 2 + 1] = limit(r * masterGain)
        }
    }

    private fun limit(x: Float): Short {
        val a = kotlin.math.abs(x)
        val y = if (a <= 0.7f) x else kotlin.math.sign(x) * (0.7f + 0.3f * (1f - kotlin.math.exp(-(a - 0.7f) / 0.3f)))
        return (y * 32000f).toInt().toShort()
    }

    private companion object { const val MAX_VOICES = 20 }
}
