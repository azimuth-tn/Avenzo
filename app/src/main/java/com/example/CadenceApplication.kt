package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.WorkoutRepository
import com.example.timer.RestTimerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CadenceApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: CadenceDatabase
        private set

    lateinit var preferences: UserPreferencesRepository
        private set

    lateinit var repository: WorkoutRepository
        private set

    lateinit var restTimerController: RestTimerController
        private set

    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    private var startedActivityCount = 0

    override fun onCreate() {
        super.onCreate()
        database = CadenceDatabase.getInstance(this)
        preferences = UserPreferencesRepository(this)
        repository = WorkoutRepository(database, database.workoutDao(), preferences)
        restTimerController = RestTimerController(
            context = this,
            preferences = preferences,
            scope = applicationScope,
            isAppInForeground = { _isAppInForeground.value }
        )

        applicationScope.launch {
            repository.ensureSeeded()
            restTimerController.restoreOnProcessStart()
        }

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
                _isAppInForeground.value = startedActivityCount > 0
                restTimerController.onAppEnteredForeground()
            }

            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                _isAppInForeground.value = startedActivityCount > 0
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
