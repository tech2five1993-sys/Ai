package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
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
import com.example.core.AvatarBackgroundStyle
import com.example.core.HomeCharacterStyle
import kotlin.math.cos
import kotlin.math.sin

data class AvatarPalette(
    val skinLight: Color,
    val skinMid: Color,
    val skinShadow: Color,
    val blush: Color,
    val hairBase: Color,
    val hairHighlight: Color,
    val hairTipAccent: Color,
    val irisOuter: Color,
    val irisInner: Color,
    val lipBase: Color,
    val lipHighlight: Color,
    val outfitPrimary: Color,
    val outfitSecondary: Color,
    val outfitTrim: Color,
    val auraGlow: Color,
    val hasBindi: Boolean = false,
    val hasMaangTikka: Boolean = false,
    val hasHeadphones: Boolean = false,
    val hasDupatta: Boolean = false,
    val hasNecklace: Boolean = false,
    val hasJhumkas: Boolean = false,
    val hasPearlDrops: Boolean = false,
    val hasHoops: Boolean = false,
    val isUpdoHair: Boolean = false,
    val hasSequins: Boolean = false
)

object YasminAvatarPalettes {
    fun forStyle(style: HomeCharacterStyle): AvatarPalette = when (style) {
        HomeCharacterStyle.STUDIO_SAREE_GIRL -> AvatarPalette(
            skinLight = Color(0xFFFFE5D2),
            skinMid = Color(0xFFF0C3A4),
            skinShadow = Color(0xFFCC9474),
            blush = Color(0xFFF47B96),
            hairBase = Color(0xFF1A121C),
            hairHighlight = Color(0xFF45314B),
            hairTipAccent = Color(0xFF281B2C),
            irisOuter = Color(0xFF382018),
            irisInner = Color(0xFF8B583A),
            lipBase = Color(0xFFD45674),
            lipHighlight = Color(0xFFFFA5BB),
            outfitPrimary = Color(0xFF5B1B8C),
            outfitSecondary = Color(0xFF350E56),
            outfitTrim = Color(0xFFE2E8F0),
            auraGlow = Color(0xFFA855F7),
            hasBindi = true,
            hasDupatta = true,
            hasJhumkas = true,
            hasNecklace = true
        )

        HomeCharacterStyle.CASUAL_GIRL -> AvatarPalette(
            skinLight = Color(0xFFFFE5D4),
            skinMid = Color(0xFFF5C9AE),
            skinShadow = Color(0xFFD69F83),
            blush = Color(0xFFFF8BA7),
            hairBase = Color(0xFF2B1B17),
            hairHighlight = Color(0xFF6B4236),
            hairTipAccent = Color(0xFF472A22),
            irisOuter = Color(0xFF4A2B1D),
            irisInner = Color(0xFFA86C42),
            lipBase = Color(0xFFD9657B),
            lipHighlight = Color(0xFFFFA5B8),
            outfitPrimary = Color(0xFF7C66DC),
            outfitSecondary = Color(0xFF483B8E),
            outfitTrim = Color(0xFFC4B5FD),
            auraGlow = Color(0xFF9D7BFF),
            hasHoops = true
        )

        HomeCharacterStyle.TRADITIONAL_GIRL -> AvatarPalette(
            skinLight = Color(0xFFFDE0C8),
            skinMid = Color(0xFFEDC09E),
            skinShadow = Color(0xFFC9926E),
            blush = Color(0xFFF48195),
            hairBase = Color(0xFF15121A),
            hairHighlight = Color(0xFF3E354A),
            hairTipAccent = Color(0xFF231C2B),
            irisOuter = Color(0xFF382015),
            irisInner = Color(0xFF8C5633),
            lipBase = Color(0xFFC74B63),
            lipHighlight = Color(0xFFF58A9D),
            outfitPrimary = Color(0xFF0F766E),
            outfitSecondary = Color(0xFF0A4F4B),
            outfitTrim = Color(0xFFF5C84C),
            auraGlow = Color(0xFF2DD4BF),
            hasBindi = true,
            hasDupatta = true,
            hasJhumkas = true,
            hasNecklace = true
        )

        HomeCharacterStyle.BRIDAL_GIRL -> AvatarPalette(
            skinLight = Color(0xFFFEE2CA),
            skinMid = Color(0xFFEFBF9C),
            skinShadow = Color(0xFFC98F6B),
            blush = Color(0xFFF27894),
            hairBase = Color(0xFF120E16),
            hairHighlight = Color(0xFF3A2936),
            hairTipAccent = Color(0xFF22141E),
            irisOuter = Color(0xFF3A1D16),
            irisInner = Color(0xFF9C5432),
            lipBase = Color(0xFFB91C3C),
            lipHighlight = Color(0xFFF46B86),
            outfitPrimary = Color(0xFF9F1239),
            outfitSecondary = Color(0xFF6B0924),
            outfitTrim = Color(0xFFFACC15),
            auraGlow = Color(0xFFFB7185),
            hasBindi = true,
            hasMaangTikka = true,
            hasDupatta = true,
            hasJhumkas = true,
            hasNecklace = true
        )

        HomeCharacterStyle.DANCE_GIRL -> AvatarPalette(
            skinLight = Color(0xFFFFE3CE),
            skinMid = Color(0xFFF1C3A3),
            skinShadow = Color(0xFFCC9573),
            blush = Color(0xFFFF7A9A),
            hairBase = Color(0xFF14111C),
            hairHighlight = Color(0xFF4B3863),
            hairTipAccent = Color(0xFF2B1F3A),
            irisOuter = Color(0xFF2E1A30),
            irisInner = Color(0xFFA3619E),
            lipBase = Color(0xFFD63B66),
            lipHighlight = Color(0xFFFF89AA),
            outfitPrimary = Color(0xFF171422),
            outfitSecondary = Color(0xFF0B0912),
            outfitTrim = Color(0xFFFBBF24),
            auraGlow = Color(0xFFF59E0B),
            hasBindi = true,
            hasJhumkas = true,
            hasNecklace = true,
            hasSequins = true
        )

        HomeCharacterStyle.HEADPHONES_GIRL -> AvatarPalette(
            skinLight = Color(0xFFFFE8DA),
            skinMid = Color(0xFFF7CCB4),
            skinShadow = Color(0xFFD69F86),
            blush = Color(0xFFFF8FB1),
            hairBase = Color(0xFF1B1533),
            hairHighlight = Color(0xFF7B4DFF),
            hairTipAccent = Color(0xFF22D3EE),
            irisOuter = Color(0xFF432578),
            irisInner = Color(0xFFC084FC),
            lipBase = Color(0xFFD85E8A),
            lipHighlight = Color(0xFFFFA9C9),
            outfitPrimary = Color(0xFF2E1B59),
            outfitSecondary = Color(0xFF1A1036),
            outfitTrim = Color(0xFF38BDF8),
            auraGlow = Color(0xFFA855F7),
            hasHeadphones = true
        )

        HomeCharacterStyle.ELEGANT_GIRL -> AvatarPalette(
            skinLight = Color(0xFFFFE6D6),
            skinMid = Color(0xFFF4C8AE),
            skinShadow = Color(0xFFD1997C),
            blush = Color(0xFFF48BA3),
            hairBase = Color(0xFF1C141E),
            hairHighlight = Color(0xFF543C57),
            hairTipAccent = Color(0xFF2F2033),
            irisOuter = Color(0xFF2B223D),
            irisInner = Color(0xFF818CF8),
            lipBase = Color(0xFFC44F6F),
            lipHighlight = Color(0xFFF79CB4),
            outfitPrimary = Color(0xFF1E1638),
            outfitSecondary = Color(0xFF100B22),
            outfitTrim = Color(0xFFE2E8F0),
            auraGlow = Color(0xFFC084FC),
            hasNecklace = true,
            hasPearlDrops = true,
            isUpdoHair = true
        )
    }
}

