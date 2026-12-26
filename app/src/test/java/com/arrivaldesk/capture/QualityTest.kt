package com.arrivaldesk.capture

import org.junit.Assert.*
import org.junit.Test

class QualityTest {

    @Test
    fun sharpnessAndExposure() {
        val w = 64
        val h = 64

        val sharp = IntArray(w * h) {
            if ((it % w / 4) % 2 == 0) 30 else 220
        }

        val blurred = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w

            (-3..3).map { dx ->
                sharp[y * w + (x + dx).coerceIn(0, w - 1)]
            }.average().toInt()
        }

        val detailed = FrameQuality.measure(sharp, w, h)
        val soft = FrameQuality.measure(blurred, w, h)
        val flat = FrameQuality.measure(
            IntArray(w * h) { 120 }, w, h
        )

        assertTrue(detailed.sharpness > soft.sharpness)
        assertTrue(soft.sharpness > flat.sharpness)

        assertEquals(0.0, flat.sharpness, 0.0)
        assertEquals(120.0, flat.brightness, 0.0)

        assertEquals(190, detailed.contrast)
        assertEquals(0, flat.contrast)

        println(
            "Quality fixture: sharp=${detailed.sharpness}, " +
            "blurred=${soft.sharpness}, flat=${flat.sharpness}"
        )
    }

    @Test
    fun boundedQualityExport() {
        val m = QualityMetrics()

        repeat(2010) {
            m.record(
                "TD3",
                960,
                540,
                FrameQuality(54.0, 120.0, 60),
                "Locked",
                1f,
                0
            )
        }

        val csv = m.csv()
        val lines = csv.trimEnd().lines()

        assertEquals(
            "CSV header and retained rows",
            2001,
            lines.size
        )

        assertTrue(
            "Unexpected CSV row: ${lines.last()}",
            csv.contains(
                "0.5.0,TD3,960,540,54.00,120.00,60,Locked,1.00,0"
            )
        )
    }

    @Test
    fun mrzRejectionDistinguishesMissingAndInvalid() {
        val sample =
            "P<UTOEXAMPLE<<ALEX".padEnd(44, '<') + "\n" +
            "X000000012UTO9001158<3512311<<<<<<<<<<<<<<04"

        assertEquals(
            "found",
            MrzDiagnostics.text(sample, "Auto").reason
        )

        assertEquals(
            "no_text",
            MrzDiagnostics.text("", "Auto").reason
        )

        assertEquals(
            "line_length_mismatch",
            MrzDiagnostics.text(sample.dropLast(1), "TD3").reason
        )

        assertEquals(
            "validation_failed",
            MrzDiagnostics.text(
                sample.replace("X000000012", "X000000013"),
                "TD3"
            ).reason
        )

        assertEquals(
            "found",
            MrzDiagnostics.grid(sample, "TD3", 0.1).reason
        )

        assertEquals(
            "grid_penalty",
            MrzDiagnostics.grid(sample, "TD3", 0.29).reason
        )

        assertEquals(
            "format_mismatch",
            MrzDiagnostics.grid(sample, "TD1", 0.1).reason
        )

        assertNull(
            MrzDiagnostics.grid("NOISE\n" + sample, "TD3", 0.1).result
        )
    }
}
