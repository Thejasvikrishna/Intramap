package com.intramap.research

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionEvaluatorTest {
    private val lines = listOf(
        """{"t":0,"type":"session_start","building":"b"}""",
        """{"t":500,"type":"estimate","floor":"f1","x":1.0,"y":1.0,"spread":0.5}""",
        """{"t":900,"type":"step","len":0.7,"heading":90.0}""",
        """{"t":1000,"type":"status","text":"Camera observation accepted: Lab"}""",
        """{"t":1100,"type":"status","text":"Rejected camera result: invalid"}""",
        """{"t":2000,"type":"ground_truth","floor":"f1","x":10.0,"y":10.0,"estFloor":"f1","estX":13.0,"estY":14.0}""",
        """{"t":3000,"type":"ground_truth","floor":"f1","x":0.0,"y":0.0,"estFloor":"f1","estX":0.0,"estY":1.0}""",
        """{"t":4000,"type":"ground_truth","floor":"f2","x":0.0,"y":0.0,"estFloor":"f1","estX":0.0,"estY":0.0}""",
        "not json"
    )

    @Test
    fun computesErrorsFromGroundTruthMarksOnly() {
        val s = SessionEvaluator.summarize(lines)
        assertEquals(3, s.groundTruthMarks)
        assertEquals(2, s.sameFloorMarks)
        assertEquals(2.0 / 3.0, s.floorAccuracy!!, 1e-9)
        assertEquals(3.0, s.medianErrorM!!, 1e-9)
        assertEquals(5.0, s.p95ErrorM!!, 1e-9)
        assertEquals(3.0, s.meanErrorM!!, 1e-9)
        assertEquals(0.5, s.within1!!, 1e-9)
    }

    @Test
    fun countsEventsAndIgnoresBadLines() {
        val s = SessionEvaluator.summarize(lines)
        assertEquals(1, s.estimates)
        assertEquals(1, s.steps)
        assertEquals(1, s.observationsAccepted)
        assertEquals(1, s.observationsRejected)
        assertEquals(4.0, s.durationS, 1e-9)
    }

    @Test
    fun reportsNoAccuracyWithoutGroundTruth() {
        val s = SessionEvaluator.summarize(lines.take(5))
        assertEquals(0, s.groundTruthMarks)
        assertNull(s.meanErrorM)
    }

    @Test
    fun summarisesStepTimeAndBattery() {
        val s = SessionEvaluator.summarize(listOf(
            """{"t":0,"type":"battery","percent":80}""",
            """{"t":100,"type":"step","len":0.7,"heading":0.0,"ms":1.0}""",
            """{"t":200,"type":"step","len":0.7,"heading":0.0,"ms":3.0}""",
            """{"t":300,"type":"battery","percent":79}"""
        ))
        assertEquals(2.0, s.meanStepMs!!, 1e-9)
        assertEquals(3.0, s.maxStepMs!!, 1e-9)
        assertEquals(80, s.batteryStart)
        assertEquals(79, s.batteryEnd)
    }
}
