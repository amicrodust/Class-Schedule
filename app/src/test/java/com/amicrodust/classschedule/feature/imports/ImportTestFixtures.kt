package com.amicrodust.classschedule.feature.imports

import com.amicrodust.classschedule.core.model.ImportContext
import com.amicrodust.classschedule.domain.DefaultPeriodTemplate
import java.time.LocalDate
import java.time.ZoneId

internal val TEST_CSV_HEADER =
    "课程名称,星期,开始节次,结束节次,开始周,结束周,单双周,教师,教室,备注,颜色"

internal fun testContext(
    totalWeeks: Int = 20,
    semesterStart: LocalDate = LocalDate.of(2026, 9, 7),
    zoneId: ZoneId = ZoneId.of("Asia/Shanghai"),
): ImportContext = ImportContext(
    totalWeeks = totalWeeks,
    periods = DefaultPeriodTemplate.periods(),
    semesterStart = semesterStart,
    zoneId = zoneId,
)
