package com.fanix.connect.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator

/** Sons de connexion, sonnerie d'appel et alarme d'alerte famille (aucun fichier audio : sons du système). */
object Sounds {
    private var ring: Ringtone? = null
    private var alarm: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())

    private fun beep(tone: Int) {
        try {
            val t = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
            t.startTone(tone, 180)
            main.postDelayed({ try { t.release() } catch (_: Exception) {} }, 500)
        } catch (_: Exception) {}
    }

    fun connected() = beep(ToneGenerator.TONE_PROP_ACK)
    fun disconnected() = beep(ToneGenerator.TONE_PROP_NACK)
    fun message() = beep(ToneGenerator.TONE_PROP_BEEP2)

    @Suppress("DEPRECATION")
    private fun vibrate(ctx: Context, pattern: LongArray, repeat: Int) {
        try {
            val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            v.vibrate(VibrationEffect.createWaveform(pattern, repeat))
        } catch (_: Exception) {}
    }

    @Suppress("DEPRECATION")
    fun stopVibration(ctx: Context) {
        try { (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel() } catch (_: Exception) {}
    }

    @Synchronized
    fun startRing(ctx: Context) {
        stopRing(ctx)
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ring = RingtoneManager.getRingtone(ctx.applicationContext, uri)
            ring?.play()
        } catch (_: Exception) {}
        vibrate(ctx, longArrayOf(0, 700, 500), 0)
    }

    @Synchronized
    fun stopRing(ctx: Context) {
        try { ring?.stop() } catch (_: Exception) {}
        ring = null
        stopVibration(ctx)
    }

    @Synchronized
    fun startAlarm(ctx: Context) {
        stopAlarm(ctx)
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(ctx.applicationContext, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            alarm = mp
        } catch (_: Exception) {}
        vibrate(ctx, longArrayOf(0, 900, 400), 0)
    }

    @Synchronized
    fun stopAlarm(ctx: Context) {
        try { alarm?.stop() } catch (_: Exception) {}
        try { alarm?.release() } catch (_: Exception) {}
        alarm = null
        stopVibration(ctx)
    }
}
