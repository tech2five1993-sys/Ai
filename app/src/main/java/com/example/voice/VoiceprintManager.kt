package com.example.voice

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Compact acoustic speaker feature vector computed on-device from 16kHz PCM16 voice audio:
 * - fundamentalPitchHz (F0 via autocorrelation)
 * - zeroCrossingRate (ZCR)
 * - spectralCentroidHz (brightness/formant balance)
 * - melBands (13 Mel-spaced log filterbank energy coefficients — MFCC-style spectral profile)
 */
data class VoiceFeatureProfile(
    val fundamentalPitchHz: Double,
    val zeroCrossingRate: Double,
    val spectralCentroidHz: Double,
    val melBands: List<Double>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("f0", fundamentalPitchHz)
        put("zcr", zeroCrossingRate)
        put("centroid", spectralCentroidHz)
        put("mel", JSONArray().apply { melBands.forEach { put(it) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): VoiceFeatureProfile? {
            val melArr = obj.optJSONArray("mel") ?: return null
            if (melArr.length() == 0) return null
            val bands = (0 until melArr.length()).map { melArr.optDouble(it, 0.0) }
            return VoiceFeatureProfile(
                fundamentalPitchHz = obj.optDouble("f0", 160.0),
                zeroCrossingRate = obj.optDouble("zcr", 0.08),
                spectralCentroidHz = obj.optDouble("centroid", 1400.0),
                melBands = bands
            )
        }
    }
}

data class OwnerVoiceprint(
    val sampleCount: Int,
    val averageProfile: VoiceFeatureProfile,
    val pitchToleranceHz: Double,
    val createdAtMs: Long
) {
    fun toJsonString(): String = JSONObject().apply {
        put("sampleCount", sampleCount)
        put("avg", averageProfile.toJson())
        put("pitchTol", pitchToleranceHz)
        put("createdAt", createdAtMs)
    }.toString()

    companion object {
        fun fromJsonString(json: String): OwnerVoiceprint? {
            if (json.isBlank()) return null
            return runCatching {
                val obj = JSONObject(json)
                val avg = VoiceFeatureProfile.fromJson(obj.getJSONObject("avg")) ?: return null
                OwnerVoiceprint(
                    sampleCount = obj.optInt("sampleCount", 5),
                    averageProfile = avg,
                    pitchToleranceHz = obj.optDouble("pitchTol", 65.0),
                    createdAtMs = obj.optLong("createdAt", 0L)
                )
            }.getOrNull()
        }
    }
}

data class VoiceMatchResult(
    val isOwner: Boolean,
    val similarityScore: Float,
    val detectedPitchHz: Int,
    val detail: String
)

/**
 * Pure Kotlin on-device Owner Voiceprint DSP analyzer.
 * Computes pitch (F0), ZCR, spectral centroid, and 13-band Mel log-energy spectrum from 16kHz PCM16 audio.
 */
object VoiceprintAnalyzer {

    private const val SAMPLE_RATE = 16_000
    // 13 Mel-spaced center frequencies from 180Hz to 4600Hz (covers male/female human vocal formants)
    private val MEL_CENTER_FREQS = doubleArrayOf(
        180.0, 280.0, 400.0, 550.0, 730.0, 950.0, 1220.0,
        1550.0, 1950.0, 2420.0, 3000.0, 3700.0, 4550.0
    )

    fun extractProfile(pcm16: ShortArray): VoiceFeatureProfile? {
        if (pcm16.size < 2048) return null

        // Trim leading/trailing silence by keeping active energy frames
        val frameSize = 512
        val hop = 256
        val activeFrames = mutableListOf<DoubleArray>()
        var globalMaxRms = 1.0

        val frameRmsList = mutableListOf<Pair<Int, Double>>()
        var pos = 0
        while (pos + frameSize <= pcm16.size) {
            var sumSq = 0.0
            for (i in 0 until frameSize) {
                val v = pcm16[pos + i].toDouble() / 32768.0
                sumSq += v * v
            }
            val rms = sqrt(sumSq / frameSize)
            if (rms > globalMaxRms) globalMaxRms = rms
            frameRmsList.add(pos to rms)
            pos += hop
        }

        val threshold = (globalMaxRms * 0.16).coerceAtLeast(0.012)
        for ((offset, rms) in frameRmsList) {
            if (rms >= threshold && activeFrames.size < 45) {
                val frame = DoubleArray(frameSize)
                for (i in 0 until frameSize) {
                    // Apply Hann window to minimize spectral leakage
                    val window = 0.5 * (1.0 - cos(2.0 * PI * i / (frameSize - 1)))
                    frame[i] = (pcm16[offset + i].toDouble() / 32768.0) * window
                }
                activeFrames.add(frame)
            }
        }
        if (activeFrames.size < 3) return null

        val pitchEstimates = mutableListOf<Double>()
        var totalZcr = 0.0
        var totalCentroid = 0.0
        val melAccum = DoubleArray(MEL_CENTER_FREQS.size)

        for (frame in activeFrames) {
            // 1. Zero-Crossing Rate
            var crossings = 0
            for (i in 1 until frame.size) {
                if ((frame[i - 1] >= 0.0 && frame[i] < 0.0) || (frame[i - 1] < 0.0 && frame[i] >= 0.0)) {
                    crossings++
                }
            }
            totalZcr += crossings.toDouble() / frame.size

            // 2. Autocorrelation F0 (Human voice range 75Hz - 360Hz => lag 44..213 at 16kHz)
            val f0 = estimatePitchAutocorr(frame)
            if (f0 in 75.0..360.0) {
                pitchEstimates.add(f0)
            }

            // 3. Goertzel 13-band Mel Filterbank Energies + Spectral Centroid
            var weightedFreqSum = 0.0
            var magSum = 1e-9
            for (b in MEL_CENTER_FREQS.indices) {
                val freq = MEL_CENTER_FREQS[b]
                val energy = goertzelPower(frame, freq)
                val mag = sqrt(energy)
                melAccum[b] += ln(1.0 + energy * 1000.0)
                weightedFreqSum += freq * mag
                magSum += mag
            }
            totalCentroid += weightedFreqSum / magSum
        }

        val n = activeFrames.size.toDouble()
        val avgMel = melAccum.map { it / n }
        // L2-normalize Mel profile so volume changes don't affect speaker matching
        val melNorm = sqrt(avgMel.sumOf { it * it }).coerceAtLeast(1e-6)
        val normalizedMel = avgMel.map { it / melNorm }

        val medianPitch = if (pitchEstimates.isNotEmpty()) {
            val sorted = pitchEstimates.sorted()
            sorted[sorted.size / 2]
        } else {
            165.0
        }

        return VoiceFeatureProfile(
            fundamentalPitchHz = medianPitch,
            zeroCrossingRate = totalZcr / n,
            spectralCentroidHz = totalCentroid / n,
            melBands = normalizedMel
        )
    }

    fun buildOwnerVoiceprint(samples: List<VoiceFeatureProfile>): OwnerVoiceprint? {
        if (samples.isEmpty()) return null
        val count = samples.size
        val avgPitch = samples.map { it.fundamentalPitchHz }.average()
        val avgZcr = samples.map { it.zeroCrossingRate }.average()
        val avgCentroid = samples.map { it.spectralCentroidHz }.average()

        val bandCount = samples.first().melBands.size
        val avgMel = (0 until bandCount).map { idx ->
            samples.map { it.melBands.getOrElse(idx) { 0.0 } }.average()
        }
        val norm = sqrt(avgMel.sumOf { it * it }).coerceAtLeast(1e-6)
        val normMel = avgMel.map { it / norm }

        val maxDev = samples.maxOfOrNull { abs(it.fundamentalPitchHz - avgPitch) } ?: 25.0
        val pitchTol = (maxDev * 1.8 + 30.0).coerceIn(48.0, 95.0)

        return OwnerVoiceprint(
            sampleCount = count,
            averageProfile = VoiceFeatureProfile(
                fundamentalPitchHz = avgPitch,
                zeroCrossingRate = avgZcr,
                spectralCentroidHz = avgCentroid,
                melBands = normMel
            ),
            pitchToleranceHz = pitchTol,
            createdAtMs = System.currentTimeMillis()
        )
    }

    fun verifySpeaker(
        pcm16: ShortArray,
        ownerVoiceprint: OwnerVoiceprint,
        sensitivityThreshold: Float = 0.72f
    ): VoiceMatchResult {
        val candidate = extractProfile(pcm16)
            ?: return VoiceMatchResult(
                isOwner = false,
                similarityScore = 0f,
                detectedPitchHz = 0,
                detail = "Awaaz bahut chhoti ya saaf nahi thi."
            )

        val ref = ownerVoiceprint.averageProfile
        // Cosine similarity across 13-band Mel spectral fingerprint (weight 60%)
        val melCosine = cosineSimilarity(candidate.melBands, ref.melBands).coerceIn(0.0, 1.0)

        // Fundamental pitch proximity score (weight 25%)
        val pitchDiff = abs(candidate.fundamentalPitchHz - ref.fundamentalPitchHz)
        val pitchScore = (1.0 - (pitchDiff / (ownerVoiceprint.pitchToleranceHz * 1.6))).coerceIn(0.0, 1.0)

        // Spectral centroid proximity score (weight 15%)
        val centroidDiff = abs(candidate.spectralCentroidHz - ref.spectralCentroidHz)
        val centroidScore = (1.0 - (centroidDiff / 1400.0)).coerceIn(0.0, 1.0)

        val combined = (melCosine * 0.60 + pitchScore * 0.25 + centroidScore * 0.15).toFloat().coerceIn(0f, 1f)
        val isMatch = combined >= sensitivityThreshold.coerceIn(0.55f, 0.90f)
        val pct = (combined * 100).toInt()
        val detail = if (isMatch) {
            "Owner Voice Verified ($pct% match · ${candidate.fundamentalPitchHz.toInt()} Hz)"
        } else {
            "Voice Lock Blocked ($pct% < ${(sensitivityThreshold * 100).toInt()}% · ${candidate.fundamentalPitchHz.toInt()} Hz)"
        }
        return VoiceMatchResult(
            isOwner = isMatch,
            similarityScore = combined,
            detectedPitchHz = candidate.fundamentalPitchHz.toInt(),
            detail = detail
        )
    }

    private fun estimatePitchAutocorr(frame: DoubleArray): Double {
        val minLag = SAMPLE_RATE / 360 // ~44 samples
        val maxLag = (SAMPLE_RATE / 75).coerceAtMost(frame.size - 1) // ~213 samples
        var zeroLagEnergy = 0.0
        for (x in frame) zeroLagEnergy += x * x
        if (zeroLagEnergy < 1e-6) return 0.0

        var bestLag = -1
        var bestCorr = 0.0
        for (lag in minLag..maxLag) {
            var sum = 0.0
            val limit = frame.size - lag
            for (i in 0 until limit) {
                sum += frame[i] * frame[i + lag]
            }
            val normCorr = sum / zeroLagEnergy
            if (normCorr > bestCorr) {
                bestCorr = normCorr
                bestLag = lag
            }
        }
        return if (bestLag > 0 && bestCorr > 0.25) SAMPLE_RATE.toDouble() / bestLag else 0.0
    }

    private fun goertzelPower(frame: DoubleArray, targetFreqHz: Double): Double {
        val n = frame.size
        val k = (0.5 + (n * targetFreqHz) / SAMPLE_RATE).toInt()
        val omega = (2.0 * PI * k) / n
        val coeff = 2.0 * cos(omega)
        var q0: Double
        var q1 = 0.0
        var q2 = 0.0
        for (sample in frame) {
            q0 = coeff * q1 - q2 + sample
            q2 = q1
            q1 = q0
        }
        return (q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(0.0)
    }

    private fun cosineSimilarity(a: List<Double>, b: List<Double>): Double {
        val len = minOf(a.size, b.size)
        if (len == 0) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0 until len) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-9) dot / denom else 0.0
    }
}
