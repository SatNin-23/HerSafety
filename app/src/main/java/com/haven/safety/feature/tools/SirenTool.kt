package com.haven.safety.feature.tools

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin

class SirenTool {

    private var audioTrack: AudioTrack? = null
    private var sirenJob: Job? = null
    private var isPlaying = false

    fun toggleSiren(scope: CoroutineScope, onStateChanged: (Boolean) -> Unit) {
        if (isPlaying) {
            stopSiren()
            onStateChanged(false)
        } else {
            startSiren(scope)
            onStateChanged(true)
        }
    }

    fun startSiren(scope: CoroutineScope) {
        if (isPlaying) return
        isPlaying = true

        val sampleRate = 44100
        val bufferSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack?.play()

        sirenJob = scope.launch(Dispatchers.Default) {
            val samples = ShortArray(bufferSize)
            var currentFreq = 700.0
            var freqDelta = 20.0
            var phase = 0.0

            while (isActive && isPlaying) {
                for (i in samples.indices) {
                    val angle = 2.0 * Math.PI * phase
                    samples[i] = (sin(angle) * Short.MAX_VALUE).toInt().toShort()
                    phase += currentFreq / sampleRate
                    if (phase > 1.0) phase -= 1.0
                }

                currentFreq += freqDelta
                if (currentFreq > 1500.0 || currentFreq < 700.0) {
                    freqDelta = -freqDelta
                }

                audioTrack?.write(samples, 0, samples.size)
            }
        }
    }

    fun stopSiren() {
        isPlaying = false
        sirenJob?.cancel()
        sirenJob = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        audioTrack = null
    }
}
