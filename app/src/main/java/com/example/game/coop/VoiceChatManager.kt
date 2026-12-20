package com.example.game.coop

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight, 100% free Push-to-Talk voice manager using 8kHz mono mu-law PCM compression.
 * 3 seconds of audio compresses to ~24KB raw (~32KB Base64), safely inside Firestore's 48KB clip limit.
 * Zero WebRTC/SFU servers or paid SDKs required.
 */
class VoiceChatManager {
  @Volatile var speakerMuted: Boolean = false
  private val recording = AtomicBoolean(false)
  private var recordStartMs = 0L

  val isRecording: Boolean
    get() = recording.get()

  @SuppressLint("MissingPermission")
  suspend fun recordClipAndEncode(maxDurationMs: Long = MAX_DURATION_MS): EncodedVoiceClip? =
    withContext(Dispatchers.IO) {
      if (!recording.compareAndSet(false, true)) return@withContext null
      var audioRecord: AudioRecord? = null
      try {
        val minBuf = AudioRecord.getMinBufferSize(
          SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = maxOf(minBuf, SAMPLE_RATE) // at least ~0.5s buffer
        audioRecord = AudioRecord(
          MediaRecorder.AudioSource.MIC,
          SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          bufferSize,
        )
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
          Log.w(TAG, "AudioRecord failed to initialize")
          return@withContext null
        }

        val out = ByteArrayOutputStream(24_000)
        val pcmChunk = ShortArray(640) // 80ms chunk
        recordStartMs = System.currentTimeMillis()
        audioRecord.startRecording()

        while (recording.get()) {
          val elapsed = System.currentTimeMillis() - recordStartMs
          if (elapsed >= maxDurationMs || out.size() >= MAX_RAW_BYTES) break
          val read = audioRecord.read(pcmChunk, 0, pcmChunk.size)
          if (read > 0) {
            for (i in 0 until read) {
              if (out.size() >= MAX_RAW_BYTES) break
              out.write(linearToMuLaw(pcmChunk[i]).toInt() and 0xFF)
            }
          }
        }

        val rawBytes = out.toByteArray()
        val durationMs = (System.currentTimeMillis() - recordStartMs).coerceIn(120L, MAX_DURATION_MS)
        if (rawBytes.size < 400) return@withContext null

        val b64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
        if (b64.length !in 16..47_500) return@withContext null
        EncodedVoiceClip(base64 = b64, durationMs = durationMs)
      } catch (e: Exception) {
        Log.w(TAG, "Voice capture error", e)
        null
      } finally {
        recording.set(false)
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
      }
    }

  fun stopRecording() {
    recording.set(false)
  }

  suspend fun playClipBase64(base64Audio: String) = withContext(Dispatchers.IO) {
    if (speakerMuted || base64Audio.isBlank()) return@withContext
    var track: AudioTrack? = null
    try {
      val ulaw = Base64.decode(base64Audio, Base64.NO_WRAP)
      if (ulaw.isEmpty()) return@withContext
      val pcm = ShortArray(ulaw.size)
      for (i in ulaw.indices) {
        pcm[i] = muLawToLinear(ulaw[i])
      }
      val byteSize = pcm.size * 2
      track = AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(maxOf(byteSize, AudioTrack.getMinBufferSize(
          SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )))
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()

      track.write(pcm, 0, pcm.size)
      track.play()
      val waitMs = ((pcm.size * 1000L) / SAMPLE_RATE) + 120L
      kotlinx.coroutines.delay(waitMs.coerceAtMost(4200L))
    } catch (e: Exception) {
      Log.w(TAG, "Voice playback error", e)
    } finally {
      runCatching { track?.stop() }
      runCatching { track?.release() }
    }
  }

  private fun linearToMuLaw(sample: Short): Byte {
    var pcm = sample.toInt()
    val sign = if (pcm < 0) {
      pcm = -pcm
      0x80
    } else 0
    if (pcm > CLIP) pcm = CLIP
    pcm += BIAS

    var exponent = 7
    var expMask = 0x4000
    while ((pcm and expMask) == 0 && exponent > 0) {
      exponent--
      expMask = expMask shr 1
    }
    val mantissa = (pcm shr (exponent + 3)) and 0x0F
    val mu = (sign or (exponent shl 4) or mantissa).inv()
    return (mu and 0xFF).toByte()
  }

  private fun muLawToLinear(muLawByte: Byte): Short {
    val mu = muLawByte.toInt().inv() and 0xFF
    val sign = mu and 0x80
    val exponent = (mu shr 4) and 0x07
    val mantissa = mu and 0x0F
    var sample = ((mantissa shl 3) + BIAS) shl exponent
    sample -= BIAS
    return (if (sign != 0) -sample else sample).toShort()
  }

  data class EncodedVoiceClip(val base64: String, val durationMs: Long)

  private companion object {
    const val TAG = "VoiceChat"
    const val SAMPLE_RATE = 8000
    const val MAX_DURATION_MS = 3000L
    const val MAX_RAW_BYTES = 26_000 // ~34.7KB base64, well below 48KB rule limit
    const val BIAS = 0x84
    const val CLIP = 32635
  }
}
