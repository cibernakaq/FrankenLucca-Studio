// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.WorkstationTelemPoller
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32

class MidiFileBridgeTest {

    private fun buildSampleSmfBytes(trackCount: Int): ByteArray {
        val tracks = (0 until trackCount).map { idx ->
            val ch = if (idx == trackCount - 1 && trackCount >= 4) 9 else idx
            val note = if (ch == 9) 36 else 48 + idx * 5
            SmfTrack(
                index = idx + 1,
                name = if (ch == 9) "Drums" else "Track ${idx + 1}",
                channelsUsed = setOf(ch),
                programChanges = if (ch == 9) emptyList() else listOf(SmfProgramChange(0L, ch, idx * 10)),
                notes = listOf(
                    SmfNote(ch, note, 110, 0L, 120L),
                    SmfNote(ch, note + 2, 100, 120L, 120L),
                ),
            )
        }
        return SmfFile.encode(tracks, ppqn = 480, format = 1, bpm = 126.0)
    }

    @Test
    fun bridgeLoads1And7TrackPlansAndPreparesCorrectPayload() {
        val bridge = MidiFileBridge()

        // 1-track SMF with explicit target T6
        val oneBytes = buildSampleSmfBytes(1)
        val onePlan = bridge.loadBytes("solo_lead.mid", oneBytes).getOrThrow()
        assertEquals(1, onePlan.sources.size)
        bridge.updateTargetTrack(5)
        val onePrep = bridge.preparePayloadForFirmware()!!
        assertEquals(WorkstationSysEx.MIDI_STRAT_AUTO, onePrep.strat)
        assertEquals(5, onePrep.targetTrack)
        assertArrayEquals(oneBytes, onePrep.bytes)

        // 7-track SMF fits 1:1 on NTRK=8 via AUTO_SMART without GM spillover
        val sevenBytes = buildSampleSmfBytes(7)
        val sevenPlan = bridge.loadBytes("septet_band.mid", sevenBytes).getOrThrow()
        assertEquals(7, sevenPlan.sources.size)
        assertEquals(MidiMappingStrategy.AUTO_SMART, sevenPlan.strategy)
        assertEquals(0, sevenPlan.gmBusCount())
        assertEquals(MidiTrackTarget.T7, sevenPlan.assignments.values.last())

        // 10-track SMF defaults to HYBRID_16CH (8 Synth + 2 GM Bus) preserving all 10 tracks
        val tenBytes = buildSampleSmfBytes(10)
        val tenPlan = bridge.loadBytes("full_band.mid", tenBytes).getOrThrow()
        assertEquals(10, tenPlan.sources.size)
        assertEquals(MidiMappingStrategy.HYBRID_16CH, tenPlan.strategy)
        assertEquals(2, tenPlan.gmBusCount())
        val hybridPrep = bridge.preparePayloadForFirmware()!!
        assertEquals(WorkstationSysEx.MIDI_STRAT_HYBRID_16CH, hybridPrep.strat)
        val parsedHybrid = SmfFile.parse(hybridPrep.bytes)
        assertEquals(10, parsedHybrid.tracks.count { it.notes.isNotEmpty() })

        // Switching explicitly to AUTO_SMART folds 10 tracks to <= 8 tracks and sends EXACT4/8
        bridge.updateStrategy(MidiMappingStrategy.AUTO_SMART)
        val tenFoldPrep = bridge.preparePayloadForFirmware()!!
        assertEquals(WorkstationSysEx.MIDI_STRAT_EXACT4, tenFoldPrep.strat)
        val parsedFold = SmfFile.parse(tenFoldPrep.bytes)
        assertTrue(parsedFold.tracks.count { it.notes.isNotEmpty() } <= MidiProjectMapper.NTRK)

        // Toggling assignGmEngines updates plan & prepared payload
        bridge.updateAssignGmEngines(false)
        assertFalse(bridge.preparePayloadForFirmware()!!.assignEngines)
    }

