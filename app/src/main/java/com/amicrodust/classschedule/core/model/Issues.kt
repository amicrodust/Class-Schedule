package com.amicrodust.classschedule.core.model

enum class IssueSeverity { ERROR, WARNING, INFO }

/**
 * Structured validation / import issue. [line] is a physical CSV line, an Excel row number or
 * the ICS line where a VEVENT starts. All user-facing text is produced from [IssueCode] in UI.
 */
data class Issue(
    val code: IssueCode,
    val line: Int? = null,
    val field: String? = null,
    val args: List<String> = emptyList(),
    val severity: IssueSeverity = IssueSeverity.ERROR,
)

enum class IssueCode {
    // Shared form validation
    REQUIRED,
    TOO_LONG,
    DAY_INVALID,
    PERIOD_OUT_OF_RANGE,
    PERIOD_ORDER,
    WEEK_OUT_OF_RANGE,
    WEEK_ORDER,
    PARITY_INVALID,
    COLOR_INVALID,
    TOTAL_WEEKS_OUT_OF_RANGE,
    PERIOD_TIME_ORDER,
    PERIOD_OVERLAP,
    PERIOD_COUNT_INVALID,
    PERIOD_IN_USE,
    FIRST_DAY_NOT_MONDAY,
    EVENT_TITLE_REQUIRED,
    EVENT_TIME_REQUIRED,
    EVENT_END_BEFORE_START,
    EVENT_REMINDER_INVALID,
    EVENT_COURSE_MISSING,

    // Import fatal / parse errors
    IMPORT_EMPTY_FILE,
    IMPORT_TOO_LARGE,
    IMPORT_UNSUPPORTED_FORMAT,
    IMPORT_FILE_READ_FAILED,
    IMPORT_CSV_DECODE_ERROR,
    IMPORT_MISSING_COLUMN,
    IMPORT_NO_DATA_ROWS,
    IMPORT_TOO_MANY_ROWS,
    IMPORT_COLUMN_COUNT,
    IMPORT_XLSX_INVALID,
    IMPORT_XLSX_TOO_LARGE,
    IMPORT_XLSX_NO_SHEET,
    IMPORT_ICS_INVALID,
    IMPORT_ICS_UNSUPPORTED,
    IMPORT_ICS_ALL_DAY,
    IMPORT_ICS_NO_TIME,
    IMPORT_ICS_TIME_MAPPING_FAILED,
    IMPORT_ICS_WEEK_OUTSIDE,
    IMPORT_ICS_INVALID_DATE,
    IMPORT_ICS_MISSING_SUMMARY,
    IMPORT_ICS_INTERVAL_UNSUPPORTED,

    // Import row warnings
    IMPORT_DUPLICATE_ROW,
    IMPORT_WEEK_CLAMPED,
    IMPORT_COLOR_IGNORED,
    IMPORT_ICS_COUNT_UNREACHABLE,
}

/**
 * Error field keys used by form ViewModels. Kept as constants so UI and domain agree without
 * passing Android resources into the domain layer.
 */
object IssueFields {
    const val NAME = "name"
    const val TEACHER = "teacher"
    const val CLASSROOM = "classroom"
    const val NOTE = "note"
    const val COLOR = "color"
    const val FIRST_WEEK_MONDAY = "firstWeekMonday"
    const val TOTAL_WEEKS = "totalWeeks"
    const val DAY = "dayOfWeek"
    const val START_PERIOD = "startPeriod"
    const val END_PERIOD = "endPeriod"
    const val START_WEEK = "startWeek"
    const val END_WEEK = "endWeek"
    const val PARITY = "parity"
    const val PERIODS = "periods"
    const val TITLE = "title"
    const val DATE = "date"
    const val TIME = "time"
    const val REMINDER = "reminder"
    const val COURSE = "course"
    const val SESSIONS = "sessions"

    fun session(index: Int): String = "session:$index"
    fun period(index: Int): String = "period:$index"
}
