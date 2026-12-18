package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportContext
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.ImportParseResult
import com.amicrodust.classschedule.core.model.ImportedCourse
import com.amicrodust.classschedule.core.model.ImportedSession
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.IssueSeverity
import com.amicrodust.classschedule.domain.Limits
import com.amicrodust.classschedule.domain.Validators
import java.util.Locale
import kotlin.math.floor

/** One row of a CSV or XLSX sheet. [line] is the physical source line / Excel row number. */
data class TabularRow(val line: Int, val cells: List<String>)

/**
 * Shared CSV/XLSX mapping and validation. The first non-empty row is the header; accepted
 * headers are Chinese template columns plus a few unambiguous English aliases.
 */
object TabularScheduleParser {

    private const val MAX_DATA_ROWS = 2000

    val headers: List<String> = listOf(
        "课程名称", "星期", "开始节次", "结束节次", "开始周", "结束周", "单双周",
        "教师", "教室", "备注", "颜色",
    )
    val requiredHeaders: List<String> = headers.take(7)
    val optionalHeaders: List<String> = headers.drop(7)

    private val aliases: Map<String, List<String>> = mapOf(
        "课程名称" to listOf("课程名称", "课程名", "name", "course", "coursename"),
        "星期" to listOf("星期", "周几", "day", "weekday", "dayofweek"),
        "开始节次" to listOf("开始节次", "开始节", "startperiod", "start"),
        "结束节次" to listOf("结束节次", "结束节", "endperiod", "end"),
        "开始周" to listOf("开始周", "开始周次", "startweek"),
        "结束周" to listOf("结束周", "结束周次", "endweek"),
        "单双周" to listOf("单双周", "周类型", "parity", "weekparity"),
        "教师" to listOf("教师", "老师", "teacher"),
        "教室" to listOf("教室", "地点", "classroom", "room", "location"),
        "备注" to listOf("备注", "note", "notes", "description"),
        "颜色" to listOf("颜色", "color"),
    )

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(" ", "").replace("_", "").replace("-", "")

    private fun canonicalFor(header: String): String? {
        val normalized = normalizeHeader(header)
        return aliases.entries.firstOrNull { (_, values) -> values.any { it == normalized } }?.key
    }

