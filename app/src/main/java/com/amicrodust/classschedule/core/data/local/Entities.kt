package com.amicrodust.classschedule.core.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.amicrodust.classschedule.core.model.DEFAULT_SEMESTER_ID

@Entity(tableName = "semesters")
data class SemesterEntity(
    @PrimaryKey val id: Long = DEFAULT_SEMESTER_ID,
    val name: String,
    val firstWeekMondayEpochDay: Long,
    val totalWeeks: Int,
)

@Entity(
    tableName = "periods",
    primaryKeys = ["semesterId", "periodIndex"],
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("semesterId")],
)
data class PeriodEntity(
    val semesterId: Long,
    val periodIndex: Int,
    val startMinute: Int,
    val endMinute: Int,
)

@Entity(
    tableName = "courses",
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("semesterId"), Index("name")],
)
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val semesterId: Long = DEFAULT_SEMESTER_ID,
    val name: String,
    val teacher: String,
    val classroom: String,
    val colorArgb: Int?,
    val note: String,
)

@Entity(
    tableName = "course_sessions",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("courseId")],
)
data class CourseSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val courseId: Long,
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val startWeek: Int,
    val endWeek: Int,
    val parity: String,
)

@Entity(
    tableName = "course_events",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("courseId"), Index("dateEpochDay")],
)
data class CourseEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val courseId: Long,
    val title: String,
    val dateEpochDay: Long,
    val isAllDay: Boolean,
    val startMinute: Int?,
    val endMinute: Int?,
    val note: String,
    val reminderMinutesBefore: Int?,
    val isDone: Boolean,
)

data class CourseWithSessionsRow(
    @Embedded val course: CourseEntity,
    @Relation(parentColumn = "id", entityColumn = "courseId")
    val sessions: List<CourseSessionEntity>,
)

data class CourseEventWithCourseRow(
    @Embedded val event: CourseEventEntity,
    val courseName: String,
    val courseColorArgb: Int?,
)
