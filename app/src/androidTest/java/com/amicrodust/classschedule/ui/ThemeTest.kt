package com.amicrodust.classschedule.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amicrodust.classschedule.core.designsystem.ClassScheduleTheme
import com.amicrodust.classschedule.core.model.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun lightAndDarkThemeModes_switchColorScheme() {
        var mode by mutableStateOf(ThemeMode.LIGHT)
        rule.setContent {
            ClassScheduleTheme(themeMode = mode, dynamicColor = false) {
                val light = MaterialTheme.colorScheme.background.luminance() >= 0.5f
                Text(if (light) "light-scheme" else "dark-scheme")
            }
        }

        rule.onNodeWithText("light-scheme").assertExists()
        rule.runOnIdle { mode = ThemeMode.DARK }
        rule.onNodeWithText("dark-scheme").assertExists()
        rule.runOnIdle { mode = ThemeMode.LIGHT }
        rule.onNodeWithText("light-scheme").assertExists()
    }
}
