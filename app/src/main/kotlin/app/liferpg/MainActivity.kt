package app.liferpg

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import app.liferpg.core.data.game.GameToast
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.theme.LrSpacing
import kotlinx.coroutines.delay
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import app.liferpg.feature.stats.AchievementOverlayData
import app.liferpg.feature.stats.AchievementUnlockOverlay
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.isDark
import app.liferpg.feature.settings.AppLanguage
import app.liferpg.feature.hero.LevelUpOverlay
import app.liferpg.navigation.LifeRpgNavHost
import dagger.hilt.android.AndroidEntryPoint

/** AppCompatActivity (not ComponentActivity) so per-app locales work on Android < 13. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        viewModel.onStart() // day-rollover catch-up on launch and on return to the app
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After super.onCreate AppCompat has synced stored locales (API < 33), so this only
        // fires on a genuinely fresh install.
        AppLanguage.ensureDefault()
        consumeDeepLink(intent)

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val dark = state.themeMode.isDark()
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            val celebration by viewModel.celebration.collectAsStateWithLifecycle()
            val achievement by viewModel.achievement.collectAsStateWithLifecycle()
            val deepLink by viewModel.deepLink.collectAsStateWithLifecycle()
            val toast by viewModel.toast.collectAsStateWithLifecycle()
            LifeRpgTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize().background(LifeRpgTheme.colors.bg)) {
                    if (state.loaded) {
                        LifeRpgNavHost(
                            appVersion = BuildConfig.VERSION_NAME,
                            externalAppPackage = state.externalAppPackage,
                            deepLink = deepLink,
                            onDeepLinkHandled = viewModel::deepLinkHandled,
                        )
                    }
                    toast?.let { t ->
                        LaunchedEffect(t) { delay(TOAST_MILLIS); viewModel.dismissToast() }
                        val text = when (t) {
                            is GameToast.Crit -> stringResource(R.string.toast_crit, t.xp.toInt())
                            GameToast.ComebackDone -> stringResource(R.string.toast_comeback, viewModel.economy.comeback.rewardHp)
                            is GameToast.Quest -> stringResource(R.string.toast_quest, t.progress.toInt(), t.target.toInt())
                            GameToast.ChestDropped -> stringResource(R.string.toast_chest)
                        }
                        LrToast(
                            text, LrToastKind.Success,
                            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = LrSpacing.s16, vertical = LrSpacing.s24),
                        )
                    }
                    // Overlays live above the nav host (HANDOFF §8.15): one at a time.
                    val lvl = celebration
                    val ach = achievement
                    if (lvl != null) LevelUpOverlay(lvl, onDone = viewModel::dismissCelebration)
                    else if (ach != null) {
                        val data = remember { AchievementOverlayData(viewModel.economy) }
                        key(ach) { AchievementUnlockOverlay(ach, onDone = viewModel::dismissAchievement, game = data) }
                    }
                }
            }
        }
    }

    private companion object { const val TOAST_MILLIS = 2_500L }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        consumeDeepLink(intent)
    }

    /** Notification / widget taps carry a route; read it once so a recreation doesn't repeat it. */
    private fun consumeDeepLink(intent: android.content.Intent?) {
        val route = intent?.getStringExtra(app.liferpg.core.data.common.DeepLinks.EXTRA) ?: return
        intent.removeExtra(app.liferpg.core.data.common.DeepLinks.EXTRA)
        viewModel.openDeepLink(route)
    }
}
