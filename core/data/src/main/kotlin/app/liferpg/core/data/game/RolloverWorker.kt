package app.liferpg.core.data.game

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Closes finished game days in the background. Idempotent: the same catch-up runs on every app
 * start, so a killed/deferred job (Samsung battery optimisation) only delays the rollover.
 */
@HiltWorker
class RolloverWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val game: GameRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching { game.catchUp() }
        .fold({ Result.success() }, { Result.retry() })

    companion object {
        private const val NAME = "game-rollover"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RolloverWorker>(6, TimeUnit.HOURS, 1, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
