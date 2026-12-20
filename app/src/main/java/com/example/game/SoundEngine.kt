package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class SfxType(val minIntervalMs: Long) {
  SHOOT(55L),
  HIT(50L),
  DEATH(65L),
  HURT(180L),
  PICKUP(50L),
  LEVEL_UP(200L),
  SHOCKWAVE(200L),
  LIGHTNING(110L),
  STAGE_UP(400L),
  BOSS_SPAWN(500L),
  BOSS_DEFEAT(450L),
  VICTORY(500L),
}

/**
 * Zero-asset procedural PCM synthesizer for arcade SFX and a subtle dark ambient loop.
 */
class SoundEngine(initialEnabled: Boolean) {
  @Volatile var enabled: Boolean = initialEnabled
    private set

  private val sampleRate = 22050
  private val sfxExecutor = Executors.newSingleThreadExecutor()
  private val lastPlayedMs = LongArray(SfxType.entries.size)
  private val buffers = HashMap<SfxType, ShortArray>(SfxType.entries.size)

  private var musicTrack: AudioTrack? = null
  @Volatile private var musicShouldPlay = false
  @Volatile private var released = false
  private var pickupCombo = 0
  private var lastPickupTime = 0L

  init {
    sfxExecutor.execute {
      if (released) return@execute
      buffers[SfxType.SHOOT] = synthSweep(0.065, 760.0, 290.0, 0.20, waveNoise = 0.08)
      buffers[SfxType.HIT] = synthSweep(0.055, 220.0, 95.0, 0.22, waveNoise = 0.25)
      buffers[SfxType.DEATH] = synthSweep(0.14, 280.0, 65.0, 0.26, waveNoise = 0.45)
      buffers[SfxType.HURT] = synthSawBuzz(0.20, 155.0, 72.0, 0.32)
      buffers[SfxType.PICKUP] = synthPickupChime(0.095, 740.0, 1180.0, 0.18)
      buffers[SfxType.LEVEL_UP] = synthArpeggio(doubleArrayOf(523.25, 659.25, 783.99, 1046.5), 0.085, 0.25)
      buffers[SfxType.SHOCKWAVE] = synthSweep(0.28, 190.0, 48.0, 0.34, waveNoise = 0.30)
      buffers[SfxType.LIGHTNING] = synthSweep(0.13, 1850.0, 320.0, 0.22, waveNoise = 0.58)
      buffers[SfxType.STAGE_UP] = synthArpeggio(doubleArrayOf(392.0, 523.25, 659.25), 0.10, 0.24)
      buffers[SfxType.BOSS_SPAWN] = synthArpeggio(doubleArrayOf(110.0, 103.83, 82.41, 65.41), 0.20, 0.36)
      buffers[SfxType.BOSS_DEFEAT] = synthArpeggio(doubleArrayOf(220.0, 329.63, 440.0, 659.25, 880.0), 0.12, 0.32)
      buffers[SfxType.VICTORY] = synthArpeggio(doubleArrayOf(440.0, 554.37, 659.25, 880.0, 1108.73), 0.11, 0.30)
      initMusicTrack()
    }
  }

  private fun initMusicTrack() {
    if (released) return
    val pcm = synthAmbientLoop(durationSec = 6.4)
    val track =
      AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(pcm.size * 2)
        .build()
    track.write(pcm, 0, pcm.size)
    track.setLoopPoints(0, pcm.size, -1)
    track.setVolume(0.38f)
    musicTrack = track
    if (musicShouldPlay && enabled && !released) {
      runCatching { track.play() }
    }
  }

  fun setEnabled(value: Boolean) {
    enabled = value
    val track = musicTrack ?: return
    if (value && musicShouldPlay && !released) {
      runCatching { track.play() }
    } else {
      runCatching { track.pause() }
    }
  }

  fun startMusic() {
    musicShouldPlay = true
    if (enabled && !released) {
      musicTrack?.let { runCatching { it.play() } }
    }
  }

  fun pauseMusic() {
    musicShouldPlay = false
    musicTrack?.let { runCatching { it.pause() } }
  }

  fun play(type: SfxType) {
    if (!enabled || released) return
    val now = SystemClock.uptimeMillis()
    val idx = type.ordinal
    if (now - lastPlayedMs[idx] < type.minIntervalMs) return
    lastPlayedMs[idx] = now

    val pitchBoost =
      if (type == SfxType.PICKUP) {
        if (now - lastPickupTime < 550L) pickupCombo = (pickupCombo + 1).coerceAtMost(8)
        else pickupCombo = 0
        lastPickupTime = now
        1.0 + pickupCombo * 0.06
      } else {
        1.0
      }

    sfxExecutor.execute {
      if (!enabled || released) return@execute
      val data = buffers[type] ?: return@execute
      playPcmOneShot(data, (sampleRate * pitchBoost).toInt().coerceIn(8000, 44100))
    }
  }

