package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.AvatarState
import com.example.core.OrbStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders all 13 animated procedural Orb styles matching the LIA aesthetic:
 * Classic, Hologram, Black hole, Eclipse, Saturn, Bubble, Tesla ball,
 * Matrix, Eye, Liquid chrome, Vortex, Moon, and Prism.
 */
@Composable
fun AnimatedOrbStyleCanvas(
    style: OrbStyle,
    state: AvatarState = AvatarState.IDLE,
    audioLevel: Float = 0f,
    reduceMotion: Boolean = false,
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orb_${style.name}")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (reduceMotion) 24000 else 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (reduceMotion) 4000 else 1500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val effectivePhase = if (reduceMotion) 45f else phase
    val effectivePulse = if (reduceMotion) 1f else pulse + audioLevel * 0.14f

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val center = Offset(cx, cy)
        val radius = (minOf(this.size.width, this.size.height) * 0.39f) * effectivePulse.coerceIn(0.88f, 1.15f)
        val stateTint = when (state) {
            AvatarState.LISTENING -> Color(0xFF38BDF8)
            AvatarState.SPEAKING -> Color(0xFFD946EF)
            AvatarState.THINKING, AvatarState.PROCESSING -> Color(0xFFA855F7)
            AvatarState.ERROR -> Color(0xFFFB7185)
            AvatarState.HAPPY -> Color(0xFF34D399)
            else -> Color(0xFFA855F7)
        }

        when (style) {
            OrbStyle.CLASSIC -> drawClassicOrb(center, radius, effectivePhase, stateTint)
            OrbStyle.HOLOGRAM -> drawHologramOrb(center, radius, effectivePhase, stateTint)
            OrbStyle.BLACK_HOLE -> drawBlackHoleOrb(center, radius, effectivePhase)
            OrbStyle.ECLIPSE -> drawEclipseOrb(center, radius, effectivePhase)
            OrbStyle.SATURN -> drawSaturnOrb(center, radius, effectivePhase)
            OrbStyle.BUBBLE -> drawBubbleOrb(center, radius, effectivePhase)
            OrbStyle.TESLA_BALL -> drawTeslaOrb(center, radius, effectivePhase, audioLevel)
            OrbStyle.MATRIX -> drawMatrixOrb(center, radius, effectivePhase)
            OrbStyle.EYE -> drawEyeOrb(center, radius, effectivePhase, audioLevel, stateTint)
            OrbStyle.LIQUID_CHROME -> drawLiquidChromeOrb(center, radius, effectivePhase)
            OrbStyle.VORTEX -> drawVortexOrb(center, radius, effectivePhase, stateTint)
            OrbStyle.MOON -> drawMoonOrb(center, radius, effectivePhase)
            OrbStyle.PRISM -> drawPrismOrb(center, radius, effectivePhase)
        }
    }
}

private fun DrawScope.drawClassicOrb(center: Offset, r: Float, phase: Float, tint: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(tint.copy(alpha = 0.45f), Color.Transparent),
            center = center,
            radius = r * 1.45f
        ),
        radius = r * 1.45f,
        center = center
    )
    val rad = phase * PI / 180.0
    val highlight = Offset(
        center.x + cos(rad).toFloat() * r * 0.26f,
        center.y + sin(rad).toFloat() * r * 0.24f
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFF3E8FF), tint, Color(0xFF3B1764), Color(0xFF0E081F)),
            center = highlight,
            radius = r * 1.35f
        ),
        radius = r,
        center = center
    )
    drawCircle(
        color = Color(0xFFE9D5FF).copy(alpha = 0.55f),
        radius = r,
        center = center,
        style = Stroke(width = (r * 0.045f).coerceAtLeast(1.2f))
    )
}

