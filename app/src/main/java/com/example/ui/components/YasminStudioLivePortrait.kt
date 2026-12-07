package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.R
import com.example.avatar.AvatarSnapshot
import com.example.core.AvatarState
import com.example.core.YasminSettings
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.TelemetryCyan
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Photorealistic Live Talking Studio Companion Renderer.
 * Displays the full-bleed royal-purple saree studio portrait of YASMIN with:
 * - Organic breathing, gentle head sway & speaking micro-nods
 * - Natural randomized photorealistic eyelid blinking
 * - Real-time phoneme-to-viseme anatomical lip-sync (only visible while speaking, leaving
 *   her natural photograph smile completely untouched when idle)
 * - Voice-reactive neon studio rim aura when listening or speaking
 */
@Composable
fun YasminStudioLivePortrait(
    snapshot: AvatarSnapshot,
    settings: YasminSettings,
    isPreviewCard: Boolean = false,
    onAvatarTapped: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val portraitBitmap = ImageBitmap.imageResource(id = R.drawable.img_yasmin_home_girl_1796582357259)

    var timeSec by remember { mutableFloatStateOf(0f) }
    var blinkAmount by remember { mutableFloatStateOf(0f) }
    var smoothJawOpen by remember { mutableFloatStateOf(0f) }
    var smoothMouthWidth by remember { mutableFloatStateOf(0.95f) }
    var smoothLipRound by remember { mutableFloatStateOf(0f) }
    var smoothTeethShow by remember { mutableFloatStateOf(0f) }
    var smoothTongueShow by remember { mutableFloatStateOf(0f) }
    var smoothHeadNod by remember { mutableFloatStateOf(0f) }

    val frameDelayMs = remember(settings.lipSyncQuality, settings.reduceMotion, isPreviewCard) {
        when {
            isPreviewCard -> 33L
            settings.reduceMotion -> 33L
            else -> settings.lipSyncQuality.frameDelayMs
        }
    }

    val currentSnapshot by rememberUpdatedState(snapshot)
    val currentSettings by rememberUpdatedState(settings)

    LaunchedEffect(frameDelayMs) {
        var nextBlinkAt = timeSec + 2.2f + Random.nextFloat() * 2.6f
        var blinkPhase = -1f
        val dt = frameDelayMs / 1000f

        while (isActive) {
            val snap = currentSnapshot
            val cfg = currentSettings

            if (cfg.characterAnimationEnabled) {
                timeSec += dt
            }

            // Natural eyelid blink cadence (fast close 85ms, smooth open 130ms)
            if (cfg.characterAnimationEnabled && cfg.naturalBlinkingEnabled && snap.state != AvatarState.SLEEPING) {
                if (blinkPhase < 0f && timeSec >= nextBlinkAt) {
                    blinkPhase = 0f
                }
                if (blinkPhase >= 0f) {
                    blinkPhase += dt
                    blinkAmount = when {
                        blinkPhase < 0.085f -> (blinkPhase / 0.085f).coerceIn(0f, 1f)
                        blinkPhase < 0.115f -> 1f
                        blinkPhase < 0.245f -> (1f - (blinkPhase - 0.115f) / 0.130f).coerceIn(0f, 1f)
                        else -> {
                            blinkPhase = -1f
                            nextBlinkAt = timeSec + 2.6f + Random.nextFloat() * 3.1f
                            0f
                        }
                    }
                } else {
                    blinkAmount = 0f
                }
            } else if (snap.state == AvatarState.SLEEPING) {
                blinkAmount = 0.92f
            } else {
                blinkAmount = 0f
            }

            val isSpeaking = snap.state == AvatarState.SPEAKING && cfg.lipSyncEnabled
            val viseme = snap.visemeFrame
            val targetJaw = if (isSpeaking) (viseme.jawOpen * cfg.mouthSensitivity).coerceIn(0f, 1f) else 0f
            val targetWidth = if (isSpeaking) viseme.mouthWidth.coerceIn(0.68f, 1.24f) else 0.95f
            val targetRound = if (isSpeaking) viseme.lipRound.coerceIn(0f, 1f) else 0f
            val targetTeeth = if (isSpeaking) viseme.teethShow.coerceIn(0f, 1f) else 0f
            val targetTongue = if (isSpeaking) viseme.tongueShow.coerceIn(0f, 1f) else 0f
            val targetNod = when {
                isSpeaking && cfg.speakingGesturesEnabled -> sin(timeSec * 5.2f) * 0.008f + targetJaw * 0.006f
                snap.state == AvatarState.LISTENING -> sin(timeSec * 2.4f) * 0.004f
                else -> 0f
            }

            val mouthLerp = if (targetJaw > smoothJawOpen) 0.56f else 0.34f
            smoothJawOpen += (targetJaw - smoothJawOpen) * mouthLerp
            smoothMouthWidth += (targetWidth - smoothMouthWidth) * 0.36f
            smoothLipRound += (targetRound - smoothLipRound) * 0.36f
            smoothTeethShow += (targetTeeth - smoothTeethShow) * 0.36f
            smoothTongueShow += (targetTongue - smoothTongueShow) * 0.32f
            smoothHeadNod += (targetNod - smoothHeadNod) * 0.16f

            delay(frameDelayMs)
        }
    }

    val clickModifier = if (onAvatarTapped != null) {
        val interaction = remember { MutableInteractionSource() }
        Modifier.clickable(interactionSource = interaction, indication = null) { onAvatarTapped() }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(clickModifier)
    ) {
        val imgW = portraitBitmap.width.toFloat()
        val imgH = portraitBitmap.height.toFloat()
        if (imgW <= 0f || imgH <= 0f) return@Canvas

        // Waist-up studio framing matching the reference screenshot (keeps neon sign + head + clasped hands)
        val srcTopNorm = if (isPreviewCard) 0.05f else 0.035f
        val srcHeightNorm = if (isPreviewCard) 0.54f else 0.72f
        val srcTopPx = (imgH * srcTopNorm).roundToInt().coerceIn(0, portraitBitmap.height - 1)
        val srcHeightPx = (imgH * srcHeightNorm).roundToInt().coerceIn(1, portraitBitmap.height - srcTopPx)

        val scale = maxOf(size.width / imgW, size.height / srcHeightPx.toFloat())
        val drawW = imgW * scale
        val drawH = srcHeightPx.toFloat() * scale
        val drawLeft = (size.width - drawW) * 0.5f
        // Keep head & top studio sign nicely framed without clipping
        val drawTop = (size.height - drawH) * 0.12f

        val userScale = if (isPreviewCard) 1f else settings.characterSizeScale.coerceIn(0.92f, 1.16f)
        val animActive = settings.characterAnimationEnabled && !settings.reduceMotion
        val breathScale = if (animActive && settings.idleAnimationEnabled) {
            1f + sin(timeSec * 1.75f) * 0.0065f
        } else 1f
        val swayX = if (animActive && settings.idleAnimationEnabled) {
            sin(timeSec * 0.9f) * (size.width * 0.0045f)
        } else 0f
        val swayY = if (animActive && settings.idleAnimationEnabled) {
            cos(timeSec * 1.45f) * (size.height * 0.003f) + smoothHeadNod * size.height
        } else 0f

        // Coordinate helper from full-image normalized (nx, ny) -> canvas Offset
        fun mapPoint(nx: Float, ny: Float): Offset {
            val px = drawLeft + (nx * imgW) * scale
            val py = drawTop + ((ny - srcTopNorm) * imgH) * scale
            return Offset(px, py)
        }

        val facePivot = mapPoint(0.50f, 0.22f)

        withTransform({
            translate(left = swayX, top = swayY)
            scale(
                scaleX = breathScale * userScale,
                scaleY = breathScale * userScale,
                pivot = facePivot
            )
        }) {
            drawImage(
                image = portraitBitmap,
                srcOffset = IntOffset(0, srcTopPx),
                srcSize = IntSize(portraitBitmap.width, srcHeightPx),
                dstOffset = IntOffset(drawLeft.roundToInt(), drawTop.roundToInt()),
                dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt())
            )

            // 1. Photorealistic Natural Eyelid Blinking
            if (blinkAmount > 0.02f) {
                val leftEyeCenter = mapPoint(0.468f, 0.210f)
                val rightEyeCenter = mapPoint(0.531f, 0.208f)
                val eyeRx = (0.0225f * imgW) * scale
                val eyeRy = (0.0095f * imgH) * scale
                drawPhotorealisticEyelid(leftEyeCenter, eyeRx, eyeRy, blinkAmount, tiltDeg = -3f)
                drawPhotorealisticEyelid(rightEyeCenter, eyeRx, eyeRy, blinkAmount, tiltDeg = 3f)
            }

            // 2. Real-Time Anatomical Lip-Sync (only drawn while speaking so resting smile stays 100% photographic)
            if (smoothJawOpen >= 0.04f) {
                val mouthCenter = mapPoint(0.501f, 0.246f)
                val mouthRx = (0.033f * imgW) * scale * smoothMouthWidth * (1f - smoothLipRound * 0.26f)
                val mouthRy = (0.0135f * imgH) * scale
                drawPhotorealisticTalkingMouth(
                    center = mouthCenter,
                    halfW = mouthRx,
                    baseHalfH = mouthRy,
                    jawOpen = smoothJawOpen,
                    lipRound = smoothLipRound,
                    teethShow = smoothTeethShow,
                    tongueShow = smoothTongueShow
                )
            }
        }

        // 3. Subtle Voice-Reactive Ambient Neon Studio Aura
        val auraAlpha = when (snapshot.state) {
            AvatarState.LISTENING -> 0.22f + (snapshot.lipSyncLevel * 0.18f)
            AvatarState.SPEAKING -> 0.18f + (smoothJawOpen * 0.20f)
            AvatarState.THINKING -> 0.16f
            else -> 0.08f
        }.coerceIn(0f, 0.42f)

        val auraColor = when (snapshot.state) {
            AvatarState.LISTENING -> TelemetryCyan
            AvatarState.SPEAKING -> PlasmaOrchid
            else -> ElectricViolet
        }

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Transparent, auraColor.copy(alpha = auraAlpha)),
                center = Offset(size.width * 0.5f, size.height * 0.36f),
                radius = size.maxDimension * 0.72f
            )
        )
    }
}

