package com.fanix.connect.services

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder

/** Micro et haut-parleur : audio brut 16 kHz mono (appels et talkie-walkie). */
class AudioEngine(@Suppress("unused") private val ctx: Context) {

    companion object {
        const val RATE = 16000
    }

    @Volatile private var recording = false
    private var track: AudioTrack? = null
    private var trackForCall = false

    @SuppressLint("MissingPermission")
    fun startCapture(voiceComm: Boolean, onPcm: (ByteArray) -> Unit): Boolean {
        if (recording) return true
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val src = if (voiceComm) MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.MIC
        val r = try {
            AudioRecord(src, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 4096))
        } catch (e: Exception) {
            return false
        }
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            r.release()
            return false
        }
        try {
            r.startRecording()
        } catch (e: Exception) {
            r.release()
            return false
        }
        recording = true
        Thread {
            val buf = ByteArray(1280) // 40 ms
            while (recording) {
                val n = r.read(buf, 0, buf.size)
                if (n > 0) onPcm(buf.copyOf(n)) else if (n < 0) break
            }
            try { r.stop() } catch (_: Exception) {}
            r.release()
        }.start()
        return true
    }

    fun stopCapture() {
        recording = false
    }

    fun play(pcm: ByteArray, forCall: Boolean) {
        try {
            val t = ensureTrack(forCall)
            t.write(pcm, 0, pcm.size)
        } catch (_: Exception) {}
    }

    @Synchronized
    private fun ensureTrack(forCall: Boolean): AudioTrack {
        val cur = track
        if (cur != null && trackForCall == forCall) return cur
        cur?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val attrs = AudioAttributes.Builder()
            .setUsage(if (forCall) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val fmt = AudioFormat.Builder()
            .setSampleRate(RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val t = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(fmt)
            .setBufferSizeInBytes(maxOf(min * 2, 8192))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        t.play()
        track = t
        trackForCall = forCall
        return t
    }

    @Synchronized
    fun stopPlayback() {
        track?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        track = null
    }
}
