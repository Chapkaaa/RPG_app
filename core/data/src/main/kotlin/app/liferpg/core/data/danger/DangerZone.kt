package app.liferpg.core.data.danger

import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.LifeRpgDatabase
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.core.data.wardrobe.WardrobeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Settings → Danger zone (spec §9). Both actions are confirmed in the UI first.
 * - [resetHero]: the ledger (XP, credits, HP, achievements) and wardrobe purchases go; habits,
 *   tasks, money and notes stay.
 * - [resetEverything]: every table and every setting goes; the caller restarts the app. Note files
 *   in the user's folder are never touched (they are the user's vault, not app data).
 */
class DangerZone @Inject constructor(
    private val db: LifeRpgDatabase,
    private val game: GameRepository,
    private val wardrobe: WardrobeRepository,
    private val settings: SettingsRepository,
    private val time: TimeProvider,
) {
    suspend fun resetHero() {
        game.resetHero()
        wardrobe.resetToStarters()
    }

    suspend fun resetEverything() {
        withContext(Dispatchers.IO) { db.clearAllTables() }
        settings.clearAll(time.nowMillis())
    }
}
