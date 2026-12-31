package com.destinationalarm.app.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class AlarmAudioController(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var savedAlarmVolume: Int? = null
    private var isPlaying = false
    private var earphoneOnlyMode = false
    private var forceMaxVolumeMode = false
    private var escalationStep = 0

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            val connected = isEarphoneConnected()
            TrackingStateHolder.updateEarphoneConnected(connected)
            if (isPlaying && earphoneOnlyMode && connected) {
                applyPreferredOutputDevice()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val connected = isEarphoneConnected()
            TrackingStateHolder.updateEarphoneConnected(connected)
            if (isPlaying && earphoneOnlyMode && !connected) {
                // Earphones disconnected mid-alarm -> immediately fallback to speaker
                clearPreferredOutputDevice()
                setMaxAlarmVolume()
            }
        }
    }

    private val escalationRunnable = object : Runnable {
        override fun run() {
            if (!isPlaying) return
            escalationStep++
            if (!forceMaxVolumeMode) {
                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
                val fraction = (0.35f + escalationStep * 0.15f).coerceAtMost(1.0f)
                val targetVol = (maxVol * fraction).toInt().coerceIn(1, maxVol)
                try {
                    audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetVol, 0)
                } catch (_: SecurityException) {
                    // Some OEMs restrict stream changes during strict DND; MediaPlayer volume still runs
                }
            }
            if (escalationStep == 3 && !forceMaxVolumeMode) {
                startVibration(highIntensity = true)
            }
            if (escalationStep < 6) {
                handler.postDelayed(this, 2500L)
            }
        }
    }

    private val fallbackToneRunnable = object : Runnable {
        override fun run() {
            if (!isPlaying) return
            toneGenerator?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 900)
            handler.postDelayed(this, 1100L)
        }
    }

    fun registerAudioDeviceListener() {
        audioManager.registerAudioDeviceCallback(deviceCallback, handler)
        TrackingStateHolder.updateEarphoneConnected(isEarphoneConnected())
    }

    fun unregisterAudioDeviceListener() {
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
    }

    fun isEarphoneConnected(): Boolean = findConnectedEarphoneDevice() != null

    private fun findConnectedEarphoneDevice(): AudioDeviceInfo? {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return devices.firstOrNull { device ->
            when (device.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_USB_HEADSET -> true
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                    } else {
                        false
                    }
                }
            }
        }
    }

    fun startAlarm(earphoneOnly: Boolean, forceMaxVolume: Boolean) {
        if (isPlaying) {
            if (forceMaxVolume && !forceMaxVolumeMode) {
                forceMaxVolumeMode = true
                setMaxAlarmVolume()
                startVibration(highIntensity = true)
            }
            return
        }

        isPlaying = true
        earphoneOnlyMode = earphoneOnly
        forceMaxVolumeMode = forceMaxVolume
        escalationStep = 0

        savedAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)

        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(alarmAttributes)
            .setAcceptsDelayedFocusGain(false)
            .build()
        audioFocusRequest = focusReq
        audioManager.requestAudioFocus(focusReq)

        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        val initialVol = if (forceMaxVolume) maxVol else (maxVol * 0.4f).toInt().coerceIn(1, maxVol)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, initialVol, 0)
        }

        val startedMediaPlayer = startAlarmMediaPlayer(alarmAttributes, earphoneOnly)
        if (!startedMediaPlayer) {
            // Device-safe fallback if no system alarm URI can be opened
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            handler.post(fallbackToneRunnable)
        }

        startVibration(highIntensity = forceMaxVolume)
        handler.postDelayed(escalationRunnable, 2500L)
    }

    private fun startAlarmMediaPlayer(attributes: AudioAttributes, earphoneOnly: Boolean): Boolean {
        val candidateUris: List<Uri> = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )

        for (uri in candidateUris) {
            val player = MediaPlayer()
            val prepared = runCatching {
                player.setAudioAttributes(attributes)
                player.setDataSource(context, uri)
                player.isLooping = true
                if (earphoneOnly) {
                    val headset = findConnectedEarphoneDevice()
                    if (headset != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        player.setPreferredDevice(headset)
                    }
                }
                player.prepare()
                player.start()
            }
            if (prepared.isSuccess) {
                mediaPlayer = player
                return true
            } else {
                runCatching { player.release() }
            }
        }
        return false
    }

    private fun applyPreferredOutputDevice() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val headset = findConnectedEarphoneDevice()
            mediaPlayer?.setPreferredDevice(headset)
        }
    }

    private fun clearPreferredOutputDevice() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            mediaPlayer?.setPreferredDevice(null)
        }
    }

    private fun setMaxAlarmVolume() {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
        }
    }

    private fun startVibration(highIntensity: Boolean) {
        if (!vibrator.hasVibrator()) return
        vibrator.cancel()

        val effect = if (highIntensity) {
            VibrationEffect.createWaveform(
                longArrayOf(0L, 650L, 200L, 650L, 200L),
                intArrayOf(0, 255, 0, 255, 0),
                0
            )
        } else {
            VibrationEffect.createWaveform(
                longArrayOf(0L, 350L, 450L, 500L, 350L),
                intArrayOf(0, 120, 0, 200, 0),
                0
            )
        }

        val vibrationAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        @Suppress("DEPRECATION")
        vibrator.vibrate(effect, vibrationAttrs)
    }

    fun playLowBatteryWarningBeep() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
            handler.postDelayed({ runCatching { tg.release() } }, 600L)
        }
        if (vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(250L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun stopAlarm() {
        isPlaying = false
        handler.removeCallbacks(escalationRunnable)
        handler.removeCallbacks(fallbackToneRunnable)

        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null

        runCatching { toneGenerator?.release() }
        toneGenerator = null

        runCatching { vibrator.cancel() }

        audioFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null

        savedAlarmVolume?.let { originalVol ->
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, originalVol, 0)
            }
        }
        savedAlarmVolume = null
    }
}
