package app.liferpg

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.game.Celebration
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.game.GameToast
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.core.data.settings.ThemePreference
import app.liferpg.core.design.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainUiState(val loaded: Boolean, val themeMode: ThemeMode, val externalAppPackage: String?)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settings: SettingsRepository,
    time: TimeProvider,
    private val game: GameRepository,
) : ViewModel() {

    private val _celebration = MutableStateFlow<Celebration?>(null)
    /** Level-up to show once; survives rotation (ViewModel), cleared when dismissed. */
    val celebration: StateFlow<Celebration?> = _celebration.asStateFlow()

    private val _achievements = MutableStateFlow<List<String>>(emptyList())
    /** Achievement unlocks waiting for their overlay (shown one at a time, after any level-up). */
    val achievement: StateFlow<String?> = _achievements.map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val economy get() = game.config

    private val _toast = MutableStateFlow<GameToast?>(null)
    /** Neon City game toast currently shown (Settings → Notifications → Game toasts). */
    val toast: StateFlow<GameToast?> = _toast.asStateFlow()
    fun dismissToast() { _toast.value = null }

    init {
        viewModelScope.launch {
            game.gameToasts.collect { t ->
                if (settings.settings.first().notifications.gameToasts) _toast.value = t
            }
        }
        viewModelScope.launch { settings.ensureInstalledAt(time.nowMillis()) }
        viewModelScope.launch { game.celebrations.collect { _celebration.value = it } }
        viewModelScope.launch { game.achievementUnlocks.collect { id -> _achievements.value = _achievements.value + id } }
    }

    fun dismissAchievement() { _achievements.value = _achievements.value.drop(1) }

    /** Called on every app start / return to foreground: close any finished game days. */
    fun onStart() {
        viewModelScope.launch { game.catchUp() }
    }

    fun dismissCelebration() { _celebration.value = null }

    private val _deepLink = MutableStateFlow<String?>(null)
    /** Route requested by a notification or widget tap (`DeepLinks`), consumed by the nav host. */
    val deepLink: StateFlow<String?> = _deepLink.asStateFlow()
    fun openDeepLink(route: String?) { if (route != null) _deepLink.value = route }
    fun deepLinkHandled() { _deepLink.value = null }

    val state: StateFlow<MainUiState> = settings.settings
        .map {
            MainUiState(
                loaded = true,
                themeMode = when (it.theme) {
                    ThemePreference.SYSTEM -> ThemeMode.SYSTEM
                    ThemePreference.DARK -> ThemeMode.DARK
                    ThemePreference.LIGHT -> ThemeMode.LIGHT
                },
                externalAppPackage = it.externalAppPackage,
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MainUiState(loaded = false, themeMode = ThemeMode.SYSTEM, externalAppPackage = null))
}