private fun DrawScope.drawHologramOrb(center: Offset, r: Float, phase: Float, tint: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF0EA5E9).copy(alpha = 0.35f), Color.Transparent),
            center = center,
            radius = r * 1.4f
        ),
        radius = r * 1.4f,
        center = center
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF1E3A5F), Color(0xFF081426)),
            center = center,
            radius = r
        ),
        radius = r,
        center = center
    )
    val lineColor = Color(0xFF38BDF8).copy(alpha = 0.8f)
    val strokeW = (r * 0.035f).coerceAtLeast(1f)
    drawCircle(color = lineColor, radius = r, center = center, style = Stroke(strokeW))
    for (i in -2..2) {
        val yOff = i * r * 0.34f
        val halfW = kotlin.math.sqrt((r * r - yOff * yOff).coerceAtLeast(0f))
        drawOval(
            color = lineColor.copy(alpha = 0.55f),
            topLeft = Offset(center.x - halfW, center.y + yOff - r * 0.10f),
            size = Size(halfW * 2f, r * 0.20f),
            style = Stroke(strokeW * 0.85f)
        )
    }
    for (i in 0..3) {
        val angle = (phase * 0.5f + i * 45f) % 180f
        val scaleX = cos(angle * PI / 180.0).toFloat().let { kotlin.math.abs(it).coerceAtLeast(0.14f) }
        drawOval(
            color = tint.copy(alpha = 0.65f),
            topLeft = Offset(center.x - r * scaleX, center.y - r),
            size = Size(r * 2f * scaleX, r * 2f),
            style = Stroke(strokeW * 0.85f)
        )
    }
}

private fun DrawScope.drawBlackHoleOrb(center: Offset, r: Float, phase: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFF7A18).copy(alpha = 0.45f), Color.Transparent),
            center = center,
            radius = r * 1.45f
        ),
        radius = r * 1.45f,
        center = center
    )
    rotate(degrees = phase * 0.4f - 18f, pivot = center) {
        drawOval(
            brush = Brush.sweepGradient(
                colors = listOf(Color(0xFFFFD166), Color(0xFFFF5E1A), Color(0xFF7C2D12), Color(0xFFFFD166)),
                center = center
            ),
            topLeft = Offset(center.x - r * 1.38f, center.y - r * 0.32f),
            size = Size(r * 2.76f, r * 0.64f),
            style = Stroke(width = (r * 0.16f).coerceAtLeast(2.5f))
        )
    }
    drawCircle(color = Color(0xFF040308), radius = r * 0.72f, center = center)
    drawCircle(
        color = Color(0xFFFFB703).copy(alpha = 0.9f),
        radius = r * 0.75f,
        center = center,
        style = Stroke(width = (r * 0.06f).coerceAtLeast(1.5f))
    )
}

private fun DrawScope.drawEclipseOrb(center: Offset, r: Float, phase: Float) {
    rotate(degrees = phase * 0.6f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color(0xFFFF9E00),
                    Color(0xFFFFD166),
                    Color(0xFFFF5400),
                    Color(0xFFFFF3B0),
                    Color(0xFFFF9E00)
                ),
                center = center
            ),
            radius = r * 1.15f,
            center = center,
            style = Stroke(width = (r * 0.22f).coerceAtLeast(3f))
        )
    }
    drawCircle(color = Color(0xFF07050D), radius = r * 0.92f, center = center)
    drawCircle(
        color = Color(0xFFFFE5B4),
        radius = r * 0.94f,
        center = center,
        style = Stroke(width = (r * 0.045f).coerceAtLeast(1.2f))
    )
}

private fun DrawScope.drawSaturnOrb(center: Offset, r: Float, phase: Float) {
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFF6D7A7), Color(0xFFD9A05B), Color(0xFF9C6639), Color(0xFF6B4226)),
            start = Offset(center.x - r, center.y - r),
            end = Offset(center.x + r, center.y + r)
        ),
        radius = r * 0.76f,
        center = center
    )
    rotate(degrees = -22f + sin(phase * PI / 180.0).toFloat() * 5f, pivot = center) {
        drawOval(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFE9C46A), Color(0xFFF4E4BC), Color(0xFFC99755))
            ),
            topLeft = Offset(center.x - r * 1.38f, center.y - r * 0.28f),
            size = Size(r * 2.76f, r * 0.56f),
            style = Stroke(width = (r * 0.14f).coerceAtLeast(2.2f))
        )
        drawOval(
            color = Color(0xFFFFF1D0).copy(alpha = 0.5f),
            topLeft = Offset(center.x - r * 1.18f, center.y - r * 0.20f),
            size = Size(r * 2.36f, r * 0.40f),
            style = Stroke(width = (r * 0.04f).coerceAtLeast(1f))
        )
    }
}

