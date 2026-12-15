package app.liferpg.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.backup.ImportResult
import app.liferpg.core.data.settings.ThemePreference
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import java.time.LocalDate

private const val DEV_TOOLS_TAPS = 7

@Composable
fun SettingsScreen(
    appVersion: String,
    onBack: () -> Unit,
    onOpenCredits: () -> Unit,
    onOpenExternalApp: () -> Unit,
    onOpenDevTools: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    var confirmImport by rememberSaveable { mutableStateOf<String?>(null) }
    var versionTaps by rememberSaveable { mutableIntStateOf(0) }
    var confirmDanger by rememberSaveable { mutableIntStateOf(0) }
    val dangerDone by viewModel.dangerDone.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.export(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmImport = uri.toString()
    }
    val c = LifeRpgTheme.colors

    LrScaffold(title = stringResource(R.string.settings_title), onBack = onBack) { padding ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = LrSpacing.s24),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s24),
        ) {
            Section(stringResource(R.string.settings_language)) {
                val current = AppLanguage.current()
                LrSegmentedControl(
                    options = listOf(
                        AppLanguage.UK to stringResource(R.string.settings_language_uk),
                        AppLanguage.EN to stringResource(R.string.settings_language_en),
                    ),
                    selected = current,
                    onSelect = { AppLanguage.apply(it) },
                )
            }
            Section(stringResource(R.string.settings_theme)) {
                LrSegmentedControl(
                    options = listOf(
                        ThemePreference.SYSTEM to stringResource(R.string.settings_theme_system),
                        ThemePreference.DARK to stringResource(R.string.settings_theme_dark),
                        ThemePreference.LIGHT to stringResource(R.string.settings_theme_light),
                    ),
                    selected = settings.theme,
                    onSelect = { viewModel.setTheme(it) },
                )
            }
            Section(stringResource(R.string.settings_game_day)) { RolloverSection(settings.dayRolloverHour, viewModel::setRolloverHour) }
            Section(stringResource(R.string.settings_notifications)) { NotificationsEntry(onOpenNotifications) }
            Section(stringResource(R.string.settings_widgets)) {
                Text(stringResource(R.string.settings_widgets_help), style = LifeRpgTheme.type.bodySmall, color = c.text)
            }
            Section(stringResource(R.string.settings_vacation)) { VacationSection(viewModel) }
            Section(stringResource(R.string.settings_currency)) { CurrencySection(viewModel) }
            Section(stringResource(R.string.settings_notes)) { NotesSection(viewModel) }
            Section(stringResource(R.string.settings_backup)) {
                Text(stringResource(R.string.settings_backup_hint), style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
                LrListRow(stringResource(R.string.settings_backup_export), leading = LrIcon.Backup, onClick = {
                    exportLauncher.launch("life-rpg-backup-${LocalDate.now()}.json")
                })
                LrListRow(stringResource(R.string.settings_backup_import), leading = LrIcon.Backup, onClick = {
                    importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                })
                BackupStatusToast(backupStatus)
            }
            Section(stringResource(R.string.settings_external_app)) {
                LrListRow(
                    settings.externalAppPackage ?: stringResource(R.string.settings_external_app_none),
                    leading = LrIcon.Crypto,
                    onClick = onOpenExternalApp,
                )
            }
            Section(stringResource(R.string.settings_about)) {
                LrListRow(stringResource(R.string.settings_credits), leading = LrIcon.Info, onClick = onOpenCredits)
                Text(
                    stringResource(R.string.settings_version, appVersion),
                    style = LifeRpgTheme.type.counterTiny,
                    color = c.textMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = LrSpacing.touchMin)
                        .clickable(role = Role.Button) {
                            versionTaps += 1
                            if (versionTaps >= DEV_TOOLS_TAPS) {
                                versionTaps = 0
                                onOpenDevTools()
                            }
                        }
                        .padding(vertical = LrSpacing.s12),
                )
            }
            Section(stringResource(R.string.settings_danger)) {
                DangerSection(onResetHero = { confirmDanger = 1 }, onResetAll = { confirmDanger = 2 }, heroResetDone = dangerDone)
            }
        }
    }

    when (confirmDanger) {
        1 -> LrDialog(
            title = stringResource(R.string.settings_reset_hero),
            body = stringResource(R.string.settings_reset_hero_body),
            confirmText = stringResource(R.string.settings_reset_hero_yes),
            onConfirm = { viewModel.resetHero(); confirmDanger = 0 },
            dismissText = stringResource(R.string.settings_cancel),
            onDismiss = { confirmDanger = 0 },
            destructive = true,
            icon = LrIcon.Delete,
        )
        2 -> LrDialog(
            title = stringResource(R.string.settings_reset_all),
            body = stringResource(R.string.settings_reset_all_body),
            confirmText = stringResource(R.string.settings_reset_all_yes),
            onConfirm = { confirmDanger = 0; viewModel.resetEverything { restartApp(context) } },
            dismissText = stringResource(R.string.settings_cancel),
            onDismiss = { confirmDanger = 0 },
            destructive = true,
            icon = LrIcon.Delete,
        )
    }

    confirmImport?.let { uriString ->
        LrDialog(
            title = stringResource(R.string.settings_import_confirm_title),
            body = stringResource(R.string.settings_import_confirm_body),
            confirmText = stringResource(R.string.settings_import_confirm_yes),
            onConfirm = { viewModel.import(uriString.toUri()); confirmImport = null },
            dismissText = stringResource(R.string.settings_cancel),
            onDismiss = { confirmImport = null },
            destructive = true,
            icon = LrIcon.Backup,
        )
    }
}

