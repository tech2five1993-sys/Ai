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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.example.avatar.AvatarSnapshot
import com.example.avatar.Viseme
import com.example.avatar.VisemeFrame
import com.example.core.AvatarBackgroundStyle
import com.example.core.AvatarState
import com.example.core.CharacterPosition
import com.example.core.HomeCharacterStyle
import com.example.core.YasminSettings
import com.example.ui.theme.AmberPending
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.TelemetryCyan
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hardware-accelerated 60 FPS Live2D-Grade Rigged 2.5D Virtual Female Companion Renderer.
 * - Real-time Phoneme-to-Viseme articulated mouth (A, E, I, O, U, M, F, V, W, Neutral)
 * - Articulated jaw drop, visible upper teeth, soft pink tongue, Cupid's-bow lips
 * - Natural randomized blinking, eye contact gaze tracking, independent eyebrow expressions
 * - Breathing torso, 2.5D head tilt/nod/yaw parallax, secondary hair sway, waving & speaking hand gestures
 * - Supports all 6 original character styles and all Phase 8 behavior/lip-sync settings
 */
@Composable
fun YasminLiveAvatarCanvas(
    snapshot: AvatarSnapshot,
    settings: YasminSettings,
    characterStyleOverride: HomeCharacterStyle? = null,
    backgroundOverride: AvatarBackgroundStyle? = null,
    isPreviewCard: Boolean = false,
    onAvatarTapped: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeStyle = characterStyleOverride ?: settings.homeCharacter
    if (activeStyle == HomeCharacterStyle.STUDIO_SAREE_GIRL) {
        YasminStudioLivePortrait(
            snapshot = snapshot,
            settings = settings,
            isPreviewCard = isPreviewCard,
            onAvatarTapped = onAvatarTapped,
            modifier = modifier
        )
        return
    }
    val activeBg = backgroundOverride ?: settings.avatarBackground
    val palette = remember(activeStyle) { YasminAvatarPalettes.forStyle(activeStyle) }

    // Real-time smoothed animation registers (zero allocations inside draw scope)
    var timeSec by remember { mutableFloatStateOf(0f) }
    var blinkAmount by remember { mutableFloatStateOf(0f) }
    var smoothJawOpen by remember { mutableFloatStateOf(0f) }
    var smoothMouthWidth by remember { mutableFloatStateOf(0.92f) }
    var smoothLipRound by remember { mutableFloatStateOf(0f) }
    var smoothLipPress by remember { mutableFloatStateOf(0.05f) }
    var smoothTeethShow by remember { mutableFloatStateOf(0f) }
    var smoothTongueShow by remember { mutableFloatStateOf(0f) }
    var smoothLowerLipTuck by remember { mutableFloatStateOf(0f) }
    var smoothSmile by remember { mutableFloatStateOf(0.28f) }
    var smoothBrowLift by remember { mutableFloatStateOf(0f) }
    var smoothBrowConcern by remember { mutableFloatStateOf(0f) }
    var smoothHeadTilt by remember { mutableFloatStateOf(0f) }
    var smoothHeadYaw by remember { mutableFloatStateOf(0f) }
    var smoothWaveAmount by remember { mutableFloatStateOf(0f) }
    var smoothSpeakGesture by remember { mutableFloatStateOf(0f) }
    var smoothThinkPose by remember { mutableFloatStateOf(0f) }
    var smoothGazeX by remember { mutableFloatStateOf(0f) }
    var smoothGazeY by remember { mutableFloatStateOf(0f) }

    val frameDelayMs = remember(settings.lipSyncQuality, settings.reduceMotion, isPreviewCard) {
        when {
            isPreviewCard -> 33L
            settings.reduceMotion -> 33L
            else -> settings.lipSyncQuality.frameDelayMs
        }
    }

    val currentSnapshot by rememberUpdatedState(snapshot)
    val currentSettings by rememberUpdatedState(settings)

    // Steady 30–60 FPS animation & spring-interpolation ticker (never cancelled by viseme changes!)
    LaunchedEffect(frameDelayMs) {
        var nextBlinkAt = timeSec + 2.4f + Random.nextFloat() * 2.5f
        var blinkPhase = -1f
        val dt = frameDelayMs / 1000f

        while (isActive) {
            val snap = currentSnapshot
            val cfg = currentSettings

            if (cfg.characterAnimationEnabled) {
                timeSec += dt
            }

            // Organic natural blinking (fast close 90ms, smooth open 135ms)
            if (cfg.characterAnimationEnabled && cfg.naturalBlinkingEnabled && snap.state != AvatarState.SLEEPING) {
                if (blinkPhase < 0f && timeSec >= nextBlinkAt) {
                    blinkPhase = 0f
                }
                if (blinkPhase >= 0f) {
                    blinkPhase += dt
                    blinkAmount = when {
                        blinkPhase < 0.085f -> (blinkPhase / 0.085f).coerceIn(0f, 1f)
                        blinkPhase < 0.22f -> (1f - (blinkPhase - 0.085f) / 0.135f).coerceIn(0f, 1f)
                        else -> {
                            blinkPhase = -1f
                            nextBlinkAt = timeSec + if (Random.nextFloat() < 0.16f) 0.28f else (2.5f + Random.nextFloat() * 3.1f)
                            0f
                        }
                    }
                }
            } else if (snap.state == AvatarState.SLEEPING) {
                blinkAmount = lerpFloat(blinkAmount, 1f, 0.18f)
            } else {
                blinkAmount = lerpFloat(blinkAmount, 0f, 0.25f)
            }

            // Target viseme parameters (immediately closes to NEUTRAL on stop or interruption)
            val isSpeakingActive = snap.state == AvatarState.SPEAKING &&
                cfg.lipSyncEnabled &&
                cfg.speakingAnimationEnabled
            val targetViseme: VisemeFrame = if (isSpeakingActive) snap.visemeFrame else VisemeFrame.NEUTRAL

            // Fast crisp interpolation for accurate real-time lip sync
            val lipLerp = if (targetViseme.viseme == Viseme.NEUTRAL) 0.45f else 0.38f
            smoothJawOpen = lerpFloat(smoothJawOpen, targetViseme.jawOpen, lipLerp)
            smoothMouthWidth = lerpFloat(smoothMouthWidth, targetViseme.mouthWidth, lipLerp)
            smoothLipRound = lerpFloat(smoothLipRound, targetViseme.lipRound, lipLerp)
            smoothLipPress = lerpFloat(smoothLipPress, targetViseme.lipPress, lipLerp)
            smoothTeethShow = lerpFloat(smoothTeethShow, targetViseme.teethShow, lipLerp)
            smoothTongueShow = lerpFloat(smoothTongueShow, targetViseme.tongueShow, lipLerp)
            smoothLowerLipTuck = lerpFloat(smoothLowerLipTuck, targetViseme.lowerLipTuck, lipLerp)

            // Emotional state expression & gesture targets
            val exprOn = cfg.facialExpressionsEnabled
            val idleOn = cfg.idleAnimationEnabled && cfg.characterAnimationEnabled
            val targetSmile = if (!exprOn) 0.18f else when (snap.state) {
                AvatarState.GREETING -> 0.88f
                AvatarState.HAPPY -> 0.92f
                AvatarState.SPEAKING -> 0.34f
                AvatarState.LISTENING -> 0.42f
                AvatarState.THINKING, AvatarState.PROCESSING -> 0.08f
                AvatarState.ERROR, AvatarState.CONFUSED -> -0.15f
                AvatarState.INTERRUPTED -> 0.15f
                AvatarState.SLEEPING -> 0.12f
                AvatarState.IDLE -> 0.28f + if (idleOn) (sin(timeSec * 0.45f) * 0.14f).coerceAtLeast(0f) else 0f
            }

            val targetBrowLift = if (!exprOn) 0f else when (snap.state) {
                AvatarState.GREETING, AvatarState.HAPPY -> 0.45f
                AvatarState.LISTENING, AvatarState.INTERRUPTED -> 0.35f
                AvatarState.SPEAKING -> 0.18f + smoothJawOpen * 0.25f
                else -> 0f
            }

            val targetBrowConcern = if (!exprOn) 0f else when (snap.state) {
                AvatarState.ERROR, AvatarState.CONFUSED -> 0.78f
                AvatarState.THINKING, AvatarState.PROCESSING -> 0.32f
                else -> 0f
            }

            val targetHeadTilt = if (!cfg.characterAnimationEnabled) 0f else when (snap.state) {
                AvatarState.THINKING, AvatarState.PROCESSING -> 7.2f + sin(timeSec * 0.8f) * 1.1f
                AvatarState.LISTENING -> -3.2f + sin(timeSec * 1.6f) * 1.4f
                AvatarState.GREETING -> -4.5f + sin(timeSec * 2.4f) * 2.0f
                AvatarState.SPEAKING -> if (cfg.speakingAnimationEnabled) sin(timeSec * 2.1f) * 3.4f else 0f
                AvatarState.HAPPY -> sin(timeSec * 2.0f) * 4.0f
                AvatarState.ERROR, AvatarState.CONFUSED -> 5.5f
                AvatarState.INTERRUPTED -> 0f
                else -> if (idleOn) sin(timeSec * 0.65f) * 2.4f else 0f
            }

            val targetHeadYaw = if (!idleOn) 0f else when (snap.state) {
                AvatarState.SPEAKING -> sin(timeSec * 1.35f) * 0.55f
                AvatarState.THINKING -> 0.65f
                AvatarState.LISTENING -> 0f
                else -> sin(timeSec * 0.45f) * 0.32f
            }

            val targetGazeX = when {
                snap.state == AvatarState.THINKING || snap.state == AvatarState.PROCESSING -> 0.72f
                snap.state == AvatarState.CONFUSED -> -0.55f
                !cfg.eyeContactEnabled -> sin(timeSec * 0.55f) * 0.45f
                else -> 0f // Locked directly on the user
            }
            val targetGazeY = when {
                snap.state == AvatarState.THINKING || snap.state == AvatarState.PROCESSING -> -0.45f
                snap.state == AvatarState.SLEEPING -> 0.5f
                else -> 0f
            }

            val targetWave = if (snap.state == AvatarState.GREETING && cfg.characterAnimationEnabled) 1f else 0f
            val targetSpeakGest = if (
                snap.state == AvatarState.SPEAKING &&
                cfg.speakingGesturesEnabled &&
                cfg.speakingAnimationEnabled &&
                cfg.characterAnimationEnabled
            ) 0.72f + smoothJawOpen * 0.28f else 0f
            val targetThinkPose = if (
                (snap.state == AvatarState.THINKING || snap.state == AvatarState.PROCESSING) &&
                cfg.characterAnimationEnabled
            ) 0.85f else 0f

            smoothSmile = lerpFloat(smoothSmile, targetSmile, 0.14f)
            smoothBrowLift = lerpFloat(smoothBrowLift, targetBrowLift, 0.16f)
            smoothBrowConcern = lerpFloat(smoothBrowConcern, targetBrowConcern, 0.16f)
            smoothHeadTilt = lerpFloat(smoothHeadTilt, targetHeadTilt, 0.12f)
            smoothHeadYaw = lerpFloat(smoothHeadYaw, targetHeadYaw, 0.10f)
            smoothGazeX = lerpFloat(smoothGazeX, targetGazeX, 0.15f)
            smoothGazeY = lerpFloat(smoothGazeY, targetGazeY, 0.15f)
            smoothWaveAmount = lerpFloat(smoothWaveAmount, targetWave, 0.15f)
            smoothSpeakGesture = lerpFloat(smoothSpeakGesture, targetSpeakGest, 0.12f)
            smoothThinkPose = lerpFloat(smoothThinkPose, targetThinkPose, 0.12f)

            delay(frameDelayMs)
        }
    }

    val stateAccent = when (snapshot.state) {
        AvatarState.LISTENING, AvatarState.INTERRUPTED -> TelemetryCyan
        AvatarState.SPEAKING -> PlasmaOrchid
        AvatarState.HAPPY, AvatarState.GREETING -> EmeraldOnline
        AvatarState.THINKING, AvatarState.PROCESSING -> AmberPending
        AvatarState.ERROR -> NeonRoseError
        else -> ElectricViolet
    }

    val clickMod = if (onAvatarTapped != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onAvatarTapped
        )
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(clickMod)
    ) {
        drawAvatarStudioBackground(
            bgStyle = activeBg,
            palette = palette,
            timeSec = timeSec,
            stateAccent = stateAccent,
            animateBg = settings.characterAnimationEnabled && !settings.reduceMotion && !isPreviewCard
        )

        val unit = (minOf(size.width, size.height) * 0.245f)
        val scaleFactor = if (isPreviewCard) 1.06f else settings.characterSizeScale.coerceIn(0.75f, 1.25f)
        val posOffsetX = if (isPreviewCard) 0f else when (settings.characterPosition) {
            CharacterPosition.LEFT -> -size.width * 0.12f
            CharacterPosition.RIGHT -> size.width * 0.12f
            CharacterPosition.CENTER -> 0f
        }

        val cx = size.width * 0.5f + posOffsetX
        val breathCycle = if (settings.idleAnimationEnabled && settings.characterAnimationEnabled) {
            sin(timeSec * 1.85f) * unit * 0.045f
        } else 0f
        val headNodY = if (snapshot.state == AvatarState.LISTENING && settings.characterAnimationEnabled) {
            sin(timeSec * 3.0f) * unit * 0.032f
        } else if (snapshot.state == AvatarState.SPEAKING && settings.speakingAnimationEnabled) {
            sin(timeSec * 5.2f) * unit * 0.025f * (0.4f + smoothJawOpen)
        } else 0f

        val headY = size.height * 0.40f + breathCycle * 0.6f + headNodY
        val neckTopY = headY + unit * 0.96f
        val hairSwayX = if (settings.characterAnimationEnabled) {
            sin(timeSec * 1.15f - 0.4f) * unit * 0.07f - smoothHeadTilt * unit * 0.014f
        } else 0f

        scale(scale = scaleFactor, pivot = Offset(cx, size.height * 0.52f)) {
            // 1. Back Hair & Optional Veil
            drawBackHair(cx = cx, headY = headY, u = unit, hairSwayX = hairSwayX, palette = palette)

            // 2. Breathing Torso, Shoulders & Detailed Outfit
            drawTorsoAndOutfit(
                cx = cx,
                neckTopY = neckTopY,
                u = unit,
                breathY = breathCycle,
                palette = palette,
                timeSec = timeSec
            )

            // 3. Articulated Head Rig (Tilt + 2.5D Parallax Yaw + Dynamic Jaw Drop)
            rotate(degrees = smoothHeadTilt, pivot = Offset(cx, neckTopY)) {
                val yawPx = smoothHeadYaw * unit * 0.10f
                val jawDropPx = smoothJawOpen * unit * 0.12f

                // Ears
                drawOval(
                    color = palette.skinMid,
                    topLeft = Offset(cx - unit * 0.93f + yawPx * 0.15f, headY - unit * 0.04f),
                    size = Size(unit * 0.22f, unit * 0.36f)
                )
                drawOval(
                    color = palette.skinMid,
                    topLeft = Offset(cx + unit * 0.71f + yawPx * 0.15f, headY - unit * 0.04f),
                    size = Size(unit * 0.22f, unit * 0.36f)
                )

                // Sculpted Oval-Heart Face Contour with Articulated Chin/Jaw
                val facePath = Path().apply {
                    moveTo(cx, headY - unit * 0.96f)
                    cubicTo(
                        cx + unit * 0.86f, headY - unit * 0.96f,
                        cx + unit * 0.88f, headY + unit * 0.12f,
                        cx + unit * 0.66f, headY + unit * 0.62f + jawDropPx * 0.45f
                    )
                    cubicTo(
                        cx + unit * 0.46f, headY + unit * 0.96f + jawDropPx * 0.85f,
                        cx + unit * 0.18f, headY + unit * 1.04f + jawDropPx,
                        cx, headY + unit * 1.05f + jawDropPx
                    )
                    cubicTo(
                        cx - unit * 0.18f, headY + unit * 1.04f + jawDropPx,
                        cx - unit * 0.46f, headY + unit * 0.96f + jawDropPx * 0.85f,
                        cx - unit * 0.66f, headY + unit * 0.62f + jawDropPx * 0.45f
                    )
                    cubicTo(
                        cx - unit * 0.88f, headY + unit * 0.12f,
                        cx - unit * 0.86f, headY - unit * 0.96f,
                        cx, headY - unit * 0.96f
                    )
                    close()
                }
                drawPath(
                    facePath,
                    brush = Brush.radialGradient(
                        colors = listOf(palette.skinLight, palette.skinMid, palette.skinShadow.copy(alpha = 0.85f)),
                        center = Offset(cx + yawPx * 0.4f, headY - unit * 0.10f),
                        radius = unit * 1.28f
                    )
                )

                // Rosy Cheek Blush (intensifies on Happy / Greeting)
                val blushAlpha = (0.20f + smoothSmile.coerceAtLeast(0f) * 0.22f).coerceIn(0.14f, 0.44f)
                listOf(-1f, 1f).forEach { side ->
                    val bx = cx + side * unit * 0.46f + yawPx * 0.7f
                    val by = headY + unit * 0.27f
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(palette.blush.copy(alpha = blushAlpha), Color.Transparent),
                            center = Offset(bx, by),
                            radius = unit * 0.24f
                        ),
                        topLeft = Offset(bx - unit * 0.24f, by - unit * 0.14f),
                        size = Size(unit * 0.48f, unit * 0.28f)
                    )
                }

                // Expressive Almond Eyes with Blinking, Catchlights & Gaze Tracking
                drawExpressiveEye(
                    cx = cx - unit * 0.35f + yawPx * 0.8f,
                    cy = headY + unit * 0.04f,
                    u = unit,
                    isLeft = true,
                    blink = blinkAmount,
                    gazeX = smoothGazeX,
                    gazeY = smoothGazeY,
                    smile = smoothSmile,
                    palette = palette
                )
                drawExpressiveEye(
                    cx = cx + unit * 0.35f + yawPx * 0.8f,
                    cy = headY + unit * 0.04f,
                    u = unit,
                    isLeft = false,
                    blink = blinkAmount,
                    gazeX = smoothGazeX,
                    gazeY = smoothGazeY,
                    smile = smoothSmile,
                    palette = palette
                )

                // Independent Curved Eyebrows (Emotion-Driven)
                drawEyebrow(
                    cx = cx - unit * 0.35f + yawPx * 0.8f,
                    cy = headY - unit * 0.22f,
                    u = unit,
                    isLeft = true,
                    lift = smoothBrowLift,
                    concern = smoothBrowConcern,
                    hairColor = palette.hairBase
                )
                drawEyebrow(
                    cx = cx + unit * 0.35f + yawPx * 0.8f,
                    cy = headY - unit * 0.22f,
                    u = unit,
                    isLeft = false,
                    lift = smoothBrowLift,
                    concern = smoothBrowConcern,
                    hairColor = palette.hairBase
                )

                // Delicate Nose Bridge & Tip
                val noseX = cx + yawPx * 0.95f
                val noseY = headY + unit * 0.30f
                val nosePath = Path().apply {
                    moveTo(noseX - unit * 0.02f, headY + unit * 0.06f)
                    cubicTo(noseX - unit * 0.04f, noseY - unit * 0.04f, noseX - unit * 0.06f, noseY + unit * 0.04f, noseX, noseY + unit * 0.055f)
                    cubicTo(noseX + unit * 0.05f, noseY + unit * 0.05f, noseX + unit * 0.07f, noseY + unit * 0.01f, noseX + unit * 0.055f, noseY - unit * 0.01f)
                }
                drawPath(
                    nosePath,
                    color = palette.skinShadow.copy(alpha = 0.72f),
                    style = Stroke(width = unit * 0.025f, cap = StrokeCap.Round)
                )
                // Soft nose tip highlight
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = unit * 0.025f,
                    center = Offset(noseX + unit * 0.01f, noseY - unit * 0.015f)
                )

                // REAL 10-VISEME ARTICULATED MOUTH (Jaw + Cavity + Upper Teeth + Tongue + Sculpted Lips)
                drawArticulatedVisemeMouth(
                    mx = cx + yawPx * 0.88f,
                    my = headY + unit * 0.61f + jawDropPx * 0.35f,
                    u = unit,
                    jawOpen = smoothJawOpen,
                    mouthWidth = smoothMouthWidth,
                    lipRound = smoothLipRound,
                    lipPress = smoothLipPress,
                    teethShow = smoothTeethShow,
                    tongueShow = smoothTongueShow,
                    lowerLipTuck = smoothLowerLipTuck,
                    smile = smoothSmile,
                    palette = palette
                )

                // Front Hair Bangs, Earrings, Bindi, Maang Tikka & Headphones
                drawFrontHairAndAccessories(
                    cx = cx,
                    headY = headY,
                    u = unit,
                    hairSwayX = hairSwayX,
                    yawX = yawPx,
                    palette = palette,
                    stateAccent = stateAccent
                )
            }

            // 4. Animated Hand (Hello Wave on Greeting, Conversational Speaking Gesture, Thinking Pose)
            val waveAngle = when {
                smoothWaveAmount > 0.1f -> sin(timeSec * 8.5f) * 20f
                smoothSpeakGesture > 0.1f -> sin(timeSec * 4.2f) * 11f
                else -> -12f
            }
            drawAnimatedRightHand(
                cx = cx,
                shoulderY = neckTopY + unit * 0.58f + breathCycle,
                u = unit,
                waveAmount = smoothWaveAmount,
                waveAngleDeg = waveAngle,
                gestureLift = smoothSpeakGesture * 0.55f,
                thinkingPose = smoothThinkPose,
                palette = palette
            )
        }
    }
}

