package com.amicrodust.classschedule.core.model

import java.time.ZoneId

enum class ImportFormat(val extension: String, val displayName: String) {
    CSV("csv", "CSV"),
    XLSX("xlsx", "XLSX"),
    ICS("ics", "ICS"),
}

/** One imported course time slot, before it is attached to a database course id. */
data class ImportedSession(
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val startWeek: Int,
    val endWeek: Int,
    val parity: WeekParity = WeekParity.ALL,
)

/** Imported course grouped by course name. */
data class ImportedCourse(
    val name: String,
    val teacher: String = "",
    val classroom: String = "",
    val note: String = "",
    val colorArgb: Int? = null,
    val sessions: List<ImportedSession> = emptyList(),
)

data class ImportParseResult(
    val format: ImportFormat,
    val courses: List<ImportedCourse>,
    val issues: List<Issue>,
    val rowCount: Int,
    /** True when the file could not be interpreted at all (no preview should be shown). */
    val fatal: Boolean = false,
) {
    val errors: List<Issue> get() = issues.filter { it.severity == IssueSeverity.ERROR }
    val warnings: List<Issue> get() = issues.filter { it.severity == IssueSeverity.WARNING }
    val canImport: Boolean get() = !fatal && errors.isEmpty() && courses.isNotEmpty()
}

/** Everything an importer may need from the current semester configuration. */
data class ImportContext(
    val totalWeeks: Int,
    val periods: List<PeriodSlot>,
    val semesterStart: java.time.LocalDate,
    val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    val periodCount: Int get() = periods.size
}

data class CourseImportUpsert(
    val existingCourseId: Long?,
    val semesterId: Long,
    val name: String,
    val teacher: String,
    val classroom: String,
    val colorArgb: Int?,
    val note: String,
    val sessions: List<ImportedSession>,
)

data class ImportMutationPlan(
    val deleteExistingCourses: Boolean,
    val upserts: List<CourseImportUpsert>,
    val skippedDuplicateSessions: Int = 0,
)

data class ImportApplySummary(
    val courseCount: Int,
    val sessionCount: Int,
    val skippedDuplicateSessions: Int,
    val replaced: Boolean,
)
