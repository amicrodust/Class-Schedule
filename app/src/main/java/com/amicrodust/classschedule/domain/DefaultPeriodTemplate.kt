package com.amicrodust.classschedule.domain

import com.amicrodust.classschedule.core.model.PeriodSlot

/** Default school-day rhythm offered on first launch; every time can be edited in settings. */
object DefaultPeriodTemplate {

    private val templates: List<Pair<Int, Int>> = listOf(
        8 * 60 to 8 * 60 + 45,
        8 * 60 + 55 to 9 * 60 + 40,
        10 * 60 to 10 * 60 + 45,
        10 * 60 + 55 to 11 * 60 + 40,
        14 * 60 to 14 * 60 + 45,
        14 * 60 + 55 to 15 * 60 + 40,
        16 * 60 to 16 * 60 + 45,
        16 * 60 + 55 to 17 * 60 + 40,
        19 * 60 to 19 * 60 + 45,
        19 * 60 + 55 to 20 * 60 + 40,
        20 * 60 + 50 to 21 * 60 + 35,
        21 * 60 + 45 to 22 * 60 + 30,
    )

    fun periods(count: Int = templates.size): List<PeriodSlot> =
        templates.take(count.coerceIn(Limits.MIN_PERIODS, Limits.MAX_PERIODS))
            .mapIndexed { i, (start, end) -> PeriodSlot(index = i + 1, startMinute = start, endMinute = end) }

    /** Default for a newly appended period: ten minutes after the last one, 45 minutes long. */
    fun appendPeriod(existing: List<PeriodSlot>): PeriodSlot? {
        if (existing.size >= Limits.MAX_PERIODS) return null
        val start = (existing.maxOfOrNull { it.endMinute } ?: 0) + 10
        val end = start + 45
        if (end > 1439) return null
        return PeriodSlot(index = existing.size + 1, startMinute = start, endMinute = end)
    }
}
