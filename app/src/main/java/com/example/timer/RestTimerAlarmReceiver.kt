package com.example.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.CadenceApplication
import kotlinx.coroutines.launch

class RestTimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? CadenceApplication ?: return
        val action = intent.action ?: return
        val pendingResult = goAsync()
        app.applicationScope.launch {
            try {
                when (action) {
                    RestTimerNotifications.ACTION_TIMER_ALARM_EXPIRED -> {
                        val expectedEnd = intent.getLongExtra(RestTimerNotifications.EXTRA_ALARM_END_EPOCH, 0L)
                        app.restTimerController.handleTimerReachedZero(expectedEndMillis = expectedEnd)
                    }
                    RestTimerNotifications.ACTION_ALARM_AUTO_STOP -> {
                        val expectedAlarmEnd = intent.getLongExtra(RestTimerNotifications.EXTRA_ALARM_END_EPOCH, 0L)
                        app.restTimerController.handleAlarmAutoStopped(expectedAlarmEndMillis = expectedAlarmEnd)
                    }
                    RestTimerNotifications.ACTION_MUTE_ALARM -> {
                        app.restTimerController.muteAlarmAsync()
                    }
                    RestTimerNotifications.ACTION_SKIP_REST -> {
                        app.restTimerController.skipRestAsync()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
