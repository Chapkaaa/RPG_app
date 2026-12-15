package app.liferpg.game

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class LevelsAndClockTest {
    private val levels = Levels(40)

    @Test fun `level curve matches the spec table`() {
        val table = mapOf(0L to 1, 159L to 1, 160L to 2, 359L to 2, 360L to 3, 1000L to 5, 3999L to 9, 4000L to 10,
            9000L to 15, 16000L to 20, 25000L to 25, 36000L to 30, 100000L to 50)
        table.forEach { (xp, level) -> assertThat(levels.levelFor(xp)).isEqualTo(level) }
    }

    @Test fun `cumulative xp per level and progress`() {
        assertThat(levels.xpForLevel(1)).isEqualTo(0)
        assertThat(levels.xpForLevel(2)).isEqualTo(160)
        assertThat(levels.xpForLevel(5)).isEqualTo(1000)
        assertThat(levels.xpForLevel(10)).isEqualTo(4000)
        assertThat(levels.progress(1100)).isEqualTo(100L to 440L) // L5: 1000..1440
        assertThat(levels.progress(0)).isEqualTo(0L to 160L)
    }

    @Test fun `integer sqrt is exact around perfect squares`() {
        for (n in 0L..10_000L) {
            val r = Levels.isqrt(n)
            assertThat(r * r <= n && (r + 1) * (r + 1) > n).isTrue()
        }
        assertThat(Levels.isqrt(Long.MAX_VALUE / 2)).isGreaterThan(0)
    }

    @Test fun `late night counts for the previous game day`() {
        val clock = GameClock(ZoneOffset.UTC, 4)
        val d = LocalDate.parse("2026-03-10")
        fun t(date: String, h: Int, m: Int = 0) = ZonedDateTime.of(LocalDate.parse(date).atTime(h, m), ZoneOffset.UTC).toInstant().toEpochMilli()
        assertThat(clock.dayOf(t("2026-03-11", 1, 30))).isEqualTo(d)
        assertThat(clock.dayOf(t("2026-03-11", 3, 59))).isEqualTo(d)
        assertThat(clock.dayOf(t("2026-03-11", 4, 0))).isEqualTo(d.plusDays(1))
        assertThat(clock.rolloverInstant(d)).isEqualTo(t("2026-03-11", 4))
        assertThat(clock.dayOf(clock.closingStamp(d))).isEqualTo(d)
    }

    @Test fun `rollover hour respects DST in local zones`() {
        val kyiv = GameClock(ZoneId.of("Europe/Kyiv"), 4)
        val d = LocalDate.parse("2026-03-28") // DST switch night 29 March
        assertThat(kyiv.dayOf(kyiv.closingStamp(d))).isEqualTo(d)
        assertThat(kyiv.dayOf(kyiv.rolloverInstant(d))).isEqualTo(d.plusDays(1))
    }

    @Test fun `iso week ids order correctly`() {
        assertThat(GameClock.weekId(LocalDate.parse("2026-01-05"))).isEqualTo("2026-W02")
        assertThat(GameClock.weekId(LocalDate.parse("2026-12-31"))).isEqualTo("2026-W53")
        assertThat(GameClock.weekId(LocalDate.parse("2027-01-04")) > GameClock.weekId(LocalDate.parse("2026-12-31"))).isTrue()
    }

    @Test fun `titles by level band`() {
        assertThat(HeroTitle.forLevel(1)).isEqualTo(HeroTitle.ROOKIE)
        assertThat(HeroTitle.forLevel(9)).isEqualTo(HeroTitle.RUNNER)
        assertThat(HeroTitle.forLevel(10)).isEqualTo(HeroTitle.OPERATIVE)
        assertThat(HeroTitle.forLevel(19)).isEqualTo(HeroTitle.VETERAN)
        assertThat(HeroTitle.forLevel(20)).isEqualTo(HeroTitle.ELITE)
        assertThat(HeroTitle.forLevel(99)).isEqualTo(HeroTitle.LEGEND)
    }
}
