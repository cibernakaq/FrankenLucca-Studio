// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysExReply
import com.quixotic7.remotefm1.ui.faceplate.parseWorkstationSysExReply
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class SmfCodecAndMapperTest {

    private fun assertValidSysexFrame(bytes: ByteArray, expectedOp: Byte, expectedSub: Int) {
        assertTrue("Frame too short: ${bytes.size}", bytes.size >= 9)
        assertEquals(0xF0.toByte(), bytes[0])
        assertEquals(0x7D.toByte(), bytes[1])
        assertEquals(0x46.toByte(), bytes[2])
        assertEquals(0x4C.toByte(), bytes[3])
        assertEquals(0x63.toByte(), bytes[4])
        assertEquals(expectedOp, bytes[5])
        assertEquals(expectedSub.toByte(), bytes[6])
        assertEquals(0xF7.toByte(), bytes.last())
        for (i in 1 until bytes.lastIndex) {
            val v = bytes[i].toInt() and 0xFF
            assertTrue("SysEx payload byte $i ($v) must be 7-bit safe (0..127)", v in 0..127)
        }
    }

    @Test
    fun parseRawType0WithRunningStatusTempoAndTiesAndImportSingleTrack() {
        // Build a raw SMF Type 0 binary using Running Status, multi-byte VLQ, FF 51 (135 BPM), Program 79 (Ocarina)
        val trk = ByteArrayOutputStream().apply {
            // Tick 0: FF 03 Track Name "Ocarina Lead"
            write(0x00); write(0xFF); write(0x03); write(12); write("Ocarina Lead".toByteArray())
            // Tick 0: FF 51 03 Tempo 135 BPM -> 60_000_000 / 135 = 444444 = 0x06C81C
            write(0x00); write(0xFF); write(0x51); write(0x03); write(0x06); write(0xC8); write(0x1C)
            // Tick 0: FF 58 04 4/4
            write(0x00); write(0xFF); write(0x58); write(0x04); write(0x04); write(0x02); write(0x18); write(0x08)
            // Tick 0: Program Change Ch 0 -> 79 (Ocarina)
            write(0x00); write(0xC0); write(79)
            // Tick 0: Note On Ch 0, C5 (72), vel 118 (accented)
            write(0x00); write(0x90); write(72); write(118)
            // Running status Note Off via vel=0 at +360 ticks (3 sixteenth steps at 480 PPQN: VLQ 0x82 0x68)
            write(0x82); write(0x68); write(72); write(0)
            // Running status Note On E5 (76), vel 90 at +120 ticks (step 4, tick 480)
            write(0x78); write(76); write(90)
            // Running status Note Off via vel=0 at +120 ticks (tick 600)
            write(0x78); write(76); write(0)
            // End of Track
            write(0x00); write(0xFF); write(0x2F); write(0x00)
        }.toByteArray()

        val raw = ByteArrayOutputStream().apply {
            write("MThd".toByteArray())
            write(byteArrayOf(0, 0, 0, 6, 0, 0, 0, 1, 0x01, 0xE0.toByte())) // Format 0, 1 track, 480 PPQN
            write("MTrk".toByteArray())
            write(byteArrayOf(
                ((trk.size ushr 24) and 0xFF).toByte(),
                ((trk.size ushr 16) and 0xFF).toByte(),
                ((trk.size ushr 8) and 0xFF).toByte(),
                (trk.size and 0xFF).toByte(),
            ))
            write(trk)
        }.toByteArray()

        val smf = SmfFile.parse(raw)
        assertEquals(0, smf.format)
        assertEquals(480, smf.ppqn)
        assertEquals(135.0, smf.initialBpm, 0.2)
        assertEquals(1, smf.tracks.size)
        assertEquals("Ocarina Lead", smf.tracks[0].name)
        assertEquals(2, smf.tracks[0].notes.size)
        assertEquals(360L, smf.tracks[0].notes[0].durationTicks)

        val plan = MidiProjectMapper.analyze(smf)
        assertEquals(1, plan.sources.size)
        assertEquals(MidiProjectMapper.ENG_PHYS2, plan.sources[0].suggestedEngine.engineId)

        val result = MidiProjectMapper.mapToProject(smf, plan)
        val t1 = result.tracks[0]
        assertEquals(MidiProjectMapper.ENG_PHYS2, t1.engineId)
        assertEquals(FeluccaStep.StepTime.NOTE, t1.steps[0].time)
        assertEquals(listOf(72), t1.steps[0].notes)
        assertTrue(t1.steps[0].accent)
        // Sustained across steps 1 and 2 via ST_TIE
        assertEquals(FeluccaStep.StepTime.TIE, t1.steps[1].time)
        assertEquals(FeluccaStep.StepTime.TIE, t1.steps[2].time)
        assertEquals(FeluccaStep.StepTime.REST, t1.steps[3].time)
        assertEquals(FeluccaStep.StepTime.NOTE, t1.steps[4].time)
        assertEquals(listOf(76), t1.steps[4].notes)
        assertFalse(t1.steps[4].accent)
    }

    @Test
    fun type0MultiChannelSplitsIntoVirtualSourcesAndMapsCleanly() {
        val multiChTrack = SmfTrack(
            index = 0,
            name = "Type0 Song",
            channelsUsed = setOf(0, 1, 9),
            programChanges = listOf(
                SmfProgramChange(0L, 0, 38), // Synth Bass
                SmfProgramChange(0L, 1, 81), // Synth Lead
            ),
            notes = listOf(
                SmfNote(0, 36, 100, 0L, 240L),
                SmfNote(1, 72, 100, 0L, 120L),
                SmfNote(9, 36, 120, 0L, 120L),
                SmfNote(9, 42, 90, 120L, 120L),
            ),
        )
        val encoded = SmfFile.encode(listOf(multiChTrack), ppqn = 480, format = 0, bpm = 124.0)
        val parsed = SmfFile.parse(encoded)
        assertEquals(0, parsed.format)

        val plan = MidiProjectMapper.analyze(parsed)
        assertEquals(3, plan.sources.size)
        val result = MidiProjectMapper.mapToProject(parsed, plan)
        assertTrue(result.tracks.any { it.isDrum && it.engineId == MidiProjectMapper.ENG_DRUM })
        assertTrue(result.tracks.any { !it.isDrum && it.engineId == MidiProjectMapper.ENG_BSMONO })
        assertTrue(result.tracks.any { !it.isDrum && it.engineId == MidiProjectMapper.ENG_VAPRO })
    }

    @Test
    fun malformedAndTruncatedSmfClampsSafelyWithoutCrashOrOom() {
        // MTrk claims 0x7FFF_FFFF bytes, truncated mid-note with no End-of-Track
        val corrupted = byteArrayOf(
            'M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte(),
            0, 0, 0, 6, 0, 1, 0, 1, 0x01, 0xE0.toByte(),
            'M'.code.toByte(), 'T'.code.toByte(), 'r'.code.toByte(), 'k'.code.toByte(),
            0x7F, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0x00, 0x90.toByte(), 60, 100,
            0x78, 0x90.toByte(), 64, // truncated before velocity byte
        )
        val parsed = SmfFile.parse(corrupted)
        assertEquals(1, parsed.tracks.size)
        assertEquals(1, parsed.tracks[0].notes.size)
        assertEquals(60, parsed.tracks[0].notes[0].note)
        assertTrue(parsed.tracks[0].notes[0].durationTicks >= 1L)
    }

    @Test
    fun fourTrackType1Imports1To1AndHonorsAssignEnginesToggle() {
        val tracks = listOf(
            SmfTrack(
                index = 1,
                name = "Bassline",
                programChanges = listOf(SmfProgramChange(0L, 0, 38)),
                notes = listOf(SmfNote(0, 36, 105, 0L, 240L), SmfNote(0, 43, 105, 240L, 240L)),
            ),
            SmfTrack(
                index = 2,
                name = "Lead",
                programChanges = listOf(SmfProgramChange(0L, 1, 80)),
                notes = listOf(SmfNote(1, 72, 115, 0L, 120L), SmfNote(1, 74, 95, 120L, 120L)),
            ),
            SmfTrack(
                index = 3,
                name = "Warm Pad",
                programChanges = listOf(SmfProgramChange(0L, 2, 89)),
                notes = listOf(
                    SmfNote(2, 60, 88, 0L, 480L),
                    SmfNote(2, 64, 88, 0L, 480L),
                    SmfNote(2, 67, 88, 0L, 480L),
                ),
            ),
            SmfTrack(
                index = 4,
                name = "Kit",
                notes = listOf(
                    SmfNote(9, 36, 120, 0L, 120L),
                    SmfNote(9, 38, 115, 240L, 120L),
                    SmfNote(9, 42, 80, 120L, 120L),
                ),
            ),
        )
        val smf = SmfFile.parse(SmfFile.encode(tracks, ppqn = 480, format = 1, bpm = 128.0))

        // 1) Assign GM Engines ON
        val planAssign = MidiProjectMapper.analyze(smf, assignGmEngines = true)
        val resAssign = MidiProjectMapper.mapToProject(smf, planAssign)
        assertEquals(MidiProjectMapper.ENG_BSMONO, resAssign.tracks[0].engineId)
        assertEquals(MidiProjectMapper.ENG_VAPRO, resAssign.tracks[1].engineId)
        assertEquals(MidiProjectMapper.ENG_VITALIS, resAssign.tracks[2].engineId)
        assertEquals(MidiProjectMapper.ENG_DRUM, resAssign.tracks[3].engineId)
        assertTrue(resAssign.tracks[3].isDrum)
        // Kick (lane 0) on step 0 accented, CHH (lane 3) on step 1, Snare (lane 1) on step 2 accented
        assertEquals(1 shl 0, resAssign.tracks[3].steps[0].drumHitMask)
        assertEquals(1 shl 0, resAssign.tracks[3].steps[0].drumAccMask)
        assertEquals(1 shl 3, resAssign.tracks[3].steps[1].drumHitMask)
        assertEquals(1 shl 1, resAssign.tracks[3].steps[2].drumHitMask)

        // 2) Keep Current Track Sounds (assignGmEngines = false)
        val existingEngines = listOf(32, 26, 58, 10)
        val planKeep = MidiProjectMapper.analyze(smf, assignGmEngines = false)
        val resKeep = MidiProjectMapper.mapToProject(smf, planKeep, existingTrackEngines = existingEngines)
        assertEquals(32, resKeep.tracks[0].engineId)
        assertEquals(26, resKeep.tracks[1].engineId)
        assertEquals(58, resKeep.tracks[2].engineId)
        assertEquals(10, resKeep.tracks[3].engineId)
    }

    @Test
    fun sevenTrackType1AutoSmartAndCustomMultiMapEnforce4VoiceCapAndDrumMerge() {
        // 7 real musical tracks:
        // 1: Drums Ch10 (Kick 36, CHH 42)
        // 2: Bass (36, 40)
        // 3: Piano Chords (4-note chord 48,52,55,59)
        // 4: Rhodes (2-note voicing 62,65 -> collides with Piano -> 6 total harmonic notes at tick 0!)
        // 5: Synth Lead (84)
        // 6: Strings (60,67,72 -> collides at tick 0 too!)
        // 7: Percussion Aux (Tambourine 54 -> lane 3, Cowbell 56 -> lane 7, Conga 63 -> lane 5)
        val sevenTracks = listOf(
            SmfTrack(
                index = 1,
                name = "Drums Ch10",
                notes = listOf(SmfNote(9, 36, 120, 0L, 120L), SmfNote(9, 42, 85, 120L, 120L)),
            ),
            SmfTrack(
                index = 2,
                name = "Bass",
                programChanges = listOf(SmfProgramChange(0L, 0, 34)),
                notes = listOf(SmfNote(0, 36, 110, 0L, 240L), SmfNote(0, 40, 100, 240L, 240L)),
            ),
            SmfTrack(
                index = 3,
                name = "Piano Chords",
                programChanges = listOf(SmfProgramChange(0L, 1, 0)),
                notes = listOf(
                    SmfNote(1, 48, 95, 0L, 480L),
                    SmfNote(1, 52, 95, 0L, 480L),
                    SmfNote(1, 55, 95, 0L, 480L),
                    SmfNote(1, 59, 95, 0L, 480L),
                ),
            ),
            SmfTrack(
                index = 4,
                name = "Rhodes",
                programChanges = listOf(SmfProgramChange(0L, 2, 4)),
                notes = listOf(
                    SmfNote(2, 62, 100, 0L, 480L),
                    SmfNote(2, 65, 100, 0L, 480L),
                ),
            ),
            SmfTrack(
                index = 5,
                name = "Synth Lead",
                programChanges = listOf(SmfProgramChange(0L, 3, 81)),
                notes = listOf(
                    SmfNote(3, 84, 115, 0L, 240L),
                    SmfNote(3, 86, 110, 240L, 240L),
                ),
            ),
            SmfTrack(
                index = 6,
                name = "Strings",
                programChanges = listOf(SmfProgramChange(0L, 4, 48)),
                notes = listOf(
                    SmfNote(4, 60, 82, 0L, 480L),
                    SmfNote(4, 67, 82, 0L, 480L),
                    SmfNote(4, 72, 90, 0L, 480L),
                ),
            ),
            SmfTrack(
                index = 7,
                name = "Percussion Aux",
                notes = listOf(
                    SmfNote(9, 56, 118, 0L, 120L),   // Cowbell -> lane 7 (BELL)
                    SmfNote(9, 63, 95, 240L, 120L),  // Open Hi Conga -> lane 5 (TOM)
                ),
            ),
        )

        val smf = SmfFile.parse(SmfFile.encode(sevenTracks, ppqn = 480, format = 1, bpm = 118.0))
        val smartPlan = MidiProjectMapper.analyze(smf, strategy = MidiMappingStrategy.AUTO_SMART)
        assertEquals(7, smartPlan.sources.size)

        val smartRes = MidiProjectMapper.mapToProject(smf, smartPlan)
        assertEquals(8, smartRes.tracks.size)
        // With NTRK=8, 7 tracks map 1:1 to T1..T7 (T8 unused)
        assertEquals(7, smartRes.tracks.count { it.sourceIds.isNotEmpty() })
        val allAssignedIds = smartRes.tracks.flatMap { it.sourceIds }.toSet()
        assertEquals(7, allAssignedIds.size)
        assertEquals(MidiProjectMapper.ENG_BSMONO, smartRes.tracks[1].engineId)
        assertEquals(MidiProjectMapper.ENG_VAPRO, smartRes.tracks[4].engineId)
        assertTrue(smartRes.tracks[0].isDrum)

        // CUSTOM_MULTI_MAP: merge Piano + Rhodes + Strings onto T3 (9->4 voice cap), Drums + Perc onto T8 (drum lanes), Bass -> T1, Lead -> T2
        val mergeAllMap = mapOf(
            smartPlan.sources[0].sourceId to MidiTrackTarget.T8, // Drums Ch10
            smartPlan.sources[1].sourceId to MidiTrackTarget.T1, // Bass
            smartPlan.sources[2].sourceId to MidiTrackTarget.T3, // Piano
            smartPlan.sources[3].sourceId to MidiTrackTarget.T3, // Rhodes
            smartPlan.sources[4].sourceId to MidiTrackTarget.T2, // Synth Lead
            smartPlan.sources[5].sourceId to MidiTrackTarget.T3, // Strings
            smartPlan.sources[6].sourceId to MidiTrackTarget.T8, // Perc Aux merged into T8
        )
        val mergedPlan = MidiProjectMapper.analyze(smf, strategy = MidiMappingStrategy.CUSTOM_MULTI_MAP, customAssignments = mergeAllMap)
        val mergedRes = MidiProjectMapper.mapToProject(smf, mergedPlan)

        assertEquals(MidiProjectMapper.ENG_BSMONO, mergedRes.tracks[0].engineId)
        assertEquals(MidiProjectMapper.ENG_VAPRO, mergedRes.tracks[1].engineId)
        assertEquals(3, mergedRes.tracks[2].sourceIds.size)
        assertTrue(mergedRes.tracks[7].isDrum)
        assertEquals(2, mergedRes.tracks[7].sourceIds.size)

        // Step 0 on T8 must merge Kick (lane 0) AND Bell/Cowbell (lane 7) in 8-lane bitmask
        val drumStep0 = mergedRes.tracks[7].steps[0]
        assertTrue((drumStep0.drumHitMask and (1 shl 0)) != 0)
        assertTrue((drumStep0.drumHitMask and (1 shl 7)) != 0)
        assertTrue((drumStep0.drumAccMask and (1 shl 0)) != 0)
        assertTrue((drumStep0.drumAccMask and (1 shl 7)) != 0)
        // Step 2 on T8 has Conga -> lane 5
        assertTrue((mergedRes.tracks[7].steps[2].drumHitMask and (1 shl 5)) != 0)

        // T3 folded Piano(4) + Rhodes(2) + Strings(3) = 9 notes at tick 0 -> capped at <= 4 voices/step!
        for (trk in mergedRes.tracks) {
            for (st in trk.steps) {
                assertTrue("Polyphony ${st.notes.size} exceeded 4", st.notes.size <= 4)
            }
        }
        val t3Step0 = mergedRes.tracks[2].steps[0]
        assertEquals(4, t3Step0.notes.size)
        assertEquals(48, t3Step0.notes.first()) // lowest root preserved
        assertEquals(72, t3Step0.notes.last())  // highest top voice preserved
        assertEquals(5, mergedRes.tracks[2].droppedNotes) // 9 attacks - 4 kept = 5 dropped
        assertEquals(5, mergedRes.telemetry.droppedNotes)
        assertEquals(2, mergedRes.telemetry.mergedTrackCount) // T3 (3 sources) + T8 (2 drum sources)

        // CUSTOM_MULTI_MAP subset: user merges Piano + Strings onto T2, skips Rhodes, keeps Bass on T1, Lead on T3, Drums on T4
        val customMap = mapOf(
            smartPlan.sources[0].sourceId to MidiTrackTarget.T4, // Drums Ch10
            smartPlan.sources[1].sourceId to MidiTrackTarget.T1, // Bass
            smartPlan.sources[2].sourceId to MidiTrackTarget.T2, // Piano
            smartPlan.sources[3].sourceId to MidiTrackTarget.SKIP, // Rhodes skipped
            smartPlan.sources[4].sourceId to MidiTrackTarget.T3, // Synth Lead
            smartPlan.sources[5].sourceId to MidiTrackTarget.T2, // Strings merged into T2
            smartPlan.sources[6].sourceId to MidiTrackTarget.T4, // Perc Aux merged into T4
        )
        val customPlan = MidiProjectMapper.analyze(smf, strategy = MidiMappingStrategy.CUSTOM_MULTI_MAP, customAssignments = customMap)
        val customRes = MidiProjectMapper.mapToProject(smf, customPlan)
        assertEquals(2, customRes.tracks[1].sourceIds.size) // T2 = Piano + Strings
        assertEquals(4, customRes.tracks[1].steps[0].notes.size) // 7 notes -> 4 kept
        assertEquals(3, customRes.tracks[1].droppedNotes) // 7 - 4 = 3 dropped
        assertEquals(listOf(84), customRes.tracks[2].steps[0].notes) // T3 = Lead
    }

    @Test
    fun longSongOver512StepsSplitsIntoMultiSlotSongChainAndHandlesOverflow() {
        // 1536 sixteenth steps = 96 bars -> 2 slots (1024 + 512)
        val notes768 = (0 until 1536 step 4).map { step ->
            SmfNote(0, 48 + (step % 12), 100, step * 120L, 120L)
        }
        val smf768 = SmfFile.parse(
            SmfFile.encode(listOf(SmfTrack(1, "Long Bass", notes = notes768)), ppqn = 480, format = 1, bpm = 120.0)
        )
        val splitPlan = MidiProjectMapper.analyze(smf768, strategy = MidiMappingStrategy.LONG_SONG_SPLIT)
        assertTrue(splitPlan.fileSummary.exceedsSinglePattern)
        val splitRes = MidiProjectMapper.mapToProject(smf768, splitPlan)
        assertEquals(2, splitRes.slots.size)
        assertEquals(1024, splitRes.slots[0].tracks[0].stepLen)
        assertEquals(512, splitRes.slots[1].tracks[0].stepLen)
        assertEquals(2, splitRes.songChain.size)
        assertEquals(0, splitRes.songChain[0].slotByTrack[0])
        assertEquals(1, splitRes.songChain[1].slotByTrack[0])
        assertEquals(0, splitRes.telemetry.overflowTruncatedSteps)

        // AUTO_SMART + AUTO quantize on 1536 steps auto-downsamples to 1/8 so it fits in 1 slot (<= 1024 steps)
        val autoFitPlan = MidiProjectMapper.analyze(smf768, strategy = MidiMappingStrategy.AUTO_SMART, quantizeMode = MidiQuantizeMode.AUTO)
        val autoFitRes = MidiProjectMapper.mapToProject(smf768, autoFitPlan)
        assertEquals(1, autoFitRes.slots.size)
        assertEquals(MidiProjectMapper.SDIV_EIGHTH, autoFitRes.tracks[0].stepDiv)
        assertEquals(768, autoFitRes.tracks[0].stepLen)

        // Marathon > 8192 steps (8 slots x 1024) reports overflowTruncatedSteps > 0
        val marathon = SmfFile.parse(
            SmfFile.encode(
                listOf(SmfTrack(1, "Marathon", notes = listOf(SmfNote(0, 60, 100, 8500L * 120L, 120L)))),
                ppqn = 480,
                format = 1,
            )
        )
        val marathonRes = MidiProjectMapper.mapToProject(
            marathon,
            MidiProjectMapper.analyze(marathon, strategy = MidiMappingStrategy.LONG_SONG_SPLIT),
        )
        assertEquals(MidiProjectMapper.MAX_SLOTS, marathonRes.slots.size)
        assertTrue(marathonRes.telemetry.overflowTruncatedSteps > 0)
    }

    @Test
    fun patternAndSongChainExportRoundTripsFaithfullyThroughSmfCodec() {
        val bassSteps = List(16) { i ->
            when (i) {
                0 -> FeluccaStep(notes = listOf(36), time = FeluccaStep.StepTime.NOTE, vel = 120, accent = true)
                1 -> FeluccaStep(notes = listOf(36), time = FeluccaStep.StepTime.TIE, vel = 120)
                8 -> FeluccaStep(notes = listOf(43), time = FeluccaStep.StepTime.NOTE, vel = 96)
                else -> FeluccaStep()
            }
        }
        val drumSteps = List(16) { i ->
            when (i) {
                0 -> FeluccaStep(drumHitMask = (1 shl 0) or (1 shl 3), drumAccMask = 1 shl 0, vel = 100)
                4 -> FeluccaStep(drumHitMask = 1 shl 1, drumAccMask = 1 shl 1, vel = 100)
                else -> FeluccaStep()
            }
        }
        val tracks = listOf(
            FeluccaTrackData(0, "Bass", isDrum = false, engineId = MidiProjectMapper.ENG_BSMONO, stepDiv = 2, stepLen = 16, steps = bassSteps),
            FeluccaTrackData(1, "Drums", isDrum = true, engineId = MidiProjectMapper.ENG_DRUM, stepDiv = 2, stepLen = 16, steps = drumSteps),
        )

        // Pattern Type 1 export -> parse -> re-import
        val exportedSmf = MidiProjectMapper.exportPatternToSmf(tracks, bpm = 132.0, format = 1)
        val bytes = exportedSmf.encode(targetFormat = 1)
        val reparsed = SmfFile.parse(bytes)
        assertEquals(132.0, reparsed.initialBpm, 0.2)
        val reimported = MidiProjectMapper.mapToProject(reparsed)
        assertEquals(FeluccaStep.StepTime.NOTE, reimported.tracks[0].steps[0].time)
        assertEquals(listOf(36), reimported.tracks[0].steps[0].notes)
        assertTrue(reimported.tracks[0].steps[0].accent)
        assertEquals(FeluccaStep.StepTime.TIE, reimported.tracks[0].steps[1].time)
        assertEquals(listOf(43), reimported.tracks[0].steps[8].notes)

        assertTrue(reimported.tracks[1].isDrum)
        assertEquals((1 shl 0) or (1 shl 3), reimported.tracks[1].steps[0].drumHitMask)
        assertEquals(1 shl 0, reimported.tracks[1].steps[0].drumAccMask)
        assertEquals(1 shl 1, reimported.tracks[1].steps[4].drumHitMask)

        // Multi-pattern Song Chain export (slot 0 repeated 2x -> 32 steps = 3840 ticks)
        val slot0 = FeluccaPatternSlot(0, tracks)
        val chain = listOf(FeluccaSongChainRow(listOf(0, 0, MidiProjectMapper.CHAIN_SILENT, MidiProjectMapper.CHAIN_SILENT), repeat = 2))
        val songSmf = MidiProjectMapper.exportSongChainToSmf(listOf(slot0), chain, bpm = 125.0, format = 1)
        val songParsed = SmfFile.parse(songSmf.encode())
        assertEquals(125.0, songParsed.initialBpm, 0.2)
        val bassTrackParsed = songParsed.tracks.first { it.name == "Bass" }
        assertEquals(4, bassTrackParsed.notes.size) // 2 notes per 16-step pattern × 2 repeats
        assertTrue(bassTrackParsed.notes.any { it.startTick == 1920L && it.note == 36 })

        // Type 0 single-track export round-trip preserves BPM, Ch 0 bass, and Ch 9 drums
        val type0Bytes = MidiProjectMapper.exportPatternToSmf(tracks, bpm = 132.0, format = 0).encode(targetFormat = 0)
        val type0Parsed = SmfFile.parse(type0Bytes)
        assertEquals(0, type0Parsed.format)
        assertEquals(1, type0Parsed.tracks.size)
        assertTrue(type0Parsed.tracks[0].notes.any { it.channel == 0 && it.note == 36 })
        assertTrue(type0Parsed.tracks[0].notes.any { it.channel == 9 && it.note == 36 })
    }

    @Test
    fun mergeByRoleAndSubStepRatchetAndNudgeRoundTrip() {
        // 3 sub-16th notes inside step 0 (ticks 0, 40, 80 at 480 PPQN where 1/16 = 120 ticks) -> ratchet = 3
        // Plus nudged note near step 4 (tick 495 = +15 ticks -> nudge ~ +3)
        val leadRatchetTrack = SmfTrack(
            index = 1,
            name = "Lead Arp",
            programChanges = listOf(SmfProgramChange(0L, 0, 80)),
            notes = listOf(
                SmfNote(0, 72, 110, 0L, 30L),
                SmfNote(0, 72, 110, 40L, 30L),
                SmfNote(0, 72, 110, 80L, 30L),
                SmfNote(0, 76, 95, 495L, 90L),
            ),
        )
        val bassTrack = SmfTrack(
            index = 2,
            name = "Sub Bass",
            programChanges = listOf(SmfProgramChange(0L, 1, 38)),
            notes = listOf(SmfNote(1, 36, 100, 0L, 240L)),
        )
        val chordTrack = SmfTrack(
            index = 3,
            name = "Pad",
            programChanges = listOf(SmfProgramChange(0L, 2, 89)),
            notes = listOf(SmfNote(2, 60, 80, 0L, 480L), SmfNote(2, 64, 80, 0L, 480L), SmfNote(2, 67, 80, 0L, 480L)),
        )
        val drumTrack = SmfTrack(
            index = 4,
            name = "Drums",
            notes = listOf(SmfNote(9, 36, 120, 0L, 120L)),
        )
        val smf = SmfFile.parse(SmfFile.encode(listOf(leadRatchetTrack, bassTrack, chordTrack, drumTrack), ppqn = 480, format = 1))
        val mergePlan = MidiProjectMapper.analyze(smf, strategy = MidiMappingStrategy.MERGE_ROLES)
        val res = MidiProjectMapper.mapToProject(smf, mergePlan)

        // MERGE_ROLES: Bass -> T1 (0), Chords -> T2 (1), Lead -> T3 (2), Drums -> T8 (7)
        assertEquals(listOf(36), res.tracks[0].steps[0].notes)
        assertEquals(listOf(60, 64, 67), res.tracks[1].steps[0].notes)
        assertEquals(3, res.tracks[2].steps[0].ratchet)
        assertTrue(res.tracks[2].steps[4].nudge > 0)
        assertEquals(1 shl 0, res.tracks[7].steps[0].drumHitMask)

        // Export ratchet step -> re-parse -> verify 3 bursts emitted within step 0!
        val exported = MidiProjectMapper.exportPatternToSmf(res.tracks, bpm = 120.0, format = 1)
        val leadOut = exported.tracks.first { it.notes.any { n -> n.note == 72 } }
        assertEquals(3, leadOut.notes.count { it.note == 72 && it.startTick < 120L })
    }

    @Test
    fun workstationSysExOp125PackingFramingAndReplyDecoding() {
        // Test arbitrary binary payload with high bits (>= 0x80) across chunk boundaries
        val payload = ByteArray(230) { i -> ((i * 37 + 0x81) and 0xFF).toByte() }
        val packed = WorkstationSysEx.pack7Bit(payload)
        for (v in packed) {
            assertTrue("Packed value $v must be 7-bit", v in 0..127)
        }
        val packedBytes = ByteArray(packed.size) { packed[it].toByte() }
        val unpacked = WorkstationSysEx.unpack7Bit(packedBytes, expectedRawLength = payload.size)
        assertArrayEquals(payload, unpacked)

        // Upload frames = sequential chunks (seq = 0, 1, 2) + final apply
        val uploadFrames = WorkstationSysEx.midiUploadFrames(
            payload,
            srcMode = WorkstationSysEx.MIDI_SRC_RX_BUF,
            strat = WorkstationSysEx.MIDI_STRAT_EXACT4,
            assignEngines = true,
            quantDiv = 1,
            splitLong = true,
            targetTrack = 2,
            clearUnused = true,
            chunkSize = 96,
        )
        assertEquals(4, uploadFrames.size) // 96 + 96 + 38 = 3 chunks + 1 apply
        for (i in 0 until 3) {
            assertValidSysexFrame(uploadFrames[i], WorkstationSysEx.CMD_MIDI_FILE, WorkstationSysEx.SUBOP_MIDI_CHUNK_XFER)
            assertEquals(WorkstationSysEx.MIDI_DIR_WRITE.toByte(), uploadFrames[i][7])
            val seq = (uploadFrames[i][8].toInt() and 0x7F) or ((uploadFrames[i][9].toInt() and 0x7F) shl 7)
            assertEquals(i, seq)
        }
        val applyFrame = uploadFrames.last()
        assertValidSysexFrame(applyFrame, WorkstationSysEx.CMD_MIDI_FILE, WorkstationSysEx.SUBOP_MIDI_IMPORT_APPLY)
        assertEquals(WorkstationSysEx.MIDI_SRC_RX_BUF.toByte(), applyFrame[7])
        assertEquals(WorkstationSysEx.MIDI_STRAT_EXACT4.toByte(), applyFrame[8])
        assertEquals(1.toByte(), applyFrame[9])  // assignEngines
        assertEquals(1.toByte(), applyFrame[10]) // quantDiv
        assertEquals(1.toByte(), applyFrame[11]) // splitLong
        assertEquals(2.toByte(), applyFrame[12]) // targetTrack
        assertEquals(1.toByte(), applyFrame[13]) // clearUnused

        val prepFrame = WorkstationSysEx.midiExportPrepare(scope = 1, format = 1, writeFs1 = false)
        assertValidSysexFrame(prepFrame, WorkstationSysEx.CMD_MIDI_FILE, WorkstationSysEx.SUBOP_MIDI_EXPORT_PREP)
        assertEquals(1.toByte(), prepFrame[7]) // scope = songChain
        assertEquals(1.toByte(), prepFrame[8]) // format = Type 1
        assertEquals(0.toByte(), prepFrame[9]) // writeFs1 = 0

        val readReq = WorkstationSysEx.midiReadChunk(offset = 192, maxRawBytes = 200)
        assertValidSysexFrame(readReq, WorkstationSysEx.CMD_MIDI_FILE, WorkstationSysEx.SUBOP_MIDI_CHUNK_XFER)
        assertEquals(WorkstationSysEx.MIDI_DIR_READ.toByte(), readReq[7])
        assertEquals(200, (readReq[11].toInt() and 0x7F) or ((readReq[12].toInt() and 0x7F) shl 7))

        // Decode replies matching editor_crv.c ed_crv_v114_op125 exactly
        // sub 0: [125, 0, rc=0, effTracks=4, bpmLo, bpmHi, maxStLo, maxStHi, chainSec=2, trunc=0, notes[4], roles[4]]
        val bpm = 132
        val maxSteps = 512
        val importAckFrame = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x7D,
            0x00, 0x00, 4,
            (bpm and 0x7F).toByte(), ((bpm ushr 7) and 0x7F).toByte(),
            (maxSteps and 0x7F).toByte(), ((maxSteps ushr 7) and 0x7F).toByte(),
            2, 0,
            16, 24, 32, 48,
            1, 3, 2, 4,
            0xF7.toByte(),
        )
        val decodedImport = parseWorkstationSysExReply(importAckFrame) as? WorkstationSysExReply.MidiFileImportAck
        assertNotNull(decodedImport)
        assertTrue(decodedImport!!.ok)
        assertEquals(4, decodedImport.importedTracks)
        assertEquals(132, decodedImport.bpm)
        assertEquals(1320, decodedImport.bpmX10)
        assertEquals(512, decodedImport.importedSteps)
        assertEquals(2, decodedImport.chainSections)
        assertFalse(decodedImport.truncated)
        assertEquals(listOf(16, 24, 32, 48), decodedImport.notesPerTrack)
        assertEquals(listOf(1, 3, 2, 4), decodedImport.rolesPerTrack)

        // sub 1: [125, 1, ok=1, bytes[3], mtrk, barsLo, barsHi, stepsLo, stepsHi, crc[5]]
        val totalLen = 20_000
        val totalBars = 160
        val totalSteps = 2560
        val crc = 0x1A2B3C4DL
        val exportMetaFrame = ByteArrayOutputStream().apply {
            write(byteArrayOf(0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x7D, 0x01, 0x01))
            write((totalLen ushr 14) and 0x7F)
            write((totalLen ushr 7) and 0x7F)
            write(totalLen and 0x7F)
            write(4)
            write(totalBars and 0x7F)
            write((totalBars ushr 7) and 0x7F)
            write(totalSteps and 0x7F)
            write((totalSteps ushr 7) and 0x7F)
            for (k in 0 until 5) write(((crc ushr (k * 7)) and 0x7FL).toInt())
            write(0xF7)
        }.toByteArray()
        val decodedMeta = parseWorkstationSysExReply(exportMetaFrame) as? WorkstationSysExReply.MidiFileExportMeta
        assertNotNull(decodedMeta)
        assertTrue(decodedMeta!!.ok)
        assertEquals(totalLen, decodedMeta.totalBytes)
        assertEquals(4, decodedMeta.tracks)
        assertEquals(totalBars, decodedMeta.bars)
        assertEquals(totalSteps, decodedMeta.totalSteps)
        assertEquals(crc, decodedMeta.crc32)

        // sub 2 dir 0: [125, 2, 0, rc=0, off[3], actLo, actHi, ...packed starting at msg[14]...]
        val chunkSlice = payload.copyOfRange(0, 140)
        val packedSlice = WorkstationSysEx.pack7Bit(chunkSlice)
        val readReplyOut = ByteArrayOutputStream().apply {
            write(
                byteArrayOf(
                    0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x7D,
                    0x02, 0x00, 0x00,
                    0x00, 0x00, 0x00,
                    (140 and 0x7F).toByte(), ((140 ushr 7) and 0x7F).toByte(),
                )
            )
            for (v in packedSlice) write(v)
            write(0xF7)
        }.toByteArray()
        val decodedChunk = parseWorkstationSysExReply(readReplyOut) as? WorkstationSysExReply.MidiFileChunk
        assertNotNull(decodedChunk)
        assertTrue(decodedChunk!!.ok)
        assertEquals(WorkstationSysEx.MIDI_DIR_READ, decodedChunk.dir)
        assertEquals(140, decodedChunk.rawLength)
        assertArrayEquals(chunkSlice, decodedChunk.data)

        // sub 2 dir 1: [125, 2, 1, rc=0, seqLo, seqHi, rxLen[3]]
        val rxLen = 230
        val writeAckOut = byteArrayOf(
            0xF0.toByte(), 0x7D, 0x46, 0x4C, 0x63, 0x7D,
            0x02, 0x01, 0x00,
            2, 0,
            ((rxLen ushr 14) and 0x7F).toByte(),
            ((rxLen ushr 7) and 0x7F).toByte(),
            (rxLen and 0x7F).toByte(),
            0xF7.toByte(),
        )
        val decodedWriteAck = parseWorkstationSysExReply(writeAckOut) as? WorkstationSysExReply.MidiFileChunk
        assertNotNull(decodedWriteAck)
        assertTrue(decodedWriteAck!!.ok)
        assertEquals(WorkstationSysEx.MIDI_DIR_WRITE, decodedWriteAck.dir)
        assertEquals(2, decodedWriteAck.seq)
        assertEquals(rxLen, decodedWriteAck.rxLen)
    }

    @Test
    fun sixteenChannelHybrid16ChRoutes4HeroTracksAnd12GmBusChannels() {
        val tracks16 = (0 until 16).map { ch ->
            val name = when (ch) {
                0 -> "Bass"
                1 -> "Lead Solo"
                2 -> "Piano Chords"
                9 -> "Drums"
                else -> "GM Backing ${ch + 1}"
            }
            val notes = when (ch) {
                9 -> listOf(SmfNote(9, 36, 120, 0L, 120L), SmfNote(9, 42, 90, 120L, 120L), SmfNote(9, 38, 115, 240L, 120L))
                0 -> listOf(SmfNote(0, 36, 110, 0L, 240L), SmfNote(0, 43, 105, 240L, 240L), SmfNote(0, 38, 108, 480L, 240L))
                1 -> listOf(SmfNote(1, 76, 115, 0L, 240L), SmfNote(1, 79, 110, 240L, 240L), SmfNote(1, 81, 112, 480L, 240L))
                2 -> listOf(SmfNote(2, 48, 90, 0L, 480L), SmfNote(2, 52, 90, 0L, 480L), SmfNote(2, 55, 90, 0L, 480L))
                else -> listOf(SmfNote(ch, 50 + (ch % 10) * 2, 95, 0L, 480L))
            }
            val prog = when (ch) {
                0 -> 33 // Fingered Bass
                1 -> 80 // Lead 1 (Square)
                2 -> 0  // Acoustic Grand Piano
                9 -> 0
                else -> (40 + ch * 3) and 0x7F
            }
            SmfTrack(
                index = ch + 1,
                name = name,
                channelsUsed = setOf(ch),
                programChanges = if (ch == 9) emptyList() else listOf(SmfProgramChange(0L, ch, prog)),
                notes = notes,
            )
        }
        val smf16 = SmfFile.parse(SmfFile.encode(tracks16, ppqn = 480, format = 1, bpm = 128.0))
        assertEquals(MidiMappingStrategy.HYBRID_16CH, MidiProjectMapper.suggestedStrategyFor(smf16))

        val plan = MidiProjectMapper.analyze(smf16, strategy = MidiMappingStrategy.HYBRID_16CH)
        assertEquals(16, plan.sources.size)
        assertEquals(8, plan.gmBusCount())
        assertEquals(MidiTrackTarget.T1, plan.assignments["t1_ch0"])
        assertEquals(MidiTrackTarget.T2, plan.assignments["t2_ch1"])
        assertEquals(MidiTrackTarget.T3, plan.assignments["t3_ch2"])
        assertEquals(MidiTrackTarget.T8, plan.assignments["t10_ch9"])

        val res = MidiProjectMapper.mapToProject(smf16, plan)
        assertEquals(8, res.gmBusSources.size)
        assertEquals(8, res.telemetry.gmBusChannelCount)
        assertEquals(16, res.normalizedSmf.tracks.size)
        assertEquals(listOf("T1", "T2", "T3", "T4", "T5", "T6", "T7", "T8", "GM", "Off"), MidiTrackTarget.entries.map { it.label })
    }
}
