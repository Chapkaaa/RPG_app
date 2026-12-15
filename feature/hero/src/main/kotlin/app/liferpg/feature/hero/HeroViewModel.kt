package app.liferpg.feature.hero

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.game.HeroSnapshot
import app.liferpg.game.RoadmapProgress
import app.liferpg.game.StatInsight
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class HeroViewModel @Inject constructor(
    private val game: GameRepository,
    wardrobe: app.liferpg.core.data.wardrobe.WardrobeRepository,
) : ViewModel() {
    val wardrobe: StateFlow<app.liferpg.core.data.wardrobe.WardrobeState?> = wardrobe.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val hero: StateFlow<HeroSnapshot?> = game.hero

    private val _window = MutableStateFlow(14)
    val window: StateFlow<Int> = _window

    val insights: StateFlow<List<StatInsight>> = combine(game.hero.filterNotNull(), _window) { _, w -> w }
        .mapLatest { w -> game.insights(w) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val roadmap: StateFlow<RoadmapProgress?> = game.hero.filterNotNull()
        .mapLatest { game.roadmap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { game.refresh() } // buff expiry is time-based
    }

    fun setWindow(days: Int) { _window.value = days }
}
