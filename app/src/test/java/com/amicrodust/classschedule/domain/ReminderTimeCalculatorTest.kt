package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.CourseEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderTimeCalculatorTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun timedEvent_firesReminderMinutesBeforeStart() {
        val event = event(startMinute = 8 * 60, reminderMinutesBefore = 15)
        val expected = ZonedDateTime.of(2026, 9, 10, 7, 45, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, ReminderTimeCalculator.triggerAtMillis(event, zone))

        val atTime = event(reminderMinutesBefore = 0)
        val expectedAtStart = ZonedDateTime.of(2026, 9, 10, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedAtStart, ReminderTimeCalculator.triggerAtMillis(atTime, zone))
    }

    @Test
    fun allDayEvent_usesDocumentedNineAmRule() {
        val event = event(isAllDay = true, startMinute = null, endMinute = null, reminderMinutesBefore = 0)
        val expected = ZonedDateTime.of(2026, 9, 10, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expected, ReminderTimeCalculator.triggerAtMillis(event, zone))

        val dayBefore = event(isAllDay = true, startMinute = null, endMinute = null, reminderMinutesBefore = 24 * 60)
        val expectedPrev = ZonedDateTime.of(2026, 9, 9, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedPrev, ReminderTimeCalculator.triggerAtMillis(dayBefore, zone))
    }

    @Test
    fun missingOrInvalidReminder_returnsNull() {
        assertNull(ReminderTimeCalculator.triggerAtMillis(event(reminderMinutesBefore = null), zone))
        assertNull(ReminderTimeCalculator.triggerAtMillis(event(startMinute = null, reminderMinutesBefore = 5), zone))
        assertNull(ReminderTimeCalculator.triggerAtMillis(event(reminderMinutesBefore = -1), zone))
        assertNull(ReminderTimeCalculator.triggerAtMillis(event(startMinute = 2000, reminderMinutesBefore = 5), zone))
    }

    @Test
    fun staleRule_skipsRemindersDelayedMoreThanOneHour() {
        val trigger = 1_000_000L
        assertFalse(ReminderTimeCalculator.isStale(trigger, trigger))
        assertFalse(ReminderTimeCalculator.isStale(trigger, trigger + 60 * 60 * 1000L))
        assertTrue(ReminderTimeCalculator.isStale(trigger, trigger + 60 * 60 * 1000L + 1))
    }

    @Test
    fun timezoneIsEvaluatedFreshly() {
        val event = event(startMinute = 8 * 60, reminderMinutesBefore = 0)
        val shanghai = ReminderTimeCalculator.triggerAtMillis(event, zone)!!
        val utc = ReminderTimeCalculator.triggerAtMillis(event, ZoneId.of("UTC"))!!
        // 08:00 in Shanghai is 00:00 UTC, so the same local wall time in UTC is eight hours later.
        assertEquals(-8 * 60 * 60 * 1000L, shanghai - utc)
    }

    private fun event(
        isAllDay: Boolean = false,
        startMinute: Int? = 8 * 60,
        endMinute: Int? = 9 * 60,
        reminderMinutesBefore: Int? = 15,
    ) = CourseEvent(
        courseId = 1L,
        title = "交作业一",
        date = LocalDate.of(2026, 9, 10),
        isAllDay = isAllDay,
        startMinute = startMinute,
        endMinute = endMinute,
        reminderMinutesBefore = reminderMinutesBefore,
    )
}