private fun DrawScope.drawBubbleOrb(center: Offset, r: Float, phase: Float) {
    rotate(degrees = phase, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color(0xFF38BDF8).copy(alpha = 0.65f),
                    Color(0xFFF472B6).copy(alpha = 0.65f),
                    Color(0xFFFDE047).copy(alpha = 0.55f),
                    Color(0xFF34D399).copy(alpha = 0.65f),
                    Color(0xFFA855F7).copy(alpha = 0.65f),
                    Color(0xFF38BDF8).copy(alpha = 0.65f)
                ),
                center = center
            ),
            radius = r,
            center = center
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF0E0B1A).copy(alpha = 0.65f), Color.Transparent),
            center = center,
            radius = r * 0.82f
        ),
        radius = r * 0.82f,
        center = center
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.72f),
        radius = r * 0.18f,
        center = Offset(center.x - r * 0.34f, center.y - r * 0.34f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.55f),
        radius = r,
        center = center,
        style = Stroke(width = (r * 0.045f).coerceAtLeast(1.2f))
    )
}

private fun DrawScope.drawTeslaOrb(center: Offset, r: Float, phase: Float, audioLevel: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF4C1D95), Color(0xFF150B2E), Color(0xFF070412)),
            center = center,
            radius = r
        ),
        radius = r,
        center = center
    )
    drawCircle(color = Color(0xFFE879F9), radius = r * 0.22f, center = center)
    val boltCount = 7
    val jitter = 0.18f + audioLevel * 0.22f
    for (i in 0 until boltCount) {
        val baseAngle = (phase * 1.4f + i * (360f / boltCount)) * PI / 180.0
        val path = Path().apply {
            moveTo(center.x, center.y)
            val mid1 = r * 0.42f
            val mid2 = r * 0.74f
            val a1 = baseAngle + sin(phase * 0.12 + i) * jitter
            val a2 = baseAngle - cos(phase * 0.15 + i * 2) * jitter
            lineTo(center.x + cos(a1).toFloat() * mid1, center.y + sin(a1).toFloat() * mid1)
            lineTo(center.x + cos(a2).toFloat() * mid2, center.y + sin(a2).toFloat() * mid2)
            lineTo(center.x + cos(baseAngle).toFloat() * r * 0.96f, center.y + sin(baseAngle).toFloat() * r * 0.96f)
        }
        drawPath(
            path = path,
            color = if (i % 2 == 0) Color(0xFF67E8F9) else Color(0xFFF0ABFC),
            style = Stroke(width = (r * 0.055f).coerceAtLeast(1.4f), cap = StrokeCap.Round)
        )
    }
    drawCircle(
        color = Color(0xFFC084FC).copy(alpha = 0.8f),
        radius = r,
        center = center,
        style = Stroke(width = (r * 0.05f).coerceAtLeast(1.3f))
    )
}

private fun DrawScope.drawMatrixOrb(center: Offset, r: Float, phase: Float) {
    val clip = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center.x - r, center.y - r, center.x + r, center.y + r)) }
    drawCircle(color = Color(0xFF04140B), radius = r, center = center)
    clipPath(clip) {
        val cols = 9
        for (c in 0 until cols) {
            val x = center.x - r * 0.8f + c * (r * 1.6f / (cols - 1))
            val fall = ((phase * 0.025f + c * 0.37f) % 1f)
            val startY = center.y - r + fall * r * 2f
            for (d in 0..4) {
                val y = startY - d * r * 0.22f
                drawCircle(
                    color = Color(0xFF22C55E).copy(alpha = (1f - d * 0.19f).coerceAtLeast(0.1f)),
                    radius = (r * 0.065f).coerceAtLeast(1.6f),
                    center = Offset(x, y)
                )
            }
        }
    }
    drawCircle(
        color = Color(0xFF4ADE80).copy(alpha = 0.8f),
        radius = r,
        center = center,
        style = Stroke(width = (r * 0.05f).coerceAtLeast(1.3f))
    )
}

