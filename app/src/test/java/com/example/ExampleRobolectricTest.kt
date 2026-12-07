package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.BoardroomSessionState
import com.example.ui.components.ConferenceRoom3DStage
import com.example.ui.theme.TradexTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Tradex AI", appName)
    }

    @Test
    fun `conference room renders master ai and all 9 seated agents without crash`() {
        composeRule.setContent {
            TradexTheme {
                ConferenceRoom3DStage(
                    boardroomState = BoardroomSessionState(),
                    marketSnapshot = null,
                    lipSyncAmplitude = 0.4f,
                    onSelectAgent = {},
                    onOpenPrivateAgent = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("seat_master_ai").assertIsDisplayed()
        for (i in 1..9) {
            composeRule.onNodeWithTag("seat_agent_$i").assertIsDisplayed()
        }
    }
}
