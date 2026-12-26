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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*

// Pantalla de música de la PSP: cabecera, datos, visualizador y tiempo
@Composable
fun PspScreen(song: Song?, s: State, lines: Boolean, lineColor: Color) {
    val c = LocalContext.current
    val format = remember(song?.uri) {
        val type = song?.let { c.contentResolver.getType(android.net.Uri.parse(it.uri)) } ?: ""
        when {
            "flac" in type -> "FLAC"
            "ogg" in type || "opus" in type -> "OPUS"
            else -> "MP3"
        }
    }
    val head = if (lines) listOf(Color(0xFF2FA5A5), Color(0xFF0F5F66)) else listOf(Color(0xFFAD9B72), Color(0xFF6E603F))
    val total = s.queue.size
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(head)).padding(12.dp, 5.dp)) {
            Text("♫ MUSIC", Modifier.weight(1f), fontSize = 16.sp)
            Text("(${if (total > 0) s.index + 1 else 0}/$total)", fontSize = 16.sp)
        }
        Row(Modifier.padding(12.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (lines) Cover(song, Modifier.size(52.dp), 140)
            else Box(Modifier.size(48.dp).border(2.dp, Color.White, RoundedCornerShape(8.dp)), Alignment.Center) {
                Text("${s.index + 1}", fontSize = 20.sp)
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text(song?.title ?: "", fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(song?.artist ?: "", Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$format ))", Modifier.padding(top = 4.dp).background(Color(0xFFF2F2F2), RoundedCornerShape(2.dp))
                        .padding(10.dp, 0.dp), color = Color.Black, fontSize = 12.sp)
                }
            }
        }
        if (lines) PspLines(s.playing, lineColor, Modifier.weight(1f).fillMaxWidth())
        else PspBars(s.playing, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp))
        Row(Modifier.fillMaxWidth().padding(14.dp, 8.dp), verticalAlignment = Alignment.Bottom) {
            Text(if (s.playing) "▶" else "❚❚", fontSize = 24.sp)
            if (s.shuffle) Text("SHUF", Modifier.padding(start = 24.dp).background(Color.White, RoundedCornerShape(50))
                .padding(10.dp, 0.dp), color = Color.Black, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth(0.6f), horizontalAlignment = Alignment.End) {
                Row {
                    Text(time(s.pos), color = Color(0xFF3355FF), fontSize = 18.sp)
                    Text(" / " + time(s.dur), fontSize = 18.sp)
                }
                val f = if (s.dur > 0) (s.pos.toFloat() / s.dur).coerceIn(0f, 1f) else 0f
                Box(Modifier.fillMaxWidth().height(4.dp).background(Color.White)) {
                    Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Color(0xFF2244EE)))
                }
            }
        }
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

// Muchas líneas finas (las ondas anteriores) detrás de una brillante, en forma de lente
@Composable
private fun PspLines(playing: Boolean, color: Color, modifier: Modifier) {
    val now = frames()
    val points = remember { FloatArray(48) }
    val history = remember { ArrayDeque<FloatArray>() }
    val last = remember { longArrayOf(0L) }
    Canvas(modifier) {
        val t = now.value
        val wave = Levels.wave
        val peak = max(0.2f, wave.maxOf { abs(it) })
        for (i in 0 until 48) {
            // los extremos siempre vuelven a la línea central
            val goal = if (playing) wave[i] / peak * sin(PI.toFloat() * i / 47).pow(1.3f) else 0f
            points[i] += (goal - points[i]) * 0.3f
        }
        if (t - last[0] > 70_000_000L) {
            last[0] = t
            history.addLast(points.copyOf())
            if (history.size > 18) history.removeFirst()
        }
        val mid = size.height / 2
        val amp = minOf(size.height * 0.45f, size.width * 0.35f)
        val margin = size.width * 0.06f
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
            drawPath(path(v), color.copy(alpha = 0.12f + 0.25f * k / history.size), style = Stroke(1.2.dp.toPx()))
        }
        val front = path(points)
        drawPath(front, color.copy(alpha = 0.15f), style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
        drawPath(front, color.copy(alpha = 0.4f), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
        drawPath(front, lerp(color, Color.White, 0.35f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}
