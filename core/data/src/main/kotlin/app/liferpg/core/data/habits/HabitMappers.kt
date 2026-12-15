package app.liferpg.core.data.habits

import app.liferpg.core.data.common.JsonLists
import app.liferpg.core.data.common.enumOr
import app.liferpg.core.data.db.HabitEntity
import app.liferpg.core.data.db.HabitEntryEntity
import app.liferpg.core.data.db.RelapseEntity
import app.liferpg.game.Difficulty
import app.liferpg.game.RelapseSeverity
import app.liferpg.game.Stat
import java.time.DayOfWeek
import java.time.LocalDate

internal fun HabitEntity.toModel() = Habit(
    id = id, name = name, description = description,
    kind = enumOr(kind, HabitKind.POSITIVE), stat = enumOr(stat, Stat.DIS), stats = decodeStats(stats), difficulty = enumOr(difficulty, Difficulty.EASY),
    icon = icon, color = color, tagIds = JsonLists.decode(tagIds),
    schedule = enumOr(schedule, ScheduleType.DAILY),
    weekdays = DayOfWeek.entries.filter { weekdays and (1 shl it.ordinal) != 0 }.toSet(),
    target = target.coerceAtLeast(1), strict = strict, reminderMinutes = reminderMinutes, reminderIgnoresQuiet = reminderIgnoresQuiet,
    quitMode = enumOr(quitMode, QuitMode.QUIT), allowedPerWeek = allowedPerWeek,
    severity = enumOr(severity, RelapseSeverity.MINOR), costPerDayMinor = costPerDayMinor, currency = currency,
    startedAt = startedAt, startDay = LocalDate.parse(startDay), archived = archived, sortOrder = sortOrder,
    createdAt = createdAt, updatedAt = updatedAt,
)

internal fun Habit.toEntity(createdAt: Long, updatedAt: Long, deletedAt: Long? = null) = HabitEntity(
    id = id, name = name.trim(), description = description.trim(), kind = kind.name, stat = allStats.first().name, stats = encodeStats(allStats), difficulty = difficulty.name,
    icon = icon, color = color, tagIds = JsonLists.encode(tagIds), schedule = schedule.name,
    weekdays = weekdays.fold(0) { acc, d -> acc or (1 shl d.ordinal) }, target = target, strict = strict,
    reminderMinutes = reminderMinutes, reminderIgnoresQuiet = reminderIgnoresQuiet, quitMode = quitMode.name, allowedPerWeek = allowedPerWeek, severity = severity.name,
    costPerDayMinor = costPerDayMinor, currency = currency, startedAt = startedAt, startDay = startDay.toString(),
    archived = archived, sortOrder = sortOrder, createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
)

internal fun HabitEntryEntity.toModel() = HabitEntry(id, habitId, LocalDate.parse(day), enumOr(state, DayState.DONE), occurredAt, gameEventId)

internal fun RelapseEntity.toModel() = RelapseRecord(
    id, habitId, occurredAt, LocalDate.parse(day), enumOr(severity, RelapseSeverity.MINOR), note, withinAllowance, gameEventId,
)

/** "STR,WIL" → stats (unknown names dropped); "" → empty (= just the primary stat). */
internal fun decodeStats(raw: String): List<Stat> = raw.split(',').mapNotNull { n -> Stat.entries.firstOrNull { it.name == n.trim() } }.distinct()

/** Stored only when there are several; one stat lives in the `stat` column alone. */
internal fun encodeStats(stats: List<Stat>): String = if (stats.size > 1) stats.joinToString(",") { it.name } else ""
