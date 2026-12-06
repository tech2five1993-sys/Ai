package com.example.avatar

/**
 * Real-Time Phoneme-to-Viseme Lip-Sync Engine supporting Hindi (Devanagari),
 * Hinglish, and English speech. Maps actual spoken words and phonetic segments
 * into 10 distinct anatomical mouth visemes with timing & natural punctuation pauses.
 */
enum class Viseme(
    val code: String,
    val jawOpen: Float,
    val mouthWidth: Float,
    val lipRound: Float,
    val lipPress: Float,
    val teethShow: Float,
    val tongueShow: Float,
    val lowerLipTuck: Float
) {
    NEUTRAL("Neutral", 0.00f, 0.92f, 0.00f, 0.05f, 0.00f, 0.00f, 0.00f),
    A("A", 0.92f, 1.06f, 0.12f, 0.00f, 0.72f, 0.68f, 0.00f),
    E("E", 0.46f, 1.24f, 0.00f, 0.00f, 0.85f, 0.35f, 0.00f),
    I("I", 0.28f, 1.28f, 0.00f, 0.00f, 0.92f, 0.20f, 0.00f),
    O("O", 0.78f, 0.66f, 0.92f, 0.00f, 0.22f, 0.18f, 0.00f),
    U("U", 0.42f, 0.52f, 1.00f, 0.00f, 0.05f, 0.05f, 0.00f),
    M("M", 0.00f, 0.88f, 0.00f, 1.00f, 0.00f, 0.00f, 0.00f),
    F("F", 0.16f, 1.04f, 0.00f, 0.20f, 0.95f, 0.00f, 0.92f),
    V("V", 0.19f, 1.02f, 0.05f, 0.15f, 0.88f, 0.00f, 0.82f),
    W("W", 0.34f, 0.56f, 0.95f, 0.10f, 0.00f, 0.00f, 0.00f)
}

data class VisemeFrame(
    val viseme: Viseme = Viseme.NEUTRAL,
    val jawOpen: Float = 0f,
    val mouthWidth: Float = 0.92f,
    val lipRound: Float = 0f,
    val lipPress: Float = 0f,
    val teethShow: Float = 0f,
    val tongueShow: Float = 0f,
    val lowerLipTuck: Float = 0f,
    val energy: Float = 0f
) {
    companion object {
        val NEUTRAL = fromViseme(Viseme.NEUTRAL, 0f, 1f)

        fun fromViseme(viseme: Viseme, energy: Float = 0.85f, sensitivity: Float = 1.0f): VisemeFrame {
            val scale = sensitivity.coerceIn(0.55f, 1.50f)
            val amp = energy.coerceIn(0f, 1f)
            if (viseme == Viseme.NEUTRAL) {
                return VisemeFrame(
                    viseme = Viseme.NEUTRAL,
                    jawOpen = 0f,
                    mouthWidth = 0.92f,
                    lipRound = 0f,
                    lipPress = 0.05f,
                    teethShow = 0f,
                    tongueShow = 0f,
                    lowerLipTuck = 0f,
                    energy = 0f
                )
            }
            val openFactor = (0.65f + 0.35f * amp) * scale
            return VisemeFrame(
                viseme = viseme,
                jawOpen = (viseme.jawOpen * openFactor).coerceIn(0f, 1f),
                mouthWidth = viseme.mouthWidth,
                lipRound = (viseme.lipRound * (0.75f + 0.25f * amp)).coerceIn(0f, 1f),
                lipPress = viseme.lipPress,
                teethShow = (viseme.teethShow * (0.7f + 0.3f * amp)).coerceIn(0f, 1f),
                tongueShow = (viseme.tongueShow * openFactor).coerceIn(0f, 1f),
                lowerLipTuck = viseme.lowerLipTuck,
                energy = amp
            )
        }
    }
}

data class TimedVisemeSegment(
    val viseme: Viseme,
    val durationMs: Long,
    val weight: Float = 1f
)

object PhonemeVisemeEngine {

