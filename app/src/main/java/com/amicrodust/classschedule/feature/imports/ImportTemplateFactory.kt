package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportContext
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.PeriodSlot
import com.amicrodust.classschedule.domain.DefaultPeriodTemplate
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Generates fictional, ready-to-edit template files. No personal data is included. */
object ImportTemplateFactory {

    private val templateRows: List<List<String>> = listOf(
        listOf("课程名称", "星期", "开始节次", "结束节次", "开始周", "结束周", "单双周", "教师", "教室", "备注", "颜色"),
        listOf("高等数学", "1", "1", "2", "1", "16", "全", "林老师", "教一-101", "虚构示例，请按实际课表修改", "#7FA99B"),
        listOf("高等数学", "3", "3", "4", "1", "16", "全", "林老师", "教一-101", "虚构示例：同一课程多行表示多个时段", "#7FA99B"),
        listOf("大学英语", "2", "5", "6", "1", "16", "单", "周老师", "博雅楼-203", "虚构示例：单周上课", "#8CA8C7"),
    )

    fun filename(format: ImportFormat): String = when (format) {
        ImportFormat.CSV -> "课程表导入模板.csv"
        ImportFormat.XLSX -> "课程表导入模板.xlsx"
        ImportFormat.ICS -> "课程表导入模板.ics"
    }

    fun mimeType(format: ImportFormat): String = when (format) {
        ImportFormat.CSV -> "text/csv"
        ImportFormat.XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        ImportFormat.ICS -> "text/calendar"
    }

    fun bytes(format: ImportFormat, context: ImportContext?): ByteArray = when (format) {
        ImportFormat.CSV -> csvTemplate()
        ImportFormat.XLSX -> xlsxTemplate()
        ImportFormat.ICS -> icsTemplate(context)
    }

    private fun csvTemplate(): ByteArray {
        val text = templateRows.joinToString("\r\n") { row -> row.joinToString(",") { csvEscape(it) } } + "\r\n"
        val body = text.toByteArray(StandardCharsets.UTF_8)
        return byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body
    }

    private fun csvEscape(value: String): String =
        if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    private fun xlsxTemplate(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun add(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
            add("[Content_Types].xml", CONTENT_TYPES)
            add("_rels/.rels", ROOT_RELS)
            add("xl/workbook.xml", WORKBOOK)
            add("xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
            add("xl/worksheets/sheet1.xml", worksheetXml(templateRows))
        }
        return out.toByteArray()
    }

    private fun worksheetXml(rows: List<List<String>>): String {
        val sheet = StringBuilder()
        sheet.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sheet.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
        rows.forEachIndexed { rowIndex, row ->
            val rowNumber = rowIndex + 1
            sheet.append("<row r=\"").append(rowNumber).append("\">")
            row.forEachIndexed { columnIndex, value ->
                val ref = columnName(columnIndex) + rowNumber
                sheet.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t>")
                sheet.append(xmlEscape(value))
                sheet.append("</t></is></c>")
            }
            sheet.append("</row>")
        }
        sheet.append("</sheetData></worksheet>")
        return sheet.toString()
    }

    private fun columnName(index: Int): String {
        var n = index + 1
        val builder = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            builder.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return builder.reverse().toString()
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun icsTemplate(context: ImportContext?): ByteArray {
        val zone = context?.zoneId ?: ZoneId.systemDefault()
        val startDate: LocalDate = context?.semesterStart ?: LocalDate.now(zone)
        val periods: List<PeriodSlot> = context?.periods?.takeIf { it.isNotEmpty() } ?: DefaultPeriodTemplate.periods()
        val first: PeriodSlot = periods.first()
        val last: PeriodSlot = periods.getOrElse(1) { first }
        val startMinute = first.startMinute
        val endMinute = last.endMinute
        val start = startDate.atStartOfDay().plusMinutes(startMinute.toLong())
        val end = startDate.atStartOfDay().plusMinutes(endMinute.toLong())
        val count = (context?.totalWeeks ?: 16).coerceIn(1, 16)
        val formatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        val calendar = buildString {
            append("BEGIN:VCALENDAR\r\n")
            append("VERSION:2.0\r\n")
            append("PRODID:-//Class-Schedule//Import Template//ZH\r\n")
            append("CALSCALE:GREGORIAN\r\n")
            append("BEGIN:VEVENT\r\n")
            append("UID:template-1@class-schedule.invalid\r\n")
            append("DTSTAMP:20250101T000000Z\r\n")
            append("SUMMARY:高等数学\r\n")
            append("DTSTART;TZID=").append(zone.id).append(':').append(formatter.format(start)).append("\r\n")
            append("DTEND;TZID=").append(zone.id).append(':').append(formatter.format(end)).append("\r\n")
            append("RRULE:FREQ=WEEKLY;COUNT=").append(count).append("\r\n")
            append("LOCATION:教一-101\r\n")
            append("DESCRIPTION:虚构示例，可直接删除或修改\\n同一时间的不同星期请使用 BYDAY 或复制事件\r\n")
            append("END:VEVENT\r\n")
            append("END:VCALENDAR\r\n")
        }
        return calendar.toByteArray(StandardCharsets.UTF_8)
    }

    private const val CONTENT_TYPES =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
            "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
            "</Types>"

    private const val ROOT_RELS =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "</Relationships>"

    private const val WORKBOOK =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
            "<sheets><sheet name=\"课表\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"

    private const val WORKBOOK_RELS =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
            "</Relationships>"
}
