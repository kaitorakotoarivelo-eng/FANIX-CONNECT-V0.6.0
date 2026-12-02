package com.fanix.connect.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FxCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val fx = LocalFx.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fx.card)
            .border(1.dp, fx.cardBorder, shape)
            .padding(16.dp),
        content = content
    )
}

/** Voyant lumineux. Il change de couleur en douceur et pulse pendant la connexion. */
@Composable
fun GlowDot(color: Color, pulse: Boolean = false, dot: Dp = 12.dp) {
    val c by animateColorAsState(color, tween(500), label = "led")
    val alpha = if (pulse) {
        val inf = rememberInfiniteTransition(label = "pulse")
        val a by inf.animateFloat(
            initialValue = 0.4f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "a"
        )
        a
    } else 1f
    Canvas(Modifier.size(dot * 2)) {
        val r = this.size.minDimension / 2f
        drawCircle(c.copy(alpha = 0.22f * alpha), radius = r)
        drawCircle(c.copy(alpha = alpha), radius = r * 0.52f)
        drawCircle(
            Color.White.copy(alpha = 0.35f * alpha), radius = r * 0.17f,
            center = Offset(center.x - r * 0.12f, center.y - r * 0.12f)
        )
    }
}

@Composable
fun FanixLogo(dp: Dp = 56.dp) {
    Canvas(Modifier.size(dp)) {
        val w = this.size.width
        val cx = w / 2f
        val cy = w * 0.74f
        val sw = w * 0.085f
        val brush = Brush.linearGradient(
            listOf(Cyan, Color(0xFF3B82F6)), start = Offset(0f, 0f), end = Offset(w, w)
        )
        for (k in listOf(0.2f, 0.38f, 0.56f)) {
            val r = w * k
            drawArc(
                brush = brush, startAngle = 225f, sweepAngle = 90f, useCenter = false,
                topLeft = Offset(cx - r, cy - r), size = Size(2 * r, 2 * r),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
        drawCircle(brush, radius = sw * 0.95f, center = Offset(cx, cy))
    }
}

/** Radar : faisceau lumineux qui tourne, onde cyan pulsante, un point vert par téléphone trouvé. */
@Composable
fun Radar(scanning: Boolean, ids: List<String>, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "radar")
    val angle by inf.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
        label = "angle"
    )
    val wave by inf.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing)),
        label = "wave"
    )
    val strength = if (scanning) 1f else 0.3f
    Canvas(modifier.aspectRatio(1f)) {
        val r = size.minDimension / 2f
        val c = center
        for (i in 1..4) {
            drawCircle(Cyan.copy(alpha = 0.18f), radius = r * i / 4f, style = Stroke(width = 1.5f))
        }
        drawLine(Cyan.copy(alpha = 0.12f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5f)
        drawLine(Cyan.copy(alpha = 0.12f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5f)
        rotate(angle, pivot = c) {
            drawCircle(
                brush = Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.72f to Color.Transparent,
                    1f to Cyan.copy(alpha = 0.55f * strength),
                    center = c
                ),
                radius = r, center = c
            )
        }
        drawCircle(Cyan.copy(alpha = (1f - wave) * 0.45f * strength), radius = r * wave, style = Stroke(width = 3f))
        ids.forEach { id ->
            val h = id.hashCode()
            val a = ((h and 0xFFFF) / 65535f) * 2f * PI.toFloat()
            val d = r * (0.3f + 0.6f * (((h shr 16) and 0xFF) / 255f))
            val p = Offset(c.x + cos(a) * d, c.y + sin(a) * d)
            drawCircle(Green.copy(alpha = 0.25f), radius = 17f, center = p)
            drawCircle(Green, radius = 7f, center = p)
        }
        drawCircle(Cyan, radius = 8f, center = c)
    }
}

@Composable
fun ScreenTitle(title: String, subtitle: String) {
    val fx = LocalFx.current
    Column(Modifier.padding(bottom = 14.dp)) {
        Text(title, color = fx.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = fx.sub, fontSize = 13.sp)
    }
}

@Composable
fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val fx = LocalFx.current
    FxCard(modifier) {
        Text(label, color = fx.sub, fontSize = 12.sp)
        Spacer(Modifier.padding(top = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlowDot(color, dot = 6.dp)
            Spacer(Modifier.width(6.dp))
            Text(value, color = fx.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun InfoRow(label: String, value: String, color: Color? = null) {
    val fx = LocalFx.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = fx.sub, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (color != null) {
                GlowDot(color, dot = 5.dp)
                Spacer(Modifier.width(6.dp))
            }
            Text(value, color = fx.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}
