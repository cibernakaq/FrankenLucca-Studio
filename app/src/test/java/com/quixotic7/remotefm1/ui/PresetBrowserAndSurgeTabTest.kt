// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.ui

import com.quixotic7.remotefm1.preset.PresetCatalog
import com.quixotic7.remotefm1.preset.PresetSysExReply
import com.quixotic7.remotefm1.ui.faceplate.FaceplateUi
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationTelemPoller
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetBrowserAndSurgeTabTest {

    private fun buildOp84SummaryFrame(
        track: Int,
        sx2Active: Boolean,
        sceneMode: Int,
        splitKey: Int,
        sceneMix: Int,
        oscA: List<Int>,
        flt1Type: Int,
        flt1Cut: Int,
        flt1Res: Int,
        oscB: List<Int>,
        wtSlotA0: Int,
        wtSlotB0: Int,
    ): ByteArray = byteArrayOf(
        WorkstationSysEx.SYSEX_START,
        WorkstationSysEx.ID_NON_COMMERCIAL,
        WorkstationSysEx.HDR_F,
        WorkstationSysEx.HDR_L,
        WorkstationSysEx.CMD_C,
        PresetCatalog.OP_ED_CRV_SURGE2_INSPECT.toByte(),
        0x00,
        (track and 0x03).toByte(),
        if (sx2Active) 1 else 0,
        (sceneMode and 0x03).toByte(),
        (splitKey and 0x7F).toByte(),
        (sceneMix and 0x7F).toByte(),
        (oscA.getOrElse(0) { 0 } and 0x7F).toByte(),
        (oscA.getOrElse(1) { 0 } and 0x7F).toByte(),
        (oscA.getOrElse(2) { 0 } and 0x7F).toByte(),
        (flt1Type and 0x7F).toByte(),
        (flt1Cut and 0x7F).toByte(),
        (flt1Res and 0x7F).toByte(),
        (oscB.getOrElse(0) { 0 } and 0x7F).toByte(),
        (oscB.getOrElse(1) { 0 } and 0x7F).toByte(),
        (oscB.getOrElse(2) { 0 } and 0x7F).toByte(),
        ((wtSlotA0 + 1) and 0x7F).toByte(),
        ((wtSlotB0 + 1) and 0x7F).toByte(),
        WorkstationSysEx.SYSEX_END,
    )

    @Test
    fun op84SummaryAndSetFieldRepliesUpdateSurge2State() {
        val ui = FaceplateUi()
        assertFalse(ui.surge2State.synced)

        ui.applyPresetSysExReply(
            PresetSysExReply.Op84Summary(
                track = 2,
                sx2Active = true,
                sceneMode = 2,
                splitKey = 55,
                sceneMix = 80,
                sceneAOscTypes = listOf(2, 5, 1),
                sceneAFlt1Type = 3,
                sceneAFlt1Cutoff = 92,
                sceneAFlt1Res = 44,
                sceneBOscTypes = listOf(6, 0, 4),
                wtSlotA0 = 7,
                wtSlotB0 = -1,
            )
        )

        assertTrue(ui.surge2State.synced)
        assertTrue(ui.surge2State.sx2Active)
        assertEquals(2, ui.surge2State.trk)
        assertEquals(2, ui.surge2State.sceneMode)
        assertEquals(55, ui.surge2State.splitKey)
        assertEquals(80, ui.surge2State.sceneMix)
        assertEquals(listOf(2, 5, 1), ui.surge2State.sceneA.oscs.map { it.type })
        assertEquals(3, ui.surge2State.sceneA.flt1Type)
        assertEquals(92, ui.surge2State.sceneA.flt1Cutoff)
        assertEquals(44, ui.surge2State.sceneA.flt1Res)
        assertEquals(7, ui.surge2State.sceneA.wtSlot0)
        assertEquals(listOf(6, 0, 4), ui.surge2State.sceneB.oscs.map { it.type })
        assertEquals(-1, ui.surge2State.sceneB.wtSlot0)

        // Scene B Osc 2 mode -> TWIST (8), pitch -> +12 (wire: 60), Filter 1 Cutoff -> 110, WS -> FOLD (3)
        ui.applyPresetSysExReply(
            PresetSysExReply.Op84SetFieldAck(
                ok = true,
                track = 2,
                fieldId = PresetCatalog.sx2OscField(scene = 1, osc = 1, offset = 0),
                rawValue = 8,
                sx2Active = true,
            )
        )
        ui.applyPresetSysExReply(
            PresetSysExReply.Op84SetFieldAck(
                ok = true,
                track = 2,
                fieldId = PresetCatalog.sx2OscField(scene = 1, osc = 1, offset = 3),
                rawValue = 60,
                sx2Active = true,
            )
        )
        ui.applyPresetSysExReply(
            PresetSysExReply.Op84SetFieldAck(
                ok = true,
                track = 2,
                fieldId = PresetCatalog.sx2SceneField(scene = 1, offset = 2),
                rawValue = 110,
                sx2Active = true,
            )
        )
        ui.applyPresetSysExReply(
            PresetSysExReply.Op84SetFieldAck(
                ok = true,
                track = 2,
                fieldId = PresetCatalog.sx2SceneField(scene = 0, offset = 10),
                rawValue = 3,
                sx2Active = true,
            )
        )

        assertEquals(8, ui.surge2State.sceneB.oscs[1].type)
        assertEquals(12, ui.surge2State.sceneB.oscs[1].pitch)
        assertEquals(110, ui.surge2State.sceneB.flt1Cutoff)
        assertEquals(3, ui.surge2State.sceneA.wsType)

        // Op83BindWtAck updates wtSlot0 cleanly
        ui.applyPresetSysExReply(
            PresetSysExReply.Op83BindWtAck(ok = true, track = 2, scene = 1, osc = 0, cacheSlot = 11)
        )
        assertEquals(11, ui.surge2State.sceneB.wtSlot0)
    }

    @Test
    fun pollerRoutesOp84AndOp83RepliesToFaceplateUiAndListener() {
        val ui = FaceplateUi()
        val poller = WorkstationTelemPoller(throttleMs = 50L)
        poller.telemUi = ui
        val received = ArrayList<PresetSysExReply>()
        poller.onPresetReply = { received.add(it) }

        val op84Reply = buildOp84SummaryFrame(
            track = 1,
            sx2Active = true,
            sceneMode = 1,
            splitKey = 60,
            sceneMix = 64,
            oscA = listOf(2, 0, 4),
            flt1Type = 1,
            flt1Cut = 88,
            flt1Res = 32,
            oscB = listOf(7, 8, 9),
            wtSlotA0 = 3,
            wtSlotB0 = 5,
        )

        val sent = ArrayList<ByteArray>()
        poller.poll(
            booted = true,
            namesGen = 1,
            nowMs = 100L,
            canPollHost = true,
            setTelemEnabled = {},
            sendSysEx = { sent.add(it); true },
            takeSysEx = { listOf(op84Reply) },
        )

        assertEquals(1, received.size)
        assertTrue(received[0] is PresetSysExReply.Op84Summary)
        assertTrue(ui.surge2State.synced)
        assertEquals(1, ui.surge2State.sceneMode)
        assertEquals(listOf(2, 0, 4), ui.surge2State.sceneA.oscs.map { it.type })
        assertEquals(listOf(7, 8, 9), ui.surge2State.sceneB.oscs.map { it.type })
        assertEquals(3, ui.surge2State.sceneA.wtSlot0)
        assertEquals(5, ui.surge2State.sceneB.wtSlot0)

        // Verify op 84 frame encoding helpers
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 84, 0, 2, 0xF7.toByte()),
            PresetCatalog.buildOp84QueryFrame(2),
        )
        assertArrayEquals(
            byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 84, 1, 1, 2, 99, 0, 0xF7.toByte()),
            PresetCatalog.buildOp84SetFieldFrame(1, PresetCatalog.SX2_FIELD_SCENE_MIX, 99),
        )
    }
}
