package com.example.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.domain.REST_ALARM_MAX_DURATION_MS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class AlertPlaybackResult(
    val playedSound: Boolean,
    val playedVibration: Boolean,
    val fallbackUsed: String? = null,
    val issueMessage: String? = null
)

class RestTimerAlertPlayer(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val lock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var alertJob: Job? = null
    private val generationCounter = AtomicLong(0L)

    @Volatile
    var isPlaying: Boolean = false
        private set

    @Volatile
    var lastIssueMessage: String? = null
        private set

    /**
     * Starts alarm sound and/or vibration synchronously on the calling thread so wake-locked
     * BroadcastReceiver / ForegroundService transitions begin playback BEFORE returning control
     * to the OS (preventing Android from suspending the CPU prior to MediaPlayer.start()).
     */
    fun playAlert(
        vibrationEnabled: Boolean,
        soundEnabled: Boolean,
        maxDurationMs: Long = REST_ALARM_MAX_DURATION_MS,
        onAutoStopped: (() -> Unit)? = null
    ): AlertPlaybackResult {
        stopInternal()
        if (!vibrationEnabled && !soundEnabled) {
            return AlertPlaybackResult(
                playedSound = false,
                playedVibration = false,
                issueMessage = "Sound and vibration are disabled in Settings."
            )
        }

        val clampedDurationMs = maxDurationMs.coerceIn(1L, REST_ALARM_MAX_DURATION_MS)
        val gen = generationCounter.incrementAndGet()
        isPlaying = true
        lastIssueMessage = null

        acquireWakeLock(clampedDurationMs + 1_500L)

        var playedVibration = false
        var playedSound = false
        var fallbackUsed: String? = null
        var soundIssue: String? = null
        var vibrationIssue: String? = null

        if (vibrationEnabled) {
            val (ok, issue) = triggerVibration()
            playedVibration = ok
            vibrationIssue = issue
        }

        if (soundEnabled) {
            requestAlarmAudioFocus()
            val soundOutcome = startAlarmSoundWithFallbacks()
            playedSound = soundOutcome.played
            fallbackUsed = soundOutcome.fallbackUsed
            soundIssue = soundOutcome.issue
        }

        val combinedIssue = when {
            soundEnabled && !playedSound && vibrationEnabled && !playedVibration ->
                soundIssue ?: vibrationIssue ?: "Device prevented alarm sound and vibration."
            soundEnabled && !playedSound ->
                soundIssue ?: "No alarm sound could be played. Check alarm volume and sound settings."
            vibrationEnabled && !playedVibration && !soundEnabled ->
                vibrationIssue ?: "Vibration is unavailable on this device."
            else -> null
        }
        lastIssueMessage = combinedIssue

        val startedAtMs = System.currentTimeMillis()
        alertJob = scope.launch {
            val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
            val remaining = (clampedDurationMs - elapsed).coerceAtLeast(0L)
            if (remaining > 0L) {
                delay(remaining)
            }
            if (generationCounter.get() != gen) return@launch

            stopPlaybackResourcesOnly()
            isPlaying = false
            onAutoStopped?.invoke()
        }

        return AlertPlaybackResult(
            playedSound = playedSound,
            playedVibration = playedVibration,
            fallbackUsed = fallbackUsed,
            issueMessage = combinedIssue
        )
    }

    private data class SoundOutcome(
        val played: Boolean,
        val fallbackUsed: String? = null,
        val issue: String? = null
    )

    private fun startAlarmSoundWithFallbacks(): SoundOutcome {
        val candidates = listOf(
            RingtoneManager.TYPE_ALARM to "alarm",
            RingtoneManager.TYPE_NOTIFICATION to "notification_fallback",
            RingtoneManager.TYPE_RINGTONE to "ringtone_fallback"
        )

        var lastError: String? = null
        for ((type, label) in candidates) {
            val uri = try {
                RingtoneManager.getDefaultUri(type)
            } catch (_: Exception) {
                null
            } ?: continue

            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    try {
                        setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
                    } catch (_: Exception) {
                        // Safe fallback if WAKE_LOCK unavailable in restricted/test env
                    }
                    setDataSource(context, uri)
                    isLooping = (type != RingtoneManager.TYPE_NOTIFICATION)
                    prepare()
                    start()
                }
                synchronized(lock) {
                    mediaPlayer = player
                }
                return SoundOutcome(
                    played = true,
                    fallbackUsed = if (type == RingtoneManager.TYPE_ALARM) null else label
                )
            } catch (e: Exception) {
                lastError = e.message
                stopSoundOnly()
            }

            // Secondary fallback via Ringtone API (handles OEM/media restrictions gracefully)
            try {
                val ringtone = RingtoneManager.getRingtone(context, uri)
                if (ringtone != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        ringtone.audioAttributes = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        ringtone.isLooping = (type != RingtoneManager.TYPE_NOTIFICATION)
                    }
                    ringtone.play()
                    synchronized(lock) {
                        activeRingtone = ringtone
                    }
                    return SoundOutcome(played = true, fallbackUsed = "${label}_ringtone")
                }
            } catch (e: Exception) {
                lastError = e.message
                stopSoundOnly()
            }
        }

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val alarmVol = try {
            audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: -1
        } catch (_: Exception) {
            -1
        }
        val issue = when {
            alarmVol == 0 -> "Alarm volume is muted on this device."
            !lastError.isNullOrBlank() -> "Unable to play alarm audio on this device."
            else -> "No default alarm tone is configured on this device."
        }
        Log.w(TAG, "Rest alarm sound could not start: $issue (err=$lastError)")
        return SoundOutcome(played = false, issue = issue)
    }

    @Suppress("DEPRECATION")
    private fun triggerVibration(): Pair<Boolean, String?> {
        return try {
            val vibrator = getVibrator() ?: return false to "No vibrator available on this device."
            if (!vibrator.hasVibrator()) return false to "No vibrator available on this device."

            // Repeatable alert pulse strictly capped by cancelVibration() at maxDurationMs
            val pattern = longArrayOf(0L, 280L, 200L, 280L, 680L)
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                VibrationEffect.createWaveform(pattern, 0)
            } else {
                null
            }
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && effect != null -> {
                    val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
                    vibrator.vibrate(effect, attrs)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effect != null -> {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    vibrator.vibrate(effect, attrs)
                }
                else -> {
                    vibrator.vibrate(pattern, 0)
                }
            }
            true to null
        } catch (e: Exception) {
            Log.w(TAG, "Rest alarm vibration failed: ${e.message}")
            false to "Device prevented vibration."
        }
    }

    fun stop() {
        stopInternal()
    }

    private fun stopInternal() {
        generationCounter.incrementAndGet()
        alertJob?.cancel()
        alertJob = null
        isPlaying = false
        lastIssueMessage = null
        stopPlaybackResourcesOnly()
    }

    private fun stopPlaybackResourcesOnly() {
        stopSoundOnly()
        cancelVibration()
        abandonAudioFocus()
        releaseWakeLock()
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            synchronized(lock) {
                val existing = wakeLock
                if (existing == null || !existing.isHeld) {
                    val wl = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "avenzo:RestTimerAlarm"
                    ).apply {
                        setReferenceCounted(false)
                    }
                    wl.acquire(timeoutMs.coerceIn(2_000L, 20_000L))
                    wakeLock = wl
                }
            }
        } catch (_: Exception) {
            // Ignore in test environments or restricted devices
        }
    }

    private fun releaseWakeLock() {
        synchronized(lock) {
            try {
                wakeLock?.let { wl ->
                    if (wl.isHeld) wl.release()
                }
            } catch (_: Exception) {
            } finally {
                wakeLock = null
            }
        }
    }

    private fun requestAlarmAudioFocus() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .build()
                am.requestAudioFocus(req)
                synchronized(lock) {
                    audioFocusRequest = req
                }
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonAudioFocus() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val req = synchronized(lock) {
                audioFocusRequest.also { audioFocusRequest = null }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && req != null) {
                am.abandonAudioFocusRequest(req)
            }
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun cancelVibration() {
        try {
            getVibrator()?.cancel()
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun stopSoundOnly() {
        synchronized(lock) {
            try {
                mediaPlayer?.let { mp ->
                    if (mp.isPlaying) mp.stop()
                    mp.release()
                }
            } catch (_: Exception) {
            } finally {
                mediaPlayer = null
            }

            try {
                activeRingtone?.let { rt ->
                    if (rt.isPlaying) rt.stop()
                }
            } catch (_: Exception) {
            } finally {
                activeRingtone = null
            }
        }
    }

    companion object {
        private const val TAG = "RestTimerAlertPlayer"
    }
}