/** Draws ambient studio background + soft glowing halo + subtle floating bokeh dust. */
fun DrawScope.drawAvatarStudioBackground(
    bgStyle: AvatarBackgroundStyle,
    palette: AvatarPalette,
    timeSec: Float,
    stateAccent: Color,
    animateBg: Boolean
) {
    val bgTop: Color
    val bgBottom: Color
    val glowCenter: Color
    when (bgStyle) {
        AvatarBackgroundStyle.MIDNIGHT_AURA -> {
            bgTop = Color(0xFF1D103B)
            bgBottom = Color(0xFF0A0614)
            glowCenter = palette.auraGlow.copy(alpha = 0.34f)
        }
        AvatarBackgroundStyle.COSMIC_VIOLET -> {
            bgTop = Color(0xFF2C1259)
            bgBottom = Color(0xFF0D061D)
            glowCenter = Color(0xFFD946EF).copy(alpha = 0.32f)
        }
        AvatarBackgroundStyle.WARM_STUDIO -> {
            bgTop = Color(0xFF2E1A26)
            bgBottom = Color(0xFF120B14)
            glowCenter = Color(0xFFF59E0B).copy(alpha = 0.28f)
        }
        AvatarBackgroundStyle.EMERALD_GLOW -> {
            bgTop = Color(0xFF0D282C)
            bgBottom = Color(0xFF071118)
            glowCenter = Color(0xFF2DD4BF).copy(alpha = 0.30f)
        }
        AvatarBackgroundStyle.MINIMAL_OBSIDIAN -> {
            bgTop = Color(0xFF120F1C)
            bgBottom = Color(0xFF07050C)
            glowCenter = stateAccent.copy(alpha = 0.22f)
        }
    }

    drawRect(
        brush = Brush.verticalGradient(listOf(bgTop, bgBottom))
    )

    // Soft studio rim glow behind avatar head/shoulders
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(glowCenter, stateAccent.copy(alpha = 0.10f), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.42f),
            radius = size.minDimension * 0.62f
        ),
        radius = size.minDimension * 0.62f,
        center = Offset(size.width * 0.5f, size.height * 0.42f)
    )

    // Subtle animated bokeh light motes
    if (animateBg) {
        for (i in 0 until 8) {
            val seed = i * 1.37f
            val x = size.width * (0.12f + 0.76f * ((sin(seed * 3.1f + timeSec * 0.18f) + 1f) * 0.5f))
            val y = size.height * (0.10f + 0.78f * ((cos(seed * 2.3f + timeSec * 0.14f) + 1f) * 0.5f))
            val r = (size.minDimension * (0.008f + (i % 3) * 0.005f))
            val alpha = 0.12f + 0.12f * sin(timeSec * 1.4f + seed).coerceAtLeast(0f)
            drawCircle(
                color = if (i % 2 == 0) palette.auraGlow.copy(alpha = alpha) else stateAccent.copy(alpha = alpha),
                radius = r,
                center = Offset(x, y)
            )
        }
    }
}

