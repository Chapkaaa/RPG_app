package app.liferpg.game

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields

/**
 * Game days: a day ends at [rolloverHour] local time (default 04:00), so 01:30 still counts for
 * the previous date. All storage is epoch millis UTC; the zone is only used to derive dates.
 */
class GameClock(val zone: ZoneId, val rolloverHour: Int) {
    init { require(rolloverHour in 0..23) }

    /** Shift on the *local* clock, not the instant timeline, so DST nights land on the right day. */
    fun dayOf(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime().minusHours(rolloverHour.toLong()).toLocalDate()

    /** The instant at which game day [day] ends. */
    fun rolloverInstant(day: LocalDate): Long =
        day.plusDays(1).atTime(rolloverHour, 0).atZone(zone).toInstant().toEpochMilli()

    /** Timestamp for events generated while closing [day] (sorts inside that day). */
    fun closingStamp(day: LocalDate): Long = rolloverInstant(day) - 1

    companion object {
        /** ISO week id, e.g. "2026-W47" (weeks start on Monday). */
        fun weekId(day: LocalDate): String =
            "%d-W%02d".format(day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

        fun mondayOf(day: LocalDate): LocalDate = day.with(DayOfWeek.MONDAY)
    }
}