    /**
     * Converts a single spoken word (Hindi Devanagari, Hinglish, or English) into
     * an ordered sequence of timed visemes matching its phonetic syllables.
     */
    fun wordToVisemes(rawWord: String, speechSpeed: Float = 1.0f): List<TimedVisemeSegment> {
        val word = rawWord.trim()
        if (word.isEmpty()) return listOf(TimedVisemeSegment(Viseme.NEUTRAL, 70L, 0f))

        val speedFactor = (1.0f / speechSpeed.coerceIn(0.6f, 1.85f))
        val out = mutableListOf<TimedVisemeSegment>()
        val lower = word.lowercase()
        var i = 0

        while (i < lower.length) {
            val ch = lower[i]
            val next = lower.getOrNull(i + 1)

            // 1. Punctuation -> natural breath pause
            when (ch) {
                ',', ';', ':' -> {
                    out.add(TimedVisemeSegment(Viseme.NEUTRAL, (150 * speedFactor).toLong(), 0f))
                    i++
                    continue
                }
                '.', '!', '?', '।', '\n' -> {
                    out.add(TimedVisemeSegment(Viseme.NEUTRAL, (250 * speedFactor).toLong(), 0f))
                    i++
                    continue
                }
                ' ', '\t' -> {
                    out.add(TimedVisemeSegment(Viseme.NEUTRAL, (45 * speedFactor).toLong(), 0.1f))
                    i++
                    continue
                }
            }

            // 2. Hindi Devanagari characters (vowels, matras, and key consonants)
            if (ch in '\u0900'..'\u097F') {
                val (viseme, baseMs) = mapDevanagariChar(ch)
                if (viseme != null) {
                    out.add(TimedVisemeSegment(viseme, (baseMs * speedFactor).toLong(), if (viseme == Viseme.NEUTRAL) 0f else 0.92f))
                }
                i++
                continue
            }

            // 3. English / Hinglish digraphs
            if (next != null) {
                val pair = "$ch$next"
                val digraph: Pair<Viseme, Long>? = when (pair) {
                    "ph" -> Viseme.F to 68L
                    "oo", "ou" -> Viseme.U to 92L
                    "ee", "ea", "ie" -> Viseme.I to 88L
                    "ai", "ay", "ey" -> Viseme.E to 88L
                    "au", "aw", "oa" -> Viseme.O to 94L
                    "aa" -> Viseme.A to 105L
                    "wh" -> Viseme.W to 70L
                    "th", "sh", "ch", "zh" -> Viseme.I to 62L
                    "bh", "mh" -> Viseme.M to 66L
                    else -> null
                }
                if (digraph != null) {
                    out.add(TimedVisemeSegment(digraph.first, (digraph.second * speedFactor).toLong(), 0.92f))
                    i += 2
                    continue
                }
            }

            // 4. Single Latin letters (English + Hinglish)
            val single: Pair<Viseme, Long>? = when (ch) {
                'a' -> Viseme.A to 88L
                'e' -> Viseme.E to 80L
                'i', 'y' -> Viseme.I to 76L
                'o' -> Viseme.O to 90L
                'u' -> Viseme.U to 84L
                'm', 'b', 'p' -> Viseme.M to 60L
                'f' -> Viseme.F to 68L
                'v' -> Viseme.V to 68L
                'w', 'q' -> Viseme.W to 72L
                'r', 'l' -> Viseme.O to 52L
                's', 'z', 'c', 'x' -> Viseme.I to 54L
                't', 'd', 'n', 'k', 'g', 'j', 'h' -> Viseme.E to 48L
                else -> null
            }

            if (single != null) {
                // Coalesce consecutive identical visemes slightly so mouth flows naturally
                val prev = out.lastOrNull()
                if (prev != null && prev.viseme == single.first && prev.viseme != Viseme.NEUTRAL) {
                    out[out.lastIndex] = prev.copy(durationMs = (prev.durationMs + (single.second * 0.45f * speedFactor).toLong()).coerceAtMost(190L))
                } else {
                    out.add(TimedVisemeSegment(single.first, (single.second * speedFactor).toLong(), 0.88f))
                }
            }
            i++
        }

        return if (out.isEmpty()) listOf(TimedVisemeSegment(Viseme.NEUTRAL, 60L, 0f)) else out
    }

    /**
     * Converts a complete sentence into a full timed viseme timeline used for
     * real-time MediaPlayer audio clock synchronization (ElevenLabs) and fallback alignment.
     */
    fun sentenceToTimeline(sentence: String, speechSpeed: Float = 1.0f): List<TimedVisemeSegment> {
        val tokens = sentence.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return listOf(TimedVisemeSegment(Viseme.NEUTRAL, 80L, 0f))

        val timeline = mutableListOf<TimedVisemeSegment>()
        tokens.forEachIndexed { idx, token ->
            timeline.addAll(wordToVisemes(token, speechSpeed))
            if (idx < tokens.lastIndex) {
                timeline.add(TimedVisemeSegment(Viseme.NEUTRAL, (38f / speechSpeed.coerceIn(0.6f, 1.85f)).toLong(), 0.12f))
            }
        }
        timeline.add(TimedVisemeSegment(Viseme.NEUTRAL, 90L, 0f))
        return timeline
    }

    /**
     * Looks up the exact Viseme at normalized audio playback progress [0.0..1.0].
     * Used by ElevenLabs MediaPlayer so mouth stays locked 1:1 with live audio clock.
     */
    fun visemeAtNormalizedProgress(timeline: List<TimedVisemeSegment>, progress: Float): Viseme {
        if (timeline.isEmpty()) return Viseme.NEUTRAL
        val clamped = progress.coerceIn(0f, 1f)
        val totalMs = timeline.sumOf { it.durationMs }.coerceAtLeast(1L)
        val targetMs = (totalMs * clamped).toLong()
        var acc = 0L
        for (seg in timeline) {
            acc += seg.durationMs
            if (targetMs <= acc) return seg.viseme
        }
        return Viseme.NEUTRAL
    }

    private fun mapDevanagariChar(ch: Char): Pair<Viseme?, Long> = when (ch) {
        'अ', 'आ', 'ा', 'ऑ' -> Viseme.A to 92L
        'इ', 'ई', 'ि', 'ी' -> Viseme.I to 82L
        'उ', 'ऊ', 'ु', 'ू' -> Viseme.U to 88L
        'ए', 'ऐ', 'े', 'ै' -> Viseme.E to 84L
        'ओ', 'औ', 'ो', 'ौ' -> Viseme.O to 94L
        'प', 'ब', 'भ', 'म' -> Viseme.M to 64L
        'फ' -> Viseme.F to 70L
        'व' -> Viseme.V to 68L
        'य', 'स', 'श', 'ष', 'च', 'छ', 'ज', 'झ' -> Viseme.I to 54L
        'र', 'ल', 'ळ' -> Viseme.O to 54L
        'क', 'ख', 'ग', 'घ', 'त', 'थ', 'द', 'ध', 'न', 'ट', 'ठ', 'ड', 'ढ', 'ण', 'ह' -> Viseme.A to 56L
        'ं', 'ँ' -> Viseme.M to 45L
        '्' -> null to 0L // halant suppresses inherent vowel
        '।' -> Viseme.NEUTRAL to 220L
        else -> null to 0L
    }
}