@Composable
private fun BackupStatusToast(status: BackupStatus) {
    when (status) {
        BackupStatus.Idle -> Unit
        BackupStatus.Working -> LrToast(stringResource(R.string.settings_backup_working), LrToastKind.Info)
        BackupStatus.Exported -> LrToast(stringResource(R.string.settings_backup_exported), LrToastKind.Success)
        is BackupStatus.Imported -> {
            val base = pluralStringResource(R.plurals.settings_backup_imported, status.sections, status.sections)
            LrToast(if (status.newerSchema) base + "\n" + stringResource(R.string.settings_backup_newer) else base, LrToastKind.Success)
        }
        is BackupStatus.Failed -> LrToast(
            stringResource(
                when (status.reason) {
                    ImportResult.Reason.NOT_A_BACKUP -> R.string.settings_backup_err_not_backup
                    ImportResult.Reason.CORRUPT -> R.string.settings_backup_err_corrupt
                    else -> R.string.settings_backup_err_io
                },
            ),
            LrToastKind.Error,
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        LrSectionLabel(title)
        LrCardColumn(Modifier.fillMaxWidth(), spacing = LrSpacing.s8) { content() }
    }
}

/** Entry to Settings → Notifications, with a non-blocking hint when notifications are off. */
@Composable
private fun NotificationsEntry(open: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val enabled = androidx.compose.runtime.remember(tick) { androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() }
    LrListRow(
        stringResource(R.string.settings_notifications_open),
        subtitle = if (enabled) stringResource(R.string.settings_notifications_on) else stringResource(R.string.settings_notifications_off_hint),
        leading = app.liferpg.core.design.icon.LrIcon.Clock,
        onClick = open,
    )
}

/** Game day end hour (spec §9): 00:00–06:00, applies from the next rollover. */
@Composable
private fun RolloverSection(hour: Int, onSet: (Int) -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_rollover, "%02d:00".format(hour)), style = t.body, color = c.text, modifier = Modifier.weight(1f))
            app.liferpg.core.design.component.LrIconButton(LrIcon.Back, stringResource(R.string.settings_rollover_earlier), { onSet(hour - 1) }, enabled = hour > 0)
            app.liferpg.core.design.component.LrIconButton(LrIcon.Plus, stringResource(R.string.settings_rollover_later), { onSet(hour + 1) }, enabled = hour < 6)
        }
        Text(stringResource(R.string.settings_rollover_hint), style = t.bodySmall, color = c.textMuted)
    }
}

@Composable
private fun DangerSection(onResetHero: () -> Unit, onResetAll: () -> Unit, heroResetDone: Boolean) {
    val c = LifeRpgTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Text(stringResource(R.string.settings_danger_hint), style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
        app.liferpg.core.design.component.LrDangerButton(stringResource(R.string.settings_reset_hero), onResetHero, Modifier.fillMaxWidth())
        if (heroResetDone) Text(stringResource(R.string.settings_reset_hero_done), style = LifeRpgTheme.type.bodySmall, color = c.success)
        app.liferpg.core.design.component.LrDangerButton(stringResource(R.string.settings_reset_all), onResetAll, Modifier.fillMaxWidth())
    }
}

private fun restartApp(context: android.content.Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
    context.startActivity(intent)
    Runtime.getRuntime().exit(0)
}
