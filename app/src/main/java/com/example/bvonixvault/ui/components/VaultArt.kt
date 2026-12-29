package com.example.bvonixvault.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.bvonixvault.ui.theme.Tangerine
import com.example.bvonixvault.ui.theme.vault
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Modifier.vaultBackdrop(): Modifier {
    val base = MaterialTheme.colorScheme.background
    val flare = MaterialTheme.vault.heroGradientEnd
    return drawWithCache {
        val light = Brush.radialGradient(
            listOf(flare.copy(alpha = .8f), flare.copy(alpha = 0f)),
            Offset(size.width, 0f), size.width * .82f,
        )
        onDrawBehind {
            drawRect(base)
            drawRect(light)
        }
    }
}

/** Scalable, decorative combination dial. Cache paths and metallic gradients between frames. */
@Composable
fun Modifier.vaultDial(): Modifier {
    val palette = MaterialTheme.vault
    val dark = palette.hero.luminance() < .5f
    return drawWithCache {
        val w = size.width
        val h = size.height
        val r = minOf(w * .168f, h * .38f)
        val c = Offset(w * .785f, h * .54f)
        val background = Brush.horizontalGradient(
            0f to palette.hero, .48f to palette.heroGradientEnd,
            1f to if (dark) Color(0xFF9A430C) else Tangerine,
        )
        val brass = Color(0xFFAC642E)
        val light = Color(0xFFFFF8E8)
        val shade = Color(0xFF623517)
        val gold = Color(0xFFEAB685)
        val metal = Brush.sweepGradient(listOf(gold, shade, gold, light, brass, light, gold, shade, gold), c)
        val face = Brush.linearGradient(listOf(light, Color(0xFFF6D6B6), brass), c - Offset(r,r), c + Offset(r,r))
        val bevel = Brush.sweepGradient(listOf(light, gold, light, brass, light, gold, light), c)
        val shadow = Brush.radialGradient(listOf(shade, shade.copy(alpha = 0f)), c + Offset(r*.1f,r*.18f), r*1.35f)
        val waves = Path().apply {
            repeat(22) { i ->
                val t = i / 21f
                moveTo(w * (.1f + .38f*t), h)
                cubicTo(w*.76f, h*(.85f+t*.3f), w*(.45f+t*.21f), -h*.2f, w*1.1f, h*(t*.68f-.14f))
            }
        }
        val ticks = Path().apply {
            repeat(60) { i ->
                val angle = Math.PI * i / 30
                val unit = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val a = c + unit * (r*.85f)
                val b = c + unit * (r * if (i%5 == 0) .72f else .79f)
                moveTo(a.x,a.y)
                lineTo(b.x,b.y)
            }
        }
        onDrawBehind {
            drawRect(background)
            drawPath(waves, Color.White.copy(alpha = if (dark) .19f else .55f), style = Stroke(.7.dp.toPx()))
            drawRect(shadow)
            drawCircle(metal,r,c)
            drawCircle(light,r*.93f,c)
            drawCircle(shade,r*.91f,c)
            drawCircle(face,r*.89f,c)
            drawPath(ticks, shade, style = Stroke(r*.014f))
            drawCircle(shade.copy(alpha=.6f),r*.57f,c+Offset(r*.045f,r*.07f))
            drawCircle(metal,r*.57f,c)
            drawCircle(light,r*.51f,c)
            drawCircle(bevel,r*.49f,c)
        }
    }
}
