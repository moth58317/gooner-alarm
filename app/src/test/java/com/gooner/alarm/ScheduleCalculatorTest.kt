package com.gooner.alarm

import com.gooner.alarm.data.Alarm
import com.gooner.alarm.data.QrMode
import com.gooner.alarm.data.ScheduleType
import com.gooner.alarm.schedule.ScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleCalculatorTest {

    private val utc = ZoneId.of("UTC")

    private fun ms(text: String, zone: ZoneId = utc): Long =
        LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun fixed(
        startMinute: Int,
        daysMask: Int = Alarm.ALL_DAYS,
        id: Long = 1
    ) = Alarm(
        id = id,
        scheduleType = ScheduleType.FIXED,
        startMinute = startMinute,
        daysMask = daysMask
    )

    private fun window(
        startMinute: Int,
        endMinute: Int,
        intervalMinutes: Int = 5,
        daysMask: Int = Alarm.ALL_DAYS,
        onceDate: LocalDate? = null,
        id: Long = 2
    ) = Alarm(
        id = id,
        scheduleType = ScheduleType.WINDOW,
        startMinute = startMinute,
        endMinute = endMinute,
        intervalMinutes = intervalMinutes,
        daysMask = daysMask,
        onceDateEpochDay = onceDate?.toEpochDay()
    )

    @Test
    fun fixedDaily_ringsTodayOrTomorrowStrictlyAfterNow() {
        val alarm = fixed(7 * 60)
        assertEquals(ms("2026-03-10T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T06:00"), utc))
        assertEquals(ms("2026-03-11T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T07:00"), utc))
        assertEquals(ms("2026-03-11T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T07:00:00.001"), utc))
    }

    @Test
    fun fixedOnce_usesNextClockTime() {
        val alarm = fixed(7 * 60, daysMask = Alarm.ONCE)
        assertEquals(ms("2026-03-10T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T06:00"), utc))
        assertEquals(ms("2026-03-11T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T08:00"), utc))
    }

    @Test
    fun fixedRepeat_respectsSelectedWeekdays() {
        // 2026-03-09 is a Monday.
        val monday = LocalDate.of(2026, 3, 9)
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)
        val mask = (1 shl 0) or (1 shl 2) or (1 shl 4) // Mon, Wed, Fri
        val alarm = fixed(7 * 60, daysMask = mask)

        assertEquals(ms("2026-03-11T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-09T08:00"), utc))
        assertEquals(ms("2026-03-09T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-08T12:00"), utc))
        assertEquals(ms("2026-03-13T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-11T07:00"), utc))
    }

    @Test
    fun windowEveryFiveMinutes_ringsThirteenTimesInclusive() {
        val alarm = window(6 * 60, 7 * 60, 5)
        assertEquals(13, ScheduleCalculator.ringCount(alarm))
        assertEquals(ms("2026-03-10T06:05"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T06:00"), utc))
        assertEquals(ms("2026-03-10T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T06:59"), utc))

        val all = ScheduleCalculator.occurrencesBetween(
            alarm,
            ms("2026-03-10T00:00"),
            ms("2026-03-10T23:59"),
            utc
        )
        assertEquals(13, all.size)
        assertEquals(ms("2026-03-10T06:00"), all.first())
        assertEquals(ms("2026-03-10T07:00"), all.last())
        assertEquals(5 * 60_000L, all[1] - all[0])
        assertEquals(ms("2026-03-11T06:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T07:00"), utc))
    }

    @Test
    fun windowWithNonDivisibleInterval_stopsBeforeEnd() {
        val alarm = window(6 * 60, 7 * 60, 7)
        assertEquals(9, ScheduleCalculator.ringCount(alarm)) // 06:00 .. 06:56
        val all = ScheduleCalculator.occurrencesBetween(
            alarm,
            ms("2026-03-10T00:00"),
            ms("2026-03-10T23:59"),
            utc
        )
        assertEquals(ms("2026-03-10T06:56"), all.last())
        assertEquals(ms("2026-03-11T06:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T06:56"), utc))
    }

    @Test
    fun overnightWindow_continuesPastMidnight() {
        val alarm = window(23 * 60, 30, 10)
        assertEquals(10, ScheduleCalculator.ringCount(alarm))
        assertEquals(ms("2026-03-11T00:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T23:55"), utc))
        assertEquals(ms("2026-03-11T00:30"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-11T00:25"), utc))
        assertEquals(ms("2026-03-11T23:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-11T00:30"), utc))
    }

    @Test
    fun overnightWindow_weekdayMaskBelongsToStartDay() {
        val mondayBit = 1 shl 0
        val alarm = window(23 * 60, 60, 60, daysMask = mondayBit)

        assertEquals(ms("2026-03-10T00:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-09T23:30"), utc))
        assertEquals(ms("2026-03-10T01:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T00:30"), utc))
        assertEquals(ms("2026-03-16T23:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T01:00"), utc))
        // On Sunday evening it has not started yet and should wait for Monday.
        assertEquals(ms("2026-03-09T23:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-08T22:00"), utc))
    }

    @Test
    fun onceWindow_hasExactlyOneAnchoredWindow() {
        val anchor = LocalDate.of(2026, 3, 10)
        val alarm = window(6 * 60, 7 * 60, 20, daysMask = Alarm.ONCE, onceDate = anchor)

        assertEquals(4, ScheduleCalculator.ringCount(alarm))
        assertEquals(ms("2026-03-10T06:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T05:00"), utc))
        assertEquals(ms("2026-03-10T06:40"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T06:20"), utc))
        assertEquals(ms("2026-03-10T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T06:59"), utc))
        assertNull(ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T07:00"), utc))
        assertNull(ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-11T05:00"), utc))
    }

    @Test
    fun onceWindowWithoutAnchor_neverRings() {
        val alarm = window(6 * 60, 7 * 60, 5, daysMask = Alarm.ONCE, onceDate = null)
        assertNull(ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T05:00"), utc))
    }

    @Test
    fun anchorDate_isNextStartStrictlyAfterNow() {
        assertEquals(
            LocalDate.of(2026, 3, 10).toEpochDay(),
            ScheduleCalculator.nextAnchorEpochDay(6 * 60, ms("2026-03-10T05:59"), utc)
        )
        assertEquals(
            LocalDate.of(2026, 3, 11).toEpochDay(),
            ScheduleCalculator.nextAnchorEpochDay(6 * 60, ms("2026-03-10T06:00"), utc)
        )
        assertEquals(
            LocalDate.of(2026, 3, 11).toEpochDay(),
            ScheduleCalculator.nextAnchorEpochDay(6 * 60, ms("2026-03-10T09:00"), utc)
        )
    }

    @Test
    fun equalStartAndEnd_isTwentyFourHourWindow() {
        val alarm = window(6 * 60, 6 * 60, 60)
        assertEquals(25, ScheduleCalculator.ringCount(alarm))
        assertEquals(ms("2026-03-10T07:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-10T06:00"), utc))
        val all = ScheduleCalculator.occurrencesBetween(alarm, ms("2026-03-10T06:00"), ms("2026-03-11T05:00"), utc)
        assertEquals(24, all.size)
        assertEquals(ms("2026-03-11T05:00"), all.last())
        assertEquals(ms("2026-03-11T06:00"), ScheduleCalculator.nextOccurrenceAfter(alarm, ms("2026-03-11T05:00"), utc))
    }

    @Test
    fun fixedAlarmAcrossDst_keepsWallClockTime() {
        val ny = ZoneId.of("America/New_York")
        val alarm = fixed(7 * 60)
        val after = ZonedDateTime.of(2026, 3, 7, 8, 0, 0, 0, ny).toInstant().toEpochMilli()
        val next = ScheduleCalculator.nextOccurrenceAfter(alarm, after, ny)!!
        val nextLocal = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(next), ny)
        assertEquals(7, nextLocal.hour)
        assertEquals(0, nextLocal.minute)
        assertEquals(LocalDate.of(2026, 3, 8), nextLocal.toLocalDate())
    }

    @Test
    fun thousandPlusAlarms_earliestNextRingIsCorrect() {
        val now = ms("2026-03-10T12:34")
        val alarms = ArrayList<Alarm>(1500)
        for (i in 0 until 1500) {
            alarms += if (i % 5 == 0) {
                window(
                    startMinute = (i * 7) % 1440,
                    endMinute = ((i * 7) % 1440 + 55) % 1440,
                    intervalMinutes = 5,
                    id = i.toLong() + 1
                )
            } else {
                fixed(
                    startMinute = (i * 11) % 1440,
                    daysMask = if (i % 3 == 0) Alarm.ONCE else Alarm.ALL_DAYS,
                    id = i.toLong() + 1
                )
            }
        }
        var expected: Long? = null
        for (alarm in alarms) {
            val next = ScheduleCalculator.nextOccurrenceAfter(alarm, now, utc)
            if (next != null && (expected == null || next < expected)) expected = next
        }
        var actual: Long? = null
        for (alarm in alarms) {
            val next = ScheduleCalculator.nextOccurrenceAfter(alarm, now, utc)
            if (next != null && (actual == null || next < actual)) actual = next
        }
        assertEquals(1500, alarms.size)
        assertEquals(expected, actual)
        assertTrue(actual != null && actual!! > now)
        // With this many alarms, some window slot falls within a minute of the reference time.
        assertTrue(actual!! - now <= 60_000L)
    }
}