    @Test
    fun chunkedImportAndExportRoundTripViaOp125PollerPreservesPrimaryOnReply() = runBlocking {
        val bridge = MidiFileBridge()
        val smfBytes = buildSampleSmfBytes(4)
        bridge.loadBytes("four_track.mid", smfBytes).getOrThrow()

        val poller = WorkstationTelemPoller(throttleMs = 0L)
        var primaryCount = 0
        poller.onReply = { primaryCount++ }

        val rxBuf = ByteArrayOutputStream()
        var expectedSeq = 0
        val exportPayload = smfBytes.copyOf()
        val exportCrc = CRC32().apply { update(exportPayload) }.value and 0xFFFF_FFFFL
        val outbox = ArrayList<ByteArray>()

        val fakeSend: (ByteArray) -> Boolean = { frame ->
            if (frame.size >= 7 && frame[5] == WorkstationSysEx.CMD_MIDI_FILE) {
                when (frame[6].toInt() and 0x7F) {
                    WorkstationSysEx.SUBOP_MIDI_CHUNK_XFER -> {
                        val dir = frame[7].toInt() and 0x7F
                        if (dir == WorkstationSysEx.MIDI_DIR_WRITE) {
                            val seq = (frame[8].toInt() and 0x7F) or ((frame[9].toInt() and 0x7F) shl 7)
                            val rlen = (frame[10].toInt() and 0x7F) or ((frame[11].toInt() and 0x7F) shl 7)
                            assertEquals(expectedSeq, seq)
                            expectedSeq++
                            val unpacked = WorkstationSysEx.unpack7Bit(frame, 12, frame.lastIndex - 12, rlen)
                            rxBuf.write(unpacked)
                            val total = rxBuf.size()
                            outbox.add(
                                byteArrayOf(
                                    0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x7D,
                                    0x02, 0x01, 0x00,
                                    (seq and 0x7F).toByte(), ((seq ushr 7) and 0x7F).toByte(),
                                    ((total ushr 14) and 0x7F).toByte(),
                                    ((total ushr 7) and 0x7F).toByte(),
                                    (total and 0x7F).toByte(),
                                    0xF7.toByte(),
                                )
                            )
                        } else {
                            val off = ((frame[8].toInt() and 0x7F) shl 14) or
                                ((frame[9].toInt() and 0x7F) shl 7) or
                                (frame[10].toInt() and 0x7F)
                            val req = (frame[11].toInt() and 0x7F) or ((frame[12].toInt() and 0x7F) shl 7)
                            val actual = minOf(req, exportPayload.size - off).coerceAtLeast(0)
                            val packed = WorkstationSysEx.pack7Bit(exportPayload, off, actual)
                            val reply = ByteArrayOutputStream().apply {
                                write(
                                    byteArrayOf(
                                        0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x7D,
                                        0x02, 0x00, 0x00,
                                        ((off ushr 14) and 0x7F).toByte(),
                                        ((off ushr 7) and 0x7F).toByte(),
                                        (off and 0x7F).toByte(),
                                        (actual and 0x7F).toByte(),
                                        ((actual ushr 7) and 0x7F).toByte(),
                                    )
                                )
                                for (v in packed) write(v)
                                write(0xF7)
                            }.toByteArray()
                            outbox.add(reply)
                        }
                    }
                    WorkstationSysEx.SUBOP_MIDI_IMPORT_APPLY -> {
                        outbox.add(
                            byteArrayOf(
                                0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x7D,
                                0x00, 0x00, 4,
                                126, 0,
                                16, 0,
                                0, 0,
                                2, 2, 2, 2,
                                1, 3, 2, 4,
                                0xF7.toByte(),
                            )
                        )
                    }
                    WorkstationSysEx.SUBOP_MIDI_EXPORT_PREP -> {
                        val sz = exportPayload.size
                        val reply = ByteArrayOutputStream().apply {
                            write(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x7D, 0x01, 0x01))
                            write((sz ushr 14) and 0x7F)
                            write((sz ushr 7) and 0x7F)
                            write(sz and 0x7F)
                            write(4)
                            write(4); write(0)
                            write(64); write(0)
                            for (k in 0 until 5) write(((exportCrc ushr (k * 7)) and 0x7FL).toInt())
                            write(0xF7)
                        }.toByteArray()
                        outbox.add(reply)
                    }
                }
                poller.poll(
                    booted = true,
                    namesGen = 1,
                    nowMs = 100L,
                    canPollHost = true,
                    setTelemEnabled = {},
                    sendSysEx = { true },
                    takeSysEx = {
                        val copy = outbox.toList()
                        outbox.clear()
                        copy
                    },
                )
            }
            true
        }

