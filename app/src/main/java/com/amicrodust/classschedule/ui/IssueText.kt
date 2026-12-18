package com.amicrodust.classschedule.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.amicrodust.classschedule.R
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode

@StringRes
fun IssueCode.messageRes(): Int = when (this) {
    IssueCode.REQUIRED -> R.string.issue_required
    IssueCode.TOO_LONG -> R.string.issue_too_long
    IssueCode.DAY_INVALID -> R.string.issue_day_invalid
    IssueCode.PERIOD_OUT_OF_RANGE -> R.string.issue_period_out_of_range
    IssueCode.PERIOD_ORDER -> R.string.issue_period_order
    IssueCode.WEEK_OUT_OF_RANGE -> R.string.issue_week_out_of_range
    IssueCode.WEEK_ORDER -> R.string.issue_week_order
    IssueCode.PARITY_INVALID -> R.string.issue_parity_invalid
    IssueCode.COLOR_INVALID -> R.string.issue_color_invalid
    IssueCode.TOTAL_WEEKS_OUT_OF_RANGE -> R.string.issue_total_weeks_out_of_range
    IssueCode.PERIOD_TIME_ORDER -> R.string.issue_period_time_order
    IssueCode.PERIOD_OVERLAP -> R.string.issue_period_overlap
    IssueCode.PERIOD_COUNT_INVALID -> R.string.issue_period_count_invalid
    IssueCode.PERIOD_IN_USE -> R.string.issue_period_in_use
    IssueCode.FIRST_DAY_NOT_MONDAY -> R.string.issue_first_day_not_monday
    IssueCode.EVENT_TITLE_REQUIRED -> R.string.issue_event_title_required
    IssueCode.EVENT_TIME_REQUIRED -> R.string.issue_event_time_required
    IssueCode.EVENT_END_BEFORE_START -> R.string.issue_event_end_before_start
    IssueCode.EVENT_REMINDER_INVALID -> R.string.issue_event_reminder_invalid
    IssueCode.EVENT_COURSE_MISSING -> R.string.issue_event_course_missing
    IssueCode.IMPORT_EMPTY_FILE -> R.string.issue_import_empty_file
    IssueCode.IMPORT_TOO_LARGE -> R.string.issue_import_too_large
    IssueCode.IMPORT_UNSUPPORTED_FORMAT -> R.string.issue_import_unsupported_format
    IssueCode.IMPORT_CSV_DECODE_ERROR -> R.string.issue_import_csv_decode_error
    IssueCode.IMPORT_MISSING_COLUMN -> R.string.issue_import_missing_column
    IssueCode.IMPORT_NO_DATA_ROWS -> R.string.issue_import_no_data_rows
    IssueCode.IMPORT_TOO_MANY_ROWS -> R.string.issue_import_too_many_rows
    IssueCode.IMPORT_COLUMN_COUNT -> R.string.issue_import_column_count
    IssueCode.IMPORT_XLSX_INVALID -> R.string.issue_import_xlsx_invalid
    IssueCode.IMPORT_XLSX_TOO_LARGE -> R.string.issue_import_xlsx_too_large
    IssueCode.IMPORT_XLSX_NO_SHEET -> R.string.issue_import_xlsx_no_sheet
    IssueCode.IMPORT_ICS_INVALID -> R.string.issue_import_ics_invalid
    IssueCode.IMPORT_ICS_UNSUPPORTED -> R.string.issue_import_ics_unsupported
    IssueCode.IMPORT_ICS_ALL_DAY -> R.string.issue_import_ics_all_day
    IssueCode.IMPORT_ICS_NO_TIME -> R.string.issue_import_ics_no_time
    IssueCode.IMPORT_ICS_TIME_MAPPING_FAILED -> R.string.issue_import_ics_time_mapping_failed
    IssueCode.IMPORT_ICS_WEEK_OUTSIDE -> R.string.issue_import_ics_week_outside
    IssueCode.IMPORT_ICS_INVALID_DATE -> R.string.issue_import_ics_invalid_date
    IssueCode.IMPORT_ICS_MISSING_SUMMARY -> R.string.issue_import_ics_missing_summary
    IssueCode.IMPORT_ICS_INTERVAL_UNSUPPORTED -> R.string.issue_import_ics_interval_unsupported
    IssueCode.IMPORT_DUPLICATE_ROW -> R.string.issue_import_duplicate_row
    IssueCode.IMPORT_WEEK_CLAMPED -> R.string.issue_import_week_clamped
    IssueCode.IMPORT_COLOR_IGNORED -> R.string.issue_import_color_ignored
    IssueCode.IMPORT_ICS_COUNT_UNREACHABLE -> R.string.issue_import_week_clamped
    IssueCode.IMPORT_FILE_READ_FAILED -> R.string.issue_import_file_read_failed
}

@Composable
fun issueMessage(issue: Issue): String = stringResource(issue.code.messageRes(), *issue.args.toTypedArray())

/** First issue message for [field], or null when the field has no issue. */
@Composable
fun firstIssueMessage(issues: List<Issue>, field: String): String? {
    val issue = issues.firstOrNull { it.field == field } ?: return null
    return issueMessage(issue)
}

/** One-line message with its source location and field when present. */
@Composable
fun issueLineWithField(issue: Issue): String {
    val message = issueMessage(issue)
    val withField = if (!issue.field.isNullOrBlank()) {
        stringResource(R.string.issue_with_field, issue.field, message)
    } else {
        message
    }
    return if (issue.line != null) {
        stringResource(R.string.issue_with_line, issue.line, withField)
    } else {
        withField
    }
}
