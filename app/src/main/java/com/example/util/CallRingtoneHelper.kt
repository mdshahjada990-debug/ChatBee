package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object CallRingtoneHelper {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var toneGenerator: ToneGenerator? = null
    private var activeIncomingCallId: String? = null
    private var activeOutgoingCallId: String? = null

    @Synchronized
    fun startIncomingRingtone(context: Context, callId: String = "") {
        val appCtx = context.applicationContext
        if (callId.isNotBlank() && activeIncomingCallId == callId && ringtone?.isPlaying == true) {
            return
        }
        stopAll()
        activeIncomingCallId = callId.ifBlank { "incoming" }
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(appCtx, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        }
        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 500, 600, 800)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        }
    }

    @Synchronized
    fun startOutgoingRingbackTone(callId: String = "") {
        if (callId.isNotBlank() && activeOutgoingCallId == callId && toneGenerator != null) {
            return
        }
        stopAll()
        activeOutgoingCallId = callId.ifBlank { "outgoing" }
        runCatching {
            toneGenerator = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55).apply {
                startTone(ToneGenerator.TONE_SUP_RINGTONE)
            }
        }
    }

    @Synchronized
    fun stopAll() {
        activeIncomingCallId = null
        activeOutgoingCallId = null
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        runCatching {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        }
        toneGenerator = null
    }
}
