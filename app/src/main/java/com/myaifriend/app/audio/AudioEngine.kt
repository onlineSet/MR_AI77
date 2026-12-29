package com.myaifriend.app.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Full-duplex PCM audio engine:
 * - Captures 16 kHz mono 16-bit PCM with hardware echo cancellation and noise suppression.
 * - Plays back 24 kHz mono 16-bit PCM responses with instant flush on barge-in interruption.
 */
class AudioEngine(
    private val scope: CoroutineScope,
    private val onMicPcmBase64: (String) -> Unit,
    private val onInputLevel: (Float) -> Unit,
    private val onOutputLevel: (Float) -> Unit,
) {
    companion object {
        const val INPUT_SAMPLE_RATE = 16000
        const val OUTPUT_SAMPLE_RATE = 24000
    }

    @Volatile
    var isMuted: Boolean = false

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var captureJob: Job? = null

    @SuppressLint("MissingPermission")
    fun start() {
        stop()

        val minInBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val inBufSize = maxOf(minInBuf * 2, 4096)

        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            inBufSize,
        )

        if (AcousticEchoCanceler.isAvailable()) {
            aec = AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
        }
        if (NoiseSuppressor.isAvailable()) {
            ns = NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
        }

        val minOutBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val outBufSize = maxOf(minOutBuf * 2, 8192)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(OUTPUT_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(outBufSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioRecord = record
        audioTrack = track
        track.play()
        record.startRecording()

        captureJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(2048)
            while (isActive && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0) {
                    if (isMuted) {
                        onInputLevel(0f)
                        continue
                    }
                    onInputLevel(computeRms(buffer, read))
                    val encoded = Base64.encodeToString(buffer, 0, read, Base64.NO_WRAP)
                    onMicPcmBase64(encoded)
                }
            }
        }
    }

    fun playPcmBase64(base64Data: String) {
        val track = audioTrack ?: return
        val bytes = try {
            Base64.decode(base64Data, Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            return
        }
        if (bytes.isEmpty()) return
        onOutputLevel(computeRms(bytes, bytes.size))
        track.write(bytes, 0, bytes.size)
    }

    /** Immediately drops queued AI audio on user barge-in interruption. */
    fun flushPlayback() {
        val track = audioTrack ?: return
        try {
            track.pause()
            track.flush()
            track.play()
        } catch (_: IllegalStateException) {
            // ignore if tearing down
        }
        onOutputLevel(0f)
    }

    fun stop() {
        captureJob?.cancel()
        captureJob = null

        try {
            audioRecord?.stop()
        } catch (_: IllegalStateException) {
        }
        audioRecord?.release()
        audioRecord = null

        aec?.release()
        aec = null
        ns?.release()
        ns = null

        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
        } catch (_: IllegalStateException) {
        }
        audioTrack?.release()
        audioTrack = null

        onInputLevel(0f)
        onOutputLevel(0f)
    }

    private fun computeRms(pcm16le: ByteArray, length: Int): Float {
        val samples = length / 2
        if (samples <= 0) return 0f
        var sum = 0.0
        var i = 0
        while (i + 1 < length) {
            val lo = pcm16le[i].toInt() and 0xFF
            val hi = pcm16le[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val norm = sample / 32768.0
            sum += norm * norm
            i += 2
        }
        return (sqrt(sum / samples) * 3.0).toFloat().coerceIn(0f, 1f)
    }
}
