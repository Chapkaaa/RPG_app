package app.liferpg

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.liferpg.core.data.game.RolloverWorker
import dagger.hilt.android.HiltAndroidApp
import app.liferpg.core.data.notify.AppStartHook
import javax.inject.Inject

@HiltAndroidApp
class LifeRpgApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var startHooks: Set<@JvmSuppressWildcards AppStartHook>

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        RolloverWorker.schedule(this)
        // notification channels + reminder schedules, widget refresh (feature modules)
        startHooks.forEach { it.onAppStart() }
    }
}
