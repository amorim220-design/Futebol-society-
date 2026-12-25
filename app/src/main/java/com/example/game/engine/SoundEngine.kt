package com.example.game.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.example.game.engine.SoundSynth.Clip
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * Game audio: one streaming track fed by [SoundMixer], so kicks, whistles and the crowd overlap
 * freely and start within a few milliseconds. Clips are synthesized in the background at startup.
 */
class SoundEngine {
    private val mixer = SoundMixer()
    private val clips = ConcurrentHashMap<Clip, FloatArray>()
    private val stateLock = ReentrantLock()
    private val stateChanged = stateLock.newCondition()
    @Volatile private var released = false
    @Volatile private var foreground = true
    @Volatile private var crowdOn = false
    @Volatile private var musicOn = false
    @Volatile private var lastOohAt = 0L

    @Volatile
    var enabled: Boolean = true
        set(value) {
            field = value
            mixer.master = if (value) 1f else 0f
            if (!value) mixer.stopVoices()
        }

    /** Player preference for the menu song. */
    @Volatile
    var musicEnabled: Boolean = true
        set(value) {
            field = value
            applyMusic()
        }

    init {
        thread(name = "SocietySynth", isDaemon = true, priority = Thread.MIN_PRIORITY + 1) {
            // Interface and kick sounds first: they are needed right away.
            val order = listOf(Clip.CLICK, Clip.KICK, Clip.SHOT, Clip.WHISTLE) + Clip.entries
            for (clip in order) if (!released) clips.getOrPut(clip) { SoundSynth.build(clip) }
            if (!released) mixer.music = SoundSynth.menuMusic()
            if (!released) mixer.ambience = SoundSynth.ambience()
        }
        thread(name = "SocietyAudio", isDaemon = true) { streamLoop() }
    }

    private fun streamLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SoundSynth.RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val track = try {
            val minBytes = AudioTrack.getMinBufferSize(
                SoundSynth.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT
            )
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(minBytes, FRAMES * 4 * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Exception) {
            return // no audio device: the game simply stays silent
        }
        val buffer = ShortArray(FRAMES * 2)
        try {
            track.play()
            while (!released) {
                if (!foreground) {
                    track.pause()
                    stateLock.withLock { while (!foreground && !released) stateChanged.await() }
                    if (released) break
                    track.play()
                }
                mixer.render(buffer)
                if (track.write(buffer, 0, buffer.size) < 0) break
            }
        } catch (_: Exception) {
            // The device was taken away; leaving the loop frees the track below.
        } finally {
            track.release()
        }
    }

    private fun play(clip: Clip, gain: Float, pan: Float = 0f, duck: Boolean = false) {
        if (!enabled || !foreground) return
        clips[clip]?.let { mixer.play(it, gain, pan, duck) }
    }

    fun playPass() = play(Clip.KICK, 0.70f)
    fun playShot() = play(Clip.SHOT, 0.85f)
    fun playPowerShot() = play(Clip.POWER_SHOT, 0.95f)
    fun playNetSwish() = play(Clip.NET, 0.85f)
    fun playWhistle() = play(Clip.WHISTLE, 0.60f)
    fun playFinalWhistle() = play(Clip.FINAL_WHISTLE, 0.65f)
    fun playPostClang() = play(Clip.POST, 0.85f)
    fun playGoalRoar() = play(Clip.GOAL, 0.95f, duck = true)
    fun playCrowdChant() = play(Clip.CHANT, 0.55f)
    fun playLevelUp() = play(Clip.LEVEL_UP, 0.70f)
    fun playSkill() = play(Clip.SKILL, 0.75f)
    fun playSlide() = play(Clip.SLIDE, 0.75f)
    fun playTackle() = play(Clip.TACKLE, 0.85f)
    fun playSave() = play(Clip.SAVE, 0.95f)
    fun playSpecialReady() = play(Clip.SPECIAL_READY, 0.65f)
    fun playSpecial() = play(Clip.SPECIAL, 1.0f)
    fun playClick() = play(Clip.CLICK, 0.80f)

    /** Rate-limited: a goalmouth scramble would otherwise stack a gasp per touch. */
    fun playCrowdOoh() {
        val now = System.nanoTime()
        if (now - lastOohAt < 900_000_000L) return
        lastOohAt = now
        play(Clip.OOH, 0.70f)
    }

    fun setCrowdAmbiencePlaying(playing: Boolean) {
        crowdOn = playing
        if (!playing) mixer.ambienceTarget = 0f
    }

    /** Crowd loudness follows how exciting the match is (0..1). */
    fun setCrowdLevel(excitement: Float) {
        if (crowdOn) mixer.ambienceTarget = 0.20f + excitement.coerceIn(0f, 1f) * 0.34f
    }

    fun setMusicPlaying(playing: Boolean) {
        musicOn = playing
        applyMusic()
    }

    private fun applyMusic() {
        mixer.musicTarget = if (musicOn && musicEnabled) 0.42f else 0f
    }

    fun setForeground(active: Boolean) {
        stateLock.withLock {
            foreground = active
            stateChanged.signalAll()
        }
    }

    fun release() {
        stateLock.withLock {
            released = true
            stateChanged.signalAll()
        }
    }

    private companion object { const val FRAMES = 512 }
}
