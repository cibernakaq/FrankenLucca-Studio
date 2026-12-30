// SPDX-License-Identifier: MPL-2.0 OR GPL-3.0-only
// FL-Provenance: ORIGINAL_SOLO_AUTHORED
package com.quixotic7.remotefm1.ui.faceplate.protocol

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProtocolBoundaryTest {

    @Test
    fun typedBuildersEmitExpectedFrames() {
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 94, 53, 64, 0xF7.toByte()),
            WorkstationSysEx.morphPosOp94(64),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 92, 20, 0xF7.toByte()),
            WorkstationSysEx.midiLibQuerySummary(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 98, 1, 2, 5, 80, 90, 7, 0xF7.toByte()),
            WorkstationSysEx.guitarArticSet(2, 5, 80, 90, 0x17),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 79, 1, 3, 12, 0xF7.toByte()),
            WorkstationSysEx.microtonalSelectScale(3, 12),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 99, 37, 7, 1, 2, 0xF7.toByte()),
            WorkstationSysEx.sliceLazyChop(1, 2),
        )
    }

    @Test
    fun deckUiContainsZeroRawSysexFraming() {
        val deckDir = listOf(
            File("src/main/java/com/quixotic7/remotefm1/ui/faceplate/deck"),
            File("app/src/main/java/com/quixotic7/remotefm1/ui/faceplate/deck"),
        ).firstOrNull { it.isDirectory }
        assertTrue("Expected deck UI directory to exist", deckDir != null)

        val violations = mutableListOf<String>()
        deckDir!!.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                if (line.contains("0xF0.toByte()") || line.contains("0x7D, 0x46")) {
                    violations += "${file.name}:${idx + 1}: ${line.trim()}"
                }
            }
        }
        assertEquals("Raw SysEx framing found in deck UI: $violations", 0, violations.size)
    }
}
