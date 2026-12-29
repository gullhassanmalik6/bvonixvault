package com.example.bvonixvault

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation3.runtime.NavKey
import androidx.test.platform.app.InstrumentationRegistry
import com.example.bvonixvault.domain.model.ThemeMode
import com.example.bvonixvault.navigation.BackupRoute
import com.example.bvonixvault.navigation.HomeRoute
import com.example.bvonixvault.navigation.VaultNavigationBar
import com.example.bvonixvault.navigation.VaultRoute
import com.example.bvonixvault.ui.preview.BackupLayoutPreview
import com.example.bvonixvault.ui.preview.HomeLayoutPreview
import com.example.bvonixvault.ui.preview.VaultLayoutPreview
import com.example.bvonixvault.ui.theme.SecureVaultTheme
import java.io.File
import org.junit.Rule
import org.junit.Test

class DesignOneTest {
    @get:Rule val rule = createComposeRule()

    private fun show(tab: NavKey, theme: ThemeMode, body: @Composable () -> Unit) {
        rule.setContent {
            SecureVaultTheme(theme) {
                Scaffold(bottomBar = { VaultNavigationBar(tab) {} }) { padding ->
                    Box(Modifier.padding(padding)) { body() }
                }
            }
        }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        // The first redraw can exceed PixelCopy’s timeout on a cold emulator.
        val image = try {
            rule.onRoot().captureToImage()
        } catch (_: ComposeTimeoutException) {
            rule.waitForIdle()
            rule.onRoot().captureToImage()
        }
        val bitmap = image.asAndroidBitmap()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.filesDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun homeLight() {
        show(HomeRoute, ThemeMode.Light) { HomeLayoutPreview() }
        rule.onNodeWithContentDescription("Lock now").assertHasClickAction()
        rule.onNodeWithText("48 items").assertIsDisplayed()
        rule.onNodeWithText("Travel notes").assertHasClickAction()
        capture("home")
    }

    @Test fun homeDark() {
        show(HomeRoute, ThemeMode.Dark) { HomeLayoutPreview() }
        rule.onNodeWithText("Encrypted").assertIsDisplayed()
        capture("dark")
    }

    @Test fun backupOptions() {
        var changed = false
        show(BackupRoute, ThemeMode.Light) { BackupLayoutPreview { changed = !it } }
        rule.onNodeWithText("Backup verified").assertIsDisplayed()
        capture("backup")
        rule.onNodeWithText("Automatic backup").performClick()
        rule.runOnIdle { check(changed) }
    }

    @Test fun categoryFiltersAndSearch() {
        show(VaultRoute, ThemeMode.Light) { VaultLayoutPreview() }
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