    fun parse(
        rows: List<TabularRow>,
        context: ImportContext,
        format: ImportFormat,
    ): ImportParseResult {
        if (rows.isEmpty()) {
            return ImportParseResult(
                format = format,
                courses = emptyList(),
                issues = listOf(Issue(IssueCode.IMPORT_EMPTY_FILE)),
                rowCount = 0,
                fatal = true,
            )
        }

        val headerRow = rows.firstOrNull { row -> row.cells.any { it.isNotBlank() } }
            ?: return ImportParseResult(
                format = format,
                courses = emptyList(),
                issues = listOf(Issue(IssueCode.IMPORT_EMPTY_FILE)),
                rowCount = 0,
                fatal = true,
            )

        val headerIndex = mutableMapOf<String, Int>()
        headerRow.cells.forEachIndexed { index, raw ->
            val canonical = canonicalFor(raw) ?: return@forEachIndexed
            if (canonical !in headerIndex) headerIndex[canonical] = index
        }
        val missing = requiredHeaders.filter { it !in headerIndex }
        if (missing.isNotEmpty()) {
            return ImportParseResult(
                format = format,
                courses = emptyList(),
                issues = listOf(
                    Issue(
                        code = IssueCode.IMPORT_MISSING_COLUMN,
                        line = headerRow.line,
                        args = listOf(missing.joinToString("、")),
                    ),
                ),
                rowCount = 0,
                fatal = true,
            )
        }

        val dataRows = rows.filter { row ->
            row !== headerRow && row.cells.any { it.isNotBlank() }
        }
        if (dataRows.isEmpty()) {
            return ImportParseResult(
                format = format,
                courses = emptyList(),
                issues = listOf(Issue(IssueCode.IMPORT_NO_DATA_ROWS, line = headerRow.line)),
                rowCount = 0,
                fatal = true,
            )
        }
        if (dataRows.size > MAX_DATA_ROWS) {
            return ImportParseResult(
                format = format,
                courses = emptyList(),
                issues = listOf(
                    Issue(IssueCode.IMPORT_TOO_MANY_ROWS, args = listOf(MAX_DATA_ROWS.toString())),
                ),
                rowCount = dataRows.size,
                fatal = true,
            )
        }

        val issues = mutableListOf<Issue>()
        val courses = LinkedHashMap<String, CourseBuilder>()
        val seenSessions = mutableMapOf<String, Int>()

        fun cell(row: TabularRow, header: String): String =
            headerIndex[header]?.let { row.cells.getOrNull(it) }?.trim().orEmpty()

        for (row in dataRows) {
            val rowIssues = mutableListOf<Issue>()
            fun error(code: IssueCode, header: String?, vararg args: String) {
                rowIssues += Issue(code, line = row.line, field = header, args = args.toList())
            }

            val name = cell(row, "课程名称")
            if (name.isBlank()) {
                error(IssueCode.REQUIRED, "课程名称")
            } else if (name.length > Limits.COURSE_NAME_MAX) {
                error(IssueCode.TOO_LONG, "课程名称", Limits.COURSE_NAME_MAX.toString())
            }
            val teacher = cell(row, "教师")
            val classroom = cell(row, "教室")
            val note = cell(row, "备注")
            if (teacher.length > Limits.TEACHER_MAX) {
                error(IssueCode.TOO_LONG, "教师", Limits.TEACHER_MAX.toString())
            }
            if (classroom.length > Limits.CLASSROOM_MAX) {
                error(IssueCode.TOO_LONG, "教室", Limits.CLASSROOM_MAX.toString())
            }
            if (note.length > Limits.COURSE_NOTE_MAX) {
                error(IssueCode.TOO_LONG, "备注", Limits.COURSE_NOTE_MAX.toString())
            }

            val day = parseInt(cell(row, "星期"))
            if (day == null || !Validators.isValidWeekday(day)) {
                error(IssueCode.DAY_INVALID, "星期")
            }
            val startPeriod = parseInt(cell(row, "开始节次"))
            val endPeriod = parseInt(cell(row, "结束节次"))
            val periodInvalid = startPeriod == null || endPeriod == null ||
                startPeriod !in 1..context.periodCount || endPeriod !in 1..context.periodCount
            if (periodInvalid) {
                error(IssueCode.PERIOD_OUT_OF_RANGE, "开始节次", context.periodCount.toString())
                error(IssueCode.PERIOD_OUT_OF_RANGE, "结束节次", context.periodCount.toString())
            } else if (startPeriod!! > endPeriod!!) {
                error(IssueCode.PERIOD_ORDER, "结束节次")
            }

            val startWeek = parseInt(cell(row, "开始周"))
            val endWeek = parseInt(cell(row, "结束周"))
            val weekInvalid = startWeek == null || endWeek == null ||
                startWeek !in 1..context.totalWeeks || endWeek !in 1..context.totalWeeks
            if (weekInvalid) {
                error(IssueCode.WEEK_OUT_OF_RANGE, "开始周", context.totalWeeks.toString())
                error(IssueCode.WEEK_OUT_OF_RANGE, "结束周", context.totalWeeks.toString())
            } else if (startWeek!! > endWeek!!) {
                error(IssueCode.WEEK_ORDER, "结束周")
            }

            val parityRaw = cell(row, "单双周")
            val parity = Validators.parseParity(parityRaw)
            if (parity == null) {
                error(IssueCode.PARITY_INVALID, "单双周")
            }

            val colorRaw = cell(row, "颜色")
            val color = parseColor(colorRaw)
            if (colorRaw.isNotEmpty() && color == null) {
                issues += Issue(
                    code = IssueCode.IMPORT_COLOR_IGNORED,
                    line = row.line,
                    field = "颜色",
                    severity = IssueSeverity.WARNING,
                )
            }

            if (rowIssues.isNotEmpty()) {
                issues += rowIssues
                continue
            }

            val normalizedName = name.trim().lowercase(Locale.ROOT)
            val signature = ImportedSession(
                dayOfWeek = day!!,
                startPeriod = startPeriod!!,
                endPeriod = endPeriod!!,
                startWeek = startWeek!!,
                endWeek = endWeek!!,
                parity = parity!!,
            )
            val signatureKey = "$normalizedName|$signature"
            val previousLine = seenSessions[signatureKey]
            if (previousLine != null) {
                issues += Issue(
                    code = IssueCode.IMPORT_DUPLICATE_ROW,
                    line = row.line,
                    severity = IssueSeverity.WARNING,
                    args = listOf(previousLine.toString()),
                )
                continue
            }
            seenSessions[signatureKey] = row.line

            val builder = courses.getOrPut(normalizedName) { CourseBuilder(name.trim()) }
            builder.teacher = builder.teacher.ifBlank { teacher }
            builder.classroom = builder.classroom.ifBlank { classroom }
            builder.note = builder.note.ifBlank { note }
            builder.colorArgb = builder.colorArgb ?: color
            builder.sessions += signature
        }

        val importedCourses = courses.values.map { builder ->
            ImportedCourse(
                name = builder.name,
                teacher = builder.teacher,
                classroom = builder.classroom,
                note = builder.note,
                colorArgb = builder.colorArgb,
                sessions = builder.sessions,
            )
        }

        return ImportParseResult(
            format = format,
            courses = importedCourses,
            issues = issues,
            rowCount = dataRows.size,
            fatal = false,
        )
    }

    private fun parseInt(raw: String): Int? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        text.toIntOrNull()?.let { return it }
        val double = text.toDoubleOrNull() ?: return null
        if (!double.isFinite() || double != floor(double)) return null
        if (double < Int.MIN_VALUE || double > Int.MAX_VALUE) return null
        return double.toInt()
    }

    /** Accepts #RRGGBB / RRGGBB / #AARRGGBB. Returns an opaque ARGB int. */
    fun parseColor(raw: String): Int? {
        val text = raw.trim().removePrefix("#")
        if (text.length != 6 && text.length != 8) return null
        if (!text.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return runCatching {
            val value = text.toLong(16)
            if (text.length == 6) (0xFF000000L or value).toInt() else value.toInt()
        }.getOrNull()
    }

    private class CourseBuilder(val name: String) {
        var teacher: String = ""
        var classroom: String = ""
        var note: String = ""
        var colorArgb: Int? = null
        val sessions: MutableList<ImportedSession> = mutableListOf()
    }
}
