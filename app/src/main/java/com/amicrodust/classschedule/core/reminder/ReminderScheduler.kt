package com.amicrodust.classschedule.core.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.amicrodust.classschedule.core.model.CourseEvent
import com.amicrodust.classschedule.domain.ReminderTimeCalculator
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Schedules optional, inexact local reminders. No exact-alarm permission is used. */
interface ReminderScheduler {
    fun schedule(event: CourseEvent)
    fun cancel(eventId: Long)
    fun rescheduleAll(events: List<CourseEvent>)
}

@Singleton
class AlarmReminderScheduler @Inject constructor(
    private val context: Context,
    private val clock: Clock,
) : ReminderScheduler {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(AlarmManager::class.java)

    override fun schedule(event: CourseEvent) {
        val triggerAt = ReminderTimeCalculator.triggerAtMillis(event, ZoneId.systemDefault())
        if (triggerAt == null || event.isDone || triggerAt <= clock.millis()) {
            cancel(event.id)
            return
        }
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pendingIntent(event.id),
        )
    }

    override fun cancel(eventId: Long) {
        val pi = pendingIntent(eventId)
        alarmManager.cancel(pi)
        pi.cancel()
    }

    override fun rescheduleAll(events: List<CourseEvent>) {
        for (event in events) {
            if (event.reminderMinutesBefore != null && !event.isDone) schedule(event) else cancel(event.id)
        }
    }

    private fun pendingIntent(eventId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_REMINDER
            putExtra(ReminderReceiver.EXTRA_EVENT_ID, eventId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(eventId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun requestCode(eventId: Long): Int = (eventId xor (eventId ushr 32)).toInt()
}
