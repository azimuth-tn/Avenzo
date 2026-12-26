package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.ActiveRestTimerState
import com.example.domain.AppThemeMode
import com.example.domain.RestTimerStatus
import com.example.domain.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.cadenceDataStore: DataStore<Preferences> by preferencesDataStore(name = "cadence_prefs")

class UserPreferencesRepository(private val context: Context) {

    private val syncPrefs by lazy {
        context.getSharedPreferences("cadence_theme_sync", Context.MODE_PRIVATE)
    }

    private object Keys {
        val DEFAULT_REST_SECONDS = intPreferencesKey("default_rest_seconds")
        val FOCUS_PERIOD_SECONDS = intPreferencesKey("focus_period_seconds")
        val ALARM_SOUND_ENABLED = booleanPreferencesKey("alarm_sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val AUTO_RETURN_ON_REST_END = booleanPreferencesKey("auto_return_on_rest_end")
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HAS_SEEDED_DATA = booleanPreferencesKey("has_seeded_initial_data")

        // Active rest timer persistence for process recreation & lock-screen recovery
        val REST_SESSION_ID = longPreferencesKey("rest_session_id")
        val REST_EXERCISE_LABEL = stringPreferencesKey("rest_exercise_label")
        val REST_TOTAL_SECONDS = intPreferencesKey("rest_total_seconds")
        val REST_START_EPOCH_MILLIS = longPreferencesKey("rest_start_epoch_millis")
        val REST_END_EPOCH_MILLIS = longPreferencesKey("rest_end_epoch_millis")
        val REST_CARD_ID = longPreferencesKey("rest_card_id")
        val REST_IS_PAUSED = booleanPreferencesKey("rest_is_paused")
        val REST_PAUSED_REMAINING = intPreferencesKey("rest_paused_remaining")
        val REST_IS_MUTED = booleanPreferencesKey("rest_is_muted")
        val REST_EXPIRED_UNACK = booleanPreferencesKey("rest_expired_unack")
        val REST_FOCUS_EXPIRES_EPOCH = longPreferencesKey("rest_focus_expires_epoch")
        val REST_STATUS = stringPreferencesKey("rest_status")
        val REST_ALARM_STARTED_EPOCH = longPreferencesKey("rest_alarm_started_epoch")
        val REST_ALARM_ENDS_EPOCH = longPreferencesKey("rest_alarm_ends_epoch")
    }

    val userSettings: Flow<UserSettings> = context.cadenceDataStore.data.map { prefs ->
        UserSettings(
            defaultRestSeconds = (prefs[Keys.DEFAULT_REST_SECONDS] ?: 90).coerceIn(15, 600),
            focusPeriodSeconds = (prefs[Keys.FOCUS_PERIOD_SECONDS] ?: 15).coerceIn(0, 60),
            alarmSoundEnabled = prefs[Keys.ALARM_SOUND_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            autoReturnOnRestEnd = prefs[Keys.AUTO_RETURN_ON_REST_END] ?: true,
            weightUnit = prefs[Keys.WEIGHT_UNIT] ?: "kg",
            themeMode = AppThemeMode.fromString(prefs[Keys.THEME_MODE])
        )
    }

    fun getInitialThemeModeSync(): AppThemeMode {
        return AppThemeMode.fromString(syncPrefs.getString("theme_mode", AppThemeMode.SYSTEM.name))
    }

    val activeRestTimer: Flow<ActiveRestTimerState> = context.cadenceDataStore.data.map { prefs ->
        ActiveRestTimerState(
            sessionId = prefs[Keys.REST_SESSION_ID] ?: 0L,
            exerciseLabel = prefs[Keys.REST_EXERCISE_LABEL] ?: "",
            totalSeconds = prefs[Keys.REST_TOTAL_SECONDS] ?: 0,
            startEpochMillis = prefs[Keys.REST_START_EPOCH_MILLIS] ?: 0L,
            endEpochMillis = prefs[Keys.REST_END_EPOCH_MILLIS] ?: 0L,
            restCardId = prefs[Keys.REST_CARD_ID] ?: 0L,
            isPaused = prefs[Keys.REST_IS_PAUSED] ?: false,
            pausedRemainingSeconds = prefs[Keys.REST_PAUSED_REMAINING] ?: 0,
            isMuted = prefs[Keys.REST_IS_MUTED] ?: false,
            expiredUnacknowledged = prefs[Keys.REST_EXPIRED_UNACK] ?: false,
            focusExpiresAtEpochMillis = prefs[Keys.REST_FOCUS_EXPIRES_EPOCH] ?: 0L,
            status = RestTimerStatus.fromString(prefs[Keys.REST_STATUS]),
            alarmStartedAtEpochMillis = prefs[Keys.REST_ALARM_STARTED_EPOCH] ?: 0L,
            alarmEndsAtEpochMillis = prefs[Keys.REST_ALARM_ENDS_EPOCH] ?: 0L
        )
    }

    suspend fun getSettingsSnapshot(): UserSettings = userSettings.first()

    suspend fun getActiveRestSnapshot(): ActiveRestTimerState = activeRestTimer.first()

    suspend fun hasSeededInitialData(): Boolean {
        return context.cadenceDataStore.data.first()[Keys.HAS_SEEDED_DATA] ?: false
    }

    suspend fun markInitialDataSeeded() {
        context.cadenceDataStore.edit { it[Keys.HAS_SEEDED_DATA] = true }
    }

    suspend fun setDefaultRestSeconds(seconds: Int) {
        context.cadenceDataStore.edit { it[Keys.DEFAULT_REST_SECONDS] = seconds.coerceIn(15, 600) }
    }

    suspend fun setFocusPeriodSeconds(seconds: Int) {
        context.cadenceDataStore.edit { it[Keys.FOCUS_PERIOD_SECONDS] = seconds.coerceIn(0, 60) }
    }

    suspend fun setAlarmSoundEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit { it[Keys.ALARM_SOUND_ENABLED] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }
    }

