package com.isla2d.betablocker.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainScreenOpensSettings() {
        composeRule.onNodeWithText("Beta Blocker").assertIsDisplayed()
        composeRule.onNodeWithText("Grant accessibility access").assertIsDisplayed()

        composeRule.onNodeWithText("Censor settings").performClick()

        composeRule.onNodeWithText("Censor Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Sensitivity: 50%").assertIsDisplayed()
    }
}