/** Draws layered flowing back hair (or sleek bun for Elegant Girl) with secondary sway. */
fun DrawScope.drawBackHair(
    cx: Float,
    headY: Float,
    u: Float,
    hairSwayX: Float,
    palette: AvatarPalette
) {
    if (palette.isUpdoHair) {
        // Refined high chignon bun + soft tendrils
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(palette.hairHighlight, palette.hairBase),
                center = Offset(cx + hairSwayX * 0.3f, headY - u * 1.18f),
                radius = u * 0.62f
            ),
            topLeft = Offset(cx - u * 0.52f + hairSwayX * 0.25f, headY - u * 1.56f),
            size = Size(u * 1.04f, u * 0.80f)
        )
        // Pearl hairpin accent
        drawCircle(Color(0xFFF8FAFC), radius = u * 0.07f, center = Offset(cx + u * 0.34f, headY - u * 1.24f))
        drawCircle(Color(0xFFE2E8F0), radius = u * 0.055f, center = Offset(cx + u * 0.44f, headY - u * 1.14f))
        return
    }

    val backHair = Path().apply {
        moveTo(cx - u * 1.06f, headY - u * 0.35f)
        cubicTo(
            cx - u * 1.46f + hairSwayX * 0.4f, headY + u * 0.60f,
            cx - u * 1.52f + hairSwayX, headY + u * 2.05f,
            cx - u * 1.16f + hairSwayX * 1.15f, headY + u * 2.85f
        )
        cubicTo(
            cx - u * 0.55f + hairSwayX * 0.7f, headY + u * 3.05f,
            cx + u * 0.55f + hairSwayX * 0.7f, headY + u * 3.05f,
            cx + u * 1.16f + hairSwayX * 1.15f, headY + u * 2.85f
        )
        cubicTo(
            cx + u * 1.52f + hairSwayX, headY + u * 2.05f,
            cx + u * 1.46f + hairSwayX * 0.4f, headY + u * 0.60f,
            cx + u * 1.06f, headY - u * 0.35f
        )
        cubicTo(
            cx + u * 0.92f, headY - u * 1.38f,
            cx - u * 0.92f, headY - u * 1.38f,
            cx - u * 1.06f, headY - u * 0.35f
        )
        close()
    }
    drawPath(
        path = backHair,
        brush = Brush.verticalGradient(
            colors = listOf(palette.hairBase, palette.hairBase, palette.hairTipAccent),
            startY = headY - u * 1.3f,
            endY = headY + u * 3.0f
        )
    )

    // Translucent bridal / traditional veil behind head if dupatta is enabled
    if (palette.hasDupatta) {
        val veil = Path().apply {
            moveTo(cx - u * 1.18f, headY - u * 0.95f)
            cubicTo(
                cx - u * 1.85f + hairSwayX * 0.6f, headY + u * 0.65f,
                cx - u * 1.95f + hairSwayX, headY + u * 2.25f,
                cx - u * 1.48f, headY + u * 3.25f
            )
            lineTo(cx + u * 1.48f, headY + u * 3.25f)
            cubicTo(
                cx + u * 1.95f + hairSwayX, headY + u * 2.25f,
                cx + u * 1.85f + hairSwayX * 0.6f, headY + u * 0.65f,
                cx + u * 1.18f, headY - u * 0.95f
            )
            close()
        }
        drawPath(veil, color = palette.outfitPrimary.copy(alpha = 0.28f))
        drawPath(
            veil,
            color = palette.outfitTrim.copy(alpha = 0.55f),
            style = Stroke(width = u * 0.045f)
        )
    }
}