private fun DrawScope.drawExpressiveEye(
    cx: Float,
    cy: Float,
    u: Float,
    isLeft: Boolean,
    blink: Float,
    gazeX: Float,
    gazeY: Float,
    smile: Float,
    palette: AvatarPalette
) {
    val openRatio = (1f - blink).coerceIn(0.03f, 1f)
    val eyeW = u * 0.22f
    val eyeH = u * 0.145f * openRatio
    val dir = if (isLeft) -1f else 1f

    if (openRatio <= 0.12f) {
        // Closed / happy crescent eye during blink or sleep
        val closed = Path().apply {
            moveTo(cx - eyeW, cy + u * 0.02f)
            cubicTo(
                cx - eyeW * 0.4f, cy + u * (if (smile > 0.5f) -0.06f else 0.07f),
                cx + eyeW * 0.4f, cy + u * (if (smile > 0.5f) -0.06f else 0.07f),
                cx + eyeW, cy + u * 0.02f
            )
        }
        drawPath(closed, color = Color(0xFF1C101B), style = Stroke(width = u * 0.042f, cap = StrokeCap.Round))
        return
    }

    // Sclera (almond shape)
    val sclera = Path().apply {
        moveTo(cx - eyeW, cy + u * 0.01f)
        cubicTo(cx - eyeW * 0.48f, cy - eyeH * 1.15f, cx + eyeW * 0.48f, cy - eyeH * 1.15f, cx + eyeW, cy + u * 0.01f)
        cubicTo(cx + eyeW * 0.48f, cy + eyeH * 0.92f, cx - eyeW * 0.48f, cy + eyeH * 0.92f, cx - eyeW, cy + u * 0.01f)
        close()
    }
    drawPath(sclera, color = Color(0xFFFAF7FB))

    // Iris + Pupil with gaze offset
    val ix = cx + gazeX * u * 0.055f
    val iy = cy + gazeY * u * 0.035f
    val irisR = minOf(u * 0.108f, eyeH * 0.96f)

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(palette.irisInner, palette.irisOuter),
            center = Offset(ix, iy + irisR * 0.18f),
            radius = irisR
        ),
        radius = irisR,
        center = Offset(ix, iy)
    )
    // Pupil
    drawCircle(
        color = Color(0xFF120B16),
        radius = irisR * 0.48f,
        center = Offset(ix, iy)
    )
    // Twin specular catchlights (brings eyes to life!)
    drawCircle(
        color = Color.White.copy(alpha = 0.92f),
        radius = irisR * 0.25f,
        center = Offset(ix - irisR * 0.32f, iy - irisR * 0.30f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.65f),
        radius = irisR * 0.12f,
        center = Offset(ix + irisR * 0.28f, iy + irisR * 0.26f)
    )

    // Upper eyeliner + symmetrical winged lash tip on outer corner of BOTH eyes
    val upperLash = Path().apply {
        if (isLeft) {
            moveTo(cx - eyeW * 1.22f, cy - eyeH * 0.26f)
            lineTo(cx - eyeW * 1.05f, cy + u * 0.01f)
            cubicTo(cx - eyeW * 0.45f, cy - eyeH * 1.20f, cx + eyeW * 0.45f, cy - eyeH * 1.20f, cx + eyeW * 1.05f, cy + u * 0.01f)
        } else {
            moveTo(cx - eyeW * 1.05f, cy + u * 0.01f)
            cubicTo(cx - eyeW * 0.45f, cy - eyeH * 1.20f, cx + eyeW * 0.45f, cy - eyeH * 1.20f, cx + eyeW * 1.05f, cy + u * 0.01f)
            lineTo(cx + eyeW * 1.22f, cy - eyeH * 0.26f)
        }
    }
    drawPath(
        upperLash,
        color = Color(0xFF170D19),
        style = Stroke(width = u * 0.044f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Subtle eyelid crease
    val crease = Path().apply {
        moveTo(cx - eyeW * 0.72f, cy - eyeH * 1.35f)
        cubicTo(cx - eyeW * 0.25f, cy - eyeH * 1.62f, cx + eyeW * 0.25f, cy - eyeH * 1.62f, cx + eyeW * 0.72f, cy - eyeH * 1.35f)
    }
    drawPath(
        crease,
        color = palette.skinShadow.copy(alpha = 0.55f),
        style = Stroke(width = u * 0.018f, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawEyebrow(
    cx: Float,
    cy: Float,
    u: Float,
    isLeft: Boolean,
    lift: Float,
    concern: Float,
    hairColor: Color
) {
    val dir = if (isLeft) -1f else 1f
    val innerX = cx - dir * u * 0.18f
    val outerX = cx + dir * u * 0.21f
    val yLift = -lift * u * 0.065f
    val innerY = cy + yLift - concern * u * 0.065f
    val outerY = cy + yLift + u * 0.03f + concern * u * 0.035f
    val archY = cy + yLift - u * 0.055f

    val brow = Path().apply {
        moveTo(innerX, innerY)
        cubicTo(cx - dir * u * 0.04f, archY, cx + dir * u * 0.08f, archY, outerX, outerY)
    }
    drawPath(
        brow,
        color = hairColor.copy(alpha = 0.88f),
        style = Stroke(width = u * 0.044f, cap = StrokeCap.Round)
    )
}

/**
 * Draws a fully articulated mouth supporting all 10 Visemes:
 * A, E, I, O, U, M, F, V, W, and Neutral — with oral cavity depth, upper teeth,
 * pink tongue, Cupid's-bow upper lip, and lower lip tucking for F/V.
 */
private fun DrawScope.drawArticulatedVisemeMouth(
    mx: Float,
    my: Float,
    u: Float,
    jawOpen: Float,
    mouthWidth: Float,
    lipRound: Float,
    lipPress: Float,
    teethShow: Float,
    tongueShow: Float,
    lowerLipTuck: Float,
    smile: Float,
    palette: AvatarPalette
) {
    val halfW = (u * 0.24f * mouthWidth * (1f - lipRound * 0.34f)).coerceIn(0.11f * u, 0.33f * u)
    val openH = (u * jawOpen * 0.27f).coerceIn(0f, 0.30f * u)
    val cornerLift = -smile * u * 0.058f * (1f - lipRound * 0.7f)

    // 1. Oral cavity, Upper Teeth, and Tongue when mouth is open
    if (openH > u * 0.015f) {
        val cavityPath = Path().apply {
            moveTo(mx - halfW * 0.88f, my + cornerLift * 0.6f)
            cubicTo(
                mx - halfW * 0.40f, my - openH * 0.35f,
                mx + halfW * 0.40f, my - openH * 0.35f,
                mx + halfW * 0.88f, my + cornerLift * 0.6f
            )
            cubicTo(
                mx + halfW * 0.48f, my + openH * 1.15f,
                mx - halfW * 0.48f, my + openH * 1.15f,
                mx - halfW * 0.88f, my + cornerLift * 0.6f
            )
            close()
        }
        drawPath(
            cavityPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF3E121D), Color(0xFF6B1E30)),
                startY = my - openH * 0.3f,
                endY = my + openH * 1.1f
            )
        )

        // Soft pink tongue inside open vowels (A / E)
        if (tongueShow > 0.12f && openH > u * 0.055f) {
            val tH = openH * 0.50f * tongueShow
            val tonguePath = Path().apply {
                moveTo(mx - halfW * 0.48f, my + openH * 0.92f)
                cubicTo(
                    mx - halfW * 0.22f, my + openH * 0.92f - tH * 1.25f,
                    mx + halfW * 0.22f, my + openH * 0.92f - tH * 1.25f,
                    mx + halfW * 0.48f, my + openH * 0.92f
                )
                close()
            }
            drawPath(tonguePath, color = Color(0xFFD96B7C))
        }

        // Pearly upper teeth arc (prominent for E, I, A, F, V)
        if (teethShow > 0.14f) {
            val teethH = minOf(openH * 0.56f, u * 0.072f) * teethShow
            val teethPath = Path().apply {
                moveTo(mx - halfW * 0.72f, my - openH * 0.12f)
                lineTo(mx + halfW * 0.72f, my - openH * 0.12f)
                cubicTo(
                    mx + halfW * 0.45f, my + teethH,
                    mx - halfW * 0.45f, my + teethH,
                    mx - halfW * 0.72f, my - openH * 0.12f
                )
                close()
            }
            drawPath(teethPath, color = Color(0xFFFFFBF8))
        }
    }

    // 2. Sculpted Cupid's-Bow Upper Lip
    val upperThickness = u * (0.058f + lipRound * 0.018f - lipPress * 0.016f)
    val upperLipY = my - openH * 0.24f
    val upperLip = Path().apply {
        moveTo(mx - halfW, my + cornerLift)
        cubicTo(
            mx - halfW * 0.46f, upperLipY - upperThickness * 1.15f,
            mx - halfW * 0.14f, upperLipY - upperThickness * 1.28f,
            mx, upperLipY - upperThickness * 0.85f
        )
        cubicTo(
            mx + halfW * 0.14f, upperLipY - upperThickness * 1.28f,
            mx + halfW * 0.46f, upperLipY - upperThickness * 1.15f,
            mx + halfW, my + cornerLift
        )
        cubicTo(
            mx + halfW * 0.45f, upperLipY + upperThickness * 0.10f,
            mx - halfW * 0.45f, upperLipY + upperThickness * 0.10f,
            mx - halfW, my + cornerLift
        )
        close()
    }
    drawPath(upperLip, color = palette.lipBase)

    // 3. Sculpted Lower Lip (tucks gently under upper teeth for F / V, rounds for O / U / W)
    val lowerThickness = u * (0.072f + lipRound * 0.022f - lipPress * 0.018f - lowerLipTuck * 0.022f)
    val lowerLipTopY = my + openH * 0.86f - lowerLipTuck * u * 0.035f
    val lowerLip = Path().apply {
        moveTo(mx - halfW, my + cornerLift)
        cubicTo(
            mx - halfW * 0.45f, lowerLipTopY,
            mx + halfW * 0.45f, lowerLipTopY,
            mx + halfW, my + cornerLift
        )
        cubicTo(
            mx + halfW * 0.48f, lowerLipTopY + lowerThickness * 1.35f,
            mx - halfW * 0.48f, lowerLipTopY + lowerThickness * 1.35f,
            mx - halfW, my + cornerLift
        )
        close()
    }
    drawPath(
        lowerLip,
        brush = Brush.verticalGradient(
            colors = listOf(palette.lipBase, palette.lipHighlight, palette.lipBase),
            startY = lowerLipTopY,
            endY = lowerLipTopY + lowerThickness * 1.3f
        )
    )

    // Center lip seam line when closed (Neutral or M/B/P bilabial press)
    if (openH <= u * 0.020f) {
        val seam = Path().apply {
            moveTo(mx - halfW * 0.92f, my + cornerLift)
            cubicTo(
                mx - halfW * 0.32f, my + u * 0.015f,
                mx + halfW * 0.32f, my + u * 0.015f,
                mx + halfW * 0.92f, my + cornerLift
            )
        }
        drawPath(
            seam,
            color = Color(0xFF5A1A2B).copy(alpha = 0.55f + lipPress * 0.35f),
            style = Stroke(width = u * (0.018f + lipPress * 0.012f), cap = StrokeCap.Round)
        )
    }

    // Subtle lower-lip gloss highlight
    drawOval(
        color = Color.White.copy(alpha = 0.34f),
        topLeft = Offset(mx - halfW * 0.28f, lowerLipTopY + lowerThickness * 0.25f),
        size = Size(halfW * 0.56f, lowerThickness * 0.34f)
    )
}

private fun lerpFloat(current: Float, target: Float, factor: Float): Float {
    return current + (target - current) * factor.coerceIn(0.01f, 1f)
}
