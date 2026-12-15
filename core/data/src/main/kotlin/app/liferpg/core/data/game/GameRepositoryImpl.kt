package app.liferpg.core.data.game

import app.liferpg.core.data.common.Ids
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.AppMetaDao
import app.liferpg.core.data.db.AppMetaEntity
import app.liferpg.core.data.db.GameEffectEntity
import app.liferpg.core.data.db.GameEventEntity
import app.liferpg.core.data.db.GameLedgerDao
import app.liferpg.core.data.di.ApplicationScope
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.game.Buff
import app.liferpg.game.DayRollover
import app.liferpg.game.EconomyConfig
import app.liferpg.game.Effect
import app.liferpg.game.EffectKind
import app.liferpg.game.GameClock
import app.liferpg.game.GameEngine
import app.liferpg.game.GameEvent
import app.liferpg.game.GameJson
import app.liferpg.game.HeroState
import app.liferpg.game.HeroTitle
import app.liferpg.game.Insights
import app.liferpg.game.Levels
import app.liferpg.game.Reason
import app.liferpg.game.Roadmap
import app.liferpg.game.RoadmapProgress
import app.liferpg.game.Stat
import app.liferpg.game.StatInsight
import app.liferpg.game.key
import app.liferpg.game.typeTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Hero state is derived from the ledger (spec §4): incremental apply when a new event sorts
 * after the snapshot, full replay otherwise (late relapse, undo, import, rebalanced config).
 * All writes are serialised by one mutex.
 */