/** Draws graceful shoulders, neck, collarbone shading, and detailed outfit bodice for each of the 6 styles. */
fun DrawScope.drawTorsoAndOutfit(
    cx: Float,
    neckTopY: Float,
    u: Float,
    breathY: Float,
    palette: AvatarPalette,
    timeSec: Float
) {
    val shoulderY = neckTopY + u * 0.58f + breathY

    // Graceful neck with chin cast shadow
    val neckPath = Path().apply {
        moveTo(cx - u * 0.27f, neckTopY - u * 0.14f)
        lineTo(cx - u * 0.31f, shoulderY + u * 0.22f)
        lineTo(cx + u * 0.31f, shoulderY + u * 0.22f)
        lineTo(cx + u * 0.27f, neckTopY - u * 0.14f)
        close()
    }
    drawPath(
        neckPath,
        brush = Brush.verticalGradient(
            colors = listOf(palette.skinShadow, palette.skinMid, palette.skinLight),
            startY = neckTopY - u * 0.08f,
            endY = shoulderY + u * 0.24f
        )
    )

    // Upper chest & sloped shoulders skin base
    val shouldersPath = Path().apply {
        moveTo(cx - u * 1.48f, shoulderY + u * 0.92f)
        cubicTo(
            cx - u * 1.38f, shoulderY + u * 0.16f,
            cx - u * 0.86f, shoulderY - u * 0.06f,
            cx - u * 0.30f, shoulderY - u * 0.02f
        )
        lineTo(cx + u * 0.30f, shoulderY - u * 0.02f)
        cubicTo(
            cx + u * 0.86f, shoulderY - u * 0.06f,
            cx + u * 1.38f, shoulderY + u * 0.16f,
            cx + u * 1.48f, shoulderY + u * 0.92f
        )
        lineTo(cx + u * 1.56f, shoulderY + u * 2.70f)
        lineTo(cx - u * 1.56f, shoulderY + u * 2.70f)
        close()
    }
    drawPath(
        shouldersPath,
        brush = Brush.verticalGradient(
            colors = listOf(palette.skinLight, palette.skinMid),
            startY = shoulderY - u * 0.05f,
            endY = shoulderY + u * 1.1f
        )
    )

    // Delicate collarbone shadows
    val collarStroke = Stroke(width = u * 0.028f, cap = StrokeCap.Round)
    drawLine(
        color = palette.skinShadow.copy(alpha = 0.55f),
        start = Offset(cx - u * 0.58f, shoulderY + u * 0.24f),
        end = Offset(cx - u * 0.12f, shoulderY + u * 0.32f),
        strokeWidth = u * 0.028f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.skinShadow.copy(alpha = 0.55f),
        start = Offset(cx + u * 0.58f, shoulderY + u * 0.24f),
        end = Offset(cx + u * 0.12f, shoulderY + u * 0.32f),
        strokeWidth = u * 0.028f,
        cap = StrokeCap.Round
    )

    // Outfit bodice tailored per character
    val bodicePath = Path().apply {
        moveTo(cx - u * 1.46f, shoulderY + u * 0.42f)
        cubicTo(
            cx - u * 1.12f, shoulderY + u * 0.10f,
            cx - u * 0.64f, shoulderY + u * 0.08f,
            cx - u * 0.44f, shoulderY + u * 0.36f
        )
        // Sweetheart / scoop neckline
        cubicTo(
            cx - u * 0.20f, shoulderY + u * 0.66f,
            cx + u * 0.20f, shoulderY + u * 0.66f,
            cx + u * 0.44f, shoulderY + u * 0.36f
        )
        cubicTo(
            cx + u * 0.64f, shoulderY + u * 0.08f,
            cx + u * 1.12f, shoulderY + u * 0.10f,
            cx + u * 1.46f, shoulderY + u * 0.42f
        )
        lineTo(cx + u * 1.62f, shoulderY + u * 2.85f)
        lineTo(cx - u * 1.62f, shoulderY + u * 2.85f)
        close()
    }
    drawPath(
        bodicePath,
        brush = Brush.verticalGradient(
            colors = listOf(palette.outfitPrimary, palette.outfitSecondary),
            startY = shoulderY,
            endY = shoulderY + u * 2.5f
        )
    )

    // Gold zari / neon trim / pearl neckline border
    val neckTrim = Path().apply {
        moveTo(cx - u * 0.56f, shoulderY + u * 0.22f)
        cubicTo(
            cx - u * 0.24f, shoulderY + u * 0.72f,
            cx + u * 0.24f, shoulderY + u * 0.72f,
            cx + u * 0.56f, shoulderY + u * 0.22f
        )
    }
    drawPath(neckTrim, color = palette.outfitTrim, style = Stroke(width = u * 0.065f, cap = StrokeCap.Round))

    // Draped Dupatta sash for Traditional & Bridal outfits
    if (palette.hasDupatta) {
        val sash = Path().apply {
            moveTo(cx - u * 1.24f, shoulderY + u * 0.15f)
            lineTo(cx - u * 0.72f, shoulderY + u * 0.12f)
            lineTo(cx + u * 0.85f, shoulderY + u * 2.70f)
            lineTo(cx + u * 0.15f, shoulderY + u * 2.70f)
            close()
        }
        drawPath(sash, color = palette.outfitPrimary.copy(alpha = 0.78f))
        drawLine(
            color = palette.outfitTrim,
            start = Offset(cx - u * 0.72f, shoulderY + u * 0.12f),
            end = Offset(cx + u * 0.85f, shoulderY + u * 2.70f),
            strokeWidth = u * 0.055f
        )
    }

    // Shimmering sequins for Dance Girl
    if (palette.hasSequins) {
        for (i in 0 until 12) {
            val sx = cx + ((i % 4) - 1.5f) * u * 0.42f
            val sy = shoulderY + u * (0.85f + (i / 4) * 0.40f)
            val twinkle = 0.35f + 0.65f * ((sin(timeSec * 4.5f + i * 1.1f) + 1f) * 0.5f)
            drawCircle(
                color = palette.outfitTrim.copy(alpha = twinkle),
                radius = u * 0.032f,
                center = Offset(sx, sy)
            )
        }
    }

    // Necklace (Pearl choker or Gold Bridal/Traditional necklace)
    if (palette.hasNecklace) {
        val beadColor = if (palette.hasPearlDrops) Color(0xFFF8FAFC) else palette.outfitTrim
        val necklacePath = Path().apply {
            moveTo(cx - u * 0.36f, shoulderY + u * 0.12f)
            cubicTo(
                cx - u * 0.14f, shoulderY + u * 0.38f,
                cx + u * 0.14f, shoulderY + u * 0.38f,
                cx + u * 0.36f, shoulderY + u * 0.12f
            )
        }
        drawPath(necklacePath, color = beadColor.copy(alpha = 0.85f), style = collarStroke)
        for (b in -3..3) {
            val t = b / 3f
            val bx = cx + t * u * 0.30f
            val by = shoulderY + u * (0.31f - t * t * 0.15f)
            drawCircle(beadColor, radius = u * 0.036f, center = Offset(bx, by))
        }
    }
}

