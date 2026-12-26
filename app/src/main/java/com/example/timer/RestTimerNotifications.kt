package com.example.timer

import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.Formatters
import com.example.domain.RestTimerStatus

object RestTimerNotifications {
    private const val TAG = "RestTimerNotifications"

    const val CHANNEL_ONGOING = "rest_timer_ongoing"
    const val CHANNEL_ALERT = "rest_timer_alerts"

    const val NOTIFICATION_ID_ONGOING = 1001
    const val NOTIFICATION_ID_EXPIRED = 1002

    const val EXTRA_OPEN_ACTIVE_WORKOUT = "extra_open_active_workout"
    const val EXTRA_WORKOUT_SESSION_ID = "extra_workout_session_id"
    const val EXTRA_REST_CARD_ID = "extra_rest_card_id"
    const val EXTRA_WAKE_LOCK_SCREEN = "extra_wake_lock_screen"
    const val EXTRA_ALARM_SESSION_ID = "extra_alarm_session_id"
    const val EXTRA_ALARM_END_EPOCH = "extra_alarm_end_epoch"

    const val ACTION_MUTE_ALARM = "com.example.action.MUTE_REST_ALARM"
    const val ACTION_SKIP_REST = "com.example.action.SKIP_REST"
    const val ACTION_TIMER_ALARM_EXPIRED = "com.example.action.TIMER_ALARM_EXPIRED"
    const val ACTION_ALARM_AUTO_STOP = "com.example.action.REST_ALARM_AUTO_STOP"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            context.getString(R.string.rest_timer_ongoing_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.rest_timer_ongoing_channel_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val alerts = NotificationChannel(
            CHANNEL_ALERT,
            context.getString(R.string.rest_timer_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.rest_timer_channel_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            // Sound and vibration are managed by RestTimerAlertPlayer so Mute and 10s auto-stop are exact
            setSound(null, null)
            enableVibration(false)
        }

        nm.createNotificationChannel(ongoing)
        nm.createNotificationChannel(alerts)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun canAutoReturnOverApps(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun isDeviceLockedOrScreenOff(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val screenOff = pm != null && !pm.isInteractive
        val locked = km?.isKeyguardLocked == true
        return screenOff || locked
    }

    fun openOverlayPermissionSettings(context: Context) {
        val packageUri = Uri.parse("package:${context.packageName}")
        val overlayIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(overlayIntent)
        } catch (_: Exception) {
            openAppDetailsSettings(context)
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val packageUri = Uri.parse("package:${context.packageName}")
            val fsiIntent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(fsiIntent)
                return
            } catch (_: Exception) {
            }
        }
        openAppDetailsSettings(context)
    }

    private fun openAppDetailsSettings(context: Context) {
        val packageUri = Uri.parse("package:${context.packageName}")
        val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(fallbackIntent)
        } catch (_: Exception) {
        }
    }

