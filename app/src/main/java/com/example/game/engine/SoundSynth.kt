package com.example.game.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Every sound of the game, synthesized once at startup. Buffers are mono floats in [-1, 1]. */
object SoundSynth {
    const val RATE = 32000

    enum class Clip {
        KICK, SHOT, POWER_SHOT, NET, WHISTLE, FINAL_WHISTLE, POST, GOAL, OOH, CHANT,
        LEVEL_UP, SKILL, SLIDE, TACKLE, SAVE, SPECIAL_READY, SPECIAL, CLICK
    }

    fun build(clip: Clip): FloatArray = when (clip) {
        Clip.KICK -> kick(0.75f)
        Clip.SHOT -> kick(1f)
        Clip.POWER_SHOT -> powerShot()
        Clip.NET -> net()
        Clip.WHISTLE -> whistle(floatArrayOf(0.42f))
        Clip.FINAL_WHISTLE -> whistle(floatArrayOf(0.22f, 0.22f, 0.85f))
        Clip.POST -> post()
        Clip.GOAL -> goalRoar()
        Clip.OOH -> ooh()
        Clip.CHANT -> chant()
        Clip.LEVEL_UP -> levelUp()
        Clip.SKILL -> swoosh(0.26f, 900f, 3200f, 0.55f)
        Clip.SLIDE -> slide()
        Clip.TACKLE -> tackle()
        Clip.SAVE -> save()
        Clip.SPECIAL_READY -> ready()
        Clip.SPECIAL -> special()
        Clip.CLICK -> click()
    }

    private const val TAU = (2.0 * PI).toFloat()
    private fun samples(seconds: Float) = (RATE * seconds).toInt()
    private inline fun render(seconds: Float, f: (Float, Int) -> Float): FloatArray =
        FloatArray(samples(seconds)).also { for (i in it.indices) it[i] = f(i / RATE.toFloat(), i) }

    private fun attack(t: Float, a: Float) = min(1f, t / a)
    private fun noise(r: Random) = r.nextFloat() * 2f - 1f

    /** Two-pole band-pass used for formants, drum shells and filtered noise. */
    private class BandPass(freq: Float, q: Float) {
        private val w = TAU * freq / RATE
        private val alpha = sin(w) / (2f * q)
        private val a0 = 1f + alpha
        private val b0 = alpha / a0
        private val a1 = -2f * cos(w) / a0
        private val a2 = (1f - alpha) / a0
        private var x1 = 0f; private var x2 = 0f; private var y1 = 0f; private var y2 = 0f
        fun next(x: Float): Float {
            val y = b0 * (x - x2) - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            return y
        }
    }

    private class LowPass(freq: Float) {
        private val k = 1f - exp(-TAU * freq / RATE)
        private var y = 0f
        fun next(x: Float): Float { y += (x - y) * k; return y }
    }

    fun normalize(b: FloatArray, peak: Float): FloatArray {
        var m = 0f
        for (v in b) m = max(m, abs(v))
        if (m > 0f) for (i in b.indices) b[i] *= peak / m
        return b
    }

    /** Gentle saturation: raises loudness of noisy crowd material without harsh clipping. */
    private fun warm(b: FloatArray, drive: Float): FloatArray {
        for (i in b.indices) { val x = b[i] * drive; b[i] = x / sqrt(1f + x * x) }
        return b
    }

    /**
     * Choir of [voices] people singing one vowel. Each has its own pitch, timing and vibrato;
     * a shared set of formants shapes the sum, which is what makes it read as human.
     */
    private fun choir(
        seconds: Float, voices: Int, formants: FloatArray, seed: Int,
        pitch: (Float) -> Float, loud: (Float) -> Float, spread: Float = 0.16f
    ): FloatArray {
        val out = FloatArray(samples(seconds))
        val r = Random(seed)
        repeat(voices) {
            val octave = when (r.nextInt(10)) { in 0..5 -> 1f; in 6..8 -> 2f; else -> 1.5f }
            val detune = octave * 2f.pow((r.nextFloat() - 0.5f) * spread)
            val delay = r.nextFloat() * 0.09f
            val vib = 4.2f + r.nextFloat() * 2f
            val vibPhase = r.nextFloat() * TAU
            val gain = 0.5f + r.nextFloat() * 0.5f
            var phase = r.nextFloat()
            for (i in out.indices) {
                val t = i / RATE.toFloat() - delay
                if (t < 0f) continue
                val f = pitch(t) * detune * (1f + 0.012f * sin(TAU * vib * t + vibPhase))
                phase += f / RATE
                if (phase >= 1f) phase -= 1f
                out[i] += (phase * 2f - 1f) * gain * loud(t)
            }
        }
        val breath = Random(seed + 1)
        val bands = formants.mapIndexed { i, f -> BandPass(f, if (i == 0) 4.5f else 7f) }
        val gains = floatArrayOf(1f, 0.62f, 0.26f)
        for (i in out.indices) {
            val x = out[i] / voices + noise(breath) * 0.16f * loud(i / RATE.toFloat())
            var y = 0f
            for (k in bands.indices) y += bands[k].next(x) * gains[k]
            out[i] = y
        }
        return out
    }

