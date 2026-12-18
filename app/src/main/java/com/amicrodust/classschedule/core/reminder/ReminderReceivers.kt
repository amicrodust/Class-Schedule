package com.amicrodust.classschedule.core.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.domain.ReminderTimeCalculator
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.ZoneId

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ReminderEntryPoint {
    fun classScheduleRepository(): ClassScheduleRepository
    fun reminderScheduler(): ReminderScheduler
}

/** Shows one local notification after re-checking that the event is still active. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMINDER) return
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        if (eventId <= 0L) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val entry = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    ReminderEntryPoint::class.java,
                )
                val repository = entry.classScheduleRepository()
                val event = repository.getEvent(eventId) ?: return@launch
                if (event.isDone || event.reminderMinutesBefore == null) return@launch
                val triggerAt = ReminderTimeCalculator.triggerAtMillis(event, ZoneId.systemDefault()) ?: return@launch
                if (ReminderTimeCalculator.isStale(triggerAt, System.currentTimeMillis())) return@launch
                val courseName = repository.getCourse(event.courseId)?.course?.name.orEmpty()
                ReminderNotifications.show(context, event, courseName)
            } catch (_: Exception) {
                // A reminder failure must never crash the app; the event itself stays intact.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REMINDER = "com.amicrodust.classschedule.action.SHOW_REMINDER"
        const val EXTRA_EVENT_ID = "event_id"
    }
}

/** Recomputes every pending reminder after reboot, clock/timezone changes and app upgrades. */
class ReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val entry = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    ReminderEntryPoint::class.java,
                )
                val events = entry.classScheduleRepository().getEventsSnapshot()
                entry.reminderScheduler().rescheduleAll(events)
            } catch (_: Exception) {
                // Keep the app alive if a reschedule fails; the next event update retries.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
