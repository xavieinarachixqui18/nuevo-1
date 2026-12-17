package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Sintetiza y reproduce un relincho realista de caballo sin requerir archivos externos.
 */
class HorseNeighPlayer {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "horse-neigh-audio").apply { isDaemon = true }
    }

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var isReleased: Boolean = false

    private val samples: ShortArray by lazy { synthesizeNeighSamples() }

    fun play() {
        if (isReleased) return
        val pcm = samples
        executor.execute {
            if (isReleased) return@execute
            stopActiveTrack()
            runCatching {
                val minBufBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(pcm.size * 2)
                val bufferBytes = maxOf(minBufBytes, pcm.size * 2)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                activeTrack = track
                track.write(pcm, 0, pcm.size)
                track.setVolume(0.85f)
                track.play()
            }
        }
    }

    fun release() {
        isReleased = true
        stopActiveTrack()
        runCatching { executor.shutdownNow() }
    }

    private fun stopActiveTrack() {
        val current = activeTrack
        activeTrack = null
        if (current != null) {
            runCatching { current.pause() }
            runCatching { current.flush() }
            runCatching { current.stop() }
            runCatching { current.release() }
        }
    }

    companion object {
        const val SAMPLE_RATE = 22050
        private const val DURATION_SEC = 1.18

        fun synthesizeNeighSamples(): ShortArray {
            val totalSamples = (SAMPLE_RATE * DURATION_SEC).toInt()
            val out = ShortArray(totalSamples)

            var phase = 0.0
            var flutterPhase = 0.0
            var noiseState = 0x13579BDF

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / SAMPLE_RATE

                // Ruido determinista suave para textura aérea nasal/resoplido
                noiseState = noiseState * 1664525 + 1013904223
                val whiteNoise = ((noiseState ushr 16) and 0xFFFF) / 32768.0 - 1.0

                val sampleVal = if (t < 0.90) {
                    // Tramo 1 (0.00..0.16s): subida aguda de relincho ("iiii-")
                    // Tramo 2 (0.16..0.90s): vibrato rápido y descenso expresivo ("-hiii-hiii-hiii")
                    val baseFreq = if (t < 0.16) {
                        val p = t / 0.16
                        440.0 + 480.0 * sin(p * PI * 0.5)
                    } else {
                        val p = (t - 0.16) / 0.74
                        920.0 - 540.0 * (p * p * 0.75 + p * 0.25)
                    }

                    val vibratoRate = if (t < 0.16) 18.0 else 15.5
                    val vibratoDepth = if (t < 0.16) 35.0 else 72.0
                    val instFreq = baseFreq + vibratoDepth * sin(2.0 * PI * vibratoRate * t)
                    phase += 2.0 * PI * instFreq / SAMPLE_RATE

                    // Formantes nasales brillantes característicos del caballo
                    val h1 = sin(phase)
                    val h2 = 0.62 * sin(2.0 * phase + 0.3)
                    val h3 = 0.38 * sin(3.0 * phase + 0.7)
                    val h4 = 0.20 * sin(4.0 * phase)
                    val harmonic = (h1 + h2 + h3 + h4) / 2.1

                    val tremolo = if (t < 0.16) {
                        0.85 + 0.15 * sin(2.0 * PI * 18.0 * t)
                    } else {
                        0.56 + 0.44 * sin(2.0 * PI * 15.5 * t)
                    }

                    val attack = (t / 0.025).coerceIn(0.0, 1.0)
                    val tailFade = if (t > 0.76) ((0.90 - t) / 0.14).coerceIn(0.0, 1.0) else 1.0
                    val breath = 0.14 * whiteNoise * (1.0 - (t / 0.90) * 0.4)
                    (harmonic * tremolo + breath) * attack * tailFade
                } else {
                    // Tramo 3 (0.90..1.18s): resoplido final vibrando los labios ("brrrr")
                    val p = ((t - 0.90) / 0.28).coerceIn(0.0, 1.0)
                    val flutterFreq = 25.0 - 5.0 * p
                    flutterPhase += 2.0 * PI * flutterFreq / SAMPLE_RATE
                    val carrierFreq = 185.0 - 55.0 * p
                    phase += 2.0 * PI * carrierFreq / SAMPLE_RATE

                    val flutterEnv = 0.5 + 0.5 * sin(flutterPhase)
                    val snort = (0.55 * sin(phase) + 0.30 * sin(2.0 * phase) + 0.35 * whiteNoise)
                    val fade = exp(-3.4 * p) * ((1.0 - p) / 0.25).coerceIn(0.0, 1.0)
                    snort * flutterEnv * fade * 0.75
                }

                val clamped = (sampleVal * 25500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[i] = clamped.toShort()
            }
            return out
        }
    }
}
