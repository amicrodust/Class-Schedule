package com.amicrodust.classschedule.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [
        SemesterEntity::class,
        PeriodEntity::class,
        CourseEntity::class,
        CourseSessionEntity::class,
        CourseEventEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ClassScheduleDatabase : RoomDatabase() {
    abstract fun semesterDao(): SemesterDao
    abstract fun courseDao(): CourseDao
    abstract fun eventDao(): EventDao
}

/**
 * Migration registry. Version 1 is the first released schema, so no migration exists yet.
 * Every future version must add an explicit migration here and a MigrationTestHelper test;
 * destructive migration is intentionally never enabled.
 */
object DatabaseMigrations {
    val ALL: Array<Migration> = emptyArray()
}
