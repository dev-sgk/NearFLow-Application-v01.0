package com.nascraft.neerflow

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class NearFlowUiSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun customerHomeAddToCartAndTabNavigationWorkCleanly() {
        composeRule.onNodeWithText("Your Needs. Our Flow.").assertIsDisplayed()
        composeRule.onNodeWithText("Daily Essentials").assertIsDisplayed()

        // Tap first ADD button and verify sticky Checkout bar appears
        composeRule.onAllNodesWithText("ADD").onFirst().performClick()
        composeRule.onNodeWithText("Checkout").assertIsDisplayed()

        // Navigate across bottom tabs cleanly
        composeRule.onNodeWithText("Shop").performClick()
        composeRule.onNodeWithText("Orders").performClick()
        composeRule.onNodeWithText("No orders yet").assertIsDisplayed()

        composeRule.onNodeWithText("Profile").performClick()
        composeRule.onNodeWithText("Workspace & Preview").assertIsDisplayed()
    }
}
