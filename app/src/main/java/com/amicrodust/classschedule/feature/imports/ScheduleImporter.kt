package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportContext
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.ImportParseResult
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import java.nio.charset.StandardCharsets

/** Format specific timetable parser. Implementations are pure and never touch Android APIs. */
interface ScheduleImporter {
    val format: ImportFormat
    fun parse(bytes: ByteArray, context: ImportContext): ImportParseResult
}

object ImportLimits {
    const val CSV_MAX_BYTES = 512 * 1024
    const val ICS_MAX_BYTES = 512 * 1024
    const val XLSX_MAX_BYTES = 2 * 1024 * 1024
    const val MAX_ROWS = 2000
    const val MAX_ZIP_ENTRIES = 200
    const val MAX_ZIP_ENTRY_BYTES = 8 * 1024 * 1024
    const val MAX_ZIP_TOTAL_BYTES = 16 * 1024 * 1024
}

object ImportFormatRegistry {

    private val csv = CsvImporter()
    private val xlsx = XlsxImporter()
    private val ics = IcsImporter()

    fun detectFormat(fileName: String, mimeType: String?, bytes: ByteArray): ImportFormat? {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        when (extension) {
            "csv" -> return ImportFormat.CSV
            "xlsx" -> return ImportFormat.XLSX
            "ics", "ical", "ifb" -> return ImportFormat.ICS
            "xls", "xlsm", "xlsb" -> return null
        }
        if (!mimeType.isNullOrBlank()) {
            val mime = mimeType.lowercase()
            if (mime.contains("spreadsheetml") || mime.contains("sheet")) return ImportFormat.XLSX
            if (mime.contains("calendar")) return ImportFormat.ICS
            if (mime.contains("csv")) return ImportFormat.CSV
        }
        val start = bytes.dropWhile { it == 0x20.toByte() || it == 0x09.toByte() || it == 0x0A.toByte() || it == 0x0D.toByte() }
        if (start.size >= 4 && start[0] == 0x50.toByte() && start[1] == 0x4B.toByte() &&
            start[2] == 0x03.toByte() && start[3] == 0x04.toByte()
        ) {
            return ImportFormat.XLSX
        }
        val preview = String(bytes.take(4096).toByteArray(), StandardCharsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (preview.startsWith("BEGIN:VCALENDAR", ignoreCase = true)) return ImportFormat.ICS
        if (preview.contains(',') && (preview.contains('\n') || preview.contains('\r'))) return ImportFormat.CSV
        return null
    }

    fun parse(
        fileName: String,
        mimeType: String?,
        bytes: ByteArray,
        context: ImportContext,
    ): ImportParseResult {
        val format = detectFormat(fileName, mimeType, bytes)
            ?: return ImportParseResult(
                format = guessDisplayFormat(fileName, mimeType),
                courses = emptyList(),
                issues = listOf(Issue(IssueCode.IMPORT_UNSUPPORTED_FORMAT)),
                rowCount = 0,
                fatal = true,
            )
        return when (format) {
            ImportFormat.CSV -> csv.parse(bytes, context)
            ImportFormat.XLSX -> xlsx.parse(bytes, context)
            ImportFormat.ICS -> ics.parse(bytes, context)
        }
    }

    private fun guessDisplayFormat(fileName: String, mimeType: String?): ImportFormat {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            ext == "xlsx" || ext == "xlsm" || ext == "xlsb" || ext == "xls" -> ImportFormat.XLSX
            ext == "ics" || ext == "ical" -> ImportFormat.ICS
            ext == "csv" -> ImportFormat.CSV
            mimeType?.contains("calendar") == true -> ImportFormat.ICS
            mimeType?.contains("spreadsheet") == true -> ImportFormat.XLSX
            else -> ImportFormat.CSV
        }
    }
}

internal fun fatalResult(format: ImportFormat, code: IssueCode, vararg args: String): ImportParseResult =
    ImportParseResult(
        format = format,
        courses = emptyList(),
        issues = listOf(Issue(code = code, args = args.toList())),
        rowCount = 0,
        fatal = true,
    )
