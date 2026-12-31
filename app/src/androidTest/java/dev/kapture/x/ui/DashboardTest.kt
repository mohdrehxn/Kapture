package dev.kapture.x.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.kapture.x.MainActivity
import org.junit.Rule
import org.junit.Test

class DashboardTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun selectingCurrentResolutionKeepsCaptureReadyWithoutPrompting() {
        val record = hasContentDescription("Start recording")
        compose.waitUntil(15_000L) { compose.onAllNodes(record).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(record).assertHasClickAction()
        compose.onNodeWithText("Resolution").performScrollTo().performClick()
        compose.onNodeWithText("The short edge", substring = true).assertExists()
        val choice = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(isSelected() and choice).performScrollTo().performClick()
        compose.onNode(record).assertHasClickAction()
    }

    @Test
    fun destinationsExposeOperationalSettingsAndCalculators() {
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Appearance").assertHasClickAction()
        compose.onNodeWithText("Tools").performClick()
        compose.onNodeWithText("Device capabilities").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Live").performClick()
        compose.onNodeWithContentDescription("Video bitrate in megabits per second")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Recordings").performClick()
        compose.onAllNodesWithText("Recordings").assertCountEquals(2)
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Recent recordings").assertExists()
    }
}
