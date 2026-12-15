package app.liferpg.core.data.common

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** All timestamps are epoch millis UTC; the zone is only used to derive local dates. */
interface TimeProvider {
    fun nowMillis(): Long
    fun zone(): ZoneId
}

/** Debug-only time travel (debug panel "fast-forward"). 0 in normal use. */
interface DebugClock {
    val offsetMillis: Long
    fun setOffset(millis: Long)
}

/**
 * System clock plus the debug offset. The offset is kept in SharedPreferences because it must be
 * readable synchronously before anything else touches time.
 */
@Singleton
class SystemTimeProvider @Inject constructor(
    @ApplicationContext context: Context,
) : TimeProvider, DebugClock {
    private val prefs = context.getSharedPreferences("debug_clock", Context.MODE_PRIVATE)

    @Volatile
    override var offsetMillis: Long = prefs.getLong(KEY, 0L)
        private set

    override fun setOffset(millis: Long) {
        offsetMillis = millis
        prefs.edit { putLong(KEY, millis) }
    }

    override fun nowMillis(): Long = System.currentTimeMillis() + offsetMillis
    override fun zone(): ZoneId = ZoneId.systemDefault()

    private companion object { const val KEY = "offset_millis" }
}