        // 1) Import round-trip
        val importRes = bridge.importToFirmware(
            sendSysEx = fakeSend,
            getListener = { poller.onMidiFileReply },
            setListener = { poller.onMidiFileReply = it },
        )
        assertTrue("Import failed: ${importRes.exceptionOrNull()}", importRes.isSuccess)
        val ack = importRes.getOrThrow()
        assertEquals(4, ack.importedTracks)
        assertEquals(126, ack.bpm)
        assertArrayEquals(smfBytes, rxBuf.toByteArray())
        assertTrue("Primary onReply must still receive op 125 replies", primaryCount >= 2)

        // 2) Export round-trip with CRC32 check
        val exportRes = bridge.exportFromFirmware(
            sendSysEx = fakeSend,
            getListener = { poller.onMidiFileReply },
            setListener = { poller.onMidiFileReply = it },
            scope = 0,
            format = 1,
        )
        assertTrue("Export failed: ${exportRes.exceptionOrNull()}", exportRes.isSuccess)
        assertArrayEquals(exportPayload, exportRes.getOrThrow())
        assertNotNull(bridge.lastExportMeta)
        assertEquals(exportCrc, bridge.lastExportMeta!!.crc32)
    }

    @Test
    fun gmBusOp125Sub3SysExRoundTripUpdatesBridgeState() = runBlocking {
        val bridge = MidiFileBridge()
        val poller = WorkstationTelemPoller(throttleMs = 0L)
        val outbox = ArrayList<ByteArray>()

        val fakeSend: (ByteArray) -> Boolean = { frame ->
            if (frame.size >= 8 && frame[5] == WorkstationSysEx.CMD_MIDI_FILE &&
                (frame[6].toInt() and 0x7F) == WorkstationSysEx.SUBOP_MIDI_GM_CONFIG
            ) {
                val act = frame[7].toInt() and 0x7F
                val busOn = if (act == WorkstationSysEx.MIDI_GM_ACT_SET_BUS) (frame[8].toInt() and 1) else 1
                val mVol = if (act == WorkstationSysEx.MIDI_GM_ACT_SET_BUS && frame.size > 10) (frame[9].toInt() and 0x7F) else 92
                val muteLo = if (act == WorkstationSysEx.MIDI_GM_ACT_SET_MUTE_SOLO) (frame[8].toInt() and 0x7F) else 0x10
                val reply = ByteArray(82)
                reply[0] = 0xF0.toByte(); reply[1] = 0x7D; reply[2] = 0x46; reply[3] = 0x4C; reply[4] = 0x63
                reply[5] = WorkstationSysEx.CMD_MIDI_FILE
                reply[6] = WorkstationSysEx.SUBOP_MIDI_GM_CONFIG.toByte()
                reply[7] = 0 // rc=0
                reply[8] = busOn.toByte()
                reply[9] = mVol.toByte()
                reply[10] = 12 // activeVoices
                reply[11] = muteLo.toByte(); reply[12] = 0; reply[13] = 0
                reply[14] = 0; reply[15] = 0; reply[16] = 0
                for (c in 0 until 16) {
                    reply[17 + c] = if (c < 4) (c + 1).toByte() else 0
                    reply[33 + c] = ((c * 5) and 0x7F).toByte()
                    reply[49 + c] = 100
                    reply[65 + c] = 64
                }
                reply[81] = 0xF7.toByte()
                outbox.add(reply)
                poller.poll(
                    booted = true, namesGen = 1, nowMs = 200L, canPollHost = true,
                    setTelemEnabled = {}, sendSysEx = { true },
                    takeSysEx = { val cp = outbox.toList(); outbox.clear(); cp },
                )
            }
            true
        }

        val res = bridge.sendGmConfig(
            sendSysEx = fakeSend,
            getListener = { poller.onMidiFileReply },
            setListener = { poller.onMidiFileReply = it },
            frame = WorkstationSysEx.midiGmSetBus(enabled = true, masterVol = 92),
        )
        assertTrue(res.isSuccess)
        assertTrue(bridge.gmBusEnabled)
        assertEquals(92, bridge.gmMasterVol)
        assertEquals(12, bridge.gmActiveVoices)
        assertEquals(0x10, bridge.gmMuteMask)
        assertNotNull(bridge.lastGmConfig)
    }
}