    private val VOWEL_O = floatArrayOf(480f, 860f, 2500f)
    private val VOWEL_U = floatArrayOf(330f, 760f, 2300f)
    private val VOWEL_A = floatArrayOf(760f, 1250f, 2600f)
    private val VOWEL_E = floatArrayOf(520f, 1850f, 2550f)

    /** Applause: many short, randomly placed claps. */
    private fun applause(seconds: Float, perSecond: Int, seed: Int): FloatArray {
        val out = FloatArray(samples(seconds))
        val r = Random(seed)
        repeat((seconds * perSecond).toInt()) {
            val start = r.nextInt(out.size)
            val band = BandPass(900f + r.nextFloat() * 1500f, 1.6f)
            val g = 0.3f + r.nextFloat() * 0.7f
            for (k in 0 until min(700, out.size - start)) out[start + k] += band.next(noise(r)) * exp(-k / 130f) * g
        }
        return out
    }

    private fun kick(power: Float): FloatArray {
        val r = Random(42)
        val leather = BandPass(1500f, 1.1f)
        return normalize(render(0.16f) { t, _ ->
            val body = sin(TAU * (62f * t + 2.6f * power * (1f - exp(-t * 42f)))) * exp(-t * 30f)
            body + leather.next(noise(r)) * exp(-t * 130f) * 1.5f
        }, 0.62f + 0.25f * power)
    }

    private fun powerShot(): FloatArray {
        val r = Random(128)
        val leather = BandPass(1900f, 0.9f)
        val air = LowPass(1300f)
        return normalize(render(0.42f) { t, _ ->
            val body = sin(TAU * (46f * t + 4.6f * (1f - exp(-t * 34f)))) * exp(-t * 14f)
            val snap = leather.next(noise(r)) * exp(-t * 90f) * 2.4f
            body * 1.1f + snap + air.next(noise(r)) * attack(t, 0.03f) * exp(-t * 10f) * 0.7f
        }, 0.95f)
    }

    private fun net(): FloatArray {
        val r = Random(256)
        val band = BandPass(3300f, 0.8f)
        return normalize(render(0.34f) { t, _ ->
            band.next(noise(r)) * attack(t, 0.02f) * exp(-t * 11f) * (0.7f + 0.3f * sin(TAU * 27f * t))
        }, 0.6f)
    }

    /** Pea whistle: two close tones chopped by the rattling ball. */
    private fun whistle(blasts: FloatArray): FloatArray {
        val gap = 0.10f
        val out = FloatArray(samples(blasts.sum() + gap * blasts.size))
        val r = Random(9)
        val air = BandPass(3100f, 1.2f)
        var start = 0
        for (len in blasts) {
            val n = samples(len)
            for (i in 0 until n) {
                val t = i / RATE.toFloat()
                val env = attack(t, 0.012f) * min(1f, (len - t) / 0.045f)
                val pea = 0.62f + 0.38f * sin(TAU * 41f * t)
                val glide = 1f + 0.018f * sin(TAU * 41f * t)
                val tone = sin(TAU * 2850f * glide * t) * 0.6f + sin(TAU * 3120f * t) * 0.3f + air.next(noise(r)) * 0.5f
                out[start + i] = tone * env * pea
            }
            start += n + samples(gap)
        }
        return normalize(out, 0.5f)
    }

    private fun post(): FloatArray = normalize(render(0.7f) { t, _ ->
        sin(TAU * 412f * t) * exp(-t * 6f) * 0.6f + sin(TAU * 1127f * t) * exp(-t * 9f) * 0.5f +
            sin(TAU * 2211f * t) * exp(-t * 15f) * 0.35f + sin(TAU * 3650f * t) * exp(-t * 28f) * 0.25f
    }, 0.8f)

