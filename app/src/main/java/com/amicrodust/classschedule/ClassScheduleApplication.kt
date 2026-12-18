package com.amicrodust.classschedule

import android.app.Application
import com.amicrodust.classschedule.core.reminder.ReminderNotifications
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ClassScheduleApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.ensureChannel(this)
    }
}
