// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StressBenchmarkScreenTest {
    @Test
    fun parsesFullCoreBenchJsonReport() {
        val json = """
            {
              "tier": 1,
              "tierName": "Detailed",
              "sampleRate": 44100,
              "blockFrames": 256,
              "mcWorkers": 3,
              "totalWallMs": 942.25,
              "nanDetected": false,
              "maxSafePolyphony": 32,
              "verdict": "PASS",
              "summaryNotes": "PASS (32v max safe): peak 24.0% CPU on ATTRACTOR · 32v + INS1-3, p99 2090us / 5805us budget, 0 xruns (3 MC workers).",
              "stages": [
                {
                  "label": "SURGE · 8v + INS1-3",
                  "engine": "SURGE",
                  "voices": 8,
                  "avgBlockUs": 280.4,
                  "p95BlockUs": 330.1,
                  "p99BlockUs": 390.5,
                  "maxBlockUs": 450.0,
                  "budgetUs": 5804.99,
                  "cpuPct": 4.83,
                  "virtualXruns": 0,
                  "peak": 0.4123,
                  "rms": 0.1456
                },
                {
                  "label": "ATTRACTOR · 32v + INS1-3",
                  "engine": "ATTRACTOR",
                  "voices": 32,
                  "avgBlockUs": 1393.0,
                  "p95BlockUs": 1820.0,
                  "p99BlockUs": 2090.0,
                  "maxBlockUs": 2410.0,
                  "budgetUs": 5804.99,
                  "cpuPct": 24.0,
                  "virtualXruns": 0,
                  "peak": 0.6210,
                  "rms": 0.1980
                }
              ]
            }
        """.trimIndent()

        val report = parseCoreBenchReport(json)
        assertNull(report.error)
        assertFalse(report.unsupported)
        assertEquals(1, report.tier)
        assertEquals("Detailed", report.tierName)
        assertEquals(3, report.mcWorkers)
        assertEquals(32, report.maxSafePolyphony)
        assertEquals("PASS", report.verdict)
        assertEquals(2, report.stages.size)
        assertEquals(0, report.totalVirtualXruns)
        assertEquals(24.0, report.peakCpuPct, 0.01)
        assertEquals(2090.0, report.worstP99Us, 0.01)
        assertTrue(report.stages[1].p99DeadlinePct > 35.0)
    }

    @Test
    fun parsesUnsupportedCoreFallbackGracefully() {
        val raw = """{"unsupported":true,"error":"Core C stress benchmark symbol (rfm1_stress_bench_run) not available on active core."}"""
        val report = parseCoreBenchReport(raw)
        assertTrue(report.unsupported)
        assertEquals("UNAVAILABLE", report.verdict)
        assertEquals(0, report.stages.size)
        assertTrue(report.error?.contains("rfm1_stress_bench_run") == true)
    }

    @Test
    fun parsesMalformedJsonWithoutThrowing() {
        val report = parseCoreBenchReport("not json")
        assertEquals("ERROR", report.verdict)
        assertTrue(report.error != null)
        assertEquals(0, report.stages.size)
    }
}
