package app.liferpg.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import app.liferpg.feature.debug.DebugPanelRoute
import app.liferpg.feature.debug.DevToolsRoute
import app.liferpg.feature.debug.debugScreens
import app.liferpg.feature.external_app.ExternalAppLauncher
import app.liferpg.feature.external_app.ExternalAppRoute
import app.liferpg.feature.external_app.externalAppScreen
import app.liferpg.feature.habits.HabitDetailRoute
import app.liferpg.feature.habits.HabitEditRoute
import app.liferpg.feature.habits.HabitsRoute
import app.liferpg.feature.habits.habitsScreens
import app.liferpg.feature.tasks.TasksRoute
import app.liferpg.feature.finance.FinanceRoute
import app.liferpg.core.data.common.DeepLinks
import app.liferpg.feature.reminders.NotificationIntro
import app.liferpg.feature.reminders.NotificationIntroRoute
import app.liferpg.feature.reminders.NotificationSettingsRoute
import app.liferpg.feature.reminders.reminderScreens
import androidx.compose.runtime.LaunchedEffect
import app.liferpg.feature.notes.NoteEditorRoute
import app.liferpg.feature.notes.NotesRoute
import app.liferpg.feature.notes.notesScreens
import app.liferpg.feature.finance.financeScreens
import app.liferpg.feature.tasks.tasksScreens
import app.liferpg.feature.stats.AchievementsRoute
import app.liferpg.feature.stats.RoadmapRoute
import app.liferpg.feature.stats.StatsRoute
import app.liferpg.feature.stats.statsScreens
import app.liferpg.feature.game.GameRoute
import app.liferpg.feature.game.gameScreens
import app.liferpg.feature.hero.HeroRoute
import app.liferpg.feature.hero.WardrobeRoute
import app.liferpg.feature.hero.heroScreens
import app.liferpg.feature.hub.HubModule
import app.liferpg.feature.hub.HubRoute
import app.liferpg.feature.hub.ModulePlaceholderRoute
import app.liferpg.feature.hub.hubScreen
import app.liferpg.feature.settings.CreditsRoute
import app.liferpg.feature.settings.DesignGalleryRoute
import app.liferpg.feature.settings.SettingsRoute
import app.liferpg.feature.settings.settingsScreens

@Composable
fun LifeRpgNavHost(appVersion: String, externalAppPackage: String?, deepLink: String? = null, onDeepLinkHandled: () -> Unit = {}) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val back: () -> Unit = { nav.popBackStack() }

    NavHost(
        navController = nav,
        startDestination = HubRoute,
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() },
    ) {
        hubScreen(
            onOpenModule = { module ->
                when (module) {
                    HubModule.STATS -> nav.navigate(StatsRoute)
                    HubModule.HABITS -> nav.navigate(HabitsRoute)
                    HubModule.TASKS -> nav.navigate(TasksRoute)
                    HubModule.FINANCE -> nav.navigate(FinanceRoute)
                    HubModule.NOTES -> nav.navigate(NotesRoute())
                    HubModule.CRYPTO -> {
                        val launched = externalAppPackage != null && ExternalAppLauncher.launch(context, externalAppPackage)
                        if (!launched) nav.navigate(ExternalAppRoute)
                    }
                    else -> nav.navigate(ModulePlaceholderRoute(module))
                }
            },
            onOpenHero = { nav.navigate(GameRoute) },
            onOpenDailyNote = { nav.navigate(NoteEditorRoute(daily = true)) },
            onLongPressModule = { module ->
                if (module == HubModule.CRYPTO) nav.navigate(ExternalAppRoute)
            },
            onBack = back,
        )
        settingsScreens(
            appVersion = appVersion,
            onBack = back,
            onOpenCredits = { nav.navigate(CreditsRoute) },
            onOpenExternalApp = { nav.navigate(ExternalAppRoute) },
            onOpenDevTools = { nav.navigate(DevToolsRoute) },
            onOpenNotifications = { nav.navigate(NotificationSettingsRoute) },
        )
        reminderScreens(onBack = back, navigate = { nav.navigate(it) })
        externalAppScreen(onBack = back)
        gameScreens(
            onBack = back, navigate = { nav.navigate(it) }, heroSheetRoute = HeroRoute,
            wardrobeRoute = WardrobeRoute, onOpenHabits = { nav.navigate(HabitsRoute) },
        )
        heroScreens(onBack = back, navigate = { nav.navigate(it) }, achievementsRoute = AchievementsRoute, roadmapRoute = RoadmapRoute)
        statsScreens(onBack = back, navigate = { nav.navigate(it) }, onOpenSettings = { nav.navigate(SettingsRoute) })
        habitsScreens(
            onBack = back,
            onOpenDetail = { nav.navigate(HabitDetailRoute(it)) },
            onOpenEdit = { id, kind -> nav.navigate(HabitEditRoute(id, kind)) },
        )
        tasksScreens(onBack = back, onOpenTask = { nav.navigate(it) })
        financeScreens(onBack = back, navigate = { nav.navigate(it) })
        notesScreens(
            onBack = back,
            navigate = { nav.navigate(it) },
            replace = { route -> nav.popBackStack(); nav.navigate(route) },
        )
        debugScreens(
            onBack = back,
            onOpenDebug = { nav.navigate(DebugPanelRoute) },
            onOpenGallery = { nav.navigate(DesignGalleryRoute) },
        )
    }

    // Notification / widget taps (DeepLinks) land on the matching screen.
    LaunchedEffect(deepLink) {
        val route = deepLink ?: return@LaunchedEffect
        when {
            route == DeepLinks.HERO -> nav.navigate(HeroRoute)
            route == DeepLinks.HABITS -> nav.navigate(HabitsRoute)
            route == DeepLinks.NOTES_DAILY -> nav.navigate(NoteEditorRoute(daily = true))
            route == DeepLinks.SETTINGS_NOTIFICATIONS -> nav.navigate(NotificationSettingsRoute)
            route.startsWith("habit:") -> nav.navigate(HabitDetailRoute(route.removePrefix("habit:")))
        }
        onDeepLinkHandled()
    }
    // Android 13+: explain notifications once before the system asks (spec §10).
    LaunchedEffect(Unit) {
        if (NotificationIntro.shouldShow(context)) nav.navigate(NotificationIntroRoute)
    }
}
