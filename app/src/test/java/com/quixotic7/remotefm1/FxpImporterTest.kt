// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.preset.Cat2
import com.quixotic7.remotefm1.preset.FxpImporter
import com.quixotic7.remotefm1.preset.SurgeSceneMode
import com.quixotic7.remotefm1.preset.WavetableFormat
import com.quixotic7.remotefm1.preset.WavetableResolver
import com.quixotic7.remotefm1.preset.WavetableSourceKind
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.Base64
import kotlin.math.sin

class FxpImporterTest {

    private fun makeSineVawt(waveSize: Int = 64, waveCount: Int = 4, harmonicBase: Int = 1): ByteArray {
        val frames = List(waveCount) { f ->
            ShortArray(waveSize) { i ->
                val phase = 2.0 * Math.PI * (i * (f + harmonicBase)) / waveSize
                (sin(phase) * 28000.0).toInt().toShort()
            }
        }
        return WavetableResolver.buildVawtInt16(frames)
    }

    private fun makeZeroMagicWt(waveSize: Int = 64, waveCount: Int = 4, harmonicBase: Int = 2): ByteArray {
        val vawt = makeSineVawt(waveSize, waveCount, harmonicBase)
        vawt[0] = 0
        vawt[1] = 0
        vawt[2] = 0
        vawt[3] = 0
        return vawt
    }

    private fun makeMonoPcm16Wav(sampleRate: Int = 44100, frames: Int = 256): ByteArray {
        val dataSize = frames * 2
        val out = ByteArray(44 + dataSize)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        "RIFF".toByteArray().copyInto(out, 0)
        bb.putInt(4, 36 + dataSize)
        "WAVE".toByteArray().copyInto(out, 8)
        "fmt ".toByteArray().copyInto(out, 12)
        bb.putInt(16, 16)
        bb.putShort(20, 1)
        bb.putShort(22, 1)
        bb.putInt(24, sampleRate)
        bb.putInt(28, sampleRate * 2)
        bb.putShort(32, 2)
        bb.putShort(34, 16)
        "data".toByteArray().copyInto(out, 36)
        bb.putInt(40, dataSize)
        for (i in 0 until frames) {
            val s = (sin(2.0 * Math.PI * i / frames) * 24000.0).toInt().toShort()
            bb.putShort(44 + i * 2, s)
        }
        return out
    }

