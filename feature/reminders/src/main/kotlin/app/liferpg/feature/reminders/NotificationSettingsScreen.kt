package app.liferpg.feature.reminders

import androidx.core.content.edit
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.liferpg.core.data.settings.NotificationPrefs
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.core.design.R as DR
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTertiaryButton
import app.liferpg.core.design.component.LrTimePickerDialog
import app.liferpg.core.design.component.LrToggle
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable data object NotificationSettingsRoute
@Serializable data object BatteryRoute
/** One-time explanation shown before the Android 13+ permission prompt. */
@Serializable data object NotificationIntroRoute

fun NavGraphBuilder.reminderScreens(onBack: () -> Unit, navigate: (Any) -> Unit) {
    composable<NotificationSettingsRoute> { NotificationSettingsScreen(onBack, navigate) }
    composable<BatteryRoute> { BatteryScreen(onBack) }
    composable<NotificationIntroRoute> { NotificationIntroScreen(onDone = onBack) }
}

@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val scheduler: ReminderScheduler,
    val notifier: Notifier,
) : ViewModel() {
    val prefs: StateFlow<NotificationPrefs> = settings.settings.map { it.notifications }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationPrefs())

    fun update(op: (NotificationPrefs) -> NotificationPrefs) {
        viewModelScope.launch { settings.setNotificationPrefs(op(prefs.value)) }
    }

    fun resync() { viewModelScope.launch { scheduler.syncAll() } }
    fun canExact() = scheduler.canExact()

    /** Sends one test notification right now (respects permission, not quiet hours). */
    fun test(name: String) = notifier.habitReminder("test", name)
}

internal fun Context.openAppNotificationSettings() {
    val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

internal fun Context.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT < 31) return
    try {
        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$packageName".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        openAppDetails()
    }
}

internal fun Context.openAppDetails() {
    runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Re-reads permission state whenever the screen comes back (the user may have changed it in system settings). */
@Composable
private fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    return tick
}

@Composable
fun NotificationSettingsScreen(onBack: () -> Unit, navigate: (Any) -> Unit, viewModel: NotificationSettingsViewModel = hiltViewModel()) {
    val p by viewModel.prefs.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val canPost = remember(tick) { viewModel.notifier.canPost() }
    val exact = remember(tick) { viewModel.canExact() }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) context.openAppNotificationSettings()
        viewModel.resync()
    }
    remember(tick) { viewModel.resync(); 0 }

    LrScaffold(title = stringResource(R.string.ns_title), onBack = onBack) { pad ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
            if (!canPost) {
                LrCardColumn(borderColor = c.warning, spacing = LrSpacing.s8) {
                    Text(stringResource(R.string.ns_off_title), style = t.bodyStrong, color = c.text)
                    Text(stringResource(R.string.ns_off_body), style = t.bodySmall, color = c.textMuted)
                    LrPrimaryButton(stringResource(R.string.ns_allow), {
                        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else context.openAppNotificationSettings()
                    }, icon = LrIcon.Check)
                }
            }
            if (!exact) {
                LrCardColumn(spacing = LrSpacing.s8) {
                    Text(stringResource(R.string.ns_exact_title), style = t.bodyStrong, color = c.text)
                    Text(stringResource(R.string.ns_exact_body), style = t.bodySmall, color = c.textMuted)
                    LrSecondaryButton(stringResource(R.string.ns_exact_allow), { context.openExactAlarmSettings() }, icon = LrIcon.Clock)
                }
            }
            LrSectionLabel(stringResource(R.string.ns_types))
            Toggle(stringResource(R.string.ns_habit_reminders), stringResource(R.string.ns_habit_reminders_hint), p.habitReminders) { v -> viewModel.update { it.copy(habitReminders = v) } }
            Toggle(stringResource(R.string.ns_checkin), stringResource(R.string.ns_checkin_hint), p.checkIn, time = p.checkInMinutes, onTime = { picking = "checkin" }) { v -> viewModel.update { it.copy(checkIn = v) } }
            Toggle(stringResource(R.string.ns_streak), stringResource(R.string.ns_streak_hint), p.streakRisk, time = p.streakRiskMinutes, onTime = { picking = "streak" }) { v -> viewModel.update { it.copy(streakRisk = v) } }
            Toggle(stringResource(R.string.ns_milestones), stringResource(R.string.ns_milestones_hint), p.quitMilestones) { v -> viewModel.update { it.copy(quitMilestones = v) } }
            Toggle(stringResource(R.string.ns_hp), stringResource(R.string.ns_hp_hint), p.lowHp) { v -> viewModel.update { it.copy(lowHp = v) } }
            Toggle(stringResource(R.string.ns_weekly), stringResource(R.string.ns_weekly_hint), p.weekly, time = p.weeklyMinutes, onTime = { picking = "weekly" }) { v -> viewModel.update { it.copy(weekly = v) } }
            if (p.weekly) {
                LrSegmentedControl(
                    listOf(6 to stringResource(R.string.ns_saturday), 7 to stringResource(R.string.ns_sunday), 1 to stringResource(R.string.ns_monday)),
                    p.weeklyDay, { d -> viewModel.update { it.copy(weeklyDay = d) } },
                )
            }

            LrSectionLabel(stringResource(R.string.ns_game))
            Toggle(stringResource(R.string.ns_game_toasts), stringResource(R.string.ns_game_toasts_hint), p.gameToasts) { v -> viewModel.update { it.copy(gameToasts = v) } }

            LrSectionLabel(stringResource(R.string.ns_quiet))
            Toggle(stringResource(R.string.ns_quiet_on), stringResource(R.string.ns_quiet_hint), p.quietHours) { v -> viewModel.update { it.copy(quietHours = v) } }
            if (p.quietHours) {
                Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    LrSecondaryButton(stringResource(R.string.ns_from, hhmm(p.quietStartMinutes)), { picking = "qstart" }, icon = LrIcon.Clock)
                    LrSecondaryButton(stringResource(R.string.ns_to, hhmm(p.quietEndMinutes)), { picking = "qend" }, icon = LrIcon.Clock)
                }
            }

            LrSectionLabel(stringResource(R.string.ns_more))
            LrTertiaryButton(stringResource(R.string.ns_system_channels), { context.openAppNotificationSettings() })
            LrTertiaryButton(stringResource(R.string.ns_battery_link), { navigate(BatteryRoute) })
            val testName = stringResource(R.string.ns_test_name)
            if (canPost) LrTertiaryButton(stringResource(R.string.ns_test), { viewModel.test(testName) })
        }
    }
    picking?.let { which ->
        val initial = when (which) {
            "checkin" -> p.checkInMinutes
            "streak" -> p.streakRiskMinutes
            "weekly" -> p.weeklyMinutes
            "qstart" -> p.quietStartMinutes
            else -> p.quietEndMinutes
        }
        LrTimePickerDialog(initial, stringResource(R.string.ns_pick_time), { m ->
            viewModel.update {
                when (which) {
                    "checkin" -> it.copy(checkInMinutes = m)
                    "streak" -> it.copy(streakRiskMinutes = m)
                    "weekly" -> it.copy(weeklyMinutes = m)
                    "qstart" -> it.copy(quietStartMinutes = m)
                    else -> it.copy(quietEndMinutes = m)
                }
            }
        }, { picking = null }, stringResource(DR.string.common_ok), stringResource(DR.string.common_cancel))
    }
}

fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

@Composable
private fun Toggle(title: String, hint: String, value: Boolean, time: Int? = null, onTime: (() -> Unit)? = null, onChange: (Boolean) -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s4)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = t.body, color = c.text)
                Text(hint, style = t.bodySmall, color = c.textMuted)
            }
            LrToggle(value, onChange, contentDescription = title)
        }
        if (value && time != null && onTime != null) LrSecondaryButton(hhmm(time), onTime, icon = LrIcon.Clock)
    }
}

/**
 * Samsung (One UI) puts rarely opened apps to sleep and can delay alarms and background work.
 * We explain it and link to the app's battery page; we do **not** request the
 * "ignore battery optimisation" permission (DECISIONS.md, Phase 5).
 */
@Composable
fun BatteryScreen(onBack: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val unrestricted = remember(tick) {
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
    }
    LrScaffold(title = stringResource(R.string.bat_title), onBack = onBack) { pad ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad).padding(bottom = LrSpacing.s32), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
            LrCardColumn(borderColor = if (unrestricted) c.success else c.outline, spacing = LrSpacing.s8) {
                Text(stringResource(if (unrestricted) R.string.bat_status_ok else R.string.bat_status_optimised), style = t.bodyStrong, color = c.text)
                Text(stringResource(R.string.bat_why), style = t.body, color = c.textMuted)
            }
            Text(stringResource(R.string.bat_steps_title), style = t.h3, color = c.text)
            Text(stringResource(R.string.bat_steps), style = t.body, color = c.text)
            LrPrimaryButton(stringResource(R.string.bat_open_app), { context.openAppDetails() }, Modifier.fillMaxWidth(), icon = LrIcon.Settings)
            LrSecondaryButton(stringResource(R.string.bat_open_list), {
                runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { context.openAppDetails() }
            }, Modifier.fillMaxWidth())
        }
    }
}

/** "Why notifications" screen shown once, before the system prompt (Android 13+). */
@Composable
fun NotificationIntroScreen(onDone: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onDone() }
    LrScaffold(title = stringResource(R.string.intro_title), onBack = onDone) { pad ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pad), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
            Text(stringResource(R.string.intro_body), style = t.body, color = c.text)
            Text(stringResource(R.string.intro_list), style = t.body, color = c.textMuted)
            Text(stringResource(R.string.intro_privacy), style = t.bodySmall, color = c.textMuted)
            LrPrimaryButton(stringResource(R.string.intro_allow), {
                if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else onDone()
            }, Modifier.fillMaxWidth(), icon = LrIcon.Check)
            LrSecondaryButton(stringResource(R.string.intro_later), onDone, Modifier.fillMaxWidth())
        }
    }
}

/** Shows the explanation screen once on Android 13+ when notifications aren't allowed yet. */
object NotificationIntro {
    fun shouldShow(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        if (granted || prefs.getBoolean(KEY, false)) return false
        prefs.edit { putBoolean(KEY, true) }
        return true
    }

    private const val KEY = "intro_shown"
}
