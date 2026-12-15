package app.liferpg.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import app.liferpg.core.data.backup.AppMetaBackupContributor
import app.liferpg.core.data.backup.BackupContributor
import app.liferpg.core.data.backup.BackupManager
import app.liferpg.core.data.backup.BackupRepository
import app.liferpg.core.data.backup.SettingsBackupContributor
import app.liferpg.core.data.common.DebugClock
import app.liferpg.core.data.common.SystemTimeProvider
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.AppMetaDao
import app.liferpg.core.data.db.GameLedgerDao
import app.liferpg.core.data.db.HabitDao
import app.liferpg.core.data.db.TagDao
import app.liferpg.core.data.db.TaskDao
import app.liferpg.core.data.backup.HabitsBackupContributor
import app.liferpg.core.data.backup.TagsBackupContributor
import app.liferpg.core.data.backup.TasksBackupContributor
import app.liferpg.core.data.habits.HabitsRepository
import app.liferpg.core.data.habits.HabitsRepositoryImpl
import app.liferpg.core.data.habits.HabitsRolloverContributor
import app.liferpg.core.data.tags.TagsRepository
import app.liferpg.core.data.tags.TagsRepositoryImpl
import app.liferpg.core.data.tasks.TasksRepository
import app.liferpg.core.data.tasks.TasksRepositoryImpl
import app.liferpg.core.data.game.GameBackupContributor
import app.liferpg.core.data.game.GameRepository
import app.liferpg.core.data.game.GameRepositoryImpl
import app.liferpg.core.data.game.RolloverContributor
import app.liferpg.core.data.db.LifeRpgDatabase
import app.liferpg.core.data.settings.DataStoreSettingsRepository
import app.liferpg.core.data.settings.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataProvidesModule {
    @Provides
    @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): LifeRpgDatabase =
        Room.databaseBuilder(context, LifeRpgDatabase::class.java, LifeRpgDatabase.NAME).build()

    @Provides
    fun appMetaDao(db: LifeRpgDatabase): AppMetaDao = db.appMetaDao()

    @Provides
    fun gameLedgerDao(db: LifeRpgDatabase): GameLedgerDao = db.gameLedgerDao()

    @Provides fun tagDao(db: LifeRpgDatabase): TagDao = db.tagDao()
    @Provides fun habitDao(db: LifeRpgDatabase): HabitDao = db.habitDao()
    @Provides fun taskDao(db: LifeRpgDatabase): TaskDao = db.taskDao()
    @Provides fun wardrobeDao(db: LifeRpgDatabase): app.liferpg.core.data.db.WardrobeDao = db.wardrobeDao()
    @Provides fun notesDao(db: LifeRpgDatabase): app.liferpg.core.data.db.NotesDao = db.notesDao()
    @Provides fun financeDao(db: LifeRpgDatabase): app.liferpg.core.data.db.FinanceDao = db.financeDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindsModule {
    @Binds abstract fun settings(impl: DataStoreSettingsRepository): SettingsRepository
    @Binds abstract fun time(impl: SystemTimeProvider): TimeProvider
    @Binds abstract fun debugClock(impl: SystemTimeProvider): DebugClock
    @Binds abstract fun game(impl: GameRepositoryImpl): GameRepository
    @Multibinds abstract fun rolloverContributors(): Set<RolloverContributor>
    @Multibinds abstract fun widgetRefreshers(): Set<app.liferpg.core.data.notify.WidgetRefresher>
    @Multibinds abstract fun appStartHooks(): Set<app.liferpg.core.data.notify.AppStartHook>
    @Multibinds abstract fun catchUpListeners(): Set<app.liferpg.core.data.game.CatchUpListener>
    @Binds abstract fun finance(impl: app.liferpg.core.data.finance.FinanceRepositoryImpl): app.liferpg.core.data.finance.FinanceRepository
    @Binds @IntoSet abstract fun financeCatchUp(impl: app.liferpg.core.data.finance.FinanceCatchUpListener): app.liferpg.core.data.game.CatchUpListener
    @Binds abstract fun notes(impl: app.liferpg.core.data.notes.NotesRepositoryImpl): app.liferpg.core.data.notes.NotesRepository
    @Binds @IntoSet abstract fun notesBackup(impl: app.liferpg.core.data.backup.NotesBackupContributor): BackupContributor
    @Binds abstract fun wardrobe(impl: app.liferpg.core.data.wardrobe.WardrobeRepositoryImpl): app.liferpg.core.data.wardrobe.WardrobeRepository
    @Binds abstract fun character(impl: app.liferpg.core.data.neon.CharacterRepositoryImpl): app.liferpg.core.data.neon.CharacterRepository
    @Binds abstract fun quests(impl: app.liferpg.core.data.neon.QuestRepositoryImpl): app.liferpg.core.data.neon.QuestRepository
    @Binds @IntoSet abstract fun questsCatchUp(impl: app.liferpg.core.data.neon.QuestRepositoryImpl): app.liferpg.core.data.game.CatchUpListener
    @Binds @IntoSet abstract fun wardrobeBackup(impl: app.liferpg.core.data.backup.WardrobeBackupContributor): BackupContributor
    @Binds @IntoSet abstract fun metricsReporter(impl: app.liferpg.core.data.progress.MetricsReporter): app.liferpg.core.data.notify.AppStartHook
    @Binds @IntoSet abstract fun financeBackup(impl: app.liferpg.core.data.backup.FinanceBackupContributor): BackupContributor
    @Binds @IntoSet abstract fun gameBackup(impl: GameBackupContributor): BackupContributor
    @Binds abstract fun tags(impl: TagsRepositoryImpl): TagsRepository
    @Binds abstract fun habits(impl: HabitsRepositoryImpl): HabitsRepository
    @Binds abstract fun tasks(impl: TasksRepositoryImpl): TasksRepository
    @Binds @IntoSet abstract fun habitsRollover(impl: HabitsRolloverContributor): RolloverContributor
    @Binds @IntoSet abstract fun tagsBackup(impl: TagsBackupContributor): BackupContributor
    @Binds @IntoSet abstract fun habitsBackup(impl: HabitsBackupContributor): BackupContributor
    @Binds @IntoSet abstract fun tasksBackup(impl: TasksBackupContributor): BackupContributor
    @Binds abstract fun backup(impl: BackupManager): BackupRepository

    @Binds @IntoSet abstract fun settingsBackup(impl: SettingsBackupContributor): BackupContributor
    @Binds @IntoSet abstract fun metaBackup(impl: AppMetaBackupContributor): BackupContributor
}