private fun DrawScope.drawEyeOrb(center: Offset, r: Float, phase: Float, audioLevel: Float, tint: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF1F1638), Color(0xFF080512)),
            center = center,
            radius = r
        ),
        radius = r,
        center = center
    )
    val lookX = cos(phase * PI / 180.0).toFloat() * r * 0.12f
    val lookY = sin(phase * 2.0 * PI / 180.0).toFloat() * r * 0.08f
    val irisCenter = Offset(center.x + lookX, center.y + lookY)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF67E8F9), tint, Color(0xFF3B0764)),
            center = irisCenter,
            radius = r * 0.56f
        ),
        radius = r * 0.54f,
        center = irisCenter
    )
    drawCircle(
        color = Color(0xFF05020A),
        radius = r * (0.24f + audioLevel * 0.09f),
        center = irisCenter
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = r * 0.11f,
        center = Offset(irisCenter.x - r * 0.16f, irisCenter.y - r * 0.16f)
    )
    drawCircle(
        color = tint.copy(alpha = 0.7f),
        radius = r,
        center = center,
        style = Stroke(width = (r * 0.05f).coerceAtLeast(1.3f))
    )
}

private fun DrawScope.drawLiquidChromeOrb(center: Offset, r: Float, phase: Float) {
    rotate(degrees = phase * 0.7f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color(0xFFF8FAFC),
                    Color(0xFF64748B),
                    Color(0xFF0F172A),
                    Color(0xFFE2E8F0),
                    Color(0xFF475569),
                    Color(0xFFF8FAFC)
                ),
                center = center
            ),
            radius = r,
            center = center
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.85f), Color.Transparent),
            center = Offset(center.x - r * 0.28f, center.y - r * 0.28f),
            radius = r * 0.65f
        ),
        radius = r * 0.96f,
        center = center
    )
}

private fun DrawScope.drawVortexOrb(center: Offset, r: Float, phase: Float, tint: Color) {
    drawCircle(color = Color(0xFF0A0518), radius = r, center = center)
    rotate(degrees = phase * 1.5f, pivot = center) {
        for (i in 0 until 5) {
            val frac = 1f - i * 0.18f
            drawArc(
                color = if (i % 2 == 0) tint else Color(0xFF38BDF8),
                startAngle = i * 52f,
                sweepAngle = 220f,
                useCenter = false,
                topLeft = Offset(center.x - r * frac, center.y - r * frac),
                size = Size(r * 2f * frac, r * 2f * frac),
                style = Stroke(width = (r * 0.09f).coerceAtLeast(1.8f), cap = StrokeCap.Round)
            )
        }
    }
}

private fun DrawScope.drawMoonOrb(center: Offset, r: Float, phase: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF334155)),
            center = Offset(center.x - r * 0.24f, center.y - r * 0.24f),
            radius = r * 1.25f
        ),
        radius = r,
        center = center
    )
    val shift = sin(phase * PI / 180.0).toFloat() * r * 0.05f
    drawCircle(color = Color(0xFF64748B).copy(alpha = 0.55f), radius = r * 0.20f, center = Offset(center.x - r * 0.28f + shift, center.y - r * 0.14f))
    drawCircle(color = Color(0xFF475569).copy(alpha = 0.5f), radius = r * 0.14f, center = Offset(center.x + r * 0.26f + shift, center.y + r * 0.18f))
    drawCircle(color = Color(0xFF64748B).copy(alpha = 0.45f), radius = r * 0.11f, center = Offset(center.x + r * 0.05f + shift, center.y - r * 0.36f))
}

private fun DrawScope.drawPrismOrb(center: Offset, r: Float, phase: Float) {
    rotate(degrees = phase, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color(0xFFFDA4AF),
                    Color(0xFFFDE68A),
                    Color(0xFF86EFAC),
                    Color(0xFF7DD3FC),
                    Color(0xFFC4B5FD),
                    Color(0xFFFDA4AF)
                ),
                center = center
            ),
            radius = r,
            center = center
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.65f), Color.Transparent),
            center = Offset(center.x - r * 0.2f, center.y - r * 0.25f),
            radius = r * 0.8f
        ),
        radius = r,
        center = center
    )
}