    private fun ooh(): FloatArray {
        val b = choir(1.25f, 34, VOWEL_U, 919, { t -> 205f - 62f * min(t, 1.1f) }, { t -> attack(t, 0.10f) * exp(-max(0f, t - 0.32f) * 3.0f) })
        return normalize(warm(normalize(b, 1f), 2.2f), 0.72f)
    }

    private fun goalRoar(): FloatArray {
        val sec = 4.2f
        val shout = choir(sec, 60, VOWEL_O, 77, { t -> 172f + 46f * attack(t, 0.35f) - 20f * max(0f, t - 1.6f) }, { t -> attack(t, 0.07f) * exp(-max(0f, t - 1.7f) * 1.05f) }, 0.34f)
        val yell = choir(sec, 26, VOWEL_A, 78, { t -> 262f + 30f * sin(t * 3.1f) }, { t -> attack(t, 0.4f) * exp(-max(0f, t - 1.4f) * 1.0f) }, 0.6f)
        normalize(shout, 1f); normalize(yell, 0.55f)
        val claps = normalize(applause(sec, 190, 79), 0.35f)
        val r = Random(80)
        val roar = BandPass(720f, 0.6f)
        val out = render(sec) { t, i ->
            val drum = sin(TAU * (58f * (t % 0.5f) + 1.4f * (1f - exp(-(t % 0.5f) * 30f)))) * exp(-(t % 0.5f) * 9f) * 0.34f
            val fade = min(1f, (sec - t) / 0.9f)
            (shout[i] + yell[i] + claps[i] * attack(t, 0.8f) + roar.next(noise(r)) * 0.55f * attack(t, 0.15f) * exp(-t * 0.45f) + drum * attack(t, 0.6f)) * fade
        }
        return normalize(warm(out, 1.35f), 0.95f)
    }

    /** Original call-and-clap chant: "VA-MOS SO-CIE-TY" over surdo hits. */
    private fun chant(): FloatArray {
        val beat = 0.30f
        val sec = beat * 11
        val out = FloatArray(samples(sec))
        val notes = listOf(
            Triple(0f, 196f, VOWEL_A), Triple(1f, 220f, VOWEL_O), Triple(2.5f, 247f, VOWEL_O),
            Triple(3.5f, 247f, VOWEL_E), Triple(4.5f, 196f, VOWEL_E)
        )
        for ((k, n) in notes.withIndex()) {
            val part = normalize(choir(0.42f, 30, n.third, 515 + k, { n.second }, { t -> attack(t, 0.03f) * min(1f, max(0f, 0.40f - t) / 0.10f) }), 0.8f)
            val at = samples(n.first * beat)
            for (i in part.indices) if (at + i < out.size) out[at + i] += part[i]
        }
        val r = Random(4)
        for (c in floatArrayOf(6f, 7f, 8f, 8.5f, 9f)) {
            val at = samples(c * beat)
            repeat(16) {
                val o = at + r.nextInt(700)
                val band = BandPass(1000f + r.nextFloat() * 1200f, 1.5f)
                for (k in 0 until 900) if (o + k < out.size) out[o + k] += band.next(noise(r)) * exp(-k / 170f) * 0.5f
            }
        }
        for (s in 0..10 step 2) {
            val at = samples(s * beat)
            for (k in 0 until samples(0.3f)) if (at + k < out.size) {
                val t = k / RATE.toFloat()
                out[at + k] += sin(TAU * (56f * t + 1.5f * (1f - exp(-t * 30f)))) * exp(-t * 11f) * 0.7f
            }
        }
        return normalize(warm(out, 1.2f), 0.8f)
    }

    /** Seamless murmur: the tail is cross-faded into the head. */
    fun ambience(): FloatArray {
        val sec = 7f
        val fade = samples(1f)
        val n = samples(sec)
        val r = Random(303)
        val low = BandPass(420f, 0.7f)
        val mid = BandPass(1100f, 0.8f)
        val raw = FloatArray(n + fade)
        val people = choir((n + fade) / RATE.toFloat(), 26, VOWEL_E, 44, { t -> 165f + 38f * sin(t * 1.7f) }, { t -> 0.7f + 0.3f * sin(t * 2.3f) }, 0.9f)
        normalize(people, 0.30f)
        val claps = normalize(applause((n + fade) / RATE.toFloat(), 14, 45), 0.12f)
        for (i in raw.indices) {
            val x = noise(r)
            raw[i] = low.next(x) * 1.1f + mid.next(x) * 0.6f
        }
        normalize(raw, 0.5f)
        for (i in raw.indices) raw[i] += people[i] + claps[i]
        val out = FloatArray(n)
        for (i in 0 until n) {
            out[i] = if (i < fade) {
                val k = i / fade.toFloat()
                raw[i] * sqrt(k) + raw[n + i] * sqrt(1f - k)
            } else raw[i]
        }
        return normalize(out, 0.7f)
    }