    fun buildReturnToWorkoutIntent(
        context: Context,
        sessionId: Long = 0L,
        restCardId: Long = 0L,
        wakeLockScreen: Boolean = false
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(EXTRA_OPEN_ACTIVE_WORKOUT, true)
            if (sessionId > 0L) {
                putExtra(EXTRA_WORKOUT_SESSION_ID, sessionId)
            }
            if (restCardId > 0L) {
                putExtra(EXTRA_REST_CARD_ID, restCardId)
            }
            if (wakeLockScreen) {
                putExtra(EXTRA_WAKE_LOCK_SCREEN, true)
            }
        }
    }

    private fun buildBalPendingIntentOptionsBundle(): Bundle? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic()
                if (Build.VERSION.SDK_INT >= 36) {
                    options.setPendingIntentCreatorBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                    )
                } else if (Build.VERSION.SDK_INT >= 35) {
                    @Suppress("DEPRECATION")
                    options.setPendingIntentCreatorBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                } else {
                    @Suppress("DEPRECATION")
                    options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                }
                options.toBundle()
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Initiates an immediate background-to-foreground return to the active Workout Zone task
     * when Android permits direct background activity launch (e.g., SYSTEM_ALERT_WINDOW granted).
     * Returns true only when [Context.startActivity] was actually dispatched without failure.
     */
    fun attemptAutoReturnToWorkout(
        context: Context,
        sessionId: Long,
        restCardId: Long,
        wakeLockScreen: Boolean
    ): Boolean {
        if (!canAutoReturnOverApps(context)) {
            Log.i(TAG, "Direct auto-return skipped: SYSTEM_ALERT_WINDOW not granted; relying on full-screen intent when eligible.")
            return false
        }

        val wakeLock = try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "avenzo:RestAutoReturn")?.apply {
                setReferenceCounted(false)
                acquire(5_000L)
            }
        } catch (_: Exception) {
            null
        }

        return try {
            val returnIntent = buildReturnToWorkoutIntent(
                context = context,
                sessionId = sessionId,
                restCardId = restCardId,
                wakeLockScreen = wakeLockScreen
            )
            val optionsBundle = buildBalPendingIntentOptionsBundle()
            if (optionsBundle != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                context.startActivity(returnIntent, optionsBundle)
            } else {
                context.startActivity(returnIntent)
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Direct auto-return startActivity failed: ${e.message}")
            false
        } finally {
            try {
                if (wakeLock?.isHeld == true) wakeLock.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Builds the ongoing rest notification.
     *
     * Uses Android's native countdown chronometer anchored to [endEpochMillis] ONLY while
     * the deadline is strictly in the future, AND attaches [setTimeoutAfter] so System UI
     * removes the chronometer automatically at 00:00 — preventing the notification from
     * ever counting upward past zero (00:01 → 00:02 → ...).
     */
    fun buildOngoingNotification(
        context: Context,
        exerciseLabel: String,
        remainingSeconds: Int,
        isPaused: Boolean,
        sessionId: Long = 0L,
        endEpochMillis: Long = 0L,
        isMuted: Boolean = false,
        nowEpochMillis: Long? = null,
        restCardId: Long = 0L
    ): Notification {
        ensureChannels(context)
        val openIntent = PendingIntent.getActivity(
            context,
            10,
            buildReturnToWorkoutIntent(context, sessionId = sessionId, restCardId = restCardId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            buildBalPendingIntentOptionsBundle()
        )
        val skipIntent = PendingIntent.getBroadcast(
            context,
            11,
            Intent(context, RestTimerAlarmReceiver::class.java).apply {
                action = ACTION_SKIP_REST
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val safeRemaining = remainingSeconds.coerceAtLeast(0)
        val formatted = Formatters.formatDurationSeconds(safeRemaining)
        val body = buildString {
            if (exerciseLabel.isNotBlank()) {
                append("Next up: $exerciseLabel")
            } else {
                append("Active workout rest in progress")
            }
            if (isMuted) append(" · Alarm muted")
        }

        val isStrictlyFuture = if (nowEpochMillis != null) {
            endEpochMillis > nowEpochMillis && safeRemaining > 0
        } else {
            endEpochMillis > 0L && safeRemaining > 0
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_avenzo_notification)
            .setColor(0xFF2563EB.toInt())
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .addAction(0, "Return to Workout", openIntent)
            .addAction(0, "Skip rest", skipIntent)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)

        when {
            isPaused -> {
                builder
                    .setContentTitle("Rest paused · $formatted")
                    .setSubText("AVENZO · Paused")
                    .setShowWhen(false)
                    .setUsesChronometer(false)
            }
            isStrictlyFuture -> {
                val timeoutMs = if (nowEpochMillis != null) {
                    (endEpochMillis - nowEpochMillis).coerceAtLeast(1_000L)
                } else {
                    val realDiff = endEpochMillis - System.currentTimeMillis()
                    if (realDiff > 0L) realDiff else (safeRemaining * 1_000L).coerceAtLeast(1_000L)
                }
                builder
                    .setContentTitle("Rest timer")
                    .setSubText("AVENZO · Resting")
                    .setWhen(endEpochMillis)
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    // Hard cap: OS drops this chronometer at 00:00 so it can never count upward
                    .setTimeoutAfter(timeoutMs)
            }
            else -> {
                builder
                    .setContentTitle("Rest complete · 00:00")
                    .setSubText("AVENZO · Ready")
                    .setShowWhen(false)
                    .setUsesChronometer(false)
            }
        }

        return builder.build()
    }

    fun showOngoingNotification(
        context: Context,
        exerciseLabel: String,
        remainingSeconds: Int,
        isPaused: Boolean,
        sessionId: Long = 0L,
        endEpochMillis: Long = 0L,
        isMuted: Boolean = false,
        nowEpochMillis: Long? = null,
        restCardId: Long = 0L
    ) {
        if (!hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(
            NOTIFICATION_ID_ONGOING,
            buildOngoingNotification(
                context = context,
                exerciseLabel = exerciseLabel,
                remainingSeconds = remainingSeconds,
                isPaused = isPaused,
                sessionId = sessionId,
                endEpochMillis = endEpochMillis,
                isMuted = isMuted,
                nowEpochMillis = nowEpochMillis,
                restCardId = restCardId
            )
        )
    }

    fun buildExpiredNotification(
        context: Context,
        exerciseLabel: String,
        sessionId: Long = 0L,
        alarmStatus: RestTimerStatus = RestTimerStatus.ALARM_ACTIVE,
        issueMessage: String? = null,
        restCardId: Long = 0L,
        wakeLockScreen: Boolean = false,
        attachFullScreenIntent: Boolean = alarmStatus == RestTimerStatus.ALARM_ACTIVE
    ): Notification {
        ensureChannels(context)
        val openIntent = PendingIntent.getActivity(
            context,
            20,
            buildReturnToWorkoutIntent(
                context = context,
                sessionId = sessionId,
                restCardId = restCardId,
                wakeLockScreen = wakeLockScreen
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            buildBalPendingIntentOptionsBundle()
        )

        val title = when (alarmStatus) {
            RestTimerStatus.ALARM_ACTIVE -> "AVENZO · Rest complete — Alarm ringing"
            RestTimerStatus.ALARM_MUTED -> "AVENZO · Rest complete — Alarm muted"
            RestTimerStatus.ALARM_AUTO_STOPPED -> "AVENZO · Rest complete"
            else -> "AVENZO · Rest complete"
        }

        val subText = when (alarmStatus) {
            RestTimerStatus.ALARM_ACTIVE -> "Ready for next set"
            RestTimerStatus.ALARM_MUTED -> "Alarm muted"
            else -> "Workout ready"
        }

        val baseBody = when (alarmStatus) {
            RestTimerStatus.ALARM_ACTIVE -> if (exerciseLabel.isNotBlank()) {
                "$exerciseLabel is ready."
            } else {
                "Rest interval finished."
            }
            RestTimerStatus.ALARM_MUTED -> if (exerciseLabel.isNotBlank()) {
                "Alarm muted. $exerciseLabel is ready."
            } else {
                "Alarm muted. Rest interval finished."
            }
            else -> if (exerciseLabel.isNotBlank()) {
                "$exerciseLabel is ready."
            } else {
                "Rest interval finished."
            }
        }
        val body = if (!issueMessage.isNullOrBlank()) {
            "$baseBody ($issueMessage)"
        } else {
            baseBody
        }

        val isRinging = alarmStatus == RestTimerStatus.ALARM_ACTIVE
        val builder = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_avenzo_notification)
            .setColor(0xFF2563EB.toInt())
            .setContentTitle(title)
            .setSubText(subText)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setUsesChronometer(false)
            .setOnlyAlertOnce(!isRinging)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, "Return to Workout", openIntent)

        if (isRinging) {
            val muteIntent = PendingIntent.getBroadcast(
                context,
                21,
                Intent(context, RestTimerAlarmReceiver::class.java).apply {
                    action = ACTION_MUTE_ALARM
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Mute Alarm", muteIntent)
        }

        if (attachFullScreenIntent && canUseFullScreenIntent(context)) {
            builder.setFullScreenIntent(openIntent, true)
        }

        return builder.build()
    }

    fun showExpiredNotification(
        context: Context,
        exerciseLabel: String,
        sessionId: Long = 0L,
        alarmStatus: RestTimerStatus = RestTimerStatus.ALARM_ACTIVE,
        issueMessage: String? = null,
        restCardId: Long = 0L,
        wakeLockScreen: Boolean = false,
        attachFullScreenIntent: Boolean = alarmStatus == RestTimerStatus.ALARM_ACTIVE
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Always remove ongoing countdown notification before showing expired notification
        nm.cancel(NOTIFICATION_ID_ONGOING)
        nm.notify(
            NOTIFICATION_ID_EXPIRED,
            buildExpiredNotification(
                context = context,
                exerciseLabel = exerciseLabel,
                sessionId = sessionId,
                alarmStatus = alarmStatus,
                issueMessage = issueMessage,
                restCardId = restCardId,
                wakeLockScreen = wakeLockScreen,
                attachFullScreenIntent = attachFullScreenIntent
            )
        )
    }

    fun cancelOngoingNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_ONGOING)
    }

    fun cancelExpiredNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_EXPIRED)
    }

    fun cancelAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_ONGOING)
        nm.cancel(NOTIFICATION_ID_EXPIRED)
    }
}
