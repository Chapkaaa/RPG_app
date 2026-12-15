package app.liferpg.feature.reminders

import androidx.annotation.Keep
import app.liferpg.core.data.game.CatchUpListener
import app.liferpg.core.data.notify.AppStartHook
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Keep
@Module
@InstallIn(SingletonComponent::class)
abstract class RemindersModule {
    @Binds @IntoSet abstract fun startHook(impl: RemindersStartHook): AppStartHook
    @Binds @IntoSet abstract fun catchUp(impl: RemindersCatchUpListener): CatchUpListener
}
