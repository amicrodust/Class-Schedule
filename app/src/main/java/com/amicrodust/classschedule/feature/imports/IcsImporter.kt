package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportContext
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.ImportParseResult
import com.amicrodust.classschedule.core.model.ImportedCourse
import com.amicrodust.classschedule.core.model.ImportedSession
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import com.amicrodust.classschedule.core.model.IssueSeverity
import com.amicrodust.classschedule.core.model.Semester
import com.amicrodust.classschedule.core.model.WeekParity
import com.amicrodust.classschedule.domain.Limits
import com.amicrodust.classschedule.domain.WeekCalculator
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Importer for ICS calendars. Weekly recurring VEVENTs (RRULE:FREQ=WEEKLY, INTERVAL 1 or 2,
 * BYDAY, COUNT/UNTIL) are converted to timetable sessions. Clock times are mapped to the
 * nearest period that contains them (or the nearest period boundary when they do not align).
 */
class IcsImporter : ScheduleImporter {
    override val format: ImportFormat = ImportFormat.ICS

    override fun parse(bytes: ByteArray, context: ImportContext): ImportParseResult {
        if (bytes.size > ImportLimits.ICS_MAX_BYTES) {
            return fatalResult(format, IssueCode.IMPORT_TOO_LARGE, (ImportLimits.ICS_MAX_BYTES / 1024).toString())
        }
        if (bytes.isEmpty()) return fatalResult(format, IssueCode.IMPORT_EMPTY_FILE)
        val payload = stripBom(bytes)
        val text = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(payload))
                .toString()
        } catch (_: CharacterCodingException) {
            return fatalResult(format, IssueCode.IMPORT_ICS_INVALID)
        }
        if (text.isBlank()) return fatalResult(format, IssueCode.IMPORT_EMPTY_FILE)

        val logicalLines = unfold(text)
        val events = mutableListOf<IcsEvent>()
        var inEvent = false
        var alarmDepth = 0
        var currentLine = 0
        var currentProps = mutableListOf<IcsProperty>()
        var calendarSeen = false
        for ((lineNo, line) in logicalLines) {
            val property = parseProperty(line) ?: continue
            when (property.name) {
                "BEGIN" -> when (property.value.uppercase(Locale.ROOT)) {
                    "VCALENDAR" -> calendarSeen = true
                    "VEVENT" -> if (!inEvent) {
                        inEvent = true
                        alarmDepth = 0
                        currentLine = lineNo
                        currentProps = mutableListOf()
                    }
                    "VALARM" -> if (inEvent) alarmDepth++
                }
                "END" -> when (property.value.uppercase(Locale.ROOT)) {
                    "VALARM" -> if (alarmDepth > 0) alarmDepth--
                    "VEVENT" -> if (inEvent) {
                        events += IcsEvent(currentLine, currentProps.toList())
                        inEvent = false
                        alarmDepth = 0
                        currentProps = mutableListOf()
                    }
                }
                else -> if (inEvent && alarmDepth == 0) currentProps += property
            }
        }
        if (!calendarSeen || inEvent) return fatalResult(format, IssueCode.IMPORT_ICS_INVALID)
        if (events.isEmpty()) {
            return ImportParseResult(
                format = format,
                courses = emptyList(),
                issues = listOf(Issue(IssueCode.IMPORT_NO_DATA_ROWS)),
                rowCount = 0,
                fatal = true,
            )
        }

        val issues = mutableListOf<Issue>()
        val semester = Semester(name = "", firstWeekMonday = context.semesterStart, totalWeeks = context.totalWeeks)
        val semesterEnd = semester.firstWeekMonday.plusDays(7L * context.totalWeeks - 1)
        val courses = LinkedHashMap<String, CourseBuilder>()
        val seenSessions = mutableMapOf<String, Int>()

        for (event in events) {
            val props = event.properties
            val summary = props.firstOrNull { it.name == "SUMMARY" }?.let { unescapeText(it.value).trim() }.orEmpty()
            val location = props.firstOrNull { it.name == "LOCATION" }?.let { unescapeText(it.value).trim() }.orEmpty()
            val description = props.firstOrNull { it.name == "DESCRIPTION" }?.let { unescapeText(it.value) }.orEmpty()
            var rowInvalid = false
            if (summary.isBlank()) {
                issues += Issue(IssueCode.IMPORT_ICS_MISSING_SUMMARY, line = event.line, field = "SUMMARY")
                rowInvalid = true
            } else if (summary.length > Limits.COURSE_NAME_MAX) {
                issues += Issue(IssueCode.TOO_LONG, line = event.line, field = "SUMMARY", args = listOf(Limits.COURSE_NAME_MAX.toString()))
                rowInvalid = true
            }
            if (location.length > Limits.CLASSROOM_MAX) {
                issues += Issue(IssueCode.TOO_LONG, line = event.line, field = "LOCATION", args = listOf(Limits.CLASSROOM_MAX.toString()))
                rowInvalid = true
            }
            if (description.length > Limits.COURSE_NOTE_MAX) {
                issues += Issue(IssueCode.TOO_LONG, line = event.line, field = "DESCRIPTION", args = listOf(Limits.COURSE_NOTE_MAX.toString()))
                rowInvalid = true
            }
            if (rowInvalid) continue

            val unsupported = props.firstOrNull { it.name == "EXDATE" || it.name == "RDATE" || it.name == "RECURRENCE-ID" }
            if (unsupported != null) {
                issues += Issue(
                    IssueCode.IMPORT_ICS_UNSUPPORTED,
                    line = event.line,
                    field = unsupported.name,
                    args = listOf(unsupported.name),
                )
                continue
            }

            val dtstart = props.firstOrNull { it.name == "DTSTART" }
            if (dtstart == null) {
                issues += Issue(IssueCode.IMPORT_ICS_NO_TIME, line = event.line, field = "DTSTART")
                continue
            }
            val startPoint = parsePoint(dtstart, context.zoneId)
            if (startPoint == null) {
                issues += Issue(IssueCode.IMPORT_ICS_INVALID_DATE, line = event.line, field = "DTSTART")
                continue
            }
            if (startPoint.isAllDay || startPoint.minuteOfDay == null) {
                issues += Issue(IssueCode.IMPORT_ICS_ALL_DAY, line = event.line, field = "DTSTART")
                continue
            }
            val startMinute = startPoint.minuteOfDay

            var endMinute: Int? = null
            val dtend = props.firstOrNull { it.name == "DTEND" }
            if (dtend != null) {
                val endPoint = parsePoint(dtend, context.zoneId)
                if (endPoint == null) {
                    issues += Issue(IssueCode.IMPORT_ICS_INVALID_DATE, line = event.line, field = "DTEND")
                    continue
                }
                if (endPoint.isAllDay || endPoint.minuteOfDay == null) {
                    issues += Issue(IssueCode.IMPORT_ICS_ALL_DAY, line = event.line, field = "DTEND")
                    continue
                }
                if (endPoint.date != startPoint.date) {
                    issues += Issue(IssueCode.IMPORT_ICS_UNSUPPORTED, line = event.line, field = "DTEND", args = listOf("跨日事件"))
                    continue
                }
                endMinute = endPoint.minuteOfDay
            } else {
                val durationProp = props.firstOrNull { it.name == "DURATION" }
                val duration = durationProp?.let { parseDurationMinutes(it.value) }
                if (duration != null && duration > 0) {
                    val candidate = startMinute + duration
                    if (candidate < 24 * 60) endMinute = candidate
                }
            }
            if (endMinute == null || endMinute <= startMinute) {
                issues += Issue(IssueCode.IMPORT_ICS_NO_TIME, line = event.line, field = "DTEND")
                continue
            }

            val startWeek = WeekCalculator.weekOf(startPoint.date, semester)
            if (startWeek == null) {
                issues += Issue(
                    IssueCode.IMPORT_ICS_WEEK_OUTSIDE,
                    line = event.line,
                    field = "DTSTART",
                    args = listOf(context.totalWeeks.toString()),
                )
                continue
            }

            val startPeriod = periodForStart(context, startMinute)
            val endPeriod = periodForEnd(context, endMinute!!)
            if (startPeriod == null || endPeriod == null || startPeriod > endPeriod) {
                issues += Issue(
                    IssueCode.IMPORT_ICS_TIME_MAPPING_FAILED,
                    line = event.line,
                    field = "DTSTART",
                    args = listOf("${formatMinutes(startMinute)}–${formatMinutes(endMinute)}"),
                )
                continue
            }

            val sessions = mutableListOf<ImportedSession>()
            val rruleProp = props.firstOrNull { it.name == "RRULE" }
            if (rruleProp == null) {
                sessions += ImportedSession(
                    dayOfWeek = startPoint.date.dayOfWeek.value,
                    startPeriod = startPeriod,
                    endPeriod = endPeriod,
                    startWeek = startWeek,
                    endWeek = startWeek,
                    parity = WeekParity.ALL,
                )
            } else {
                val parsedRule = parseRule(rruleProp, event.line, issues, context.zoneId) ?: continue
                val days = parsedRule.days.ifEmpty { listOf(startPoint.date.dayOfWeek.value) }
                    .distinct().sorted()
                val parity = when (parsedRule.interval) {
                    1 -> WeekParity.ALL
                    else -> if (startWeek % 2 == 1) WeekParity.ODD else WeekParity.EVEN
                }
                val firstWeek = IntArray(8) { -1 }
                val lastWeek = IntArray(8) { -1 }

                fun record(week: Int, day: Int): Boolean {
                    val date = WeekCalculator.dateOf(semester, week, day)
                    if (date < startPoint.date) return true
                    if (firstWeek[day] < 0) firstWeek[day] = week
                    lastWeek[day] = week
                    return true
                }

                when {
                    parsedRule.count != null -> {
                        var remaining = parsedRule.count
                        loop@ for (week in startWeek..context.totalWeeks) {
                            if (!WeekCalculator.parityMatches(parity, week)) continue
                            for (day in days) {
                                if (remaining <= 0) break@loop
                                val date = WeekCalculator.dateOf(semester, week, day)
                                if (date < startPoint.date) continue
                                record(week, day)
                                remaining--
                            }
                        }
                        if (remaining > 0) {
                            issues += Issue(
                                IssueCode.IMPORT_WEEK_CLAMPED,
                                line = event.line,
                                field = "RRULE",
                                args = listOf(context.totalWeeks.toString()),
                                severity = IssueSeverity.WARNING,
                            )
                        }
                    }
                    parsedRule.untilDate != null -> {
                        val until = parsedRule.untilDate
                        if (until > semesterEnd) {
                            issues += Issue(
                                IssueCode.IMPORT_WEEK_CLAMPED,
                                line = event.line,
                                field = "RRULE",
                                args = listOf(context.totalWeeks.toString()),
                                severity = IssueSeverity.WARNING,
                            )
                        }
                        for (week in startWeek..context.totalWeeks) {
                            if (!WeekCalculator.parityMatches(parity, week)) continue
                            for (day in days) {
                                val date = WeekCalculator.dateOf(semester, week, day)
                                if (date < startPoint.date || date > until) continue
                                record(week, day)
                            }
                        }
                    }
                    else -> {
                        issues += Issue(
                            IssueCode.IMPORT_WEEK_CLAMPED,
                            line = event.line,
                            field = "RRULE",
                            args = listOf(context.totalWeeks.toString()),
                            severity = IssueSeverity.WARNING,
                        )
                        for (week in startWeek..context.totalWeeks) {
                            if (!WeekCalculator.parityMatches(parity, week)) continue
                            for (day in days) {
                                val date = WeekCalculator.dateOf(semester, week, day)
                                if (date < startPoint.date) continue
                                record(week, day)
                            }
                        }
                    }
                }

                for (day in days) {
                    if (firstWeek[day] > 0 && lastWeek[day] >= firstWeek[day]) {
                        sessions += ImportedSession(
                            dayOfWeek = day,
                            startPeriod = startPeriod,
                            endPeriod = endPeriod,
                            startWeek = firstWeek[day],
                            endWeek = lastWeek[day],
                            parity = parity,
                        )
                    }
                }
                if (sessions.isEmpty()) {
                    issues += Issue(
                        IssueCode.IMPORT_ICS_WEEK_OUTSIDE,
                        line = event.line,
                        field = "RRULE",
                        args = listOf(context.totalWeeks.toString()),
                    )
                    continue
                }
            }

            val normalizedName = summary.lowercase(Locale.ROOT)
            for (session in sessions) {
                val signatureKey = "$normalizedName|$session"
                val previousLine = seenSessions[signatureKey]
                if (previousLine != null) {
                    issues += Issue(
                        IssueCode.IMPORT_DUPLICATE_ROW,
                        line = event.line,
                        severity = IssueSeverity.WARNING,
                        args = listOf(previousLine.toString()),
                    )
                    continue
                }
                seenSessions[signatureKey] = event.line
                val builder = courses.getOrPut(normalizedName) { CourseBuilder(summary) }
                builder.classroom = builder.classroom.ifBlank { location }
                builder.note = builder.note.ifBlank { description }
                builder.sessions += session
            }
        }

        val importedCourses = courses.values.map { builder ->
            ImportedCourse(
                name = builder.name,
                classroom = builder.classroom,
                note = builder.note,
                sessions = builder.sessions,
            )
        }
        return ImportParseResult(
            format = format,
            courses = importedCourses,
            issues = issues,
            rowCount = events.size,
            fatal = false,
        )
    }

    private fun periodForStart(context: ImportContext, minute: Int): Int? {
        if (context.periods.isEmpty()) return null
        val containing = context.periods.firstOrNull { minute >= it.startMinute && minute < it.endMinute }
        val slot = containing ?: context.periods.minByOrNull { abs(it.startMinute - minute) }
        return slot?.index
    }

    private fun periodForEnd(context: ImportContext, minute: Int): Int? {
        if (context.periods.isEmpty()) return null
        val containing = context.periods.firstOrNull { minute > it.startMinute && minute <= it.endMinute }
        val slot = containing ?: context.periods.minByOrNull { abs(it.endMinute - minute) }
        return slot?.index
    }

    private data class ParsedRule(
        val interval: Int,
        val days: List<Int>,
        val count: Int?,
        val untilDate: LocalDate?,
    )

    private fun parseRule(prop: IcsProperty, line: Int, issues: MutableList<Issue>, zoneId: ZoneId): ParsedRule? {
        val parts = prop.value.split(';').filter { it.isNotBlank() }.associate { part ->
            val eq = part.indexOf('=')
            if (eq < 0) part.trim().uppercase(Locale.ROOT) to "" else
                part.substring(0, eq).trim().uppercase(Locale.ROOT) to part.substring(eq + 1).trim()
        }
        val freq = parts["FREQ"]?.uppercase(Locale.ROOT)
        if (freq != "WEEKLY") {
            issues += Issue(
                IssueCode.IMPORT_ICS_UNSUPPORTED,
                line = line,
                field = "RRULE",
                args = listOf(prop.value),
            )
            return null
        }
        val interval = parts["INTERVAL"]?.toIntOrNull() ?: 1
        if (interval != 1 && interval != 2) {
            issues += Issue(
                IssueCode.IMPORT_ICS_INTERVAL_UNSUPPORTED,
                line = line,
                field = "RRULE",
                args = listOf(interval.toString()),
            )
            return null
        }
        val days = mutableListOf<Int>()
        val rawDays = parts["BYDAY"]
        if (!rawDays.isNullOrBlank()) {
            for (tokenRaw in rawDays.split(',')) {
                val token = tokenRaw.trim().uppercase(Locale.ROOT)
                val match = Regex("^[+-]?\\d*([A-Z]{2})$").matchEntire(token)
                val day = match?.groupValues?.get(1)?.let(::weekdayFromCode)
                if (day == null) {
                    issues += Issue(IssueCode.IMPORT_ICS_INVALID_DATE, line = line, field = "RRULE")
                    return null
                }
                days += day
            }
        }
        val count = parts["COUNT"]?.let { raw ->
            raw.toIntOrNull()?.takeIf { it > 0 } ?: run {
                issues += Issue(IssueCode.IMPORT_ICS_INVALID_DATE, line = line, field = "RRULE")
                return null
            }
        }
        val until = parts["UNTIL"]?.let { raw ->
            parseUntilDate(raw, zoneId) ?: run {
                issues += Issue(IssueCode.IMPORT_ICS_INVALID_DATE, line = line, field = "RRULE")
                return null
            }
        }
        return ParsedRule(interval, days, count, until)
    }

    private fun parseUntilDate(raw: String, zoneId: ZoneId): LocalDate? {
        val value = raw.trim()
        if (Regex("^\\d{8}$").matches(value)) {
            return runCatching { LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
        }
        val match = Regex("^(\\d{4})(\\d{2})(\\d{2})T(\\d{2})(\\d{2})(\\d{2})(Z)?$").matchEntire(value) ?: return null
        return runCatching {
            val local = LocalDateTime.of(
                match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt(),
                match.groupValues[4].toInt(), match.groupValues[5].toInt(), match.groupValues[6].toInt(),
            )
            if (match.groupValues[7] == "Z") {
                local.atZone(ZoneOffset.UTC).withZoneSameInstant(zoneId).toLocalDate()
            } else {
                local.toLocalDate()
            }
        }.getOrNull()
    }

    private fun weekdayFromCode(code: String): Int? = when (code) {
        "MO" -> 1
        "TU" -> 2
        "WE" -> 3
        "TH" -> 4
        "FR" -> 5
        "SA" -> 6
        "SU" -> 7
        else -> null
    }

    private data class IcsPoint(val date: LocalDate, val minuteOfDay: Int?, val isAllDay: Boolean)

    private fun parsePoint(prop: IcsProperty, defaultZone: ZoneId): IcsPoint? {
        val raw = prop.value.trim()
        if (Regex("^\\d{8}$").matches(raw) || prop.params["VALUE"]?.uppercase(Locale.ROOT) == "DATE") {
            if (!Regex("^\\d{8}$").matches(raw)) return null
            val date = runCatching { LocalDate.parse(raw, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull() ?: return null
            return IcsPoint(date, null, true)
        }
        val match = Regex("^(\\d{4})(\\d{2})(\\d{2})T(\\d{2})(\\d{2})(\\d{2})(Z)?$").matchEntire(raw) ?: return null
        return runCatching {
            val local = LocalDateTime.of(
                match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt(),
                match.groupValues[4].toInt(), match.groupValues[5].toInt(), match.groupValues[6].toInt(),
            )
            val zoned = when {
                match.groupValues[7] == "Z" -> local.atZone(ZoneOffset.UTC).withZoneSameInstant(defaultZone)
                !prop.params["TZID"].isNullOrBlank() -> {
                    val zone = ZoneId.of(prop.params.getValue("TZID").trim('"'))
                    local.atZone(zone).withZoneSameInstant(defaultZone)
                }
                else -> local.atZone(defaultZone)
            }
            IcsPoint(zoned.toLocalDate(), zoned.hour * 60 + zoned.minute, false)
        }.getOrNull()
    }

    private fun parseDurationMinutes(raw: String): Int? {
        val match = Regex("^P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$").matchEntire(raw.trim())
            ?: return null
        val days = match.groupValues[1].toIntOrNull() ?: 0
        val hours = match.groupValues[2].toIntOrNull() ?: 0
        val minutes = match.groupValues[3].toIntOrNull() ?: 0
        val seconds = match.groupValues[4].toIntOrNull() ?: 0
        return days * 1440 + hours * 60 + minutes + seconds / 60
    }

    private fun formatMinutes(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)

    private fun stripBom(bytes: ByteArray): ByteArray =
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }

    private fun unfold(text: String): List<Pair<Int, String>> {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val result = mutableListOf<Pair<Int, String>>()
        normalized.split('\n').forEachIndexed { index, raw ->
            if (raw.isEmpty()) return@forEachIndexed
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && result.isNotEmpty()) {
                val (startLine, previous) = result.removeAt(result.lastIndex)
                result.add(startLine to previous + raw.substring(1))
            } else {
                result.add((index + 1) to raw)
            }
        }
        return result
    }

    private data class IcsProperty(val name: String, val params: Map<String, String>, val value: String)
    private data class IcsEvent(val line: Int, val properties: List<IcsProperty>)

    private fun parseProperty(line: String): IcsProperty? {
        var inQuotes = false
        var colon = -1
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') inQuotes = !inQuotes
            if (c == ':' && !inQuotes) {
                colon = i
                break
            }
        }
        if (colon <= 0) return null
        val head = line.substring(0, colon)
        val value = line.substring(colon + 1)
        val parts = splitOutsideQuotes(head, ';')
        val name = parts.firstOrNull()?.trim()?.uppercase(Locale.ROOT) ?: return null
        if (name.isEmpty()) return null
        val params = parts.drop(1).mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null else part.substring(0, eq).trim().uppercase(Locale.ROOT) to part.substring(eq + 1).trim().trim('"')
        }.toMap()
        return IcsProperty(name, params, value)
    }

    private fun splitOutsideQuotes(text: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (c in text) {
            if (c == '"') inQuotes = !inQuotes
            if (c == delimiter && !inQuotes) {
                result += current.toString()
                current.clear()
            } else {
                current.append(c)
            }
        }
        result += current.toString()
        return result
    }

    private fun unescapeText(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    'n', 'N' -> out.append('\n')
                    ',', ';', '\\' -> out.append(next)
                    else -> out.append(next)
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    private class CourseBuilder(val name: String) {
        var classroom: String = ""
        var note: String = ""
        val sessions: MutableList<ImportedSession> = mutableListOf()
    }
}
