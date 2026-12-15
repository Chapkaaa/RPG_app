package app.liferpg.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.backup.BackupRepository
import app.liferpg.core.data.backup.ImportResult
import app.liferpg.core.data.game.GameRepository
import app.liferpg.game.DayRange
import app.liferpg.game.VacationCancelled
import app.liferpg.game.VacationScheduled
import kotlinx.coroutines.flow.map
import app.liferpg.core.data.settings.AppSettings
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.core.data.settings.ThemePreference
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface BackupStatus {
    data object Idle : BackupStatus
    data object Working : BackupStatus
    data object Exported : BackupStatus
    data class Imported(val sections: Int, val newerSchema: Boolean) : BackupStatus
    data class Failed(val reason: ImportResult.Reason?) : BackupStatus
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    private val backup: BackupRepository,
    private val danger: app.liferpg.core.data.danger.DangerZone,
    @ApplicationContext private val context: Context,
    private val game: GameRepository,
    private val finance: app.liferpg.core.data.finance.FinanceRepository,
    private val notes: app.liferpg.core.data.notes.NotesRepository,
) : ViewModel() {

    fun setNotesFolder(uri: String, name: String) = viewModelScope.launch { notes.setFolder(uri, name) }
    fun setDailyTemplate(template: String) = viewModelScope.launch { settingsRepo.setDailyTemplate(template) }

    fun setCurrency(base: String, ratesMicros: Map<String, Long>) = viewModelScope.launch { finance.setCurrency(base, ratesMicros) }

    /** Scheduled vacations (game days) and today's game day, from the hero state. */
    val vacations: StateFlow<Pair<java.time.LocalDate?, List<DayRange>>> = game.hero
        .map { h -> h?.today to h?.state?.vacations.orEmpty().sortedBy { it.from } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null to emptyList())

    fun scheduleVacation(from: java.time.LocalDate, to: java.time.LocalDate) = viewModelScope.launch {
        val s = game.stamp()
        game.record(VacationScheduled(s.id, s.occurredAt, s.day, minOf(from, to).toString(), maxOf(from, to).toString()))
    }

    fun cancelVacation(r: DayRange) = viewModelScope.launch {
        val s = game.stamp()
        game.record(VacationCancelled(s.id, s.occurredAt, s.day, r.from, r.to))
    }

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _backupStatus = MutableStateFlow<BackupStatus>(BackupStatus.Idle)
    val backupStatus: StateFlow<BackupStatus> = _backupStatus.asStateFlow()

    fun setTheme(theme: ThemePreference) = viewModelScope.launch { settingsRepo.setTheme(theme) }

    fun export(uri: Uri) = viewModelScope.launch {
        _backupStatus.value = BackupStatus.Working
        _backupStatus.value = try {
            withContext(Dispatchers.IO) {
                val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("no stream")
                out.use { backup.export(it) }
            }
            BackupStatus.Exported
        } catch (e: Exception) {
            BackupStatus.Failed(ImportResult.Reason.IO)
        }
    }

    fun import(uri: Uri) = viewModelScope.launch {
        _backupStatus.value = BackupStatus.Working
        _backupStatus.value = try {
            val result = withContext(Dispatchers.IO) {
                val input = context.contentResolver.openInputStream(uri) ?: error("no stream")
                input.use { backup.import(it) }
            }
            when (result) {
                is ImportResult.Success -> BackupStatus.Imported(result.importedSections.size, result.newerSchema)
                is ImportResult.Failure -> BackupStatus.Failed(result.reason)
            }
        } catch (e: Exception) {
            BackupStatus.Failed(ImportResult.Reason.IO)
        }
    }

    fun clearStatus() { _backupStatus.value = BackupStatus.Idle }

    fun setRolloverHour(h: Int) { viewModelScope.launch { settingsRepo.setDayRolloverHour(h.coerceIn(0, 6)) } }

    private val _dangerDone = MutableStateFlow(false)
    val dangerDone: StateFlow<Boolean> = _dangerDone.asStateFlow()

    fun resetHero() { viewModelScope.launch { danger.resetHero(); _dangerDone.value = true } }

    /** Wipes everything, then restarts the app process so every cache starts empty. */
    fun resetEverything(restart: () -> Unit) { viewModelScope.launch { danger.resetEverything(); restart() } }
}