/** Draws articulated animated right hand for Greeting Wave, Speaking Gestures, or Thinking pose. */
fun DrawScope.drawAnimatedRightHand(
    cx: Float,
    shoulderY: Float,
    u: Float,
    waveAmount: Float,
    waveAngleDeg: Float,
    gestureLift: Float,
    thinkingPose: Float,
    palette: AvatarPalette
) {
    val activeLift = maxOf(waveAmount, gestureLift, thinkingPose)
    if (activeLift < 0.05f) return

    val anchorX = cx + u * (1.28f - thinkingPose * 0.62f)
    val anchorY = shoulderY + u * (1.28f - activeLift * 1.25f)

    rotate(degrees = waveAngleDeg, pivot = Offset(anchorX, anchorY + u * 0.45f)) {
        // Forearm
        val forearm = Path().apply {
            moveTo(anchorX - u * 0.13f, anchorY + u * 0.95f)
            lineTo(anchorX - u * 0.10f, anchorY + u * 0.08f)
            lineTo(anchorX + u * 0.12f, anchorY + u * 0.08f)
            lineTo(anchorX + u * 0.16f, anchorY + u * 0.95f)
            close()
        }
        drawPath(forearm, color = palette.skinMid)

        // Gold bangle for Traditional/Bridal/Dance styles
        if (palette.hasJhumkas) {
            drawLine(
                color = palette.outfitTrim,
                start = Offset(anchorX - u * 0.12f, anchorY + u * 0.24f),
                end = Offset(anchorX + u * 0.13f, anchorY + u * 0.24f),
                strokeWidth = u * 0.055f,
                cap = StrokeCap.Round
            )
        }

        // Open palm
        drawRoundRect(
            color = palette.skinLight,
            topLeft = Offset(anchorX - u * 0.16f, anchorY - u * 0.14f),
            size = Size(u * 0.32f, u * 0.32f),
            cornerRadius = CornerRadius(u * 0.12f, u * 0.12f)
        )

        // 4 fingers + thumb
        val fingerOffsets = listOf(-0.11f, -0.04f, 0.035f, 0.105f)
        val fingerHeights = listOf(0.24f, 0.29f, 0.27f, 0.21f)
        fingerOffsets.forEachIndexed { idx, fx ->
            drawRoundRect(
                color = palette.skinLight,
                topLeft = Offset(anchorX + u * (fx - 0.032f), anchorY - u * (0.12f + fingerHeights[idx])),
                size = Size(u * 0.064f, u * fingerHeights[idx]),
                cornerRadius = CornerRadius(u * 0.032f, u * 0.032f)
            )
        }
        // Thumb
        rotate(degrees = -34f, pivot = Offset(anchorX - u * 0.15f, anchorY + u * 0.02f)) {
            drawRoundRect(
                color = palette.skinMid,
                topLeft = Offset(anchorX - u * 0.23f, anchorY - u * 0.14f),
                size = Size(u * 0.075f, u * 0.20f),
                cornerRadius = CornerRadius(u * 0.04f, u * 0.04f)
            )
        }
    }
}