    suspend fun setAutoReturnOnRestEnd(enabled: Boolean) {
        context.cadenceDataStore.edit { it[Keys.AUTO_RETURN_ON_REST_END] = enabled }
    }

    suspend fun setWeightUnit(unit: String) {
        context.cadenceDataStore.edit { it[Keys.WEIGHT_UNIT] = if (unit == "lb") "lb" else "kg" }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        syncPrefs.edit().putString("theme_mode", mode.name).apply()
        context.cadenceDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun saveRestTimerState(state: ActiveRestTimerState) {
        context.cadenceDataStore.edit { prefs ->
            prefs[Keys.REST_SESSION_ID] = state.sessionId
            prefs[Keys.REST_EXERCISE_LABEL] = state.exerciseLabel
            prefs[Keys.REST_TOTAL_SECONDS] = state.totalSeconds
            prefs[Keys.REST_START_EPOCH_MILLIS] = state.startEpochMillis
            prefs[Keys.REST_END_EPOCH_MILLIS] = state.endEpochMillis
            prefs[Keys.REST_CARD_ID] = state.restCardId
            prefs[Keys.REST_IS_PAUSED] = state.isPaused
            prefs[Keys.REST_PAUSED_REMAINING] = state.pausedRemainingSeconds
            prefs[Keys.REST_IS_MUTED] = state.isMuted
            prefs[Keys.REST_EXPIRED_UNACK] = state.expiredUnacknowledged
            prefs[Keys.REST_FOCUS_EXPIRES_EPOCH] = state.focusExpiresAtEpochMillis
            prefs[Keys.REST_STATUS] = state.status.name
            prefs[Keys.REST_ALARM_STARTED_EPOCH] = state.alarmStartedAtEpochMillis
            prefs[Keys.REST_ALARM_ENDS_EPOCH] = state.alarmEndsAtEpochMillis
        }
    }

    suspend fun clearRestTimerState() {
        context.cadenceDataStore.edit { prefs ->
            prefs.remove(Keys.REST_SESSION_ID)
            prefs.remove(Keys.REST_EXERCISE_LABEL)
            prefs.remove(Keys.REST_TOTAL_SECONDS)
            prefs.remove(Keys.REST_START_EPOCH_MILLIS)
            prefs.remove(Keys.REST_END_EPOCH_MILLIS)
            prefs.remove(Keys.REST_CARD_ID)
            prefs.remove(Keys.REST_IS_PAUSED)
            prefs.remove(Keys.REST_PAUSED_REMAINING)
            prefs.remove(Keys.REST_IS_MUTED)
            prefs.remove(Keys.REST_EXPIRED_UNACK)
            prefs.remove(Keys.REST_FOCUS_EXPIRES_EPOCH)
            prefs.remove(Keys.REST_STATUS)
            prefs.remove(Keys.REST_ALARM_STARTED_EPOCH)
            prefs.remove(Keys.REST_ALARM_ENDS_EPOCH)
        }
    }
}
