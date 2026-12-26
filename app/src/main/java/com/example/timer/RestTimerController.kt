package com.example.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.ActiveRestTimerState
import com.example.domain.REST_ALARM_MAX_DURATION_MS
import com.example.domain.RestTimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RestTimerController(
    private val context: Context,
    private val preferences: UserPreferencesRepository,
    private val scope: CoroutineScope,
    private val isAppInForeground: () -> Boolean,
    private val nowMillisProvider: () -> Long = System::currentTimeMillis,
    private val autoReturnLauncher: (sessionId: Long, restCardId: Long, wakeLockScreen: Boolean) -> Boolean = { sid, cardId, wake ->
        RestTimerNotifications.attemptAutoReturnToWorkout(
            context = context,
            sessionId = sid,
            restCardId = cardId,
            wakeLockScreen = wake
        )
    }
) {
    private val _state = MutableStateFlow(ActiveRestTimerState())
    val state: StateFlow<ActiveRestTimerState> = _state.asStateFlow()

    private val _alarmIssueMessage = MutableStateFlow<String?>(null)
    val alarmIssueMessage: StateFlow<String?> = _alarmIssueMessage.asStateFlow()

    private val _pendingReturnRestCard = MutableStateFlow<Pair<Long, Long>?>(null)
    val pendingReturnRestCard: StateFlow<Pair<Long, Long>?> = _pendingReturnRestCard.asStateFlow()

    private val alertPlayer = RestTimerAlertPlayer(context, scope)
    private val transitionMutex = Mutex()
    private var inProcessWatcherJob: Job? = null
    private var expiryHandledForEndMillis: Long = 0L
    private var autoReturnLaunchedForEndMillis: Long = 0L
    @Volatile
    private var directLaunchSucceededForCurrentExpiry: Boolean = false
    private var loadedFromPreferences: Boolean = false

    fun requestFocusOnRestCard(sessionId: Long, restCardId: Long) {
        if (sessionId > 0L && restCardId > 0L) {
            _pendingReturnRestCard.value = sessionId to restCardId
        }
    }

    fun consumePendingReturnRestCard(sessionId: Long, restCardId: Long) {
        val current = _pendingReturnRestCard.value
        if (current != null && current.first == sessionId && current.second == restCardId) {
            _pendingReturnRestCard.value = null
        }
    }

    fun shouldAttachFullScreenIntentForCurrentExpiry(): Boolean {
        val current = _state.value
        if (!current.expiredUnacknowledged) return false
        return !directLaunchSucceededForCurrentExpiry ||
            RestTimerNotifications.isDeviceLockedOrScreenOff(context)
    }

    /**
     * Ensures persisted timer state is hydrated before processing cold-start receiver callbacks
     * (e.g., AlarmManager waking up a process previously killed by Android).
     */
    private suspend fun ensureLoadedFromPreferencesLocked() {
        if (loadedFromPreferences) return
        val restored = preferences.getActiveRestSnapshot()
        _state.value = restored
        loadedFromPreferences = true
    }

    suspend fun restoreOnProcessStart() {
        transitionMutex.withLock {
            val restored = preferences.getActiveRestSnapshot()
            loadedFromPreferences = true
            if (!restored.isActive) {
                _state.value = ActiveRestTimerState()
                _alarmIssueMessage.value = null
                RestTimerNotifications.cancelAll(context)
                return
            }
            val now = nowMillisProvider()
            when {
                !restored.isPaused && !restored.expiredUnacknowledged && restored.endEpochMillis <= now -> {
                    _state.value = restored
                    handleTimerReachedZeroLocked(expectedEndMillis = restored.endEpochMillis)
                }
                restored.expiredUnacknowledged &&
                    restored.resolvedStatus == RestTimerStatus.ALARM_ACTIVE &&
                    restored.alarmEndsAtEpochMillis > 0L &&
                    restored.alarmEndsAtEpochMillis <= now -> {
                    val autoStopped = restored.copy(
                        status = RestTimerStatus.ALARM_AUTO_STOPPED,
                        alarmEndsAtEpochMillis = 0L
                    )
                    _state.value = autoStopped
                    preferences.saveRestTimerState(autoStopped)
                    RestTimerService.stop(context)
                    RestTimerNotifications.showExpiredNotification(
                        context = context,
                        exerciseLabel = autoStopped.exerciseLabel,
                        sessionId = autoStopped.sessionId,
                        alarmStatus = RestTimerStatus.ALARM_AUTO_STOPPED
                    )
                }
                restored.expiredUnacknowledged &&
                    restored.resolvedStatus == RestTimerStatus.ALARM_ACTIVE &&
                    restored.alarmEndsAtEpochMillis > now -> {
                    _state.value = restored
                    val remainingAlarmMs = (restored.alarmEndsAtEpochMillis - now)
                        .coerceIn(1L, REST_ALARM_MAX_DURATION_MS)
                    scheduleAlarmAutoStop(restored.alarmEndsAtEpochMillis)
                    val settings = preferences.getSettingsSnapshot()
                    if (!restored.isMuted) {
                        val result = alertPlayer.playAlert(
                            vibrationEnabled = settings.vibrationEnabled,
                            soundEnabled = settings.alarmSoundEnabled,
                            maxDurationMs = remainingAlarmMs,
                            onAutoStopped = { scope.launch { handleAlarmAutoStopped(restored.alarmEndsAtEpochMillis) } }
                        )
                        _alarmIssueMessage.value = result.issueMessage
                    }
                    RestTimerNotifications.showExpiredNotification(
                        context = context,
                        exerciseLabel = restored.exerciseLabel,
                        sessionId = restored.sessionId,
                        alarmStatus = RestTimerStatus.ALARM_ACTIVE,
                        issueMessage = _alarmIssueMessage.value
                    )
                    RestTimerService.startAlarmRinging(context)
                }
                restored.isPaused -> {
                    _state.value = restored.copy(status = RestTimerStatus.PAUSED)
                    RestTimerNotifications.showOngoingNotification(
                        context = context,
                        exerciseLabel = restored.exerciseLabel,
                        remainingSeconds = restored.pausedRemainingSeconds,
                        isPaused = true,
                        sessionId = restored.sessionId,
                        endEpochMillis = 0L,
                        isMuted = restored.isMuted,
                        nowEpochMillis = now
                    )
                }
                restored.expiredUnacknowledged -> {
                    _state.value = restored
                }
                else -> {
                    val normalized = restored.copy(status = RestTimerStatus.RUNNING)
                    _state.value = normalized
                    scheduleExpiryAlarm(normalized.endEpochMillis)
                    RestTimerNotifications.showOngoingNotification(
                        context = context,
                        exerciseLabel = normalized.exerciseLabel,
                        remainingSeconds = normalized.remainingSeconds(now),
                        isPaused = false,
                        sessionId = normalized.sessionId,
                        endEpochMillis = normalized.endEpochMillis,
                        isMuted = normalized.isMuted,
                        nowEpochMillis = now
                    )
                    RestTimerService.start(context)
                    startInProcessWatcher()
                }
            }
        }
    }

    fun startRest(
        sessionId: Long,
        exerciseLabel: String,
        durationSeconds: Int,
        restCardId: Long = 0L
    ) {
        if (durationSeconds <= 0) return
        scope.launch {
            startRestAsync(sessionId, exerciseLabel, durationSeconds, restCardId)
        }
    }

    suspend fun startRestAsync(
        sessionId: Long,
        exerciseLabel: String,
        durationSeconds: Int,
        restCardId: Long = 0L
    ) {
        if (durationSeconds <= 0) return
        transitionMutex.withLock {
            loadedFromPreferences = true
            alertPlayer.stop()
            cancelExpiryAlarm()
            cancelAlarmAutoStop()
            RestTimerNotifications.cancelExpiredNotification(context)
            _alarmIssueMessage.value = null

            val now = nowMillisProvider()
            val endMillis = now + durationSeconds * 1000L
            expiryHandledForEndMillis = 0L
            autoReturnLaunchedForEndMillis = 0L
            directLaunchSucceededForCurrentExpiry = false
            _pendingReturnRestCard.value = null

            val next = ActiveRestTimerState(
                sessionId = sessionId,
                exerciseLabel = exerciseLabel,
                totalSeconds = durationSeconds,
                startEpochMillis = now,
                endEpochMillis = endMillis,
                restCardId = restCardId,
                isPaused = false,
                pausedRemainingSeconds = 0,
                isMuted = false,
                expiredUnacknowledged = false,
                focusExpiresAtEpochMillis = 0L,
                status = RestTimerStatus.RUNNING,
                alarmStartedAtEpochMillis = 0L,
                alarmEndsAtEpochMillis = 0L
            )
            _state.value = next
            preferences.saveRestTimerState(next)
            scheduleExpiryAlarm(endMillis)
            RestTimerNotifications.showOngoingNotification(
                context = context,
                exerciseLabel = next.exerciseLabel,
                remainingSeconds = durationSeconds,
                isPaused = false,
                sessionId = next.sessionId,
                endEpochMillis = next.endEpochMillis,
                isMuted = false,
                nowEpochMillis = now,
                restCardId = next.restCardId
            )
            RestTimerService.start(context)
            startInProcessWatcher()
        }
    }

    fun pauseRest() {
        scope.launch { pauseRestAsync() }
    }

    suspend fun pauseRestAsync() {
        transitionMutex.withLock {
            ensureLoadedFromPreferencesLocked()
            val current = _state.value
            if (!current.isActive || current.isPaused || current.expiredUnacknowledged) return
            val now = nowMillisProvider()
            val remaining = current.remainingSeconds(now)
            if (remaining <= 0) {
                handleTimerReachedZeroLocked(expectedEndMillis = current.endEpochMillis)
                return
            }
            cancelExpiryAlarm()
            inProcessWatcherJob?.cancel()
            RestTimerService.stop(context)

            val next = current.copy(
                isPaused = true,
                pausedRemainingSeconds = remaining,
                endEpochMillis = 0L,
                status = RestTimerStatus.PAUSED
            )
            _state.value = next
            preferences.saveRestTimerState(next)
            RestTimerNotifications.showOngoingNotification(
                context = context,
                exerciseLabel = next.exerciseLabel,
                remainingSeconds = remaining,
                isPaused = true,
                sessionId = next.sessionId,
                endEpochMillis = 0L,
                isMuted = next.isMuted,
                nowEpochMillis = now
            )
        }
    }

    fun resumeRest() {
        scope.launch { resumeRestAsync() }
    }

    suspend fun resumeRestAsync() {
        transitionMutex.withLock {
            ensureLoadedFromPreferencesLocked()
            val current = _state.value
            if (!current.isActive || !current.isPaused) return
            val now = nowMillisProvider()
            val remaining = current.pausedRemainingSeconds.coerceAtLeast(1)
            val endMillis = now + remaining * 1000L
            expiryHandledForEndMillis = 0L
            autoReturnLaunchedForEndMillis = 0L
            directLaunchSucceededForCurrentExpiry = false

            val next = current.copy(
                isPaused = false,
                pausedRemainingSeconds = 0,
                startEpochMillis = now,
                endEpochMillis = endMillis,
                status = RestTimerStatus.RUNNING
            )
            _state.value = next
            preferences.saveRestTimerState(next)
            scheduleExpiryAlarm(endMillis)
            RestTimerNotifications.showOngoingNotification(
                context = context,
                exerciseLabel = next.exerciseLabel,
                remainingSeconds = remaining,
                isPaused = false,
                sessionId = next.sessionId,
                endEpochMillis = next.endEpochMillis,
                isMuted = next.isMuted,
                nowEpochMillis = now
            )
            RestTimerService.start(context)
            startInProcessWatcher()
        }
    }

    fun addTime(deltaSeconds: Int) {
        scope.launch { addTimeAsync(deltaSeconds) }
    }

    suspend fun addTimeAsync(deltaSeconds: Int) {
        val restartArgs = transitionMutex.withLock {
            ensureLoadedFromPreferencesLocked()
            val current = _state.value
            if (!current.isActive) return
            if (current.expiredUnacknowledged) {
                if (deltaSeconds <= 0) return
                Triple(current.sessionId, current.exerciseLabel, current.restCardId)
            } else {
                val now = nowMillisProvider()
                if (current.isPaused) {
                    val newRem = (current.pausedRemainingSeconds + deltaSeconds).coerceAtLeast(1)
                    val newTotal = maxOf(current.totalSeconds, newRem)
                    val next = current.copy(
                        pausedRemainingSeconds = newRem,
                        totalSeconds = newTotal,
                        status = RestTimerStatus.PAUSED
                    )
                    _state.value = next
                    preferences.saveRestTimerState(next)
                    RestTimerNotifications.showOngoingNotification(
                        context = context,
                        exerciseLabel = next.exerciseLabel,
                        remainingSeconds = newRem,
                        isPaused = true,
                        sessionId = next.sessionId,
                        endEpochMillis = 0L,
                        isMuted = next.isMuted,
                        nowEpochMillis = now
                    )
                } else {
                    val currentRem = current.remainingSeconds(now)
                    val newRem = (currentRem + deltaSeconds).coerceAtLeast(1)
                    val newEnd = now + newRem * 1000L
                    val newTotal = maxOf(current.totalSeconds, newRem)
                    expiryHandledForEndMillis = 0L
                    autoReturnLaunchedForEndMillis = 0L
                    directLaunchSucceededForCurrentExpiry = false
                    val next = current.copy(
                        endEpochMillis = newEnd,
                        totalSeconds = newTotal,
                        status = RestTimerStatus.RUNNING
                    )
                    _state.value = next
                    preferences.saveRestTimerState(next)
                    scheduleExpiryAlarm(newEnd)
                    RestTimerNotifications.showOngoingNotification(
                        context = context,
                        exerciseLabel = next.exerciseLabel,
                        remainingSeconds = newRem,
                        isPaused = false,
                        sessionId = next.sessionId,
                        endEpochMillis = next.endEpochMillis,
                        isMuted = next.isMuted,
                        nowEpochMillis = now
                    )
                    RestTimerService.update(context)
                }
                null
            }
        }
        if (restartArgs != null) {
            val newSeconds = deltaSeconds.coerceAtLeast(5)
            startRestAsync(restartArgs.first, restartArgs.second, newSeconds, restartArgs.third)
        }
    }

    fun skipRest() {
        scope.launch { skipRestAsync() }
    }

    suspend fun skipRestAsync() {
        transitionMutex.withLock {
            loadedFromPreferences = true
            alertPlayer.stop()
            cancelExpiryAlarm()
            cancelAlarmAutoStop()
            inProcessWatcherJob?.cancel()
            inProcessWatcherJob = null
            RestTimerService.stop(context)
            RestTimerNotifications.cancelAll(context)
            expiryHandledForEndMillis = 0L
            autoReturnLaunchedForEndMillis = 0L
            directLaunchSucceededForCurrentExpiry = false
            _pendingReturnRestCard.value = null
            _alarmIssueMessage.value = null
            _state.value = ActiveRestTimerState()
            preferences.clearRestTimerState()
        }
    }

    fun toggleMute() {
        scope.launch {
            transitionMutex.withLock {
                ensureLoadedFromPreferencesLocked()
                val current = _state.value
                if (!current.isActive) return@withLock
                val nextMuted = !current.isMuted
                if (nextMuted) {
                    alertPlayer.stop()
                    cancelAlarmAutoStop()
                    _alarmIssueMessage.value = null
                }
                val nextStatus = when {
                    current.expiredUnacknowledged && nextMuted -> RestTimerStatus.ALARM_MUTED
                    current.expiredUnacknowledged && current.resolvedStatus == RestTimerStatus.ALARM_MUTED -> RestTimerStatus.ALARM_AUTO_STOPPED
                    else -> current.resolvedStatus
                }
                val next = current.copy(
                    isMuted = nextMuted,
                    status = nextStatus,
                    alarmEndsAtEpochMillis = if (nextMuted) 0L else current.alarmEndsAtEpochMillis
                )
                _state.value = next
                preferences.saveRestTimerState(next)
                if (current.expiredUnacknowledged) {
                    if (nextMuted) {
                        RestTimerService.stop(context)
                    }
                    RestTimerNotifications.showExpiredNotification(
                        context = context,
                        exerciseLabel = next.exerciseLabel,
                        sessionId = next.sessionId,
                        alarmStatus = nextStatus
                    )
                } else {
                    val now = nowMillisProvider()
                    RestTimerNotifications.showOngoingNotification(
                        context = context,
                        exerciseLabel = next.exerciseLabel,
                        remainingSeconds = next.remainingSeconds(now),
                        isPaused = next.isPaused,
                        sessionId = next.sessionId,
                        endEpochMillis = next.endEpochMillis,
                        isMuted = next.isMuted,
                        nowEpochMillis = now
                    )
                }
            }
        }
    }

    fun muteAlarm() {
        scope.launch { muteAlarmAsync() }
    }

    suspend fun muteAlarmAsync() {
        transitionMutex.withLock {
            ensureLoadedFromPreferencesLocked()
            alertPlayer.stop()
            cancelAlarmAutoStop()
            _alarmIssueMessage.value = null
            val current = _state.value
            if (!current.isActive) {
                RestTimerService.stop(context)
                return
            }
            val nextStatus = if (current.expiredUnacknowledged) {
                RestTimerStatus.ALARM_MUTED
            } else {
                current.resolvedStatus
            }
            val next = current.copy(
                isMuted = true,
                status = nextStatus,
                alarmEndsAtEpochMillis = 0L
            )
            _state.value = next
            preferences.saveRestTimerState(next)
            if (current.expiredUnacknowledged) {
                RestTimerService.stop(context)
                RestTimerNotifications.showExpiredNotification(
                    context = context,
                    exerciseLabel = next.exerciseLabel,
                    sessionId = next.sessionId,
                    alarmStatus = RestTimerStatus.ALARM_MUTED
                )
            } else {
                val now = nowMillisProvider()
                RestTimerNotifications.showOngoingNotification(
                    context = context,
                    exerciseLabel = next.exerciseLabel,
                    remainingSeconds = next.remainingSeconds(now),
                    isPaused = next.isPaused,
                    sessionId = next.sessionId,
                    endEpochMillis = next.endEpochMillis,
                    isMuted = true,
                    nowEpochMillis = now
                )
            }
        }
    }

    /**
     * Stops alarm sound and vibration automatically after the 10-second maximum window.
     * Crucially does NOT mark the rest card as thrown or completed.
     */
    suspend fun handleAlarmAutoStopped(expectedAlarmEndMillis: Long = 0L) {
        transitionMutex.withLock {
            ensureLoadedFromPreferencesLocked()
            val current = _state.value
            if (!current.isActive || !current.expiredUnacknowledged) return
            if (expectedAlarmEndMillis > 0L && current.alarmEndsAtEpochMillis > 0L &&
                current.alarmEndsAtEpochMillis != expectedAlarmEndMillis
            ) {
                return
            }
            if (current.resolvedStatus != RestTimerStatus.ALARM_ACTIVE) return

            alertPlayer.stop()
            cancelAlarmAutoStop()
            val next = current.copy(
                status = RestTimerStatus.ALARM_AUTO_STOPPED,
                alarmEndsAtEpochMillis = 0L
            )
            _state.value = next
            preferences.saveRestTimerState(next)
            RestTimerNotifications.showExpiredNotification(
                context = context,
                exerciseLabel = next.exerciseLabel,
                sessionId = next.sessionId,
                alarmStatus = RestTimerStatus.ALARM_AUTO_STOPPED,
                issueMessage = _alarmIssueMessage.value
            )
            RestTimerService.stop(context)
        }
    }

    fun dismissFocusOverlay() {
        skipRest()
    }

    fun onAppEnteredForeground() {
        scope.launch { onAppEnteredForegroundAsync() }
    }

    suspend fun onAppEnteredForegroundAsync() {
        transitionMutex.withLock {
            ensureLoadedFromPreferencesLocked()
            val current = _state.value
            if (!current.isActive) return
            val now = nowMillisProvider()

            // If timer reached zero while app was backgrounded, handle immediately
            if (!current.isPaused && !current.expiredUnacknowledged && current.endEpochMillis in 1..now) {
                handleTimerReachedZeroLocked(expectedEndMillis = current.endEpochMillis)
                return
            }

            // If the 10s alarm window elapsed while backgrounded, force stop & sync state
            if (current.expiredUnacknowledged &&
                current.resolvedStatus == RestTimerStatus.ALARM_ACTIVE &&
                current.alarmEndsAtEpochMillis in 1..now
            ) {
                alertPlayer.stop()
                cancelAlarmAutoStop()
                RestTimerService.stop(context)
                val stopped = current.copy(
                    status = RestTimerStatus.ALARM_AUTO_STOPPED,
                    alarmEndsAtEpochMillis = 0L
                )
                _state.value = stopped
                preferences.saveRestTimerState(stopped)
            }

            val latest = _state.value
            if (latest.expiredUnacknowledged) {
                if (latest.resolvedStatus != RestTimerStatus.ALARM_ACTIVE) {
                    RestTimerNotifications.cancelExpiredNotification(context)
                }
                if (latest.focusExpiresAtEpochMillis == 0L) {
                    val settings = preferences.getSettingsSnapshot()
                    if (settings.focusPeriodSeconds > 0) {
                        val focusEnd = now + settings.focusPeriodSeconds * 1000L
                        val next = latest.copy(focusExpiresAtEpochMillis = focusEnd)
                        _state.value = next
                        preferences.saveRestTimerState(next)
                    }
                }
            }
        }
    }

    suspend fun handleTimerReachedZero(expectedEndMillis: Long = 0L) {
        transitionMutex.withLock {
            ensureLoadedFromPreferencesLocked()
            handleTimerReachedZeroLocked(expectedEndMillis)
        }
    }

    private suspend fun handleTimerReachedZeroLocked(expectedEndMillis: Long = 0L) {
        val current = _state.value
        if (!current.isActive || current.isPaused || current.expiredUnacknowledged) return
        if (expectedEndMillis > 0L && current.endEpochMillis != expectedEndMillis) return
        val expiringEndMillis = current.endEpochMillis
        if (expiringEndMillis > 0L && expiryHandledForEndMillis == expiringEndMillis) return
        expiryHandledForEndMillis = expiringEndMillis

        cancelExpiryAlarm()
        inProcessWatcherJob?.cancel()
        inProcessWatcherJob = null
        RestTimerNotifications.cancelOngoingNotification(context)

        val settings = preferences.getSettingsSnapshot()
        val now = nowMillisProvider()
        val inForeground = isAppInForeground()
        val shouldPlayAlarm = !current.isMuted && (settings.alarmSoundEnabled || settings.vibrationEnabled)
        val alarmEndsAt = if (shouldPlayAlarm) now + REST_ALARM_MAX_DURATION_MS else 0L
        val alarmStatus = when {
            current.isMuted -> RestTimerStatus.ALARM_MUTED
            shouldPlayAlarm -> RestTimerStatus.ALARM_ACTIVE
            else -> RestTimerStatus.ALARM_AUTO_STOPPED
        }

        val focusEnd = if (inForeground) {
            if (settings.focusPeriodSeconds > 0) now + settings.focusPeriodSeconds * 1000L else 0L
        } else {
            0L
        }

        val next = current.copy(
            expiredUnacknowledged = true,
            focusExpiresAtEpochMillis = focusEnd,
            endEpochMillis = 0L,
            status = alarmStatus,
            alarmStartedAtEpochMillis = if (shouldPlayAlarm) now else 0L,
            alarmEndsAtEpochMillis = alarmEndsAt
        )
        _state.value = next
        preferences.saveRestTimerState(next)

        if (shouldPlayAlarm) {
            scheduleAlarmAutoStop(alarmEndsAt)
            // Start alarm sound & vibration synchronously BEFORE returning from BroadcastReceiver
            val result = alertPlayer.playAlert(
                vibrationEnabled = settings.vibrationEnabled,
                soundEnabled = settings.alarmSoundEnabled,
                maxDurationMs = REST_ALARM_MAX_DURATION_MS,
                onAutoStopped = {
                    scope.launch { handleAlarmAutoStopped(expectedAlarmEndMillis = alarmEndsAt) }
                }
            )
            _alarmIssueMessage.value = result.issueMessage
        } else {
            _alarmIssueMessage.value = null
            RestTimerService.stop(context)
        }

        if (!inForeground) {
            val wakeLockScreen = RestTimerNotifications.isDeviceLockedOrScreenOff(context)
            if (next.sessionId > 0L && next.restCardId > 0L) {
                _pendingReturnRestCard.value = next.sessionId to next.restCardId
            }

            val shouldAttemptAutoReturn = settings.autoReturnOnRestEnd &&
                (expiringEndMillis <= 0L || autoReturnLaunchedForEndMillis != expiringEndMillis)
            var launchedDirectly = false
            if (shouldAttemptAutoReturn) {
                autoReturnLaunchedForEndMillis = expiringEndMillis
                launchedDirectly = autoReturnLauncher(
                    next.sessionId,
                    next.restCardId,
                    wakeLockScreen
                )
            }
            directLaunchSucceededForCurrentExpiry = launchedDirectly

            val shouldAttachFsi = settings.autoReturnOnRestEnd &&
                (!launchedDirectly || wakeLockScreen)

            RestTimerNotifications.showExpiredNotification(
                context = context,
                exerciseLabel = next.exerciseLabel,
                sessionId = next.sessionId,
                alarmStatus = alarmStatus,
                issueMessage = _alarmIssueMessage.value,
                restCardId = next.restCardId,
                wakeLockScreen = wakeLockScreen,
                attachFullScreenIntent = shouldAttachFsi
            )
            if (shouldPlayAlarm) {
                // Keep foreground service alive for the 10-second ringing window
                RestTimerService.startAlarmRinging(context)
            }
        } else if (shouldPlayAlarm) {
            directLaunchSucceededForCurrentExpiry = false
            // Promote existing ongoing foreground service to expired alert state during ringing
            // only if notifications are permitted, avoiding silent background kills on lock.
            RestTimerService.startAlarmRinging(context)
        } else {
            directLaunchSucceededForCurrentExpiry = false
        }
    }

    private fun startInProcessWatcher() {
        inProcessWatcherJob?.cancel()
        inProcessWatcherJob = scope.launch {
            while (true) {
                val current = _state.value
                if (!current.isActive || current.isPaused || current.expiredUnacknowledged) break
                val waitMs = (current.endEpochMillis - nowMillisProvider()).coerceAtLeast(0L)
                if (waitMs <= 0L) {
                    handleTimerReachedZero(expectedEndMillis = current.endEpochMillis)
                    break
                }
                delay(waitMs.coerceAtMost(5_000L))
            }
        }
    }

    private fun scheduleExpiryAlarm(triggerAtMillis: Long) {
        scheduleExactOrFallback(triggerAtMillis, expiryAlarmPendingIntent(triggerAtMillis))
    }

    private fun cancelExpiryAlarm() {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(expiryAlarmPendingIntent(0L))
    }

    private fun scheduleAlarmAutoStop(triggerAtMillis: Long) {
        scheduleExactOrFallback(triggerAtMillis, autoStopAlarmPendingIntent(triggerAtMillis))
    }

    private fun cancelAlarmAutoStop() {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(autoStopAlarmPendingIntent(0L))
    }

    private fun scheduleExactOrFallback(triggerAtMillis: Long, pendingIntent: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        } catch (_: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        }
    }

    private fun expiryAlarmPendingIntent(endEpochMillis: Long): PendingIntent {
        val intent = Intent(context, RestTimerAlarmReceiver::class.java).apply {
            action = RestTimerNotifications.ACTION_TIMER_ALARM_EXPIRED
            putExtra(RestTimerNotifications.EXTRA_ALARM_END_EPOCH, endEpochMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            30,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun autoStopAlarmPendingIntent(alarmEndEpochMillis: Long): PendingIntent {
        val intent = Intent(context, RestTimerAlarmReceiver::class.java).apply {
            action = RestTimerNotifications.ACTION_ALARM_AUTO_STOP
            putExtra(RestTimerNotifications.EXTRA_ALARM_END_EPOCH, alarmEndEpochMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            31,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
