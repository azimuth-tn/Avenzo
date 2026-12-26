package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.AppThemeMode
import com.example.domain.Formatters
import com.example.domain.UserSettings
import com.example.timer.RestTimerNotifications
import com.example.ui.components.AvenzoBrandBadge
import com.example.ui.components.AvenzoConfirmationDialog
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceModalDialog
import com.example.ui.components.CadenceModalHeader
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferences: UserPreferencesRepository
) : ViewModel() {

    val settings: StateFlow<UserSettings> = preferences.userSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserSettings()
    )

    fun setDefaultRestSeconds(seconds: Int) {
        viewModelScope.launch { preferences.setDefaultRestSeconds(seconds) }
    }

    fun setFocusPeriodSeconds(seconds: Int) {
        viewModelScope.launch { preferences.setFocusPeriodSeconds(seconds) }
    }

    fun setAlarmSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAlarmSoundEnabled(enabled) }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setVibrationEnabled(enabled) }
    }

    fun setAutoReturnOnRestEnd(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoReturnOnRestEnd(enabled) }
    }

    fun setWeightUnit(unit: String) {
        viewModelScope.launch { preferences.setWeightUnit(unit) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    class Factory(private val preferences: UserPreferencesRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(preferences) as T
        }
    }
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val semantic = LocalCadenceSemanticColors.current

    var hasNotificationPermission by remember {
        mutableStateOf(RestTimerNotifications.hasNotificationPermission(context))
    }
    var canScheduleExactAlarms by remember {
        mutableStateOf(RestTimerNotifications.canScheduleExactAlarms(context))
    }
    var canAutoReturnOverApps by remember {
        mutableStateOf(RestTimerNotifications.canAutoReturnOverApps(context))
    }
    var canUseFullScreenIntent by remember {
        mutableStateOf(RestTimerNotifications.canUseFullScreenIntent(context))
    }
    var showExactAlarmRationale by remember { mutableStateOf(false) }
    var showOverlayRationale by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = RestTimerNotifications.hasNotificationPermission(context)
                canScheduleExactAlarms = RestTimerNotifications.canScheduleExactAlarms(context)
                canAutoReturnOverApps = RestTimerNotifications.canAutoReturnOverApps(context)
                canUseFullScreenIntent = RestTimerNotifications.canUseFullScreenIntent(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "settings_header") {
                    Column {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Rest timer, alerts, and system behavior",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Appearance & Units
                item(key = "appearance_units") {
                    SettingsSection(title = "Appearance & Units") {
                        val systemDark = isSystemInDarkTheme()
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column {
                                Text("Theme", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = when (settings.themeMode) {
                                        AppThemeMode.LIGHT -> "Always light"
                                        AppThemeMode.DARK -> "Always dark"
                                        AppThemeMode.SYSTEM -> "Follows Android appearance (${if (systemDark) "Dark" else "Light"} active)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        Triple(AppThemeMode.LIGHT, "Light", Icons.Outlined.LightMode),
                                        Triple(AppThemeMode.DARK, "Dark", Icons.Outlined.DarkMode),
                                        Triple(AppThemeMode.SYSTEM, "System", Icons.Outlined.Contrast)
                                    ).forEach { (mode, label, icon) ->
                                        val selected = settings.themeMode == mode
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 46.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .clickable { viewModel.setThemeMode(mode) }
                                                .testTag("theme_mode_${mode.name.lowercase()}"),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainer,
                                            shape = RoundedCornerShape(9.dp),
                                            border = if (selected) {
                                                BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                                            } else null
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = if (selected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Weight unit", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Display unit across planner and Workout Zone",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                listOf("kg", "lb").forEach { unit ->
                                    val selected = settings.weightUnit == unit
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceContainer
                                            )
                                            .clickable { viewModel.setWeightUnit(unit) }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                            .testTag("unit_${unit}_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = unit,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Timer & Focus Period
                item(key = "timer_focus") {
                    SettingsSection(title = "Timer & Focus") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Default rest duration", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Applied when adding new exercises",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = { viewModel.setDefaultRestSeconds(settings.defaultRestSeconds - 15) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease default rest")
                                }
                                Text(
                                    text = Formatters.formatRestShort(settings.defaultRestSeconds),
                                    style = NumericTextStyles.metricMedium,
                                    modifier = Modifier.testTag("settings_default_rest_value")
                                )
                                IconButton(
                                    onClick = { viewModel.setDefaultRestSeconds(settings.defaultRestSeconds + 15) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase default rest")
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("In-app focus period", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Calm transition overlay shown inside AVENZO when a rest timer completes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0, 10, 15, 20, 30).forEach { sec ->
                                    val selected = settings.focusPeriodSeconds == sec
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceContainer
                                            )
                                            .clickable { viewModel.setFocusPeriodSeconds(sec) }
                                            .testTag("focus_period_$sec"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (sec == 0) "Off" else "${sec}s",
                                            style = NumericTextStyles.metricSmall,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-return when rest ends", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = when {
                                        settings.autoReturnOnRestEnd && canAutoReturnOverApps ->
                                            "Active — brings AVENZO back in front of other apps when rest finishes."
                                        settings.autoReturnOnRestEnd ->
                                            "Needs Display over other apps permission to switch back from other apps."
                                        else ->
                                            "Off — sends a rest-complete notification instead of switching apps."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (settings.autoReturnOnRestEnd && !canAutoReturnOverApps) {
                                        semantic.warningTone
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = settings.autoReturnOnRestEnd,
                                onCheckedChange = { enabled ->
                                    viewModel.setAutoReturnOnRestEnd(enabled)
                                    if (enabled && !RestTimerNotifications.canAutoReturnOverApps(context)) {
                                        showOverlayRationale = true
                                    }
                                },
                                modifier = Modifier.testTag("settings_auto_return_switch")
                            )
                        }
                    }
                }

                // Alert Feedback
                item(key = "alert_feedback") {
                    SettingsSection(title = "Alert Feedback") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Vibration", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Triggers vibration-first pulse when rest finishes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.vibrationEnabled,
                                onCheckedChange = viewModel::setVibrationEnabled,
                                modifier = Modifier.testTag("settings_vibration_switch")
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Alarm sound", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Respects system alarm volume and Do Not Disturb",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.alarmSoundEnabled,
                                onCheckedChange = viewModel::setAlarmSoundEnabled,
                                modifier = Modifier.testTag("settings_sound_switch")
                            )
                        }
                    }
                }

                // Android Permissions & Platform Status
                item(key = "system_capabilities") {
                    SettingsSection(title = "Alert Reliability & Permissions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notifications", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (hasNotificationPermission) {
                                        "Enabled — background and lock-screen rest alerts can display."
                                    } else {
                                        "Disabled — background rest alerts cannot be shown."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasNotificationPermission) semantic.successTone
                                    else MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            if (!hasNotificationPermission) {
                                OutlinedButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Allow")
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        }
                                        context.startActivity(intent)
                                    }
                                ) {
                                    Text("Manage")
                                }
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Exact alarm timing", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (canScheduleExactAlarms) {
                                            "Granted — rest timers fire on the exact second while locked."
                                        } else {
                                            "Fallback active — Android may delay background timers slightly."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (canScheduleExactAlarms) semantic.successTone
                                        else semantic.warningTone
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { showExactAlarmRationale = true },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(if (canScheduleExactAlarms) "Review" else "Enable")
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Display over other apps", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (canAutoReturnOverApps) {
                                        "Granted — AVENZO can return automatically when rest ends in another app."
                                    } else {
                                        "Required so AVENZO can pull you back automatically while using another app."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when {
                                        canAutoReturnOverApps -> semantic.successTone
                                        settings.autoReturnOnRestEnd -> semantic.warningTone
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { showOverlayRationale = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("settings_overlay_permission_button")
                            ) {
                                Text(if (canAutoReturnOverApps) "Review" else "Allow")
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Full-screen alerts", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (canUseFullScreenIntent) {
                                            "Granted — AVENZO can wake the lock screen automatically when rest ends."
                                        } else {
                                            "Recommended on Android 14+ so rest alerts can appear over the lock screen."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (canUseFullScreenIntent) semantic.successTone
                                        else semantic.warningTone
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = { RestTimerNotifications.openFullScreenIntentSettings(context) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("settings_fullscreen_intent_button")
                                ) {
                                    Text(if (canUseFullScreenIntent) "Review" else "Allow")
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "When Display over other apps is granted and Auto-return is enabled, AVENZO automatically opens your active workout card as soon as rest reaches 00:00 — even from another app. Full-screen alerts handle lock-screen wake on Android 14+.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // About AVENZO
                item(key = "about_avenzo") {
                    val versionName = remember(context) {
                        try {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(context.packageName, 0)?.versionName
                                ?.takeIf { it.isNotBlank() } ?: "1.0"
                        } catch (_: Exception) {
                            "1.0"
                        }
                    }
                    SettingsSection(title = "About") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_about_avenzo_card"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AvenzoBrandBadge(
                                size = 44.dp,
                                cornerRadius = 12.dp,
                                contentDescription = "AVENZO"
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "AVENZO",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                    lineHeight = 20.sp,
                                    letterSpacing = 2.2.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Quiet precision training planner & rest timer",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = "v$versionName",
                                    style = NumericTextStyles.metricSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExactAlarmRationale && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AvenzoConfirmationDialog(
            title = "Exact alarm access",
            message = "Alarms & reminders lets AVENZO trigger your rest timer notification at the exact second when your screen is off.",
            eyebrow = "TIMING PRECISION",
            tone = AvenzoMessageTone.PERMISSION,
            calloutText = "Without this permission, Android delays notifications with battery-saving approximate alarms.",
            calloutTone = AvenzoMessageTone.INFO,
            confirmLabel = "Open settings",
            dismissLabel = "Not now",
            onConfirm = {
                showExactAlarmRationale = false
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            },
            onDismiss = { showExactAlarmRationale = false }
        )
    }

    if (showOverlayRationale) {
        AvenzoConfirmationDialog(
            title = "Auto-return permission",
            message = "Android blocks background apps from reopening automatically unless Display over other apps is allowed.",
            eyebrow = "WORKOUT RETURN",
            tone = AvenzoMessageTone.PERMISSION,
            calloutText = "AVENZO only uses this permission to return you to Workout Zone when a rest timer reaches zero.",
            calloutTone = AvenzoMessageTone.INFO,
            confirmLabel = "Open settings",
            dismissLabel = "Not now",
            onConfirm = {
                showOverlayRationale = false
                RestTimerNotifications.openOverlayPermissionSettings(context)
            },
            onDismiss = { showOverlayRationale = false }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}