    private fun wrapSteinbergFpch(prgName: String, chunkPayload: ByteArray): ByteArray {
        val total = 60 + chunkPayload.size
        val out = ByteArray(total)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.BIG_ENDIAN)
        "CcnK".toByteArray().copyInto(out, 0)
        bb.putInt(4, total - 8)
        "FPCh".toByteArray().copyInto(out, 8)
        bb.putInt(12, 1)
        "cjs3".toByteArray().copyInto(out, 16)
        bb.putInt(20, 1)
        bb.putInt(24, 1)
        val nameBytes = prgName.toByteArray(Charsets.US_ASCII)
        nameBytes.copyInto(out, 28, 0, minOf(27, nameBytes.size))
        bb.putInt(56, chunkPayload.size)
        chunkPayload.copyInto(out, 60)
        return out
    }

    private fun wrapSteinbergFbch(chunkPayload: ByteArray): ByteArray {
        val total = 160 + chunkPayload.size
        val out = ByteArray(total)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.BIG_ENDIAN)
        "CcnK".toByteArray().copyInto(out, 0)
        bb.putInt(4, total - 8)
        "FBCh".toByteArray().copyInto(out, 8)
        bb.putInt(12, 1)
        "cjs3".toByteArray().copyInto(out, 16)
        bb.putInt(20, 1)
        bb.putInt(24, 1)
        bb.putInt(156, chunkPayload.size)
        chunkPayload.copyInto(out, 160)
        return out
    }

    private fun wrapSub3(xmlBytes: ByteArray, wtBlobs: Array<ByteArray?>): ByteArray {
        require(wtBlobs.size == 6)
        val bos = ByteArrayOutputStream()
        bos.write("sub3".toByteArray(Charsets.US_ASCII))
        val hdr = ByteArray(28)
        val bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0, xmlBytes.size)
        for (i in 0 until 6) {
            bb.putInt(4 + i * 4, wtBlobs[i]?.size ?: 0)
        }
        bos.write(hdr)
        bos.write(xmlBytes)
        for (blob in wtBlobs) {
            if (blob != null) bos.write(blob)
        }
        return bos.toByteArray()
    }

    private fun sampleDualScenePatchXml(wtRefA: String = "B3Waves", embeddedBase64B: String? = null): String {
        val wtTagB = if (embeddedBase64B != null) {
            """<wavetable scene="1" osc="0" name="EmbeddedB">$embeddedBase64B</wavetable>"""
        } else {
            ""
        }
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <patch revision="16">
              <meta name="Cyber Brass" author="Surge Team" category="Brass" comment="Dual scene test patch" />
              <parameters>
                <scene_mode type="0" value="2" />
                <splitkey type="0" value="64" />
                <scene_mix type="2" value="0.35" />
                <character type="0" value="2" />
                <polylimit type="0" value="12" />

                <a_osc1_type type="0" value="2" wt_name="$wtRefA" />
                <a_osc1_pitch type="2" value="0.0" />
                <a_osc1_octave type="0" value="0" />
                <a_osc1_param0 type="2" value="0.62" />
                <a_osc1_param1 type="2" value="0.40" />
                <a_osc1_param6 type="2" value="0.25" />
                <a_osc1_unison_voices type="0" value="5" />
                <a_osc1_unison_detune type="2" value="0.32" />
                <a_level_o1 type="2" value="0.90" />
                <a_mute_o1 type="1" value="0" />
                <a_pan_o1 type="2" value="-0.2" />
                <a_route_o1 type="0" value="1" />

                <a_osc2_type type="0" value="5" />
                <a_osc2_pitch type="2" value="7.0" />
                <a_osc2_octave type="0" value="-1" />
                <a_osc2_param0 type="2" value="0.75">
                  <modrouting source="28" depth="0.65" muted="0" />
                </a_osc2_param0>
                <a_level_o2 type="2" value="0.55" />
                <a_mute_o2 type="1" value="0" />

                <a_osc3_type type="0" value="8" />
                <a_osc3_octave type="0" value="1" />
                <a_level_o3 type="2" value="0.30" />
                <a_mute_o3 type="1" value="0" />

                <a_fm_switch type="0" value="2" />
                <a_fm_depth type="2" value="0.48" />
                <a_level_ring_12 type="2" value="0.15" />
                <a_level_noise type="2" value="0.22" />
                <a_noise_color type="2" value="-0.35" />

                <a_ws_type type="0" value="3" />
                <a_ws_drive type="2" value="12.0">
                  <modrouting source="7" depth="0.50" muted="1" />
                </a_ws_drive>
                <a_filter1_type type="0" value="11" />
                <a_filter1_cutoff type="2" value="18.0">
                  <modrouting source="16" depth="24.0" muted="0" />
                  <modrouting source="12" depth="18.0" muted="0" />
                </a_filter1_cutoff>
                <a_filter1_resonance type="2" value="0.45" />
                <a_filter2_type type="0" value="15" />
                <a_filter2_cutoff type="2" value="6.0" />
                <a_filter2_resonance type="2" value="0.30" />
                <a_filter_configuration type="0" value="3" />
                <a_filter_balance type="2" value="0.25" />
                <a_feedback type="2" value="0.40" />
                <a_feg_depth type="2" value="0.50" />

                <a_env1_attack type="2" value="-6.5" />
                <a_env1_decay type="2" value="-1.5" />
                <a_env1_sustain type="2" value="0.80" />
                <a_env1_release type="2" value="-2.0" />
                <a_env2_attack type="2" value="-5.0" />
                <a_env2_decay type="2" value="-1.0" />
                <a_env2_sustain type="2" value="0.45" />
                <a_env2_release type="2" value="-2.5" />

                <a_lfo1_shape type="0" value="1" />
                <a_lfo1_rate type="2" value="1.5" />
                <a_lfo1_magnitude type="2" value="0.72" />
                <a_lfo1_phase type="2" value="0.25" />
                <a_lfo1_deform type="2" value="0.30" />
                <a_lfo1_unipolar type="1" value="1" />

                <b_osc1_type type="0" value="2" />
                <b_osc1_param0 type="2" value="0.44" />
                <b_osc1_octave type="0" value="1" />
                <b_level_o1 type="2" value="0.85" />
                <b_mute_o1 type="1" value="0" />
                <b_filter1_type type="0" value="12" />
                <b_filter1_cutoff type="2" value="24.0">
                  <modrouting source="9" depth="-18.0" muted="0" />
                </b_filter1_cutoff>
                <b_ws_type type="0" value="4" />
                <b_ws_drive type="2" value="6.0" />
                <b_fm_depth type="2" value="0.20" />

                <fx1_type type="0" value="9" />
                <fx1_p0 type="2" value="0.35" />
                <fx1_p1 type="2" value="0.60" />
                <fx1_p2 type="2" value="0.50" />
                <fx1_return type="2" value="0.55" />

                <fx2_type type="0" value="1" />
                <fx2_p0 type="2" value="0.40" />
                <fx2_p1 type="2" value="0.50" />
                <fx2_p2 type="2" value="0.70" />
                <fx2_return type="2" value="0.48" />

                <fx3_type type="0" value="5" />
                <fx3_p0 type="2" value="0.80" />
                <fx3_p1 type="2" value="0.45" />
                <fx3_p2 type="2" value="0.65" />
                <fx3_return type="2" value="0.60" />

                <fx5_type type="0" value="2" />
                <fx5_return type="2" value="0.70" />
              </parameters>
              <customcontroller>
                <entry i="0" b="0" value="0.75" name="Timbre" />
                <entry i="1" b="1" value="-0.50" name="Snap" />
                <entry i="7" b="0" value="1.00" name="OctMix" />
              </customcontroller>
              <modrouting>
                <entry source="35" destination="a_osc1_param0" depth="0.40" muted="0" scene="0" />
              </modrouting>
              <stepdata>
                <lfo steps="8" rate="2.0" loop_start="0" step0="0.5" step1="-0.5" step2="0.8" step3="0.0" />
              </stepdata>
              $wtTagB
            </patch>
        """.trimIndent()
    }

    @Test
    fun cat2MapsAllSurgeCategoriesWithoutCollapsingIntoPad() {
        assertEquals(20, Cat2.ORGAN.id)
        assertEquals(0, Cat2.NONE.id)

        val brass = Cat2.fromSurgeCategory("Brass")
        val poly = Cat2.fromSurgeCategory("Polysynths")
        val seq = Cat2.fromSurgeCategory("Sequences")
        assertEquals(Cat2.BRASS, brass)
        assertNotEquals(Cat2.PAD, brass)
        assertEquals(Cat2.POLY, poly)
        assertNotEquals(Cat2.PAD, poly)
        assertEquals(Cat2.SEQ, seq)
        assertNotEquals(Cat2.LEAD, seq)

        assertEquals(Cat2.CHORD, Cat2.fromSurgeCategory("Chords"))
        assertEquals(Cat2.WIND, Cat2.fromSurgeCategory("Winds"))
        assertEquals(Cat2.STRING, Cat2.fromSurgeCategory("Strings"))
        assertEquals(Cat2.ORGAN, Cat2.fromSurgeCategory("Organs"))
        assertEquals(Cat2.MPE, Cat2.fromSurgeCategory("MPE"))
        assertEquals(Cat2.PERC, Cat2.fromSurgeCategory("Percussion"))
        assertEquals(Cat2.SPLIT, Cat2.fromSurgeCategory("Splits"))
        assertEquals(Cat2.VOCAL, Cat2.fromSurgeCategory("Vocoder"))
        assertEquals(Cat2.BASS, Cat2.fromSurgeCategory("3rd Party/Kuro/Basses"))
        assertEquals(Cat2.POLY, Cat2.fromSurgeCategory("3rd Party", folderHint = "Polysynths"))
        assertEquals(Cat2.PAD, Cat2.fromSurgeCategory("Pads"))
        assertEquals(Cat2.INIT, Cat2.fromSurgeCategory("Templates/Init"))

        for (cat in Cat2.entries) {
            val legacy = cat.toLegacyCat()
            assertTrue("legacy cat out of 0..9: $cat -> $legacy", legacy in 0..9)
        }
    }

    @Test
    fun wavetableResolverIndexesRecursiveDirsAnd750TablesInMemory() {
        val tempRoot: File = Files.createTempDirectory("wt_idx_test").toFile()
        try {
            val subA = File(tempRoot, "Factory/Organ").apply { mkdirs() }
            val subB = File(tempRoot, "3rdParty/Vocal").apply { mkdirs() }
            val wtA = makeSineVawt(waveSize = 128, waveCount = 8, harmonicBase = 1)
            val wavB = makeMonoPcm16Wav(sampleRate = 44100, frames = 256)
            File(subA, "B3Waves.wt").writeBytes(wtA)
            File(subB, "Choir_Formant.wav").writeBytes(wavB)

            val resolver = WavetableResolver()
            val dirCount = resolver.indexDirectory(tempRoot)
            assertEquals(2, dirCount)

            val safMap = LinkedHashMap<String, ByteArray>(750)
            for (i in 0 until 750) {
                val base = makeSineVawt(waveSize = 64, waveCount = 2, harmonicBase = (i % 5) + 1)
                safMap["SurgePack/Bank${i / 50}/WT_Table_$i.wt"] = base
            }
            assertEquals(750, resolver.indexEntries(safMap))
            assertEquals(752, resolver.size)

            val byStem = resolver.resolveToVawt("B3Waves")
            assertNotNull(byStem)
            assertEquals(128, byStem!!.header.waveSize)
            assertEquals(8, byStem.header.waveCount)
            assertEquals(WavetableSourceKind.INDEX_RESOLVED, byStem.source)

            val bySuffix = resolver.find("Organ/B3Waves.wt")
            assertNotNull(bySuffix)
            val byHash = resolver.find(null, fnv1aHash = WavetableResolver.fnv1a32(wtA))
            assertNotNull(byHash)
            assertEquals("factory/organ/b3waves.wt", byHash!!.relativePath)

            val resolvedWav = resolver.resolveToVawt("choirformant")
            assertNotNull(resolvedWav)
            assertEquals(WavetableFormat.WAV, resolvedWav!!.format)
            assertNotNull(WavetableResolver.parseVawtHeader(resolvedWav.vawtBytes))

            val safHit = resolver.resolveToVawt("WT_Table_749")
            assertNotNull(safHit)
            assertEquals("surgepack/bank14/wt_table_749.wt", safHit!!.resolvedPath)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun parsesBinaryFpchSub3NestedModroutingAndSerializesExact16BUlp2() {
        val wtA1 = makeSineVawt(waveSize = 64, waveCount = 4, harmonicBase = 1)
        val wtB1 = makeZeroMagicWt(waveSize = 128, waveCount = 2, harmonicBase = 2)
        val xml = sampleDualScenePatchXml(wtRefA = "CyberTable")
        val sub3 = wrapSub3(
            xmlBytes = xml.toByteArray(Charsets.UTF_8),
            wtBlobs = arrayOf(wtA1, null, null, wtB1, null, null),
        )
        val fpchBytes = wrapSteinbergFpch("Cyber Brass", sub3)

        val importer = FxpImporter()
        val parsed = importer.importBytes(fpchBytes, fileNameHint = "Cyber Brass.fxp")

        // Meta, Cat2 & Surge -> SG2 SceneMode mapping (XML 2 -> SG2_SC_DUAL=1)
        assertEquals("Cyber Brass", parsed.meta.name)
        assertEquals("Surge Team", parsed.meta.author)
        assertEquals("Brass", parsed.meta.category)
        assertEquals(Cat2.BRASS, parsed.meta.cat2)
        assertEquals(SurgeSceneMode.DUAL, parsed.sceneMode)
        assertEquals(1, parsed.sceneMode.id)
        assertEquals(64, parsed.splitKey)
        assertEquals(44, parsed.sceneMix)

        // Surge XT osc_type -> SG2_* enum mapping
        assertEquals(2, parsed.sceneA.oscs[0].sg2Type) // wt (2) -> SG2_WTBL (2)
        assertEquals(6, parsed.sceneA.oscs[1].sg2Type) // FM3 (5) -> SG2_FM3 (6)
        assertEquals(1, parsed.sceneA.oscs[2].sg2Type) // modern (8) -> SG2_MODRN (1)
        assertEquals(5, parsed.sceneA.oscs[0].unisonVoices)
        assertEquals(3, parsed.sceneA.filter1.sg2Type) // OB-Xd 12 (11) -> SG2_FLT_OBXD (3)
        assertEquals(5, parsed.sceneA.filter2.sg2Type) // Surge 15 = Diode -> SG2_FLT_DIODE (5)
        assertEquals(2, parsed.sceneA.sg2WsType) // Surge 3 = Asym -> SG2_WS_ASYM (2)

        // Macros (CC 56..63) + signed100
        assertEquals(8, parsed.macros.size)
        assertEquals(56, parsed.macros[0].cc)
        assertEquals(75, parsed.macros[0].signed100)
        assertEquals(-50, parsed.macros[1].signed100)
        assertEquals(100, parsed.macros[7].signed100)

        // Nested <modrouting> inside parameter elements + Surge ms_* enum mapping
        // Order: a_osc2_param0 (src=28 -> MAC1), a_ws_drive (src=7 -> MODW, muted=1),
        //        a_filter1_cutoff (src=16 -> LFO1, src=12 -> FEG/ENV2),
        //        b_filter1_cutoff (src=9 -> VEL), top-level (src=35 -> MAC8)
        assertTrue(parsed.smatRoutes.size >= 6)
        assertEquals(FxpImporter.SM_SRC_MAC1, parsed.smatRoutes[0].src)
        assertEquals(FxpImporter.SM_DST_E1, parsed.smatRoutes[0].dst)
        assertEquals(FxpImporter.SM_SRC_MODW, parsed.smatRoutes[1].src)
        assertEquals(FxpImporter.SM_DST_FOLD, parsed.smatRoutes[1].dst)
        assertEquals(1, parsed.smatRoutes[1].flags and 1)
        assertEquals(FxpImporter.SM_SRC_LFO, parsed.smatRoutes[2].src)
        assertEquals(FxpImporter.SM_DST_CUT, parsed.smatRoutes[2].dst)
        assertEquals(FxpImporter.SM_SRC_ENV2, parsed.smatRoutes[3].src)
        assertEquals(FxpImporter.SM_DST_CUT, parsed.smatRoutes[3].dst)
        assertEquals(FxpImporter.SM_SRC_VEL, parsed.smatRoutes[4].src)
        assertEquals(FxpImporter.SM_DST_CUT2, parsed.smatRoutes[4].dst)
        assertEquals(FxpImporter.SM_SRC_MAC6 + 2, parsed.smatRoutes[5].src) // 35 = Macro8 -> SM_SRC_MAC8 (56)
        assertEquals(FxpImporter.SM_DST_SHP, parsed.smatRoutes[5].dst)

        // Embedded zero-magic .wt in Scene B normalized to 'vawt'
        assertEquals(2, parsed.wavetables.size)
        assertArrayEquals(wtA1, parsed.wavetables[0].vawtBytes)
        assertEquals("vawt", String(parsed.wavetables[1].vawtBytes, 0, 4, Charsets.US_ASCII))
        assertEquals(128, parsed.wavetables[1].waveSize)
        assertEquals(2, parsed.wavetables[1].waveCount)

        assertEquals(83, FxpImporter.OP_ED_CRV_PRESET_STREAM)
        assertEquals(84, FxpImporter.OP_ED_CRV_SURGE2_INSPECT)
        val transfers = parsed.edCrvOp83Transfers(track = 1)
        assertEquals(2, transfers.size)
        val t0 = transfers[0]
        assertEquals(83, t0.op)
        assertEquals(1, t0.track)
        // [28B prefix (wt_hash u32 LE + wt_name 24B) + vawtBytes]
        assertEquals(28 + wtA1.size, t0.streamPayload.size)
        val streamBb = ByteBuffer.wrap(t0.streamPayload).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(parsed.wavetables[0].fnv1aHash.toInt(), streamBb.getInt(0))
        assertArrayEquals(wtA1, t0.streamPayload.copyOfRange(28, t0.streamPayload.size))

        // sub == 2 Begin: [F0 7D 46 4C 63 | 83, 2, kind=2, arg0=(trk&3)|((sc&1)<<2)|((osc&3)<<3), lo7, mid7, hi7 | F7]
        assertEquals(13, t0.beginFrame.size)
        assertEquals(83.toByte(), t0.beginFrame[5])
        assertEquals(2.toByte(), t0.beginFrame[6])
        assertEquals(2.toByte(), t0.beginFrame[7]) // kind = 2 (WT_LOAD_BIND)
        assertEquals(1.toByte(), t0.beginFrame[8]) // arg0 = (1 & 3) | (0 << 2) | (0 << 3) = 1
        val beginTotal = (t0.beginFrame[9].toInt() and 0x7F) or
            ((t0.beginFrame[10].toInt() and 0x7F) shl 7) or
            ((t0.beginFrame[11].toInt() and 0x7F) shl 14)
        assertEquals(t0.streamPayload.size, beginTotal)

        // sub == 5 Bind Cached WT by Hash: [F0 7D 46 4C 63 | 83, 5, trk&3, sc&1, osc&3, h0..h4 | F7]
        val bind1 = parsed.wavetables[1].toEdCrvOp83CacheBindFrame(track = 2)
        assertEquals(16, bind1.size)
        assertEquals(83.toByte(), bind1[5])
        assertEquals(5.toByte(), bind1[6])
        assertEquals(2.toByte(), bind1[7]) // trk
        assertEquals(1.toByte(), bind1[8]) // scene B = 1
        assertEquals(0.toByte(), bind1[9]) // osc 0
        val reconstructedHash = (bind1[10].toLong() and 0x7FL) or
            ((bind1[11].toLong() and 0x7FL) shl 7) or
            ((bind1[12].toLong() and 0x7FL) shl 14) or
            ((bind1[13].toLong() and 0x7FL) shl 21) or
            ((bind1[14].toLong() and 0x0FL) shl 28)
        assertEquals(parsed.wavetables[1].fnv1aHash, reconstructedHash)

        // sub == 3 Chunk + sub == 4 Commit + <= 568B frame limit + 7-for-8 roundtrip
        assertTrue(t0.chunkFrames.isNotEmpty())
        assertEquals(t0.chunkFrames.size + 2, t0.packedSysExChunks.size)
        assertEquals(83.toByte(), t0.commitFrame[5])
        assertEquals(4.toByte(), t0.commitFrame[6])
        assertEquals(0.toByte(), t0.commitFrame[7])

        val reassembledWt = ByteArrayOutputStream()
        for ((idx, pkt) in t0.packedSysExChunks.withIndex()) {
            assertEquals(WorkstationSysEx.SYSEX_START, pkt[0])
            assertEquals(0x53.toByte(), pkt[5])
            assertEquals(WorkstationSysEx.SYSEX_END, pkt.last())
            assertTrue("SysEx frame exceeds 640B sx_frame cap: ${pkt.size}", pkt.size <= 570)
            for (i in 1 until pkt.lastIndex) {
                assertTrue("SysEx data byte must be 7-bit", (pkt[i].toInt() and 0x80) == 0)
            }
            if (pkt[6] == FxpImporter.OP83_SUB_CHUNK.toByte()) {
                val chunkIdx = (pkt[7].toInt() and 0x7F) or ((pkt[8].toInt() and 0x7F) shl 7)
                assertEquals(idx - 1, chunkIdx)
                val unpacked = WorkstationSysEx.unpack7Bit(pkt, offset = 9, packedLength = pkt.lastIndex - 9)
                reassembledWt.write(unpacked)
            }
        }
        assertArrayEquals(t0.streamPayload, reassembledWt.toByteArray())

        // Verify multi-chunk WT stream (> 490B raw -> 2 chunks: 490 + 62)
        val t1 = transfers[1]
        assertEquals(2, t1.chunkFrames.size)
        val t1Reassembled = ByteArrayOutputStream()
        for ((idx, pkt) in t1.chunkFrames.withIndex()) {
            assertEquals(idx, (pkt[7].toInt() and 0x7F) or ((pkt[8].toInt() and 0x7F) shl 7))
            assertTrue(pkt.size <= 570)
            t1Reassembled.write(WorkstationSysEx.unpack7Bit(pkt, offset = 9, packedLength = pkt.lastIndex - 9))
        }
        assertArrayEquals(t1.streamPayload, t1Reassembled.toByteArray())

        // Verify ulp2SysExFrames(track, importToLib) for ULP2_APPLY (kind=0) & ULP2_IMPORT_DISK_MEM (kind=1)
        val ulp2ApplyFrames = parsed.ulp2SysExFrames(track = 3, importToLib = false)
        assertEquals(83.toByte(), ulp2ApplyFrames[0][5])
        assertEquals(2.toByte(), ulp2ApplyFrames[0][6])
        assertEquals(0.toByte(), ulp2ApplyFrames[0][7]) // kind = 0
        assertEquals(3.toByte(), ulp2ApplyFrames[0][8]) // arg0 = track 3
        val ulp2ImportFrames = parsed.ulp2SysExFrames(track = 2, importToLib = true)
        assertEquals(1.toByte(), ulp2ImportFrames[0][7]) // kind = 1
        assertEquals(2.toByte(), ulp2ImportFrames[0][8]) // arg0 = track 2
        val ulp2Reassembled = ByteArrayOutputStream()
        for (pkt in ulp2ImportFrames) {
            if (pkt[6] == FxpImporter.OP83_SUB_CHUNK.toByte()) {
                ulp2Reassembled.write(WorkstationSysEx.unpack7Bit(pkt, offset = 9, packedLength = pkt.lastIndex - 9))
            }
        }
        assertArrayEquals(parsed.ulp2Bytes, ulp2Reassembled.toByteArray())

        // Exact 16B ul_ulp2_hdr_t + 80B ul_ulp1_rec_t + TLV stream verification
        val ulp2 = parsed.ulp2Bytes
        assertEquals("ULP2", String(ulp2, 0, 4, Charsets.US_ASCII))
        assertEquals("ULP1", String(ulp2, 16, 4, Charsets.US_ASCII))
        val decoded = FxpImporter.decodeUlp2(ulp2)
        assertEquals(1, decoded.version)
        assertEquals(53, decoded.engine)
        assertEquals(Cat2.BRASS.id, decoded.cat2)
        assertEquals(0, decoded.reserved)
        assertEquals(16 + 80 + decoded.payloadSize, ulp2.size)
        assertEquals(80, decoded.ulp1Base.size)
        assertEquals(53, decoded.engineId)
        assertEquals("CYBER BRASS", decoded.ulp1Name)

        val expectedFlags = ((Cat2.BRASS.id and 0x1F) shl 1) or
            FxpImporter.ULP2_FLG_HAS_SMAT or
            FxpImporter.ULP2_FLG_HAS_WT or
            FxpImporter.ULP2_FLG_HAS_SX2P
        assertEquals(expectedFlags, decoded.flags)
        assertEquals(setOf("META", "WTBL", "SMAT", "MODQ", "SX2P"), decoded.chunks.keys)

        // Exact C struct sizes from ul_preset_v2.h & ul_surge2_state.h
        val metaChunk = decoded.chunks["META"]!!
        assertEquals(79, metaChunk.size)
        assertEquals("Cyber Brass".length, metaChunk[0].toInt() and 0xFF)
        assertEquals(75, metaChunk[71].toInt()) // macro 0 signed100
        assertEquals(-50, metaChunk[72].toInt()) // macro 1 signed100

        val wtblChunk = decoded.chunks["WTBL"]!!
        assertEquals(1 + 2 * 30, wtblChunk.size)
        assertEquals(2, wtblChunk[0].toInt() and 0xFF)

        val smatChunk = decoded.chunks["SMAT"]!!
        assertEquals(1 + parsed.smatRoutes.size * 6, smatChunk.size)
        assertEquals(parsed.smatRoutes.size, smatChunk[0].toInt() and 0xFF)

        val modqChunk = decoded.chunks["MODQ"]!!
        assertEquals(14, modqChunk.size)
        assertEquals(0x83, modqChunk[5].toInt() and 0xFF) // valid mask bits 0, 1, 7

        val sx2pChunk = decoded.chunks["SX2P"]!!
        assertEquals(122, sx2pChunk.size) // sizeof(ul_sx2_cfg_t) = 4 + 2 * (3*11 + 26)
        assertEquals(2, sx2pChunk[0].toInt() and 0xFF) // version = 2
        assertEquals(1, sx2pChunk[1].toInt() and 0xFF) // SG2_SC_DUAL = 1
        assertEquals(64, sx2pChunk[2].toInt() and 0xFF) // split_key
        assertEquals(44, sx2pChunk[3].toInt() and 0xFF) // scene_mix
        assertEquals(2, sx2pChunk[4].toInt() and 0xFF) // Scene A Osc 1 = SG2_WTBL (2)
        assertEquals(6, sx2pChunk[4 + 11].toInt() and 0xFF) // Scene A Osc 2 = SG2_FM3 (6)
        assertEquals(1, sx2pChunk[4 + 22].toInt() and 0xFF) // Scene A Osc 3 = SG2_MODRN (1)

        // FBCh bank container + WavetableResolver lookup
        val resolver = WavetableResolver().apply {
            indexEntries(mapOf("Factory/Keys/CyberTable.wt" to wtA1))
        }
        val b64B = Base64.getEncoder().encodeToString(wtB1)
        val rawXml = sampleDualScenePatchXml(wtRefA = "CyberTable", embeddedBase64B = b64B)
        val fbchWrapped = wrapSteinbergFbch(rawXml.toByteArray(Charsets.UTF_8))
        val fromFbch = FxpImporter(resolver).importBytes(fbchWrapped)
        assertEquals(2, fromFbch.wavetables.size)
        assertEquals(WavetableSourceKind.INDEX_RESOLVED, fromFbch.wavetables[0].source)
        assertEquals(WavetableSourceKind.EMBEDDED, fromFbch.wavetables[1].source)
        assertArrayEquals(wtA1, fromFbch.wavetables[0].vawtBytes)
        assertEquals("vawt", String(fromFbch.wavetables[1].vawtBytes, 0, 4, Charsets.US_ASCII))
    }

    @Test
    fun extractsZeroMagicAndVawtSegmentsAfterClosingPatchTagAndBlocksXxe() {
        val wtZeroMagic = makeZeroMagicWt(waveSize = 64, waveCount = 3, harmonicBase = 2)
        val rawXml = sampleDualScenePatchXml(wtRefA = "AmenPolskaWT")
        val combined = rawXml.toByteArray(Charsets.UTF_8) + wtZeroMagic

        val parsed = FxpImporter().importBytes(combined)
        assertEquals(1, parsed.wavetables.size)
        assertEquals(WavetableSourceKind.EMBEDDED, parsed.wavetables[0].source)
        assertEquals(64, parsed.wavetables[0].waveSize)
        assertEquals(3, parsed.wavetables[0].waveCount)
        assertEquals("vawt", String(parsed.wavetables[0].vawtBytes, 0, 4, Charsets.US_ASCII))

        // Verify raw sample payload bytes match after header
        assertArrayEquals(
            wtZeroMagic.copyOfRange(4, wtZeroMagic.size),
            parsed.wavetables[0].vawtBytes.copyOfRange(4, parsed.wavetables[0].vawtBytes.size),
        )

        val xxeXml = """
            <?xml version="1.0"?>
            <!DOCTYPE patch [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <patch><meta name="&xxe;" category="Leads"/></patch>
        """.trimIndent().toByteArray(Charsets.UTF_8)
        try {
            FxpImporter().importBytes(xxeXml)
            fail("Expected XXE DOCTYPE to be rejected")
        } catch (_: Exception) {
            // Expected secure parser rejection
        }
    }
}
