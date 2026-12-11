package com.intramap.research

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.ceil
import kotlin.math.hypot

data class SessionSummary(
    val durationS: Double,
    val estimates: Int,
    val steps: Int,
    val groundTruthMarks: Int,
    val sameFloorMarks: Int,
    val floorAccuracy: Double?,
    val meanErrorM: Double?,
    val medianErrorM: Double?,
    val p95ErrorM: Double?,
    val within1: Double?,
    val within2: Double?,
    val within3: Double?,
    val observationsAccepted: Int,
    val observationsRejected: Int,
    val reroutes: Int,
    val meanStepMs: Double? = null,
    val maxStepMs: Double? = null,
    val batteryStart: Int? = null,
    val batteryEnd: Int? = null
) {
    fun toText(): String = buildString {
        appendLine("Duration: %.0f s".format(durationS))
        appendLine("Position estimates logged: $estimates")
        appendLine("Steps logged: $steps")
        if (meanStepMs != null && maxStepMs != null) appendLine("Step processing: mean %.2f ms, max %.2f ms".format(meanStepMs, maxStepMs))
        if (batteryStart != null && batteryEnd != null) appendLine("Battery: $batteryStart% to $batteryEnd%")
        appendLine("Camera observations accepted: $observationsAccepted, rejected: $observationsRejected")
        appendLine("Route recalculations: $reroutes")
        appendLine()
        if (groundTruthMarks == 0) {
            append("No ground-truth marks yet. Stand at a mapped place and use Mark ground truth to measure accuracy.")
        } else {
            appendLine("Ground-truth marks: $groundTruthMarks")
            floorAccuracy?.let { appendLine("Correct floor: %.0f%%".format(it * 100)) }
            if (meanErrorM != null && medianErrorM != null && p95ErrorM != null &&
                within1 != null && within2 != null && within3 != null
            ) {
                appendLine("Position error, same-floor marks ($sameFloorMarks):")
                appendLine("  mean %.2f m, median %.2f m, 95th percentile %.2f m".format(meanErrorM, medianErrorM, p95ErrorM))
                appendLine("  within 1 m: %.0f%%, 2 m: %.0f%%, 3 m: %.0f%%".format(within1 * 100, within2 * 100, within3 * 100))
            }
        }
    }.trimEnd()
}

/** Computes accuracy from a session log. Ground truth comes only from the user's explicit marks. */
object SessionEvaluator {
    fun summarize(lines: List<String>): SessionSummary {
        val events = lines.mapNotNull { line ->
            runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull()
        }
        fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
        fun JsonObject.number(key: String): Double? = this[key]?.jsonPrimitive?.doubleOrNull

        var estimates = 0
        var steps = 0
        var accepted = 0
        var rejected = 0
        var reroutes = 0
        var lastT = 0.0
        var marks = 0
        var floorCorrect = 0
        val errors = mutableListOf<Double>()
        val stepMs = mutableListOf<Double>()
        val battery = mutableListOf<Int>()

        for (event in events) {
            event.number("t")?.let { if (it > lastT) lastT = it }
            when (event.text("type")) {
                "estimate" -> estimates++
                "step" -> {
                    steps++
                    event.number("ms")?.let { stepMs += it }
                }
                "battery" -> event.number("percent")?.let { battery += it.toInt() }
                "status" -> {
                    val status = event.text("text").orEmpty()
                    when {
                        status.startsWith("Camera observation accepted") -> accepted++
                        status.startsWith("Rejected") -> rejected++
                        status.contains("Route recalculated") || status.contains("Route updated") -> reroutes++
                    }
                }
                "ground_truth" -> {
                    val x = event.number("x"); val y = event.number("y")
                    val ex = event.number("estX"); val ey = event.number("estY")
                    if (x != null && y != null && ex != null && ey != null) {
                        marks++
                        if (event.text("floor") == event.text("estFloor")) {
                            floorCorrect++
                            errors += hypot(x - ex, y - ey)
                        }
                    }
                }
            }
        }

        val sorted = errors.sorted()
        fun share(limit: Double) = sorted.count { it <= limit }.toDouble() / sorted.size
        return SessionSummary(
            durationS = lastT / 1000.0,
            estimates = estimates,
            steps = steps,
            groundTruthMarks = marks,
            sameFloorMarks = sorted.size,
            floorAccuracy = if (marks > 0) floorCorrect.toDouble() / marks else null,
            meanErrorM = if (sorted.isNotEmpty()) sorted.average() else null,
            medianErrorM = if (sorted.isNotEmpty()) median(sorted) else null,
            p95ErrorM = if (sorted.isNotEmpty()) percentile(sorted, 0.95) else null,
            within1 = if (sorted.isNotEmpty()) share(1.0) else null,
            within2 = if (sorted.isNotEmpty()) share(2.0) else null,
            within3 = if (sorted.isNotEmpty()) share(3.0) else null,
            observationsAccepted = accepted,
            observationsRejected = rejected,
            reroutes = reroutes,
            meanStepMs = if (stepMs.isNotEmpty()) stepMs.average() else null,
            maxStepMs = stepMs.maxOrNull(),
            batteryStart = battery.firstOrNull(),
            batteryEnd = battery.lastOrNull()
        )
    }

    /** Median of an already sorted list; the mean of the two middle values for an even count. */
    internal fun median(sorted: List<Double>): Double {
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** Nearest-rank percentile of an already sorted list. */
    internal fun percentile(sorted: List<Double>, p: Double): Double {
        val rank = ceil(p * sorted.size).toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1]
    }
}
