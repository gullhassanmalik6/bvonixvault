package com.example.bvonixvault

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.ui.preview.HomeLayoutPreview
import com.example.bvonixvault.ui.preview.VaultLayoutPreview
import com.example.bvonixvault.ui.theme.SecureVaultTheme
import org.junit.Rule
import org.junit.Test
import java.io.File

class DesignOneTest {
    @get:Rule val rule = createComposeRule()

    private fun capture(name: String) {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.filesDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun homeLight() {
        rule.setContent { SecureVaultTheme(ThemeMode.Light) { HomeLayoutPreview() } }
        rule.onNodeWithContentDescription("Lock now").assertHasClickAction()
        rule.onNodeWithText("48 items").assertIsDisplayed()
        rule.onNodeWithText("Travel notes").assertHasClickAction()
        capture("home")
    }

    @Test fun homeDark() {
        rule.setContent { SecureVaultTheme(ThemeMode.Dark) { HomeLayoutPreview() } }
        rule.onNodeWithText("Encrypted").assertIsDisplayed()
        capture("dark")
    }

    @Test fun categoryFiltersAndSearch() {
        rule.setContent { SecureVaultTheme(ThemeMode.Light) { VaultLayoutPreview() } }
        capture("vault")
        rule.onNodeWithText("Custom").performClick()
        rule.onNodeWithText("No custom categories yet").assertExists()
        rule.onNodeWithText("Default").performClick()
        rule.onNodeWithText("Documents").assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Financial")
        rule.onNodeWithText("Financial Records").assertExists()
        rule.onNodeWithText("Documents").assertDoesNotExist()
    }
}
