// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.cart.CoreCartTransport
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.SlotTelem
import com.quixotic7.remotefm1.ui.faceplate.WORKSTATION_MACROS
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.WorkstationTelemPoller
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.toggleMacroAction
import com.quixotic7.remotefm1.ui.faceplate.triggerCompareLongPress
import com.quixotic7.remotefm1.ui.faceplate.triggerCompareTap
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkstationTelemetryTest {

    @After
    fun cleanupCartFlag() {
        CoreCartTransport.running = false
    }

    private fun buildOp113Reply(
        trk: Int,
        engId: Int,
        arpLatch: Boolean,
        cmpState: Int,
        slots: List<SlotTelem>,
    ): ByteArray {
        val out = ByteArray(WorkstationSysEx.TELEM_REPLY_BYTES)
        out[0] = 0xF0.toByte()
        out[1] = 0x7D
        out[2] = 0x46
        out[3] = 0x4C
        out[4] = 0x63
        out[5] = 0x71
        out[6] = (trk and 0x7F).toByte()
        out[7] = (engId and 0x7F).toByte()
        out[8] = if (arpLatch) 1 else 0
        out[9] = (cmpState and 0x7F).toByte()
        for (k in 0 until 8) {
            val base = 10 + k * 7
            val s = slots.getOrElse(k) { SlotTelem("", 0) }
            out[base] = (s.normVal.coerceIn(0, 127)).toByte()
            val padded = s.label.take(6).padEnd(6, ' ')
            for (j in 0 until 6) {
                out[base + 1 + j] = (padded[j].code and 0x7F).toByte()
            }
        }
        out[66] = 0xF7.toByte()
        return out
    }

    private fun buildOp114Reply(trk: Int, hasA: Boolean, showingA: Boolean, rc: Int): ByteArray =
        byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x72,
            (trk and 0x7F).toByte(),
            if (hasA) 1 else 0,
            if (showingA) 1 else 0,
            (rc and 0x7F).toByte(),
            0xF7.toByte(),
        )

    @Test
    fun op113AndOp114FrameEncodingMatchesContract() {
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x71, 0x00, 0xF7.toByte()),
            WorkstationSysEx.requestTelem(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x71, 0x00, 0xF7.toByte()),
            WorkstationSysEx.requestTelem(arm = true),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x71, 0x01, 0xF7.toByte()),
            WorkstationSysEx.requestTelem(arm = false),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x71, 0x02, 0xF7.toByte()),
            WorkstationSysEx.disarmTelem(),
        )

        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x72, 0x00, 0xF7.toByte()),
            WorkstationSysEx.compareQuery(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x72, 0x01, 0xF7.toByte()),
            WorkstationSysEx.compareSnapshot(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x72, 0x02, 0xF7.toByte()),
            WorkstationSysEx.compareToggle(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x72, 0x03, 0xF7.toByte()),
            WorkstationSysEx.compareDiscard(),
        )
    }

    @Test
    fun op113TelemetryDecoderParses8SlotsAndStateCleanly() {
        val slots = listOf(
            SlotTelem("CUT", 92),
            SlotTelem("RES", 41),
            SlotTelem("ATK", 5),
            SlotTelem("REL", 110),
            SlotTelem("1 LVL", 127),
            SlotTelem("2 LVL", 0),
            SlotTelem("DRIVE+", 64),
            SlotTelem("", 0),
        )
        val frame = buildOp113Reply(
            trk = 2,
            engId = 56,
            arpLatch = true,
            cmpState = 0b11, // hasA=1, showingA=1
            slots = slots,
        )
        assertEquals(67, frame.size)

        val decoded = parseWorkstationSysExReply(frame) as WorkstationSysExReply.Telemetry
        assertEquals(2, decoded.trk)
        assertEquals(56, decoded.engineId)
        assertTrue(decoded.arpLatch)
        assertTrue(decoded.compareHasA)
        assertTrue(decoded.compareShowingA)
        assertEquals(8, decoded.slots.size)
        assertEquals(SlotTelem("CUT", 92), decoded.slots[0])
        assertEquals(SlotTelem("RES", 41), decoded.slots[1])
        assertEquals(SlotTelem("ATK", 5), decoded.slots[2])
        assertEquals(SlotTelem("REL", 110), decoded.slots[3])
        assertEquals(SlotTelem("1 LVL", 127), decoded.slots[4])
        assertEquals(SlotTelem("2 LVL", 0), decoded.slots[5])
        assertEquals(SlotTelem("DRIVE+", 64), decoded.slots[6])
        assertEquals("", decoded.slots[7].label)
        assertFalse(decoded.slots[7].isPopulated)
        assertTrue(decoded.slots[0].isPopulated)
        assertTrue(decoded.slots[5].isPopulated)

        // Malformed / truncated frames safely return null
        assertNull(parseWorkstationSysExReply(frame.copyOf(66)))
        assertNull(parseWorkstationSysExReply(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x71, 0xF7.toByte())))
        val bad7Bit = frame.copyOf().also { it[10] = 0x80.toByte() }
        assertNull(parseWorkstationSysExReply(bad7Bit))
        val badHdr = frame.copyOf().also { it[2] = 0x00 }
        assertNull(parseWorkstationSysExReply(badHdr))
    }

    @Test
    fun op114AndOp112DecodersParseRepliesAndRejectInvalid() {
        val cmpOk = parseWorkstationSysExReply(buildOp114Reply(trk = 1, hasA = true, showingA = false, rc = 0))
            as WorkstationSysExReply.Compare
        assertEquals(1, cmpOk.trk)
        assertTrue(cmpOk.hasA)
        assertFalse(cmpOk.showingA)
        assertTrue(cmpOk.ok)

        val cmpErr = parseWorkstationSysExReply(buildOp114Reply(trk = 3, hasA = false, showingA = false, rc = 1))
            as WorkstationSysExReply.Compare
        assertEquals(3, cmpErr.trk)
        assertFalse(cmpErr.hasA)
        assertFalse(cmpErr.showingA)
        assertFalse(cmpErr.ok)

        assertNull(parseWorkstationSysExReply(buildOp114Reply(0, false, false, 0).copyOf(10)))

        // op 112 16-byte reply: bpm=138 (10 | (1 << 7))
        val op112 = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x70,
            0x03, 0x01, 56, 0x00, 0x01, 10, 1, 1, 4,
            0xF7.toByte(),
        )
        val ctrl = parseWorkstationSysExReply(op112) as WorkstationSysExReply.Control
        assertEquals(3, ctrl.subop)
        assertEquals(1, ctrl.trk)
        assertEquals(56, ctrl.engineId)
        assertTrue(ctrl.ok)
        assertTrue(ctrl.arpLatch)
        assertEquals(138, ctrl.bpm)
        assertTrue(ctrl.undoAvail)
        assertEquals(4, ctrl.mutateCount)
    }

    @Test
    fun pollerRequestsOnBootThrottlesPageKnobAndRespectsManagerAndCartGuards() {
        val ui = FaceplateUi()
        val poller = WorkstationTelemPoller(throttleMs = 120L).apply { telemUi = ui }
        val sent = mutableListOf<ByteArray>()
        val inbox = ArrayDeque<ByteArray>()
        val enabledLog = mutableListOf<Boolean>()
        var canPollHost = true

        // 1. Before boot: disabled, nothing sent
        poller.poll(
            booted = false, namesGen = 1, nowMs = 100L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { emptyList() },
        )
        assertTrue(sent.isEmpty())
        assertTrue(enabledLog.isEmpty())

        // 2. Core boots -> enables MIDI out + sends F0 7D 46 4C 63 71 00 F7 immediately
        poller.poll(
            booted = true, namesGen = 1, nowMs = 100L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { inbox.toList().also { inbox.clear() } },
        )
        assertEquals(listOf(true), enabledLog)
        assertEquals(1, sent.size)
        assertArrayEquals(WorkstationSysEx.requestTelem(arm = true), sent[0])

        // 3. Incoming op 113 populates FaceplateUi cleanly
        inbox.addLast(
            buildOp113Reply(
                trk = 3, engId = 46, arpLatch = true, cmpState = 0b01,
                slots = List(8) { i -> SlotTelem("P${i + 1}", i * 16) },
            )
        )
        val got = poller.poll(
            booted = true, namesGen = 1, nowMs = 116L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { inbox.toList().also { inbox.clear() } },
        )
        assertTrue(got)
        assertTrue(ui.telemArmed)
        assertEquals(3, ui.activePart)
        assertEquals(3, ui.selectedPart)
        assertEquals(46, ui.liveEngineId)
        assertEquals(46, ui.selectedEngineId)
        assertTrue(ui.arpLatchActive)
        assertTrue(ui.compareHasA)
        assertFalse(ui.compareShowingA)
        assertEquals("P1", ui.slotTelem[0].label)
        assertEquals(112, ui.slotTelem[7].normVal)

        // 4. Rapid knob turn / page tap within 120ms is throttled, then fires once >= 120ms elapses
        poller.requestRefresh()
        poller.poll(
            booted = true, namesGen = 1, nowMs = 150L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { emptyList() },
        )
        assertEquals(1, sent.size) // throttled (< 100 + 120 = 220)

        poller.poll(
            booted = true, namesGen = 1, nowMs = 220L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { emptyList() },
        )
        assertEquals(2, sent.size)

        // 5. Web Manager guard (canPollHost = false) yields 100% priority and never calls takeSysEx
        canPollHost = false
        var takeCalled = false
        poller.requestRefresh(immediate = true)
        poller.poll(
            booted = true, namesGen = 1, nowMs = 300L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { takeCalled = true; emptyList() },
        )
        assertFalse(takeCalled)
        assertEquals(2, sent.size)
        assertFalse(enabledLog.last())

        // 6. CoreCartTransport.running = true also yields priority even if canPollHost is true
        canPollHost = true
        CoreCartTransport.running = true
        poller.poll(
            booted = true, namesGen = 1, nowMs = 350L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { takeCalled = true; emptyList() },
        )
        assertFalse(takeCalled)
        assertEquals(2, sent.size)

        // 7. ThemeEditor / modal pause guard (telemPaused = true)
        CoreCartTransport.running = false
        poller.telemPaused = true
        poller.poll(
            booted = true, namesGen = 1, nowMs = 400L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { takeCalled = true; emptyList() },
        )
        assertFalse(takeCalled)
        assertEquals(2, sent.size)

        // 8. Resuming restores telemetry and requests snapshot
        poller.telemPaused = false
        poller.poll(
            booted = true, namesGen = 1, nowMs = 450L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { emptyList() },
        )
        assertTrue(enabledLog.last())
        assertEquals(3, sent.size)

        // 9. Core unload clears stale slots
        poller.poll(
            booted = false, namesGen = 1, nowMs = 500L, canPollHost = canPollHost,
            setTelemEnabled = { enabledLog.add(it) },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { emptyList() },
        )
        assertEquals("", ui.slotTelem[0].label)
        assertFalse(ui.telemArmed)
        assertFalse(ui.compareHasA)
    }

    @Test
    fun compareAbStateTransitionsSnapshotAndToggleCleanly() {
        val ui = FaceplateUi()
        val sent = mutableListOf<ByteArray>()
        var refreshCount = 0

        // First tap when no snapshot exists -> snapshot A (mode 1)
        assertFalse(ui.compareHasA)
        val f1 = triggerCompareTap(ui, { sent.add(it); true }, { refreshCount++ })
        assertArrayEquals(WorkstationSysEx.compareSnapshot(), f1)
        assertTrue(ui.compareHasA)
        assertFalse(ui.compareShowingA)
        assertEquals(1, refreshCount)

        // Second tap -> toggle to A (mode 2)
        val f2 = triggerCompareTap(ui, { sent.add(it); true }, { refreshCount++ })
        assertArrayEquals(WorkstationSysEx.compareToggle(), f2)
        assertTrue(ui.compareHasA)
        assertTrue(ui.compareShowingA)

        // Third tap -> toggle back to B (mode 2)
        val f3 = triggerCompareTap(ui, { sent.add(it); true }, { refreshCount++ })
        assertArrayEquals(WorkstationSysEx.compareToggle(), f3)
        assertTrue(ui.compareHasA)
        assertFalse(ui.compareShowingA)

        // Firmware reply can also drive state transitions authoritatively
        ui.applyWorkstationReply(parseWorkstationSysExReply(buildOp114Reply(0, hasA = true, showingA = true, rc = 0))!!)
        assertTrue(ui.compareHasA)
        assertTrue(ui.compareShowingA)

        // Long-press always re-snapshots A (mode 1)
        val f4 = triggerCompareLongPress(ui, { sent.add(it); true }, { refreshCount++ })
        assertArrayEquals(WorkstationSysEx.compareSnapshot(), f4)
        assertTrue(ui.compareHasA)
        assertFalse(ui.compareShowingA)
        assertEquals(4, sent.size)
        assertEquals(4, refreshCount)
    }

    @Test
    fun macroButtonsM1ToM8ToggleLatching0And127OnCc56To63() {
        val ui = FaceplateUi()
        val midiOut = mutableListOf<ByteArray>()

        WORKSTATION_MACROS.forEachIndexed { idx, spec ->
            assertFalse("M${idx + 1} initially unlatched", ui.macroLatched[idx])
            assertEquals(64, ui.macroValues[idx])

            val vOn = toggleMacroAction({ midiOut.add(it) }, ui, spec)
            assertEquals(127, vOn)
            assertEquals(127, ui.macroValues[idx])
            assertTrue(ui.macroLatched[idx])

            val vOff = toggleMacroAction({ midiOut.add(it) }, ui, spec)
            assertEquals(0, vOff)
            assertEquals(0, ui.macroValues[idx])
            assertFalse(ui.macroLatched[idx])
        }

        assertEquals(16, midiOut.size)
        for (idx in 0 until 8) {
            val onMsg = midiOut[idx * 2]
            val offMsg = midiOut[idx * 2 + 1]
            assertArrayEquals(byteArrayOf(0xB0.toByte(), (56 + idx).toByte(), 127), onMsg)
            assertArrayEquals(byteArrayOf(0xB0.toByte(), (56 + idx).toByte(), 0), offMsg)
        }

        // Manual knob move clears latch when < 127 so next M-tap goes back to 127
        ui.setMacroValue(2, 127)
        assertTrue(ui.macroLatched[2])
        ui.setMacroValue(2, 42)
        assertFalse(ui.macroLatched[2])
        assertEquals(127, toggleMacroAction({ midiOut.add(it) }, ui, WORKSTATION_MACROS[2]))
    }
}
