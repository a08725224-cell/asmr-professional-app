package com.example.video

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.AmbientProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates warm, organic ASMR ambient audio PCM buffers for both live preview
 * and MP4 video export encoding.
 */
object AmbientAudioEngine {

    const val SAMPLE_RATE = 44100

    class Synthesizer(profile: AmbientProfile, seed: Int = 42) {
        private val rng = Random(seed)
        private val activeProfile = profile
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var lpState = 0.0
        private var lpState2 = 0.0
        private var bubblePhase = 0.0
        private var bubbleFreq = 260.0
        private var bubbleAmp = 0.0
        private var crackleAmp = 0.0
        private var chimePhase = 0.0
        private var chimePhase2 = 0.0
        private var chimeAmp = 0.0
        private var chimeFreq = 523.25
        private var sampleCursor = 0L

        fun fillBuffer(target: ShortArray, fadeInSamples: Long, totalSamples: Long) {
            for (i in target.indices) {
                val white = rng.nextDouble() * 2.0 - 1.0
                // Soft pink noise filter
                b0 = 0.997 * b0 + white * 0.029
                b1 = 0.985 * b1 + white * 0.032
                b2 = 0.950 * b2 + white * 0.048
                val pink = (b0 + b1 + b2 + white * 0.015) * 0.55

                var sample = when (activeProfile) {
                    AmbientProfile.SIMMERING -> generateSimmering(pink, white)
                    AmbientProfile.SOFT_RAIN -> generateSoftRain(pink, white)
                    AmbientProfile.WARM_HEARTH -> generateHearth(pink, white)
                    AmbientProfile.MORNING_BREEZE -> generateMorningBreeze(pink)
                }

                // Smooth fade-in and fade-out
                val pos = sampleCursor
                val fadeOutStart = (totalSamples - fadeInSamples).coerceAtLeast(0L)
                val envelope = when {
                    totalSamples <= 0L -> 1.0
                    pos < fadeInSamples -> pos.toDouble() / fadeInSamples.coerceAtLeast(1L)
                    pos > fadeOutStart -> ((totalSamples - pos).toDouble() / fadeInSamples.coerceAtLeast(1L)).coerceIn(0.0, 1.0)
                    else -> 1.0
                }
                sample = (sample * envelope).coerceIn(-0.92, 0.92)
                target[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                sampleCursor++
            }
        }

        private fun generateSimmering(pink: Double, white: Double): Double {
            lpState = lpState * 0.92 + pink * 0.08
            lpState2 = lpState2 * 0.97 + lpState * 0.03
            val warmBed = lpState * 0.38 + lpState2 * 0.25

            // Occasional gentle simmering soup bubble pop
            if (bubbleAmp < 0.002 && rng.nextInt(14000) == 0) {
                bubbleAmp = 0.09 + rng.nextDouble() * 0.08
                bubbleFreq = 220.0 + rng.nextDouble() * 240.0
                bubblePhase = 0.0
            }
            var bubble = 0.0
            if (bubbleAmp > 0.001) {
                bubble = sin(bubblePhase) * bubbleAmp
                bubbleFreq *= 1.00055 // subtle upward pitch bend of a bubble
                bubblePhase += 2.0 * PI * bubbleFreq / SAMPLE_RATE
                bubbleAmp *= 0.9968
            }

            // Soft steam hiss breath
            val slowBreath = 0.65 + 0.35 * sin(2.0 * PI * sampleCursor / (SAMPLE_RATE * 6.5))
            val steam = (white - lpState) * 0.012 * slowBreath
            return warmBed + bubble + steam
        }

        private fun generateSoftRain(pink: Double, white: Double): Double {
            lpState = lpState * 0.78 + pink * 0.22
            val swell = 0.8 + 0.2 * sin(2.0 * PI * sampleCursor / (SAMPLE_RATE * 9.0))
            val rainBed = (lpState * 0.55 + white * 0.06) * swell

            // Occasional soft droplet tap on glass
            if (bubbleAmp < 0.001 && rng.nextInt(19000) == 0) {
                bubbleAmp = 0.05 + rng.nextDouble() * 0.05
                bubbleFreq = 900.0 + rng.nextDouble() * 1400.0
                bubblePhase = 0.0
            }
            var drop = 0.0
            if (bubbleAmp > 0.001) {
                drop = sin(bubblePhase) * bubbleAmp
                bubblePhase += 2.0 * PI * bubbleFreq / SAMPLE_RATE
                bubbleAmp *= 0.992
            }
            return rainBed + drop
        }

        private fun generateHearth(pink: Double, white: Double): Double {
            lpState = lpState * 0.94 + pink * 0.06
            val rumble = lpState * 0.52

            // Warm wood crackle impulse
            if (crackleAmp < 0.001 && rng.nextInt(26000) == 0) {
                crackleAmp = 0.14 + rng.nextDouble() * 0.18
            }
            var crackle = 0.0
            if (crackleAmp > 0.001) {
                crackle = white * crackleAmp * exp(-0.1)
                crackleAmp *= if (rng.nextInt(4) == 0) 0.72 else 0.91
            }
            return rumble + crackle
        }

        private fun generateMorningBreeze(pink: Double): Double {
            val breezeSwell = 0.45 + 0.55 * (0.5 + 0.5 * sin(2.0 * PI * sampleCursor / (SAMPLE_RATE * 8.0)))
            lpState = lpState * 0.89 + pink * 0.11
            val wind = lpState * 0.36 * breezeSwell

            // Occasional pentatonic soft wind chime
            if (chimeAmp < 0.0005 && rng.nextInt(95000) == 0) {
                val notes = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5)
                chimeFreq = notes[rng.nextInt(notes.size)]
                chimeAmp = 0.055
                chimePhase = 0.0
                chimePhase2 = 0.0
            }
            var chime = 0.0
            if (chimeAmp > 0.0004) {
                chime = (sin(chimePhase) * 0.75 + sin(chimePhase2) * 0.25) * chimeAmp
                chimePhase += 2.0 * PI * chimeFreq / SAMPLE_RATE
                chimePhase2 += 2.0 * PI * (chimeFreq * 2.0) / SAMPLE_RATE
                chimeAmp *= 0.999935
            }
            return wind + chime
        }
    }
}

/**
 * Lightweight live audio preview player for testing ambient ASMR sounds in the Studio.
 */
class AmbientPreviewPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null
    private var activeProfile: AmbientProfile? = null

    fun isPlaying(profile: AmbientProfile): Boolean =
        playJob?.isActive == true && activeProfile == profile

    fun toggle(profile: AmbientProfile, onStateChanged: (AmbientProfile?) -> Unit) {
        if (isPlaying(profile)) {
            stop()
            onStateChanged(null)
            return
        }
        stop()
        activeProfile = profile
        onStateChanged(profile)
        playJob = scope.launch {
            val minBuf = AudioTrack.getMinBufferSize(
                AmbientAudioEngine.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(AmbientAudioEngine.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            if (track == null) {
                activeProfile = null
                onStateChanged(null)
                return@launch
            }

            try {
                val synth = AmbientAudioEngine.Synthesizer(profile)
                val chunk = ShortArray(2048)
                track.play()
                while (isActive) {
                    synth.fillBuffer(
                        target = chunk,
                        fadeInSamples = AmbientAudioEngine.SAMPLE_RATE.toLong() / 2,
                        totalSamples = 0L // continuous loop
                    )
                    track.write(chunk, 0, chunk.size)
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        activeProfile = null
    }
}
