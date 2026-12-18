package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportContext
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.ImportParseResult
import com.amicrodust.classschedule.core.model.Issue
import com.amicrodust.classschedule.core.model.IssueCode
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * RFC 4180-style CSV reader: UTF-8 (with optional BOM), quoted commas, escaped quotes and quoted
 * newlines. GB18030 is intentionally not accepted; the user gets a clear decode error instead.
 */
class CsvImporter : ScheduleImporter {
    override val format: ImportFormat = ImportFormat.CSV

    override fun parse(bytes: ByteArray, context: ImportContext): ImportParseResult {
        if (bytes.size > ImportLimits.CSV_MAX_BYTES) {
            return fatalResult(format, IssueCode.IMPORT_TOO_LARGE, (ImportLimits.CSV_MAX_BYTES / 1024).toString())
        }
        val payload = stripUtf8Bom(bytes)
        if (payload.isEmpty()) return fatalResult(format, IssueCode.IMPORT_EMPTY_FILE)

        val text = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(payload))
                .toString()
        } catch (_: CharacterCodingException) {
            return fatalResult(format, IssueCode.IMPORT_CSV_DECODE_ERROR)
        }
        if (text.isBlank()) return fatalResult(format, IssueCode.IMPORT_EMPTY_FILE)

        val outcome = parseRecords(text)
        if (outcome.hadUnterminatedQuote) {
            return ImportParseResult(
                format = format,
                courses = emptyList(),
                issues = listOf(Issue(IssueCode.IMPORT_CSV_DECODE_ERROR)),
                rowCount = 0,
                fatal = true,
            )
        }
        return TabularScheduleParser.parse(outcome.rows, context, format)
    }

    private fun stripUtf8Bom(bytes: ByteArray): ByteArray =
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }

    private data class CsvOutcome(val rows: List<TabularRow>, val hadUnterminatedQuote: Boolean)

    private fun parseRecords(text: String): CsvOutcome {
        val rows = mutableListOf<TabularRow>()
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var line = 1
        var recordStart = 1
        var i = 0
        val n = text.length

        fun finishRecord() {
            fields.add(field.toString())
            field.clear()
            if (fields.any { it.isNotBlank() }) {
                rows.add(TabularRow(recordStart, fields.map { it.trim() }))
            }
            fields.clear()
        }

        while (i < n) {
            val c = text[i]
            if (inQuotes) {
                when (c) {
                    '"' -> {
                        if (i + 1 < n && text[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    }
                    '\n' -> {
                        field.append('\n')
                        line++
                    }
                    else -> field.append(c)
                }
            } else {
                when (c) {
                    '"' -> if (field.isEmpty()) inQuotes = true else field.append('"')
                    ',' -> {
                        fields.add(field.toString())
                        field.clear()
                    }
                    '\r' -> {
                        if (i + 1 < n && text[i + 1] == '\n') i++
                        finishRecord()
                        line++
                        recordStart = line
                    }
                    '\n' -> {
                        finishRecord()
                        line++
                        recordStart = line
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (inQuotes) {
            return CsvOutcome(emptyList(), hadUnterminatedQuote = true)
        }
        if (field.isNotEmpty() || fields.isNotEmpty()) finishRecord()
        return CsvOutcome(rows, hadUnterminatedQuote = false)
    }
}
