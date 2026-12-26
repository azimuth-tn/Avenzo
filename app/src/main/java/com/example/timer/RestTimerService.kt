package com.example.timer

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.CadenceApplication
import com.example.domain.RestTimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class RestTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var expiryJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            stopSelfCleanly(removeNotification = true)
            return START_NOT_STICKY
        }

        val app = applicationContext as? CadenceApplication ?: run {
            stopSelfCleanly(removeNotification = true)
            return START_NOT_STICKY
        }
        val state = app.restTimerController.state.value
        if (!state.isActive) {
            stopSelfCleanly(removeNotification = true)
            return START_NOT_STICKY
        }

        if (action == ACTION_ALARM_RINGING || (state.expiredUnacknowledged && state.resolvedStatus == RestTimerStatus.ALARM_ACTIVE)) {
            expiryJob?.cancel()
            expiryJob = null
            val wakeLockScreen = RestTimerNotifications.isDeviceLockedOrScreenOff(this)
            val attachFsi = app.restTimerController.shouldAttachFullScreenIntentForCurrentExpiry()
            val expiredNotification = RestTimerNotifications.buildExpiredNotification(
                context = this,
                exerciseLabel = state.exerciseLabel,
                sessionId = state.sessionId,
                alarmStatus = state.resolvedStatus,
                issueMessage = app.restTimerController.alarmIssueMessage.value,
                restCardId = state.restCardId,
                wakeLockScreen = wakeLockScreen,
                attachFullScreenIntent = attachFsi
            )
            // Replace ongoing countdown notification immediately before promoting to alarm foreground state
            RestTimerNotifications.cancelOngoingNotification(this)
            val promoted = startForegroundSafely(RestTimerNotifications.NOTIFICATION_ID_EXPIRED, expiredNotification)
            if (!promoted) {
                RestTimerNotifications.showExpiredNotification(
                    context = this,
                    exerciseLabel = state.exerciseLabel,
                    sessionId = state.sessionId,
                    alarmStatus = state.resolvedStatus,
                    issueMessage = app.restTimerController.alarmIssueMessage.value,
                    restCardId = state.restCardId,
                    wakeLockScreen = wakeLockScreen,
                    attachFullScreenIntent = attachFsi
                )
                stopSelf()
            }
            return START_NOT_STICKY
        }

        if (state.expiredUnacknowledged) {
            stopSelfCleanly(removeNotification = false)
            return START_NOT_STICKY
        }

        val now = System.currentTimeMillis()
        val remaining = state.remainingSeconds(now)
        if (!state.isPaused && (state.endEpochMillis <= now || remaining <= 0)) {
            serviceScope.launch {
                app.restTimerController.handleTimerReachedZero(expectedEndMillis = state.endEpochMillis)
            }
            return START_NOT_STICKY
        }

        val notification = RestTimerNotifications.buildOngoingNotification(
            context = this,
            exerciseLabel = state.exerciseLabel,
            remainingSeconds = remaining,
            isPaused = state.isPaused,
            sessionId = state.sessionId,
            endEpochMillis = state.endEpochMillis,
            isMuted = state.isMuted,
            nowEpochMillis = now,
            restCardId = state.restCardId
        )

        val promoted = startForegroundSafely(RestTimerNotifications.NOTIFICATION_ID_ONGOING, notification)
        if (!promoted) {
            RestTimerNotifications.showOngoingNotification(
                context = this,
                exerciseLabel = state.exerciseLabel,
                remainingSeconds = remaining,
                isPaused = state.isPaused,
                sessionId = state.sessionId,
                endEpochMillis = state.endEpochMillis,
                isMuted = state.isMuted,
                nowEpochMillis = now,
                restCardId = state.restCardId
            )
            stopSelf()
            return START_NOT_STICKY
        }

        scheduleSingleExpiryWait(app)
        return START_NOT_STICKY
    }

    private fun startForegroundSafely(notificationId: Int, notification: android.app.Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    notificationId,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(notificationId, notification)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Waits against the absolute [endEpochMillis] timestamp and delegates completion exactly once
     * to [RestTimerController]. Keeps the service alive if the 10s alarm begins ringing.
     */
    private fun scheduleSingleExpiryWait(app: CadenceApplication) {
        expiryJob?.cancel()
        expiryJob = serviceScope.launch {
            val current = app.restTimerController.state.value
            if (!current.isActive || current.isPaused || current.expiredUnacknowledged) {
                return@launch
            }
            val waitMs = (current.endEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            if (waitMs > 0L) {
                delay(waitMs)
            }
            val latest = app.restTimerController.state.value
            if (latest.isActive && !latest.isPaused && !latest.expiredUnacknowledged &&
                latest.endEpochMillis == current.endEpochMillis
            ) {
                app.restTimerController.handleTimerReachedZero(expectedEndMillis = current.endEpochMillis)
                val post = app.restTimerController.state.value
                if (post.resolvedStatus != RestTimerStatus.ALARM_ACTIVE) {
                    stopSelfCleanly(removeNotification = false)
                }
            }
        }
    }

    private fun stopSelfCleanly(removeNotification: Boolean) {
        expiryJob?.cancel()
        expiryJob = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(if (removeNotification) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(removeNotification)
        }
        stopSelf()
    }

    override fun onDestroy() {
        expiryJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.timer.START"
        const val ACTION_UPDATE = "com.example.timer.UPDATE"
        const val ACTION_ALARM_RINGING = "com.example.timer.ALARM_RINGING"
        const val ACTION_STOP = "com.example.timer.STOP"

        fun start(context: Context) {
            sendAction(context, ACTION_START)
        }

        fun update(context: Context) {
            sendAction(context, ACTION_UPDATE)
        }

        fun startAlarmRinging(context: Context) {
            sendAction(context, ACTION_ALARM_RINGING)
        }

        private fun sendAction(context: Context, action: String) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                this.action = action
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // Background FGS restriction fallback handled by AlarmManager + direct notification update
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
