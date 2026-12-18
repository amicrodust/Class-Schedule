package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.CourseEvent
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Pure reminder-time arithmetic, including the documented 09:00 rule for all-day events. */
object ReminderTimeCalculator {

    const val ALL_DAY_REMINDER_MINUTE: Int = 9 * 60

    /**
     * Local instant at which the reminder should fire, or null when the event has no reminder
     * or cannot produce one. [zone] must be evaluated freshly for timezone-change handling.
     */
    fun triggerAtMillis(event: CourseEvent, zone: ZoneId): Long? {
        val reminder = event.reminderMinutesBefore ?: return null
        if (reminder < 0) return null
        val minute = if (event.isAllDay) ALL_DAY_REMINDER_MINUTE else event.startMinute ?: return null
        if (minute !in 0..1439) return null
        val dateTime = LocalDateTime.of(event.date, LocalTime.of(minute / 60, minute % 60))
        return dateTime.atZone(zone).toInstant().toEpochMilli() - reminder * 60_000L
    }

    /**
     * True when the reminder is too old to be useful. A reminder delayed by more than an hour
     * (for example by a long Doze window) is not shown, so stale events do not disturb users.
     */
    fun isStale(triggerAtMillis: Long, nowMillis: Long): Boolean = nowMillis > triggerAtMillis + STALE_AFTER_MILLIS

    const val STALE_AFTER_MILLIS: Long = 60 * 60 * 1000L
}
