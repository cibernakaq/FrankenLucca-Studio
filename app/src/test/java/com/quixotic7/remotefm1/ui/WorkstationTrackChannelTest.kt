// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.HostKeybedMode
import com.quixotic7.remotefm1.ui.faceplate.MidiNoteUtil
import com.quixotic7.remotefm1.ui.faceplate.SlotTelem
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.WorkstationTelemPoller
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkstationTrackChannelTest {

    @Test
    fun optimisticPartSelectUpdatesActiveAndSelectedPartAtomically() {
        val ui = FaceplateUi()
        assertEquals(0, ui.activePart)
        assertEquals(0, ui.selectedPart)
        assertEquals(8, ui.trackCount)
        assertEquals(0xF0, ui.partsOffMask)
        assertFalse(ui.isTrackDisabled(0))
        assertFalse(ui.isTrackDisabled(3))
        assertTrue(ui.isTrackDisabled(4))
        assertTrue(ui.isTrackDisabled(7))

        for (p in 0..7) {
            ui.optimisticPartSelect(p)
            assertEquals(p, ui.activePart)
            assertEquals(p, ui.selectedPart)
        }

        ui.optimisticPartSelect(-2)
        assertEquals(0, ui.activePart)
        assertEquals(0, ui.selectedPart)

        ui.optimisticPartSelect(9)
        assertEquals(7, ui.activePart)
        assertEquals(7, ui.selectedPart)

        // Legacy 4-track cores clamp selection cleanly to 0..3
        ui.trackCount = 4
        ui.optimisticPartSelect(6)
        assertEquals(3, ui.activePart)
        assertEquals(3, ui.selectedPart)
    }

    @Test
    fun dualKeybedMidiChannelAndPanelKeyRoutingMatchActiveTrack() {
        for (ch in 0..3) {
            val on = MidiNoteUtil.noteOnBytes(60, 108, channel = ch)
            val off = MidiNoteUtil.noteOffBytes(60, channel = ch)
            assertArrayEquals(byteArrayOf((0x90 or ch).toByte(), 60, 108), on)
            assertArrayEquals(byteArrayOf((0x80 or ch).toByte(), 60, 0), off)
        }

        // Unshifted COMPACT_TEST uses feed.key for hwIdx 0..26; DUAL_ROW_8OCT or shifted COMPACT_TEST always uses channel MIDI
        assertTrue(MidiNoteUtil.shouldUsePanelKey(HostKeybedMode.COMPACT_TEST, 0, 12))
        assertFalse(MidiNoteUtil.shouldUsePanelKey(HostKeybedMode.COMPACT_TEST, 1, 12))
        assertFalse(MidiNoteUtil.shouldUsePanelKey(HostKeybedMode.COMPACT_TEST, 0, -1))
        assertFalse(MidiNoteUtil.shouldUsePanelKey(HostKeybedMode.DUAL_ROW_8OCT, 0, 12))
    }

    @Test
    fun telemPollerRetriesBootArmUntilFirstTelemetryAndHandlesResetAndFxAck() {
        val poller = WorkstationTelemPoller(throttleMs = 120L)
        val ui = FaceplateUi()
        poller.telemUi = ui

        val sent = ArrayList<ByteArray>()
        var inbound: List<ByteArray> = emptyList()
        var telemEnabled = false

        // Booted with namesGen=1 -> sends initial arm (op 113 mode 0)
        poller.poll(
            booted = true,
            namesGen = 1,
            nowMs = 100L,
            canPollHost = true,
            setTelemEnabled = { telemEnabled = it },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { inbound },
        )
        assertTrue(telemEnabled)
        assertEquals(1, sent.size)
        assertArrayEquals(WorkstationSysEx.requestTelem(arm = true), sent[0])

        // If splash/boot dropped the first reply, poller retries arming cleanly after armRetryMs (360ms)
        poller.poll(
            booted = true,
            namesGen = 1,
            nowMs = 500L,
            canPollHost = true,
            setTelemEnabled = { telemEnabled = it },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { inbound },
        )
        assertEquals(2, sent.size)

        // Deliver a valid op 113 Telemetry frame
        val telemReply = ByteArray(WorkstationSysEx.TELEM_REPLY_BYTES).apply {
            this[0] = 0xF0.toByte()
            this[1] = 0x7D
            this[2] = 0x46
            this[3] = 0x4C
            this[4] = 0x63
            this[5] = WorkstationSysEx.CMD_TELEM
            this[6] = 2 // T3
            this[7] = 57 // SEEDS
            this[8] = 1
            this[9] = 0
            for (k in 0 until 8) {
                val base = 10 + k * 7
                this[base] = (20 + k * 10).toByte()
                val lbl = "P${k + 1}    "
                for (j in 0 until 6) this[base + 1 + j] = lbl[j].code.toByte()
            }
            this[66] = 0xF7.toByte()
        }
        inbound = listOf(telemReply)
        val got = poller.poll(
            booted = true,
            namesGen = 1,
            nowMs = 560L,
            canPollHost = true,
            setTelemEnabled = { telemEnabled = it },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { val out = inbound; inbound = emptyList(); out },
        )
        assertTrue(got)
        assertEquals(2, ui.activePart)
        assertEquals(57, ui.liveEngineId)
        assertTrue(ui.telemArmed)

        // No further spurious arm retries once first telemetry arrived
        val sentBeforeIdle = sent.size
        poller.poll(
            booted = true,
            namesGen = 1,
            nowMs = 2000L,
            canPollHost = true,
            setTelemEnabled = { telemEnabled = it },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { emptyList() },
        )
        assertEquals(sentBeforeIdle, sent.size)

        // ResetAck (op 116) triggers a dirty refresh request; FxPadAck (op 117) decodes cleanly
        val repliesObserved = ArrayList<WorkstationSysExReply>()
        poller.onReply = { repliesObserved.add(it) }
        val resetAck = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_RESET, 0, 2, 0, 0xF7.toByte()
        )
        val fxAck = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_FX_PAD, 0, 3, 7, 0, 0xF7.toByte()
        )
        inbound = listOf(resetAck, fxAck)
        poller.poll(
            booted = true,
            namesGen = 1,
            nowMs = 2200L,
            canPollHost = true,
            setTelemEnabled = { telemEnabled = it },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { val out = inbound; inbound = emptyList(); out },
        )
        assertTrue(repliesObserved.any { it is WorkstationSysExReply.ResetAck && it.ok })
        assertTrue(repliesObserved.any { it is WorkstationSysExReply.FxPadAck && it.pad == 3 && it.fxId == 7 })

        // ResetAck marked telemetry dirty -> next poll flushes requestTelem()
        poller.poll(
            booted = true,
            namesGen = 1,
            nowMs = 2400L,
            canPollHost = true,
            setTelemEnabled = { telemEnabled = it },
            sendSysEx = { sent.add(it); true },
            takeSysEx = { emptyList() },
        )
        assertTrue(sent.size > sentBeforeIdle)
    }

    @Test
    fun resetSysExEngineCountAndPageCleanupMatchWave2Spec() {
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_RESET, 0, 0xF7.toByte()),
            WorkstationSysEx.resetPage(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_RESET, 1, 0xF7.toByte()),
            WorkstationSysEx.resetGroup(),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, WorkstationSysEx.CMD_RESET, 2, 7, 0xF7.toByte()),
            WorkstationSysEx.resetTrack(7),
        )
        assertEquals(67, FRANKENLUCCA_ENGINES.size)
        assertEquals(1, FaceplateUi.Page.entries.size)
        assertEquals(FaceplateUi.Page.FULL, FaceplateUi.Page.of("screen"))
        assertEquals(FaceplateUi.Page.FULL, FaceplateUi.Page.of("ctrl"))
        assertEquals(FaceplateUi.Page.FULL, FaceplateUi.Page.of("controls"))
    }

    @Test
    fun selectPartAndAutoEnableEnablesDisabledT5ToT8AndSelectsTrack() {
        val sentSysEx = mutableListOf<ByteArray>()
        var telemRequests = 0
        val sender: (ByteArray) -> Boolean = { sentSysEx.add(it.copyOf()); true }
        val reqTelem: () -> Unit = { telemRequests++ }
        val ui = FaceplateUi()
        assertTrue(ui.isTrackDisabled(4)) // T5 initially disabled (0xF0)

        ui.selectPartAndAutoEnable(4, sender, reqTelem)

        assertEquals(4, ui.activePart)
        assertEquals(4, ui.selectedPart)
        assertFalse("T5 should auto-enable on tap", ui.isTrackDisabled(4))
        assertEquals(1, telemRequests)
        assertTrue(
            "Should emit setTrackEnabled(4, ON)",
            sentSysEx.any { it.contentEquals(WorkstationSysEx.setTrackEnabled(4, WorkstationSysEx.TRACK_MODE_ON)) },
        )
        assertTrue(
            "Should emit partSelect(4)",
            sentSysEx.any { it.contentEquals(WorkstationSysEx.partSelect(4)) },
        )

        // Tapping an already-enabled track only emits partSelect (no redundant setTrackEnabled)
        sentSysEx.clear()
        ui.selectPartAndAutoEnable(1, sender, reqTelem)
        assertEquals(1, ui.activePart)
        assertEquals(2, telemRequests)
        assertFalse(
            sentSysEx.any { it.contentEquals(WorkstationSysEx.setTrackEnabled(1, WorkstationSysEx.TRACK_MODE_ON)) },
        )
        assertTrue(sentSysEx.any { it.contentEquals(WorkstationSysEx.partSelect(1)) })
    }
}
