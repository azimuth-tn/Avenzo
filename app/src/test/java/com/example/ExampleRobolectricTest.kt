package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.UserPreferencesRepository
import com.example.timer.RestTimerNotifications
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("AVENZO", appName)
  }

  @Test
  fun `buildReturnToWorkoutIntent sets new task flag and workout extras`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val intent = RestTimerNotifications.buildReturnToWorkoutIntent(context, sessionId = 42L)

    assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    assertTrue(intent.getBooleanExtra(RestTimerNotifications.EXTRA_OPEN_ACTIVE_WORKOUT, false))
    assertEquals(42L, intent.getLongExtra(RestTimerNotifications.EXTRA_WORKOUT_SESSION_ID, -1L))
  }

  @Test
  fun `autoReturnOnRestEnd defaults true and persists updates`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = UserPreferencesRepository(context)

    assertTrue(prefs.getSettingsSnapshot().autoReturnOnRestEnd)
    prefs.setAutoReturnOnRestEnd(false)
    assertFalse(prefs.getSettingsSnapshot().autoReturnOnRestEnd)
    prefs.setAutoReturnOnRestEnd(true)
    assertTrue(prefs.getSettingsSnapshot().autoReturnOnRestEnd)
  }
}
