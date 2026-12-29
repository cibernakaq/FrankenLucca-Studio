// SPDX-License-Identifier: GPL-3.0-only
package com.quixotic7.remotefm1

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BleMidiManagerTest {

    @Before
    fun setUp() {
        BleMidiManager.resetForTest()
    }

    @After
    fun tearDown() {
        BleMidiManager.resetForTest()
    }

    @Test
    fun sendMidiOutUsesActiveSenderAndReturnsFalseWhenAbsent() {
        assertFalse(BleMidiManager.sendMidiOut("AA:BB:CC:DD:EE:01", byteArrayOf(0x90.toByte(), 60, 100)))

        val sent = mutableListOf<Pair<String, ByteArray>>()
        BleMidiManager.outSenderOverride = { addr, bytes ->
            sent += addr to bytes
            true
        }
        val msg = byteArrayOf(0x90.toByte(), 64, 110)
        assertTrue(BleMidiManager.sendMidiOut("AA:BB:CC:DD:EE:01", msg))
        assertEquals(1, sent.size)
        assertEquals("AA:BB:CC:DD:EE:01", sent[0].first)
        assertTrue(sent[0].second.contentEquals(msg))
    }

    @Test
    fun flushAllNotesOffBroadcastsCc120And123AcrossAll16Channels() {
        val packets = mutableListOf<ByteArray>()
        BleMidiManager.outSenderOverride = { _, bytes ->
            packets += bytes
            true
        }
        BleMidiManager.flushAllNotesOff("11:22:33:44:55:66")
        assertEquals(32, packets.size)
        for (ch in 0..15) {
            val status = (0xB0 or ch).toByte()
            assertTrue(packets[ch * 2].contentEquals(byteArrayOf(status, 120, 0)))
            assertTrue(packets[ch * 2 + 1].contentEquals(byteArrayOf(status, 123, 0)))
        }
    }

    @Test
    fun disconnectFlushesNotesCallsCloseBluetoothAndClearsConnectedStatus() {
        val addr = "DE:AD:BE:EF:00:01"
        val packets = mutableListOf<ByteArray>()
        val closed = mutableListOf<String>()
        BleMidiManager.outSenderOverride = { _, bytes ->
            packets += bytes
            true
        }
        BleMidiManager.closeBluetoothOverride = { closed += it }
        BleMidiManager.seedDeviceForTest(
            BleMidiDeviceStatus(
                address = addr,
                name = "Test BLE Keys",
                connected = true,
                bonded = true,
                hasMidiIn = true,
                hasMidiOut = true,
            ),
        )
        assertEquals(1, BleMidiManager.connectedCount())

        BleMidiManager.disconnect(addr)

        assertEquals(32, packets.size)
        assertEquals(listOf(addr), closed)
        assertEquals(0, BleMidiManager.connectedCount())
        val updated = BleMidiManager.statuses.value.first { it.address == addr }
        assertFalse(updated.connected)
        assertFalse(updated.hasMidiOut)
    }
}
