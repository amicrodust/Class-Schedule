package com.amicrodust.classschedule.feature.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.amicrodust.classschedule.feature.course.CourseDetailRoute
import com.amicrodust.classschedule.feature.course.CourseEditRoute
import com.amicrodust.classschedule.feature.events.EventEditRoute
import com.amicrodust.classschedule.feature.events.EventsRoute
import com.amicrodust.classschedule.feature.imports.ImportRoute
import com.amicrodust.classschedule.feature.settings.PeriodSettingsRoute
import com.amicrodust.classschedule.feature.settings.SemesterSettingsRoute
import com.amicrodust.classschedule.feature.settings.SettingsRoute
import com.amicrodust.classschedule.feature.timetable.TimetableRoute
import com.amicrodust.classschedule.ui.MainTab

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = TimetableRoute) {
        composable<TimetableRoute> {
            TimetableRoute(
                onTabSelected = { tab -> navController.navigateToTab(tab) },
                onOpenCourse = { id -> navController.navigate(CourseDetailRoute(id)) },
                onAddCourse = { day, period ->
                    navController.navigate(CourseEditRoute(presetDay = day, presetPeriod = period))
                },
                onOpenImport = { navController.navigate(ImportRoute) },
            )
        }
        composable<EventsRoute> {
            EventsRoute(
                onTabSelected = { tab -> navController.navigateToTab(tab) },
                onEditEvent = { id -> navController.navigate(EventEditRoute(eventId = id)) },
                onGoToTimetable = { navController.navigateToTab(MainTab.TIMETABLE) },
            )
        }
        composable<SettingsRoute> {
            SettingsRoute(
                onTabSelected = { tab -> navController.navigateToTab(tab) },
                onOpenSemesterSettings = { navController.navigate(SemesterSettingsRoute) },
                onOpenPeriodSettings = { navController.navigate(PeriodSettingsRoute) },
                onOpenImport = { navController.navigate(ImportRoute) },
            )
        }
        composable<CourseDetailRoute> {
            CourseDetailRoute(
                onBack = { navController.popBackStack() },
                onEditCourse = { id -> navController.navigate(CourseEditRoute(courseId = id)) },
                onAddEvent = { id -> navController.navigate(EventEditRoute(courseId = id)) },
                onEditEvent = { id -> navController.navigate(EventEditRoute(eventId = id)) },
                onOpenCopiedCourse = { id -> navController.navigate(CourseDetailRoute(id)) },
            )
        }
        composable<CourseEditRoute> {
            CourseEditRoute(onDone = { navController.popBackStack() })
        }
        composable<EventEditRoute> {
            EventEditRoute(onDone = { navController.popBackStack() })
        }
        composable<ImportRoute> {
            ImportRoute(
                onDone = {
                    navController.navigate(TimetableRoute) {
                        popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable<SemesterSettingsRoute> {
            SemesterSettingsRoute(onDone = { navController.popBackStack() })
        }
        composable<PeriodSettingsRoute> {
            PeriodSettingsRoute(onDone = { navController.popBackStack() })
        }
    }
}

private fun NavHostController.navigateToTab(tab: MainTab) {
    val route: Any = when (tab) {
        MainTab.TIMETABLE -> TimetableRoute
        MainTab.EVENTS -> EventsRoute
        MainTab.SETTINGS -> SettingsRoute
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
