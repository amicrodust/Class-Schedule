package com.amicrodust.classschedule.di

import android.content.Context
import androidx.room.Room
import com.amicrodust.classschedule.core.data.ClassScheduleRepository
import com.amicrodust.classschedule.core.data.OfflineClassScheduleRepository
import com.amicrodust.classschedule.core.data.PreferencesRepository
import com.amicrodust.classschedule.core.data.local.ClassScheduleDatabase
import com.amicrodust.classschedule.core.data.local.DatabaseMigrations
import com.amicrodust.classschedule.core.reminder.AlarmReminderScheduler
import com.amicrodust.classschedule.core.reminder.ReminderScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ClassScheduleDatabase =
        Room.databaseBuilder(context, ClassScheduleDatabase::class.java, "class_schedule.db")
            .addMigrations(*DatabaseMigrations.ALL)
            .build()

    @Provides
    @Singleton
    fun provideRepository(
        database: ClassScheduleDatabase,
        preferences: PreferencesRepository,
    ): ClassScheduleRepository = OfflineClassScheduleRepository(database, preferences)

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    fun provideReminderScheduler(
        @ApplicationContext context: Context,
        clock: Clock,
    ): ReminderScheduler = AlarmReminderScheduler(context, clock)
}
