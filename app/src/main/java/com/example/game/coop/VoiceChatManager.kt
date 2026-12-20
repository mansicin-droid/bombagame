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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Lightweight, 100% free always-on (open-mic) voice chat manager with Voice Activity Detection (VAD).
 * - Streams ~750ms 8kHz mono mu-law PCM chunks automatically whenever the player speaks.
 * - Silence is automatically gated (zero bandwidth & zero lag when quiet).
 * - Users can mute/unmute mic or speaker anytime with a single tap.
 */
class VoiceChatManager {
  @Volatile var speakerMuted: Boolean = false
  private val micActive = AtomicBoolean(false)

  val isMicRunning: Boolean
    get() = micActive.get()

  /**
   * Keeps AudioRecord continuously open while active and invokes [onVoiceChunk] for every
   * ~750ms speech chunk detected by RMS voice activity detection.
   */
  @SuppressLint("MissingPermission")
  suspend fun runOpenMicLoop(
    onSpeakingChanged: (Boolean) -> Unit,
    onVoiceChunk: suspend (EncodedVoiceClip) -> Unit,
  ) = withContext(Dispatchers.IO) {
    if (!micActive.compareAndSet(false, true)) return@withContext
    var audioRecord: AudioRecord? = null
    try {
      val minBuf = AudioRecord.getMinBufferSize(
        SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
      val bufferSize = maxOf(minBuf, SAMPLE_RATE) // ~0.5s native ring buffer
      audioRecord = AudioRecord(
        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        bufferSize,
      )
      if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
        // Fallback to standard MIC if VOICE_COMMUNICATION is unsupported on some devices/emulators
        runCatching { audioRecord.release() }
        audioRecord = AudioRecord(
          MediaRecorder.AudioSource.MIC,
          SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          bufferSize,
        )
      }
      if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
        Log.w(TAG, "AudioRecord failed to initialize")
        return@withContext
      }

      val out = ByteArrayOutputStream(CHUNK_BYTES + 256)
      val pcmFrame = ShortArray(FRAME_SAMPLES) // 80ms frame
      var chunkStartMs = 0L
      var speechDetectedInChunk = false
      var hangFramesLeft = 0
      var wasSpeaking = false

      audioRecord.startRecording()

      while (micActive.get() && currentCoroutineContext().isActive) {
        val read = audioRecord.read(pcmFrame, 0, pcmFrame.size)
        if (read <= 0) {
          delay(15L)
          continue
        }

        // Compute RMS energy for lightweight Voice Activity Detection (VAD)
        var sumSq = 0.0
        for (i in 0 until read) {
          val v = pcmFrame[i].toDouble()
          sumSq += v * v
        }
        val rms = sqrt(sumSq / read.toDouble())
        val isLoud = rms >= VAD_RMS_THRESHOLD

        if (isLoud) {
          hangFramesLeft = VAD_HANG_FRAMES
          speechDetectedInChunk = true
        } else if (hangFramesLeft > 0) {
          hangFramesLeft--
          speechDetectedInChunk = true
        }

        val currentlySpeaking = isLoud || hangFramesLeft > 0
        if (currentlySpeaking != wasSpeaking) {
          wasSpeaking = currentlySpeaking
          onSpeakingChanged(currentlySpeaking)
        }

        if (currentlySpeaking) {
          if (out.size() == 0) chunkStartMs = System.currentTimeMillis()
          for (i in 0 until read) {
            out.write(linearToMuLaw(pcmFrame[i]).toInt() and 0xFF)
          }
        }

        val shouldFlush =
          out.size() >= CHUNK_BYTES || (out.size() >= MIN_FLUSH_BYTES && !currentlySpeaking && speechDetectedInChunk)
        if (shouldFlush) {
          val raw = out.toByteArray()
          val dur = (System.currentTimeMillis() - chunkStartMs).coerceIn(120L, MAX_DURATION_MS)
          out.reset()
          speechDetectedInChunk = false
          val b64 = Base64.encodeToString(raw, Base64.NO_WRAP)
          if (b64.length in 16..47_500) {
            onVoiceChunk(EncodedVoiceClip(base64 = b64, durationMs = dur))
          }
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "Open-mic capture error", e)
    } finally {
      micActive.set(false)
      onSpeakingChanged(false)
      runCatching { audioRecord?.stop() }
      runCatching { audioRecord?.release() }
    }
  }

  fun stopOpenMic() {
    micActive.set(false)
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
        .setBufferSizeInBytes(
          maxOf(
            byteSize,
            AudioTrack.getMinBufferSize(
              SAMPLE_RATE,
              AudioFormat.CHANNEL_OUT_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
            ),
          )
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()

      track.write(pcm, 0, pcm.size)
      track.play()
      val waitMs = ((pcm.size * 1000L) / SAMPLE_RATE) + 40L
      delay(waitMs.coerceAtMost(4000L))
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
    const val FRAME_SAMPLES = 640 // 80ms frame
    const val CHUNK_BYTES = 6_400 // ~0.8s mu-law chunk (~8.5KB Base64, instant delivery)
    const val MIN_FLUSH_BYTES = 1_600 // ~0.2s minimum trailing speech chunk
    const val MAX_DURATION_MS = 3500L
    const val VAD_RMS_THRESHOLD = 420.0
    const val VAD_HANG_FRAMES = 5 // Keep recording ~400ms after speech pause
    const val BIAS = 0x84
    const val CLIP = 32635
  }
}
