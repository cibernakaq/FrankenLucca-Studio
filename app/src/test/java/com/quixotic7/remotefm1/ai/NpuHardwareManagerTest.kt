// SPDX-License-Identifier: GPL-3.0-only
package com.quixotic7.remotefm1.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NpuHardwareManagerTest {

    @Test
    fun qualcommSnapdragonEnablesHexagonNpuGates() {
        val caps = HexagonAiCompanion.detectCapabilities(
            socModelOverride = "SM8750",
            classExists = { it.contains("CompiledModel") || it.contains("QnnDelegate") },
        )
        assertEquals(NpuHardwareTier.NPU_HEXAGON, caps.npuTier)
        assertEquals(AiBackend.LITERT_QNN_HTP, caps.backend)
        assertTrue(caps.raveNpu64hEnabled)
        assertTrue(caps.nwdfNeuralMorphEnabled)
        assertTrue(caps.genoNpuSeedEnabled)
        assertEquals("HEXAGON NPU", caps.statusBadge)
    }

    @Test
    fun mediaTekDimensityEnablesMediaTekApuGates() {
        val caps = HexagonAiCompanion.detectCapabilities(
            socModelOverride = "MT6989",
            classExists = { it.contains("CompiledModel") },
        )
        assertEquals(NpuHardwareTier.NPU_MEDIATEK, caps.npuTier)
        assertEquals(AiBackend.LITERT_MEDIATEK_APU, caps.backend)
        assertTrue(caps.raveNpu64hEnabled)
        assertTrue(caps.nwdfNeuralMorphEnabled)
        assertTrue(caps.genoNpuSeedEnabled)
        assertEquals("MEDIATEK APU", caps.statusBadge)
    }

    @Test
    fun cpuOnlyDeviceStrictlyAutoDisablesAllNpuFeatures() {
        val caps = HexagonAiCompanion.detectCapabilities(
            socModelOverride = "EXYNOS990_GENERIC",
            classExists = { false },
        )
        assertEquals(NpuHardwareTier.CPU_NO_NPU, caps.npuTier)
        assertFalse(caps.raveNpu64hEnabled)
        assertFalse(caps.nwdfNeuralMorphEnabled)
        assertFalse(caps.genoNpuSeedEnabled)
        assertEquals("NPU REQUIRED — OFF", caps.statusBadge)
    }
}