  private fun playPcmOneShot(samples: ShortArray, playRate: Int) {
    runCatching {
      val track =
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_GAME)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(playRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setTransferMode(AudioTrack.MODE_STATIC)
          .setBufferSizeInBytes(samples.size * 2)
          .build()
      track.write(samples, 0, samples.size)
      track.play()
      val durationMs = ((samples.size.toLong() * 1000L) / playRate) + 35L
      Thread.sleep(durationMs)
      track.stop()
      track.release()
    }
  }

  fun release() {
    released = true
    musicShouldPlay = false
    runCatching {
      musicTrack?.stop()
      musicTrack?.release()
    }
    musicTrack = null
    sfxExecutor.shutdownNow()
  }

  private fun synthSweep(
    durationSec: Double,
    startHz: Double,
    endHz: Double,
    volume: Double,
    waveNoise: Double,
  ): ShortArray {
    val count = (sampleRate * durationSec).toInt()
    val out = ShortArray(count)
    val rng = Random(42)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / count
      val freq = startHz + (endHz - startHz) * t
      phase += 2.0 * PI * freq / sampleRate
      val env = (1.0 - t) * exp(-t * 2.2)
      val tone = sin(phase)
      val noise = (rng.nextDouble() * 2.0 - 1.0) * waveNoise
      val sample = ((tone * (1.0 - waveNoise) + noise) * env * volume).coerceIn(-1.0, 1.0)
      out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun synthSawBuzz(
    durationSec: Double,
    startHz: Double,
    endHz: Double,
    volume: Double,
  ): ShortArray {
    val count = (sampleRate * durationSec).toInt()
    val out = ShortArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / count
      val freq = startHz + (endHz - startHz) * t
      phase = (phase + freq / sampleRate) % 1.0
      val saw = phase * 2.0 - 1.0
      val env = (1.0 - t) * (0.4 + 0.6 * sin(t * PI))
      out[i] = ((saw * env * volume).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun synthPickupChime(
    durationSec: Double,
    hz1: Double,
    hz2: Double,
    volume: Double,
  ): ShortArray {
    val count = (sampleRate * durationSec).toInt()
    val out = ShortArray(count)
    var phase = 0.0
    for (i in 0 until count) {
      val t = i.toDouble() / count
      val freq = if (t < 0.45) hz1 else hz2
      phase += 2.0 * PI * freq / sampleRate
      val env = exp(-t * 3.8)
      val sample = sin(phase) * env * volume
      out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }

  private fun synthArpeggio(freqs: DoubleArray, noteDurationSec: Double, volume: Double): ShortArray {
    val noteSamples = (sampleRate * noteDurationSec).toInt()
    val total = noteSamples * freqs.size
    val out = ShortArray(total)
    for (n in freqs.indices) {
      val freq = freqs[n]
      var phase = 0.0
      val base = n * noteSamples
      for (i in 0 until noteSamples) {
        val t = i.toDouble() / noteSamples
        phase += 2.0 * PI * freq / sampleRate
        val env = (1.0 - t * 0.65) * exp(-t * 1.4)
        val tone = sin(phase) * 0.75 + sin(phase * 2.0) * 0.25
        out[base + i] = ((tone * env * volume).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
      }
    }
    return out
  }

  private fun synthAmbientLoop(durationSec: Double): ShortArray {
    val count = (sampleRate * durationSec).toInt()
    val out = ShortArray(count)
    val bassNotes = doubleArrayOf(73.42, 73.42, 58.27, 58.27, 98.00, 98.00, 55.00, 55.00)
    val arpNotes = doubleArrayOf(293.66, 349.23, 440.00, 349.23, 233.08, 293.66, 392.00, 329.63)
    val stepSamples = count / bassNotes.size
    var bassPhase = 0.0
    var arpPhase = 0.0
    for (i in 0 until count) {
      val step = (i / stepSamples).coerceAtMost(bassNotes.lastIndex)
      val localT = (i % stepSamples).toDouble() / stepSamples
      bassPhase += 2.0 * PI * bassNotes[step] / sampleRate
      arpPhase += 2.0 * PI * arpNotes[step] / sampleRate

      val bassEnv = 0.42 + 0.38 * exp(-localT * 4.5)
      val bass = (sin(bassPhase) * 0.8 + sin(bassPhase * 2.0) * 0.2) * bassEnv * 0.16

      val arpSubT = (localT * 2.0) % 1.0
      val arpEnv = exp(-arpSubT * 6.0)
      val arp = sin(arpPhase) * arpEnv * 0.08

      val edge = 600
      val fade =
        when {
          i < edge -> i.toDouble() / edge
          i > count - edge -> (count - i).toDouble() / edge
          else -> 1.0
        }

      val sample = ((bass + arp) * fade).coerceIn(-1.0, 1.0)
      out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
    }
    return out
  }
}
