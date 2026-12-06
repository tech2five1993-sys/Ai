package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.AvatarState
import com.example.core.ProviderConnectionStatus
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.TelemetryCyan
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun YasminGlowCard(
    modifier: Modifier = Modifier,
    glowAlpha: Float = 0.55f,
    containerColor: Color = AmethystSurface.copy(alpha = 0.92f),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            ElectricViolet.copy(alpha = glowAlpha),
            TelemetryCyan.copy(alpha = glowAlpha * 0.65f),
            ElectricViolet.copy(alpha = glowAlpha * 0.45f)
        )
    )
    Card(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderBrush)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    status: ProviderConnectionStatus,
    modifier: Modifier = Modifier
) {
    val (dotColor, bgColor) = when (status) {
        ProviderConnectionStatus.READY -> EmeraldOnline to EmeraldOnline.copy(alpha = 0.16f)
        ProviderConnectionStatus.DISCONNECTED -> Color(0xFF94A3B8) to Color(0xFF94A3B8).copy(alpha = 0.15f)
        ProviderConnectionStatus.ERROR -> NeonRoseError to NeonRoseError.copy(alpha = 0.16f)
    }
    Surface(
        modifier = modifier,
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor
            )
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    glowAlpha: Float = 0.55f,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    YasminGlowCard(
        modifier = modifier,
        glowAlpha = glowAlpha,
        onClick = onClick,
        content = content
    )
}

@Composable
fun GlowStatusChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

/**
 * Signature LiaNova futuristic animated neural plasma orb driven by AvatarState & live audio RMS.
 */
@Composable
fun YasminPlasmaOrb(
    avatarState: AvatarState,
    audioLevel: Float,
    glowIntensity: Float = 0.85f,
    size: Dp = 180.dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_transition")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (avatarState) {
                    AvatarState.LISTENING, AvatarState.SPEAKING -> 750
                    AvatarState.THINKING, AvatarState.PROCESSING -> 1000
                    else -> 2100
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_rot"
    )

    val (coreColor, accentColor) = when (avatarState) {
        AvatarState.LISTENING -> TelemetryCyan to ElectricViolet
        AvatarState.SPEAKING -> Color(0xFFD946EF) to TelemetryCyan
        AvatarState.THINKING, AvatarState.PROCESSING -> PlasmaOrchid to Color(0xFF818CF8)
        AvatarState.HAPPY, AvatarState.GREETING -> EmeraldOnline to PlasmaOrchid
        AvatarState.INTERRUPTED -> Color(0xFF38BDF8) to PlasmaOrchid
        AvatarState.CONFUSED -> Color(0xFFFBBF24) to ElectricViolet
        AvatarState.ERROR -> NeonRoseError to Color(0xFFF43F5E)
        AvatarState.SLEEPING -> Color(0xFF5B21B6) to Color(0xFF312E81)
        AvatarState.IDLE -> ElectricViolet to TelemetryCyan
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .semantics { contentDescription = "Yasmin AI neural orb, state ${avatarState.displayLabel}" }
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = (this.size.minDimension / 2f) * 0.56f
            val dynamicRadius = baseRadius * (pulse + audioLevel * 0.24f)

            // Outer ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.55f * glowIntensity),
                        accentColor.copy(alpha = 0.22f * glowIntensity),
                        Color.Transparent
                    ),
                    center = center,
                    radius = this.size.minDimension * 0.5f
                ),
                radius = this.size.minDimension * 0.5f,
                center = center
            )

            // Rotating energy rings
            for (ring in 0..2) {
                val r = dynamicRadius * (1.15f + ring * 0.14f)
                val angleRad = Math.toRadians((rotation * (if (ring % 2 == 0) 1 else -1) + ring * 55).toDouble())
                val offsetCenter = Offset(
                    center.x + (cos(angleRad) * 4f).toFloat(),
                    center.y + (sin(angleRad) * 4f).toFloat()
                )
                drawCircle(
                    color = (if (ring % 2 == 0) coreColor else accentColor).copy(alpha = 0.42f - ring * 0.1f),
                    radius = r,
                    center = offsetCenter,
                    style = Stroke(width = (2.4f - ring * 0.5f).dp.toPx())
                )
            }

            // Luminous inner core sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        coreColor,
                        accentColor.copy(alpha = 0.85f),
                        ObsidianVoid
                    ),
                    center = Offset(center.x - dynamicRadius * 0.22f, center.y - dynamicRadius * 0.22f),
                    radius = dynamicRadius * 1.15f
                ),
                radius = dynamicRadius,
                center = center
            )

            // Orbiting specular node
            val rad = Math.toRadians(rotation.toDouble())
            val orbitR = dynamicRadius * 1.24f
            val dotPos = Offset(
                center.x + (cos(rad) * orbitR).toFloat(),
                center.y + (sin(rad) * orbitR).toFloat()
            )
            drawCircle(
                color = TelemetryCyan,
                radius = 4.dp.toPx(),
                center = dotPos
            )
        }
    }
}

/**
 * Clean Markdown & fenced Code Block renderer for Yasmin chat replies.
 */
@Composable
fun MarkdownMessageContent(
    text: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    val segments = parseMarkdownSegments(text)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        segments.forEach { segment ->
            when (segment) {
                is MdSegment.CodeBlock -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianVoid.copy(alpha = 0.92f))
                            .border(1.dp, ElectricViolet.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        if (segment.language.isNotBlank()) {
                            Text(
                                text = segment.language.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = TelemetryCyan
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        Text(
                            text = segment.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = Color(0xFFE9D5FF)
                            )
                        )
                    }
                }
                is MdSegment.RichText -> {
                    Text(
                        text = buildInlineAnnotated(segment.text),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor
                    )
                }
            }
        }
    }
}

private sealed interface MdSegment {
    data class RichText(val text: String) : MdSegment
    data class CodeBlock(val language: String, val code: String) : MdSegment
}

private fun parseMarkdownSegments(raw: String): List<MdSegment> {
    val result = mutableListOf<MdSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n?([\\s\\S]*?)```")
    var lastEnd = 0
    for (match in regex.findAll(raw)) {
        if (match.range.first > lastEnd) {
            val before = raw.substring(lastEnd, match.range.first).trim()
            if (before.isNotEmpty()) result.add(MdSegment.RichText(before))
        }
        result.add(
            MdSegment.CodeBlock(
                language = match.groupValues[1].trim(),
                code = match.groupValues[2].trimEnd()
            )
        )
        lastEnd = match.range.last + 1
    }
    if (lastEnd < raw.length) {
        val tail = raw.substring(lastEnd).trim()
        if (tail.isNotEmpty()) result.add(MdSegment.RichText(tail))
    }
    if (result.isEmpty()) result.add(MdSegment.RichText(raw))
    return result
}

private fun buildInlineAnnotated(text: String) = buildAnnotatedString {
    val tokenRegex = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`)")
    var idx = 0
    for (match in tokenRegex.findAll(text)) {
        if (match.range.first > idx) {
            append(text.substring(idx, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color(0xFFF5F3FF))) {
                    append(token.removeSurrounding("**"))
                }
            }
            token.startsWith("`") && token.endsWith("`") -> {
                withStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        background = AmethystSurfaceHigh,
                        color = TelemetryCyan
                    )
                ) {
                    append(" ${token.removeSurrounding("`")} ")
                }
            }
            else -> append(token)
        }
        idx = match.range.last + 1
    }
    if (idx < text.length) append(text.substring(idx))
}