private fun DrawScope.drawPhotorealisticEyelid(
    center: Offset,
    rx: Float,
    ry: Float,
    blinkAmount: Float,
    tiltDeg: Float
) {
    val coverHeight = (ry * 2.35f) * blinkAmount
    val topY = center.y - ry * 1.18f
    val lidBottomY = topY + coverHeight

    // Soft warm skin eyelid fill matching her complexion
    val lidPath = Path().apply {
        moveTo(center.x - rx * 1.08f, center.y + ry * 0.15f)
        quadraticTo(center.x, topY - ry * 0.35f, center.x + rx * 1.08f, center.y + ry * 0.15f)
        quadraticTo(center.x, lidBottomY + ry * 0.22f, center.x - rx * 1.08f, center.y + ry * 0.15f)
        close()
    }

    drawPath(
        path = lidPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFEBC0A4).copy(alpha = (0.94f * blinkAmount).coerceIn(0f, 0.96f)),
                Color(0xFFD9A78A).copy(alpha = (0.96f * blinkAmount).coerceIn(0f, 0.98f))
            ),
            startY = topY,
            endY = lidBottomY + ry * 0.25f
        )
    )

    // Soft feathered lash line at bottom of descending eyelid
    val lashPath = Path().apply {
        val tiltShift = tiltDeg * 0.2f
        moveTo(center.x - rx * 1.02f, center.y + ry * 0.1f + tiltShift)
        quadraticTo(center.x, lidBottomY + ry * 0.12f, center.x + rx * 1.02f, center.y + ry * 0.1f - tiltShift)
    }
    drawPath(
        path = lashPath,
        color = Color(0xFF28181A).copy(alpha = (0.85f * blinkAmount).coerceIn(0f, 0.9f)),
        style = Stroke(width = (ry * 0.24f).coerceAtLeast(1.4f), cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawPhotorealisticTalkingMouth(
    center: Offset,
    halfW: Float,
    baseHalfH: Float,
    jawOpen: Float,
    lipRound: Float,
    teethShow: Float,
    tongueShow: Float
) {
    val alpha = ((jawOpen - 0.03f) / 0.14f).coerceIn(0f, 1f)
    val openH = baseHalfH * (0.42f + jawOpen * 1.55f)
    val upperLipY = center.y - baseHalfH * (0.45f + jawOpen * 0.16f)
    val lowerLipY = center.y + openH
    val cornerY = center.y + baseHalfH * 0.08f

    // 1. Soft skin-tone feather halo around lower chin drop for seamless blend
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFE7B89C).copy(alpha = 0.55f * alpha),
                Color.Transparent
            ),
            center = Offset(center.x, center.y + openH * 0.38f),
            radius = halfW * 1.45f
        ),
        topLeft = Offset(center.x - halfW * 1.4f, center.y - baseHalfH * 1.1f),
        size = Size(halfW * 2.8f, openH * 2.3f + baseHalfH * 1.2f)
    )

    // 2. Inner mouth cavity (deep warm maroon)
    val cavityPath = Path().apply {
        moveTo(center.x - halfW * 0.92f, cornerY)
        quadraticTo(center.x, upperLipY + baseHalfH * 0.18f, center.x + halfW * 0.92f, cornerY)
        quadraticTo(center.x, lowerLipY - baseHalfH * 0.08f, center.x - halfW * 0.92f, cornerY)
        close()
    }
    drawPath(
        path = cavityPath,
        color = Color(0xFF340F1A).copy(alpha = 0.94f * alpha)
    )

    // 3. Natural upper teeth gleam when saying open/bright vowels (A, E, I)
    if (teethShow > 0.12f && jawOpen > 0.14f) {
        val teethH = (openH * 0.36f * teethShow).coerceAtMost(baseHalfH * 0.52f)
        val teethPath = Path().apply {
            moveTo(center.x - halfW * 0.64f, upperLipY + baseHalfH * 0.24f)
            quadraticTo(center.x, upperLipY + baseHalfH * 0.16f, center.x + halfW * 0.64f, upperLipY + baseHalfH * 0.24f)
            quadraticTo(center.x, upperLipY + baseHalfH * 0.24f + teethH, center.x - halfW * 0.64f, upperLipY + baseHalfH * 0.24f)
            close()
        }
        drawPath(
            path = teethPath,
            color = Color(0xFFFFF5F0).copy(alpha = (0.86f * teethShow * alpha).coerceIn(0f, 0.9f))
        )
    }

    // 4. Soft rose tongue peek on wide vowels
    if (tongueShow > 0.14f && jawOpen > 0.26f) {
        drawOval(
            color = Color(0xFFC85D75).copy(alpha = (0.78f * tongueShow * alpha).coerceIn(0f, 0.85f)),
            topLeft = Offset(center.x - halfW * 0.44f, lowerLipY - openH * 0.46f),
            size = Size(halfW * 0.88f, openH * 0.42f)
        )
    }

    // 5. Rose-pink Cupid's-bow upper lip
    val upperLipPath = Path().apply {
        val bowDip = baseHalfH * 0.16f
        moveTo(center.x - halfW, cornerY)
        quadraticTo(center.x - halfW * 0.42f, upperLipY - baseHalfH * 0.48f, center.x, upperLipY - baseHalfH * 0.22f + bowDip)
        quadraticTo(center.x + halfW * 0.42f, upperLipY - baseHalfH * 0.48f, center.x + halfW, cornerY)
        quadraticTo(center.x, upperLipY + baseHalfH * 0.22f, center.x - halfW, cornerY)
        close()
    }
    drawPath(
        path = upperLipPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFDD5B7B).copy(alpha = 0.92f * alpha),
                Color(0xFFC24464).copy(alpha = 0.95f * alpha)
            ),
            startY = upperLipY - baseHalfH * 0.5f,
            endY = cornerY + baseHalfH * 0.2f
        )
    )

    // 6. Plush lower lip with subtle glossy highlight
    val lowerThickness = baseHalfH * (0.44f + lipRound * 0.18f)
    val lowerLipPath = Path().apply {
        moveTo(center.x - halfW * 0.96f, cornerY)
        quadraticTo(center.x, lowerLipY - baseHalfH * 0.08f, center.x + halfW * 0.96f, cornerY)
        quadraticTo(center.x, lowerLipY + lowerThickness, center.x - halfW * 0.96f, cornerY)
        close()
    }
    drawPath(
        path = lowerLipPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFE36888).copy(alpha = 0.94f * alpha),
                Color(0xFFC74B6B).copy(alpha = 0.90f * alpha)
            ),
            startY = lowerLipY - baseHalfH * 0.1f,
            endY = lowerLipY + lowerThickness
        )
    )

    // Subtle soft highlight on center of lower lip
    drawOval(
        color = Color(0xFFFFB8CC).copy(alpha = 0.34f * alpha),
        topLeft = Offset(center.x - halfW * 0.26f, lowerLipY + lowerThickness * 0.15f),
        size = Size(halfW * 0.52f, lowerThickness * 0.32f)
    )
}
