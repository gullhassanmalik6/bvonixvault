package com.example.bvonixvault

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.bvonixvault.ui.gate.OnboardingScreen
import com.example.bvonixvault.ui.theme.SecureVaultTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun getStarted_reachesPasswordSetup() {
        var started = false
        composeRule.setContent {
            SecureVaultTheme {
                OnboardingScreen(onGetStarted = { started = true })
            }
        }
        composeRule.onNodeWithText("Get started").performClick()
        assertTrue(started)
    }

    @Test
    fun learnAboutSecurity_isOffered() {
        var opened = false
        composeRule.setContent {
            SecureVaultTheme {
                OnboardingScreen(onGetStarted = {}, onLearnAboutSecurity = { opened = true })
            }
        }
        composeRule.onNodeWithText("Learn about security").performClick()
        assertTrue(opened)
    }
}