@Singleton
class GameRepositoryImpl @Inject constructor(
    private val dao: GameLedgerDao,
    private val meta: AppMetaDao,
    private val settings: SettingsRepository,
    private val time: TimeProvider,
    private val contributors: Set<@JvmSuppressWildcards RolloverContributor>,
    private val catchUpListeners: Provider<Set<@JvmSuppressWildcards CatchUpListener>>,
    @param:ApplicationScope private val scope: CoroutineScope,
) : GameRepository {

    override val config = EconomyConfig()
    override val levels = Levels(config.levelXpFactor)

    private val mutex = Mutex()
    private var loaded = false
    private lateinit var engine: GameEngine
    private lateinit var gameClock: GameClock
    private lateinit var installDay: LocalDate
    private var state: HeroState = HeroState(hp = config.hpStart)

    private val _hero = MutableStateFlow<HeroSnapshot?>(null)
    override val hero: StateFlow<HeroSnapshot?> = _hero.asStateFlow()

    private val _celebrations = MutableSharedFlow<Celebration>(extraBufferCapacity = 4)
    override val celebrations: SharedFlow<Celebration> = _celebrations.asSharedFlow()

    private val _unlocks = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val achievementUnlocks: SharedFlow<String> = _unlocks.asSharedFlow()
    private val _toasts = MutableSharedFlow<GameToast>(extraBufferCapacity = 8)
    override val gameToasts: SharedFlow<GameToast> = _toasts.asSharedFlow()

    init {
        scope.launch { mutex.withLock { ensureLoaded() } }
        // Rollover hour changes take effect for new events and future rollovers.
        scope.launch {
            settings.settings.collect { s ->
                mutex.withLock { if (loaded && s.dayRolloverHour != gameClock.rolloverHour) gameClock = GameClock(time.zone(), s.dayRolloverHour) }
            }
        }
    }

    // ------------------------------------------------------------ public API

    override suspend fun clock(): GameClock = mutex.withLock { ensureLoaded(); gameClock }

    override suspend fun stamp(atMillis: Long?): EventStamp {
        val c = clock()
        val at = atMillis ?: time.nowMillis()
        return EventStamp(Ids.newId(at.coerceAtLeast(0)), at, c.dayOf(at).toString())
    }

    override suspend fun record(event: GameEvent) = io { mutex.withLock { ensureLoaded(); recordLocked(event); publish() } }

    override suspend fun retract(eventId: String) = io {
        mutex.withLock {
            ensureLoaded()
            if (dao.markDeleted(eventId, time.nowMillis()) > 0) rebuildLocked()
        }
    }

    override suspend fun recordAll(events: List<GameEvent>) = io {
        mutex.withLock { ensureLoaded(); events.sortedBy { it.key }.forEach { recordLocked(it) }; publish() }
    }

    override suspend fun replace(retract: Collection<String>, add: List<GameEvent>) = io {
        mutex.withLock {
            ensureLoaded()
            val now = time.nowMillis()
            val removed = if (retract.isEmpty()) 0 else retract.chunked(500).sumOf { dao.markDeletedMany(it, now) }
            add.forEach { e ->
                dao.insertEvent(GameEventEntity(e.id, e.typeTag, e.day, e.occurredAt, e.priority, GameJson.encode(e), now, now))
            }
            if (removed > 0 || add.isNotEmpty()) rebuildLocked()
        }
    }

    override suspend fun liveEvents(typeTag: String, fromDay: String): List<GameEvent> = io {
        dao.liveEventsByType(typeTag, fromDay).mapNotNull { GameJson.decodeOrNull(it.payload) }
    }

    override suspend fun epochMillis(): Long = io {
        val installedAt = settings.ensureInstalledAt(time.nowMillis())
        val resetAt = meta.get(KEY_RESET_AT)?.value?.toLongOrNull() ?: 0L
        maxOf(installedAt, resetAt)
    }

    override suspend fun catchUp(): Int {
        val closed = closeDays()
        catchUpListeners.get().forEach { runCatching { it.afterCatchUp() } }
        return closed
    }

    private suspend fun closeDays(): Int = io {
        mutex.withLock {
            ensureLoaded()
            val today = gameClock.dayOf(time.nowMillis())
            var day = state.lastRolloverDay?.let { LocalDate.parse(it).plusDays(1) } ?: installDay
            var closed = 0
            while (day < today && closed < MAX_CATCH_UP_DAYS) {
                val d = day
                val generated = contributors.flatMap { it.eventsForClosedDay(d, gameClock) { at -> Ids.newId(at) } }
                val opinions = contributors.mapNotNull { it.allHabitsDone(d) }
                val allDone = if (opinions.isEmpty()) null else opinions.all { it }
                val stamp = gameClock.closingStamp(d)
                (generated + DayRollover(Ids.newId(stamp), stamp, d.toString(), allDone)).forEach { recordLocked(it) }
                day = day.plusDays(1)
                closed++
            }
            publish()
            closed
        }
    }

    override suspend fun refresh() = io { mutex.withLock { ensureLoaded(); publish() } }

    override fun recentEffects(limit: Int): Flow<List<Effect>> = dao.recentEffects(limit).map { rows -> rows.map { it.toEffect() } }

    override suspend fun insights(windowDays: Int): List<StatInsight> = io {
        val (today, xp) = mutex.withLock { ensureLoaded(); gameClock.dayOf(time.nowMillis()) to state.statXp }
        val from = today.minusDays(windowDays.toLong() - 1).toString()
        Insights.compute(dao.effectsSince(from).map { it.toEffect() }, today, windowDays, xp, levels)
    }

    override suspend fun effectsSince(fromDay: String): List<Effect> = io { dao.effectsSince(fromDay).map { it.toEffect() } }

    override suspend fun roadmap(): RoadmapProgress = mutex.withLock {
        ensureLoaded()
        Roadmap.progress(config, installDay, gameClock.dayOf(time.nowMillis()), levels.levelFor(state.totalXp))
    }

    override suspend fun rebuild() = io { mutex.withLock { ensureLoaded(); rebuildLocked() } }

    override suspend fun resetHero() = io {
        mutex.withLock {
            ensureLoaded()
            dao.replaceAll(emptyList())
            meta.upsert(AppMetaEntity(KEY_CELEBRATED, "1", time.nowMillis()))
            meta.upsert(AppMetaEntity(KEY_RESET_AT, time.nowMillis().toString(), time.nowMillis()))
            rebuildLocked()
        }
    }

    /** Called by the backup importer after it replaced the ledger rows. */
    suspend fun afterImport() = io { mutex.withLock { if (loaded) rebuildLocked() } }

    // ------------------------------------------------------------ internals (hold the mutex)

    private suspend fun ensureLoaded() {
        if (loaded) return
        val s = settings.settings.first()
        val installedAt = settings.ensureInstalledAt(time.nowMillis())
        gameClock = GameClock(time.zone(), s.dayRolloverHour)
        installDay = gameClock.dayOf(installedAt)
        engine = GameEngine(config, installDay)
        val snapshot = meta.get(KEY_SNAPSHOT)?.value?.let(GameJson::decodeState)
        val fingerprintOk = meta.get(KEY_FINGERPRINT)?.value == fingerprint()
        loaded = true
        if (snapshot == null || !fingerprintOk) {
            rebuildLocked()
            return
        }
        state = snapshot
        val last = snapshot.lastKey
        val newer = dao.liveEventsFrom(last?.occurredAt ?: 0L)
            .mapNotNull { GameJson.decodeOrNull(it.payload) }
            .filter { last == null || it.key > last }
        if (newer.isNotEmpty()) applyIncremental(newer, celebrate = false)
        // Integrity check: snapshot must account for every live event (import, crash mid-write …).
        if (state.eventCount != dao.liveCount()) rebuildLocked() else publish()
    }

    private suspend fun recordLocked(event: GameEvent) {
        val now = time.nowMillis()
        val inserted = dao.insertEvent(
            GameEventEntity(event.id, event.typeTag, event.day, event.occurredAt, event.priority, GameJson.encode(event), now, now),
        )
        if (inserted == -1L) return // duplicate id: already recorded
        if (engine.canAppend(state, event)) applyIncremental(listOf(event), celebrate = true) else rebuildLocked()
    }

    private suspend fun applyIncremental(events: List<GameEvent>, celebrate: Boolean) {
        val fx = ArrayList<Effect>()
        for (e in events.sortedBy { it.key }) {
            val step = engine.apply(state, e)
            state = step.state
            fx += step.effects
        }
        dao.insertEffects(fx.map { it.toEntity() })
        saveSnapshot()
        if (celebrate) celebrate(fx)
    }

    private suspend fun rebuildLocked() {
        val events = dao.liveEvents().mapNotNull { GameJson.decodeOrNull(it.payload) }
        val projection = engine.replay(events)
        dao.replaceEffects(projection.effects.map { it.toEntity() })
        state = projection.state.copy(eventCount = dao.liveCount())
        saveSnapshot()
        publish()
    }

    private suspend fun saveSnapshot() {
        val now = time.nowMillis()
        meta.upsert(AppMetaEntity(KEY_SNAPSHOT, GameJson.encodeState(state), now))
        meta.upsert(AppMetaEntity(KEY_FINGERPRINT, fingerprint(), now))
    }

    private suspend fun celebrate(effects: List<Effect>) {
        // Neon City toasts: one per critical hit (with that event's XP) and per finished comeback
        effects.filter { it.reason == app.liferpg.game.Reason.CRITICAL_HIT }.forEach { crit ->
            val xp = effects.filter { it.eventId == crit.eventId && it.kind == EffectKind.XP }.sumOf { it.amount }
            _toasts.tryEmit(GameToast.Crit(xp))
        }
        if (effects.any { it.reason == app.liferpg.game.Reason.COMEBACK_COMPLETED && it.kind == EffectKind.NOTE }) _toasts.tryEmit(GameToast.ComebackDone)
        effects.filter { it.reason == app.liferpg.game.Reason.QUEST_PROGRESS }.forEach { _toasts.tryEmit(GameToast.Quest(it.amount, it.value ?: it.amount)) }
        if (effects.any { it.kind == EffectKind.CHEST && it.reason == app.liferpg.game.Reason.CHEST_DROPPED }) _toasts.tryEmit(GameToast.ChestDropped)
        // achievements: announce each id once ever (a replay never re-announces)
        val ids = effects.filter { it.kind == EffectKind.ACHIEVEMENT }.mapNotNull { it.sourceId }
        if (ids.isNotEmpty()) {
            val done = meta.get(KEY_ANNOUNCED)?.value?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
            val fresh = ids.filter { it !in done }
            if (fresh.isNotEmpty()) {
                meta.upsert(AppMetaEntity(KEY_ANNOUNCED, (done + fresh).joinToString(","), time.nowMillis()))
                fresh.forEach { _unlocks.tryEmit(it) }
            }
        }
        val top = effects.filter { it.kind == EffectKind.LEVEL_UP }.maxOfOrNull { it.amount.toInt() } ?: return
        val already = meta.get(KEY_CELEBRATED)?.value?.toIntOrNull() ?: 1
        if (top <= already) return
        meta.upsert(AppMetaEntity(KEY_CELEBRATED, top.toString(), time.nowMillis()))
        _celebrations.tryEmit(Celebration(top, HeroTitle.forLevel(top)))
    }

    private suspend fun publish() {
        val now = time.nowMillis()
        val today = gameClock.dayOf(now)
        _hero.value = HeroSnapshot(engine.view(state, now, today.toString()), state, today, installDay, now, state.eventCount)
    }

    /** Snapshot is only valid for the same rules and install day. */
    private fun fingerprint(): String = "$ENGINE_VERSION|${config.toString().hashCode()}|$installDay"

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        const val ENGINE_VERSION = 7 // v7: phase D (statXpEver, district light, NPC gifts); v6: phase C (board, quests, chests, inventory, tally); v5: Neon City phase B (vow votes, LegendRevised); v4: phase A (miss twice, legend, Static, comeback, crits)
        const val MAX_CATCH_UP_DAYS = 400
        private const val KEY_SNAPSHOT = "game.snapshot"
        private const val KEY_FINGERPRINT = "game.fingerprint"
        private const val KEY_CELEBRATED = "game.celebratedLevel"
        private const val KEY_RESET_AT = "game.heroResetAt"
        private const val KEY_ANNOUNCED = "game.announcedAchievements"
    }
}

internal fun Effect.toEntity() = GameEffectEntity(
    id = "$eventId#$index", eventId = eventId, idx = index, day = day, occurredAt = occurredAt,
    kind = kind.name, reason = reason.name, amount = amount, stat = stat?.name, buff = buff?.name,
    sourceId = sourceId, sourceName = sourceName, value = value, modifiers = GameJson.encodeModifiers(modifiers),
)

internal fun GameEffectEntity.toEffect() = Effect(
    eventId = eventId, index = idx, day = day, occurredAt = occurredAt,
    kind = enumValueOrNull<EffectKind>(kind) ?: EffectKind.NOTE,
    reason = enumValueOrNull<Reason>(reason) ?: Reason.BUFF_CHANGED,
    amount = amount, stat = stat?.let { enumValueOrNull<Stat>(it) }, buff = buff?.let { enumValueOrNull<Buff>(it) },
    sourceId = sourceId, sourceName = sourceName, value = value, modifiers = GameJson.decodeModifiers(modifiers),
)

private inline fun <reified T : Enum<T>> enumValueOrNull(name: String): T? = runCatching { enumValueOf<T>(name) }.getOrNull()
