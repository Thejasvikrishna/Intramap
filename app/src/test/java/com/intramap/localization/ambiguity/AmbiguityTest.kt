package com.intramap.localization.ambiguity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbiguityTest {
    private fun blob(cx: Double, cy: Double, side: Int = 10, step: Double = 0.2) =
        (0 until side).flatMap { i -> (0 until side).map { j -> CloudPoint(cx + i * step, cy + j * step) } }

    @Test
    fun singleBlobIsNotAmbiguous() {
        val report = AmbiguityDetector.analyze(blob(0.0, 0.0))
        assertEquals(1, report.hypotheses.size)
        assertFalse(report.ambiguous)
    }

    @Test
    fun twoSeparatedBlobsAreAmbiguous() {
        val report = AmbiguityDetector.analyze(blob(0.0, 0.0) + blob(20.0, 0.0))
        assertEquals(2, report.hypotheses.size)
        assertEquals(0.5, report.hypotheses[0].mass, 1e-9)
        assertTrue(report.separationM > 15.0)
        assertTrue(report.ambiguous)
    }

    @Test
    fun tinyOutlierGroupIsIgnored() {
        val outlier = blob(30.0, 0.0, side = 2)
        val report = AmbiguityDetector.analyze(blob(0.0, 0.0, side = 14) + outlier)
        assertEquals(1, report.hypotheses.size)
        assertFalse(report.ambiguous)
    }

    @Test
    fun nearbyBlobsBelowSeparationAreNotAmbiguous() {
        val report = AmbiguityDetector.analyze(blob(0.0, 0.0, side = 5, step = 0.3) + blob(3.0, 0.0, side = 5, step = 0.3))
        assertEquals(2, report.hypotheses.size)
        assertFalse(report.ambiguous)
    }

    @Test
    fun emptyAndNonFinitePointsGiveNoAmbiguity() {
        assertFalse(AmbiguityDetector.analyze(emptyList()).ambiguous)
        assertFalse(AmbiguityDetector.analyze(listOf(CloudPoint(Double.NaN, 0.0))).ambiguous)
    }

    private val two = listOf(
        Hypothesis(0.0, 0.0, 0.5, 0.5, 100),
        Hypothesis(20.0, 0.0, 0.5, 0.5, 100)
    )

    @Test
    fun plannerPicksLandmarkThatSeparatesHypotheses() {
        val near = LandmarkCandidate("a", "Lab", 0.0, 0.0)
        val between = LandmarkCandidate("b", "Hall", 10.0, 0.0)
        val plan = ObservationPlanner.plan(two, listOf(between, near), 0.0, 0.0)!!
        assertEquals("a", plan.landmark.id)
        assertTrue(plan.informationGainBits > 0.9)
    }

    @Test
    fun plannerReturnsNullWhenNoLandmarkHelps() {
        val between = LandmarkCandidate("b", "Hall", 10.0, 0.0)
        assertNull(ObservationPlanner.plan(two, listOf(between), 0.0, 0.0))
    }

    @Test
    fun plannerNeedsTwoHypothesesAndCandidates() {
        val c = LandmarkCandidate("a", "Lab", 0.0, 0.0)
        assertNull(ObservationPlanner.plan(two.take(1), listOf(c), 0.0, 0.0))
        assertNull(ObservationPlanner.plan(two, emptyList(), 0.0, 0.0))
    }

    @Test
    fun plannerPrefersCloserOfTwoEquallyInformativeLandmarks() {
        val atFirst = LandmarkCandidate("a", "Lab", 0.0, 0.0)
        val atSecond = LandmarkCandidate("b", "Shop", 20.0, 0.0)
        val plan = ObservationPlanner.plan(two, listOf(atSecond, atFirst), 1.0, 0.0)!!
        assertEquals("a", plan.landmark.id)
    }

    @Test
    fun entropyOfFairCoinIsOneBit() {
        assertEquals(1.0, ObservationPlanner.entropy(listOf(0.5, 0.5)), 1e-9)
    }
}