    private fun swoosh(sec: Float, f0: Float, f1: Float, peak: Float): FloatArray {
        val r = Random(61)
        var lp = 0f
        var lp2 = 0f
        return normalize(render(sec) { t, _ ->
            val x = t / sec
            val f = f0 + (f1 - f0) * sin(PI.toFloat() * x)
            val k = 1f - exp(-TAU * f / RATE)
            lp += (noise(r) - lp) * k
            lp2 += (lp - lp2) * k * 0.35f
            (lp - lp2) * sin(PI.toFloat() * x)
        }, peak)
    }

    private fun slide(): FloatArray {
        val r = Random(62)
        val band = BandPass(1700f, 0.7f)
        val grit = LowPass(60f)
        return normalize(render(0.5f) { t, _ ->
            band.next(noise(r)) * attack(t, 0.03f) * exp(-t * 5.5f) * (0.6f + abs(grit.next(noise(r))) * 6f)
        }, 0.6f)
    }

    private fun tackle(): FloatArray {
        val r = Random(63)
        val band = BandPass(1100f, 0.9f)
        return normalize(render(0.22f) { t, _ ->
            sin(TAU * (80f * t + 1.6f * (1f - exp(-t * 60f)))) * exp(-t * 26f) + band.next(noise(r)) * exp(-t * 55f) * 1.8f
        }, 0.85f)
    }

    private fun save(): FloatArray {
        val r = Random(64)
        val band = BandPass(750f, 0.9f)
        return normalize(render(0.24f) { t, _ ->
            sin(TAU * (105f * t + 1.2f * (1f - exp(-t * 70f)))) * exp(-t * 28f) + band.next(noise(r)) * exp(-t * 36f) * 2.0f
        }, 0.85f)
    }

    private fun bell(f: Float, t: Float, decay: Float) =
        if (t < 0f) 0f else (sin(TAU * f * t) + 0.35f * sin(TAU * f * 2.01f * t) + 0.12f * sin(TAU * f * 3.9f * t)) * exp(-t * decay) * attack(t, 0.003f)

    private fun levelUp(): FloatArray = normalize(render(1.1f) { t, _ ->
        bell(523.25f, t, 5f) + bell(659.25f, t - 0.08f, 5f) + bell(783.99f, t - 0.16f, 5f) + bell(1046.5f, t - 0.24f, 3.6f)
    }, 0.6f)

    private fun ready(): FloatArray = normalize(render(0.7f) { t, _ ->
        bell(880f, t, 8f) + bell(1318.5f, t - 0.10f, 6f)
    }, 0.5f)

    private fun special(): FloatArray {
        val r = Random(65)
        val band = BandPass(600f, 0.7f)
        return normalize(render(1.2f) { t, _ ->
            val boom = sin(TAU * (38f * t + 5.5f * (1f - exp(-t * 16f)))) * exp(-t * 4.2f)
            val fire = band.next(noise(r)) * attack(t, 0.05f) * exp(-t * 3.4f) * 2.4f
            boom * 1.2f + fire + sin(TAU * (240f * t + 260f * t * t)) * exp(-t * 6f) * 0.18f
        }, 0.95f)
    }

    private fun click(): FloatArray = normalize(render(0.07f) { t, _ ->
        sin(TAU * 1250f * t) * exp(-t * 85f) + sin(TAU * 640f * t) * exp(-t * 60f) * 0.6f
    }, 0.4f)

    // ------------------------------------------------------------------ menu music

