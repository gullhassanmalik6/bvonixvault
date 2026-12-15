package com.example.bvonixvault.ui.gate

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bvonixvault.ui.components.LogoTile
import com.example.bvonixvault.ui.theme.Mint400
import com.example.bvonixvault.ui.theme.Navy900

private val SplashTile = Color(0xFF16263D)
private val SplashMuted = Color(0xFFB8C4D6)

/** Shown while the app checks whether a vault exists on this device. Always dark. */
@Composable
fun SplashScreen(message: String = "Opening your vault\u2026") {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Navy900)
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LogoTile(size = 112.dp, container = SplashTile, tint = Color.White)
            Text(
                text = "Secure Vault",
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Your Data. Your Device. Your Control.",
                color = SplashMuted,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LinearProgressIndicator(
                modifier = Modifier.width(120.dp),
                color = Mint400,
                trackColor = SplashTile,
            )
            Text(text = message, color = SplashMuted, fontSize = 14.sp)
        }
    }
}
