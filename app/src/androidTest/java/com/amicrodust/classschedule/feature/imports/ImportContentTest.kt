package com.amicrodust.classschedule.feature.imports

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amicrodust.classschedule.core.designsystem.ClassScheduleTheme
import com.amicrodust.classschedule.core.model.ImportFormat
import com.amicrodust.classschedule.core.model.ImportParseResult
import com.amicrodust.classschedule.core.model.ImportedCourse
import com.amicrodust.classschedule.core.model.ImportedSession
import com.amicrodust.classschedule.core.model.ThemeMode
import com.amicrodust.classschedule.core.model.WeekParity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImportContentTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun preview_showsSummaryAndApplyTriggersImport() {
        var chooseFileCalls = 0
        var applyCalls = 0
        rule.setContent {
            ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
                ImportContent(
                    state = sampleState(),
                    onChooseFile = { chooseFileCalls++ },
                    onExportCsv = {},
                    onExportXlsx = {},
                    onExportIcs = {},
                    onReplaceModeChange = {},
                    onRequestApply = { applyCalls++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        rule.onNodeWithText("选择文件").performClick()
        assertEquals(1, chooseFileCalls)
        rule.onNodeWithText("已读取：demo.csv").assertExists()
        rule.onNodeWithText("CSV · 2 门课程 · 2 个时段 · 3 行数据").assertExists()

        rule.onNode(hasScrollAction()).performScrollToNode(hasText("合并导入"))
        rule.onNodeWithText("合并导入").performClick()
        assertEquals(1, applyCalls)
    }

    @Test
    fun preview_chooseReplaceModeCallsBackAndShowsDestructiveDescription() {
        var replaceSelection: Boolean? = null
        rule.setContent {
            ClassScheduleTheme(ThemeMode.LIGHT, dynamicColor = false) {
                ImportContent(
                    state = sampleState(),
                    onChooseFile = {},
                    onExportCsv = {},
                    onExportXlsx = {},
                    onExportIcs = {},
                    onReplaceModeChange = { replaceSelection = it },
                    onRequestApply = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        rule.onNode(hasScrollAction()).performScrollToNode(hasText("清空并替换现有课表"))
        rule.onNodeWithText("清空并替换现有课表").performClick()
        assertEquals(true, replaceSelection)

        rule.onNodeWithText("将删除现有 1 门课程、1 个时段和 0 个事件，再写入导入内容。").assertExists()
    }

    private fun sampleState(): ImportUiState {
        val parse = ImportParseResult(
            format = ImportFormat.CSV,
            courses = listOf(
                ImportedCourse(
                    name = "高等数学",
                    teacher = "林老师",
                    classroom = "教一-101",
                    colorArgb = 0xFF7FA99B.toInt(),
                    sessions = listOf(
                        ImportedSession(
                            dayOfWeek = 1, startPeriod = 1, endPeriod = 2,
                            startWeek = 1, endWeek = 16, parity = WeekParity.ALL,
                        ),
                    ),
                ),
                ImportedCourse(
                    name = "大学英语",
                    teacher = "周老师",
                    classroom = "博雅楼-203",
                    sessions = listOf(
                        ImportedSession(
                            dayOfWeek = 2, startPeriod = 3, endPeriod = 4,
                            startWeek = 1, endWeek = 16, parity = WeekParity.ODD,
                        ),
                    ),
                ),
            ),
            issues = emptyList(),
            rowCount = 3,
        )
        return ImportUiState(
            fileName = "demo.csv",
            parse = parse,
            analysis = ImportAnalysis(
                internalConflicts = emptyList(),
                existingConflicts = emptyList(),
                duplicateWithExisting = 0,
                existingCourseCount = 1,
                existingSessionCount = 1,
                existingEventCount = 0,
            ),
        )
    }
}