    /** Original 8-bar samba groove: surdo, shaker, tamborim, agogo, bass and plucked chords. */
    fun menuMusic(): FloatArray {
        val bpm = 112f
        val step = 60f / bpm / 4f
        val bars = 8
        val total = samples(step * 16 * bars)
        val out = FloatArray(total)
        val r = Random(2024)

        fun mix(at: Float, clip: FloatArray, gain: Float) {
            val s = samples(at * step)
            for (i in clip.indices) out[(s + i) % total] += clip[i] * gain
        }

        val surdo = render(0.55f) { t, _ -> sin(TAU * (58f * t + 0.9f * (1f - exp(-t * 24f)))) * exp(-t * 6.5f) }
        val surdoMute = render(0.18f) { t, _ -> sin(TAU * (76f * t + 0.6f * (1f - exp(-t * 30f)))) * exp(-t * 22f) }
        val tamborim = BandPass(1450f, 3f).let { b -> normalize(render(0.09f) { t, _ -> b.next(noise(r)) * exp(-t * 60f) * 3f + sin(TAU * 720f * t) * exp(-t * 75f) }, 1f) }
        val shakerBand = BandPass(6200f, 0.9f)
        val shaker = normalize(render(0.07f) { t, _ -> shakerBand.next(noise(r)) * attack(t, 0.012f) * exp(-t * 42f) }, 1f)
        val agogoHigh = render(0.28f) { t, _ -> (sin(TAU * 1175f * t) + 0.5f * sin(TAU * 2790f * t)) * exp(-t * 16f) }
        val agogoLow = render(0.28f) { t, _ -> (sin(TAU * 880f * t) + 0.5f * sin(TAU * 2110f * t)) * exp(-t * 16f) }

        /** Karplus-Strong plucked string. */
        fun pluck(freq: Float, sec: Float, bright: Float): FloatArray {
            val period = (RATE / freq).toInt().coerceAtLeast(2)
            val line = FloatArray(period) { noise(r) }
            var last = 0f
            for (i in line.indices) { last += (line[i] - last) * bright; line[i] = last }
            return FloatArray(samples(sec)).also { b ->
                for (i in b.indices) {
                    val a = line[i % period]
                    val c = line[(i + 1) % period]
                    line[i % period] = (a + c) * 0.4975f
                    b[i] = a * min(1f, (b.size - i) / 900f)
                }
            }
        }

        fun bass(freq: Float) = render(0.36f) { t, _ -> (sin(TAU * freq * t) + 0.32f * sin(TAU * freq * 2f * t)) * attack(t, 0.006f) * exp(-t * 5.5f) }
        fun hz(midi: Int) = 440f * 2f.pow((midi - 69) / 12f)

        // Am7 - D7 - Gmaj7 - E7, two bars each half of the loop.
        val chords = listOf(intArrayOf(69, 72, 76, 79), intArrayOf(66, 72, 74, 78), intArrayOf(67, 71, 74, 78), intArrayOf(68, 71, 74, 76))
        val roots = intArrayOf(45, 50, 43, 40)
        val strum = intArrayOf(0, 3, 6, 8, 11, 14)
        val tamb = intArrayOf(0, 2, 4, 5, 7, 9, 11, 12, 14)
        val bell = listOf(0 to true, 3 to true, 6 to false, 8 to false, 10 to true, 13 to false)
        val melody = listOf(0 to 76, 3 to 79, 6 to 81, 10 to 79, 14 to 76)

        for (bar in 0 until bars) {
            val at = bar * 16f
            val c = bar % 4
            mix(at + 4, surdoMute, 0.55f); mix(at + 8, surdo, 0.90f); mix(at + 12, surdoMute, 0.5f); mix(at, surdoMute, 0.6f)
            if (bar % 4 == 3) { mix(at + 14, surdo, 0.5f); mix(at + 15, surdoMute, 0.5f) }
            for (s in 0 until 16) mix(at + s, shaker, if (s % 4 == 0) 0.13f else if (s % 2 == 0) 0.08f else 0.055f)
            for (s in tamb) mix(at + s, tamborim, 0.13f)
            if (bar >= 2) for ((s, high) in bell) mix(at + s, if (high) agogoHigh else agogoLow, 0.055f)
            for ((k, s) in intArrayOf(0, 6, 8, 14).withIndex()) mix(at + s, bass(hz(roots[c] + if (k % 2 == 1) 7 else 0)), 0.42f)
            for (s in strum) for ((k, note) in chords[c].withIndex()) mix(at + s + k * 0.045f, pluck(hz(note), 0.34f, 0.55f), 0.10f)
            if (bar >= 4) for ((s, note) in melody) {
                val shift = intArrayOf(0, -2, -2, -1)[c]
                mix(at + s, pluck(hz(note + shift + 0), 0.55f, 0.8f), 0.20f)
            }
        }
        return normalize(warm(out, 1.1f), 0.72f)
    }
}
