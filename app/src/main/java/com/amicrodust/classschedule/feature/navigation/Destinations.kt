package com.amicrodust.classschedule.feature.navigation

import kotlinx.serialization.Serializable

@Serializable
data object TimetableRoute

@Serializable
data object EventsRoute

@Serializable
data object SettingsRoute

@Serializable
data class CourseDetailRoute(val courseId: Long)

@Serializable
data class CourseEditRoute(
    val courseId: Long? = null,
    val presetDay: Int? = null,
    val presetPeriod: Int? = null,
)

@Serializable
data class EventEditRoute(
    val eventId: Long? = null,
    val courseId: Long? = null,
)

@Serializable
data object ImportRoute

@Serializable
data object SemesterSettingsRoute

@Serializable
data object PeriodSettingsRoute
