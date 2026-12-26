package com.retro.walk

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*
import kotlin.math.*

// Visualizadores de la PSP, solos sobre fondo negro
@Composable
fun PspScreen(song: Song?, s: State, lines: Boolean, lineColor: Color) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (lines) PspLines(s.playing, lineColor, Modifier.fillMaxSize())
        else PspBars(s.playing, Modifier.fillMaxSize().padding(10.dp, 16.dp))
    }
}

@Composable
private fun frames() = produceState(0L) { while (true) withFrameNanos { value = it } }

// 12 columnas de 10 luces con resplandor: celeste abajo, naranja arriba y rojo en la punta
@Composable
private fun PspBars(playing: Boolean, modifier: Modifier) {
    val now = frames()
    val level = remember { FloatArray(12) }
    Canvas(modifier) {
        now.value // redibuja en cada cuadro
        val bands = Levels.bands
        val cw = size.width / 12
        val rh = size.height / 10
        val led = Size(cw * 0.5f, minOf(rh * 0.28f, cw * 0.22f))
        for (i in 0 until 12) {
            val goal = if (playing) bands[i] else 0f
            level[i] = if (goal > level[i]) level[i] + (goal - level[i]) * 0.6f else (level[i] - 0.025f).coerceAtLeast(goal)
            val lit = (level[i] * 10).roundToInt().coerceAtLeast(1)
            val x = i * cw + cw / 2
            for (r in 0 until 10) {
                val color = when { r == 9 -> Color(0xFFFF3B30); r >= 5 -> Color(0xFFFFA51E); else -> Color(0xFF3FE0E8) }
                val y = size.height - (r + 0.5f) * rh
                val at = Offset(x - led.width / 2, y - led.height / 2)
                val round = CornerRadius(led.height / 3)
                if (r >= lit) {
                    drawRoundRect(color.copy(alpha = 0.13f), at, led, round)
                    continue
                }
                // halo en dos capas: uno ancho y suave, otro pegado a la luz
                for ((radius, alpha) in listOf(cw * 0.75f to 0.3f, cw * 0.42f to 0.55f)) {
                    scale(1f, (rh / radius).coerceAtMost(1f), Offset(x, y)) {
                        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), Offset(x, y), radius), radius, Offset(x, y))
                    }
                }
                drawRoundRect(color, at, led, round)
                drawRoundRect(Color.White.copy(alpha = 0.8f), Offset(at.x + led.width * 0.12f, at.y + led.height * 0.12f),
                    Size(led.width * 0.76f, led.height * 0.45f), round)
            }
        }
    }
}

// Como en la PSP: un trazo brillante que sube y baja dentro de una lente y deja su estela
@Composable
private fun PspLines(playing: Boolean, color: Color, modifier: Modifier) {
    val now = frames()
    val points = remember { FloatArray(48) }
    val history = remember { ArrayDeque<FloatArray>() }
    val last = remember { longArrayOf(0L) }
    Canvas(modifier) {
        val t = now.value
        val seconds = (t % 1_000_000_000_000L) / 1e9f
        // un solo valor inválido (NaN) borraría las líneas enteras
        val wave = Levels.wave.let { w -> FloatArray(48) { if (w[it].isFinite()) w[it] else 0f } }
        val soft = FloatArray(48) { (wave[max(it - 1, 0)] + wave[it] * 2 + wave[min(it + 1, 47)]) / 4 }
        val peak = max(0.08f, soft.maxOf { abs(it) })
        val loud = (peak * 3f).coerceIn(0.55f, 1f)
        val level = sin(seconds * 5.3f) * 0.6f
        for (i in 0 until 48) {
            // los extremos siempre quedan en la línea central
            val lens = if (i == 0 || i == 47) 0f else sin(PI.toFloat() * i / 47).pow(1.3f)
            val goal = if (playing) lens * loud * (level + soft[i] / peak * 0.5f).coerceIn(-1f, 1f) else 0f
            val next = points[i] + (goal - points[i]) * 0.35f
            points[i] = if (next.isFinite()) next else 0f
        }
        if (t - last[0] > 60_000_000L) {
            last[0] = t
            history.addLast(points.copyOf())
            if (history.size > 26) history.removeFirst()
        }
        // con el color original va cambiando de azul a celeste y verde agua, como en la PSP
        val ink = if (color != Color(0xFF35E04A)) color
            else Color.hsv(200f + 40f * sin(seconds * 0.35f), 0.95f, 1f)
        val mid = size.height / 2
        val amp = minOf(size.height * 0.45f, size.width * 0.3f)
        val margin = size.width * 0.05f
        fun path(v: FloatArray): Path {
            val step = (size.width - margin * 2) / 47
            val p = Path()
            p.moveTo(0f, mid)
            p.lineTo(margin, mid)
            for (i in 1 until 48) {
                val x = margin + i * step
                val before = mid - v[i - 1] * amp
                p.quadraticTo(x - step, before, x - step / 2, (before + mid - v[i] * amp) / 2)
            }
            p.lineTo(size.width - margin, mid)
            p.lineTo(size.width, mid)
            return p
        }
        history.forEachIndexed { k, v ->
            drawPath(path(v), ink.copy(alpha = 0.2f + 0.45f * k / history.size), style = Stroke(1.3.dp.toPx()))
        }
        val front = path(points)
        drawPath(front, ink.copy(alpha = 0.25f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
        drawPath(front, lerp(ink, Color.White, 0.25f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}