/** Draws glossy front bangs, framing locks, jewelry (earrings/bindi/maang tikka), or glowing studio headphones. */
fun DrawScope.drawFrontHairAndAccessories(
    cx: Float,
    headY: Float,
    u: Float,
    hairSwayX: Float,
    yawX: Float,
    palette: AvatarPalette,
    stateAccent: Color
) {
    // Earrings (Jhumkas, Pearl Drops, or Silver Hoops)
    val leftEar = Offset(cx - u * 0.86f + yawX * 0.2f, headY + u * 0.26f)
    val rightEar = Offset(cx + u * 0.86f + yawX * 0.2f, headY + u * 0.26f)

    listOf(leftEar, rightEar).forEach { ear ->
        when {
            palette.hasJhumkas -> {
                drawCircle(palette.outfitTrim, radius = u * 0.06f, center = ear)
                val dome = Path().apply {
                    moveTo(ear.x - u * 0.10f, ear.y + u * 0.24f)
                    cubicTo(ear.x - u * 0.08f, ear.y + u * 0.06f, ear.x + u * 0.08f, ear.y + u * 0.06f, ear.x + u * 0.10f, ear.y + u * 0.24f)
                    close()
                }
                drawPath(dome, color = palette.outfitTrim)
                drawCircle(Color(0xFFFFF7D6), radius = u * 0.028f, center = Offset(ear.x, ear.y + u * 0.26f))
            }
            palette.hasPearlDrops -> {
                drawLine(Color(0xFFE2E8F0), ear, Offset(ear.x, ear.y + u * 0.18f), strokeWidth = u * 0.022f)
                drawCircle(Color(0xFFF8FAFC), radius = u * 0.068f, center = Offset(ear.x, ear.y + u * 0.21f))
            }
            palette.hasHoops -> {
                drawCircle(
                    color = Color(0xFFE2E8F0),
                    radius = u * 0.11f,
                    center = Offset(ear.x, ear.y + u * 0.11f),
                    style = Stroke(width = u * 0.028f)
                )
            }
        }
    }

    // Layered side-swept front bangs + framing locks
    val bangsPath = Path().apply {
        moveTo(cx - u * 0.96f, headY - u * 0.18f)
        cubicTo(
            cx - u * 0.98f, headY - u * 1.18f,
            cx + u * 0.98f, headY - u * 1.18f,
            cx + u * 0.96f, headY - u * 0.18f
        )
        // Right temple framing sweep
        cubicTo(
            cx + u * 0.80f, headY - u * 0.45f,
            cx + u * 0.48f, headY - u * 0.66f,
            cx + u * 0.12f + yawX * 0.3f, headY - u * 0.64f
        )
        // Soft center-left fringe wisps
        cubicTo(
            cx - u * 0.18f + yawX * 0.25f, headY - u * 0.42f,
            cx - u * 0.56f, headY - u * 0.46f,
            cx - u * 0.96f, headY - u * 0.18f
        )
        close()
    }
    drawPath(
        bangsPath,
        brush = Brush.verticalGradient(
            colors = listOf(palette.hairBase, palette.hairHighlight.copy(alpha = 0.85f), palette.hairBase),
            startY = headY - u * 1.15f,
            endY = headY - u * 0.20f
        )
    )

    // Left & Right front framing hair locks (2.5D depth + secondary sway)
    val leftLock = Path().apply {
        moveTo(cx - u * 0.92f, headY - u * 0.36f)
        cubicTo(
            cx - u * 1.10f + hairSwayX * 0.5f, headY + u * 0.45f,
            cx - u * 0.96f + hairSwayX * 0.8f, headY + u * 1.25f,
            cx - u * 0.72f + hairSwayX, headY + u * 1.65f
        )
        cubicTo(
            cx - u * 0.78f + hairSwayX * 0.6f, headY + u * 0.95f,
            cx - u * 0.80f, headY + u * 0.25f,
            cx - u * 0.76f, headY - u * 0.25f
        )
        close()
    }
    val rightLock = Path().apply {
        moveTo(cx + u * 0.92f, headY - u * 0.36f)
        cubicTo(
            cx + u * 1.10f + hairSwayX * 0.5f, headY + u * 0.45f,
            cx + u * 0.96f + hairSwayX * 0.8f, headY + u * 1.25f,
            cx + u * 0.72f + hairSwayX, headY + u * 1.65f
        )
        cubicTo(
            cx + u * 0.78f + hairSwayX * 0.6f, headY + u * 0.95f,
            cx + u * 0.80f, headY + u * 0.25f,
            cx + u * 0.76f, headY - u * 0.25f
        )
        close()
    }
    drawPath(leftLock, color = palette.hairBase)
    drawPath(rightLock, color = palette.hairBase)

    // Glossy hair specular highlight ribbon
    val glossPath = Path().apply {
        moveTo(cx - u * 0.58f, headY - u * 0.78f)
        cubicTo(cx - u * 0.22f, headY - u * 0.96f, cx + u * 0.22f, headY - u * 0.96f, cx + u * 0.58f, headY - u * 0.78f)
    }
    drawPath(
        glossPath,
        color = palette.hairHighlight.copy(alpha = 0.55f),
        style = Stroke(width = u * 0.085f, cap = StrokeCap.Round)
    )

    // Bindi & Bridal Maang Tikka
    if (palette.hasBindi) {
        drawCircle(
            color = Color(0xFFDC2626),
            radius = u * 0.042f,
            center = Offset(cx + yawX * 0.65f, headY - u * 0.20f)
        )
    }
    if (palette.hasMaangTikka) {
        val tx = cx + yawX * 0.60f
        drawLine(
            color = palette.outfitTrim,
            start = Offset(tx, headY - u * 0.96f),
            end = Offset(tx, headY - u * 0.42f),
            strokeWidth = u * 0.032f
        )
        drawCircle(palette.outfitTrim, radius = u * 0.095f, center = Offset(tx, headY - u * 0.40f))
        drawCircle(Color(0xFFDC2626), radius = u * 0.052f, center = Offset(tx, headY - u * 0.40f))
    }

    // Glowing Over-Ear Studio Headphones (Headphones Girl)
    if (palette.hasHeadphones) {
        val band = Path().apply {
            moveTo(cx - u * 0.98f, headY - u * 0.02f)
            cubicTo(
                cx - u * 1.12f, headY - u * 1.38f,
                cx + u * 1.12f, headY - u * 1.38f,
                cx + u * 0.98f, headY - u * 0.02f
            )
        }
        drawPath(band, color = Color(0xFF1F1638), style = Stroke(width = u * 0.14f, cap = StrokeCap.Round))
        drawPath(band, color = stateAccent.copy(alpha = 0.85f), style = Stroke(width = u * 0.035f, cap = StrokeCap.Round))

        // Left & Right glowing earcups
        listOf(-1f, 1f).forEach { side ->
            val cupX = cx + side * u * 0.97f
            val cupY = headY + u * 0.14f
            drawRoundRect(
                color = Color(0xFF1B1233),
                topLeft = Offset(cupX - u * 0.14f, cupY - u * 0.26f),
                size = Size(u * 0.28f, u * 0.52f),
                cornerRadius = CornerRadius(u * 0.14f, u * 0.14f)
            )
            drawRoundRect(
                color = stateAccent,
                topLeft = Offset(cupX - u * 0.10f, cupY - u * 0.20f),
                size = Size(u * 0.20f, u * 0.40f),
                cornerRadius = CornerRadius(u * 0.10f, u * 0.10f),
                style = Stroke(width = u * 0.036f, join = StrokeJoin.Round)
            )
        }
    }
}
