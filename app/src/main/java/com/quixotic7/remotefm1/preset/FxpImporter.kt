// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.preset

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Surge XT scene mode aligned with `ul_surge2_state.h` (`SG2_SC_*`: `0=Single, 1=Dual, 2=KeySplit, 3=ChSplit`).
 * Note: Surge XML stores `0=Single, 1=KeySplit, 2=Dual, 3=ChSplit`, mapped via [fromSurgeXml].
 */
enum class SurgeSceneMode(val id: Int, val label: String) {
    SINGLE(0, "Single"),
    DUAL(1, "Dual"),
    KEY_SPLIT(2, "Key Split"),
    CHANNEL_SPLIT(3, "Channel Split");

    companion object {
        fun fromSurgeXml(raw: String?): SurgeSceneMode {
            val s = raw?.trim()?.lowercase().orEmpty()
            s.toIntOrNull()?.let { xmlId ->
                return when (xmlId) {
                    1 -> KEY_SPLIT
                    2 -> DUAL
                    3 -> CHANNEL_SPLIT
                    else -> SINGLE
                }
            }
            return when {
                s.contains("key") && s.contains("split") -> KEY_SPLIT
                s.contains("channel") || s.contains("chsplit") -> CHANNEL_SPLIT
                s.contains("dual") -> DUAL
                s.contains("split") -> KEY_SPLIT
                else -> SINGLE
            }
        }
    }
}

data class SurgeOscState(
    val oscIndex: Int, // 0..2
    val type: Int = 0, // Surge XML osc_type 0..11
    val sg2Type: Int = FxpImporter.mapSurgeOscToSg2(type), // SG2_* 0..11
    val active: Boolean = oscIndex == 0,
    val pitchSemi: Int = 0, // -48..48
    val fineCents: Int = 0, // -50..50
    val octave: Int = 0, // -3..3
    val unisonVoices: Int = 1, // 1..8
    val unisonDetune: Int = 0, // 0..127
    val level: Int = if (oscIndex == 0) 100 else 0, // 0..127
    val pan: Int = 0, // -64..63
    val mute: Boolean = oscIndex > 0,
    val solo: Boolean = false,
    val keytrack: Boolean = true,
    val retrigger: Boolean = false,
    val filterRoute: Int = 1, // 0=F1, 1=Both, 2=F2
    val params: IntArray = IntArray(7) { if (it == 0) 64 else 0 }, // param0..6 (0..127)
    val wavetableRef: String = "",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SurgeOscState) return false
        return oscIndex == other.oscIndex &&
            type == other.type &&
            sg2Type == other.sg2Type &&
            active == other.active &&
            pitchSemi == other.pitchSemi &&
            fineCents == other.fineCents &&
            octave == other.octave &&
            unisonVoices == other.unisonVoices &&
            unisonDetune == other.unisonDetune &&
            level == other.level &&
            pan == other.pan &&
            mute == other.mute &&
            solo == other.solo &&
            keytrack == other.keytrack &&
            retrigger == other.retrigger &&
            filterRoute == other.filterRoute &&
            wavetableRef == other.wavetableRef &&
            params.contentEquals(other.params)
    }

    override fun hashCode(): Int {
        var result = oscIndex
        result = 31 * result + type
        result = 31 * result + sg2Type
        result = 31 * result + active.hashCode()
        result = 31 * result + pitchSemi
        result = 31 * result + fineCents
        result = 31 * result + octave
        result = 31 * result + unisonVoices
        result = 31 * result + unisonDetune
        result = 31 * result + level
        result = 31 * result + pan
        result = 31 * result + mute.hashCode()
        result = 31 * result + solo.hashCode()
        result = 31 * result + keytrack.hashCode()
        result = 31 * result + retrigger.hashCode()
        result = 31 * result + filterRoute
        result = 31 * result + wavetableRef.hashCode()
        result = 31 * result + params.contentHashCode()
        return result
    }
}

data class SurgeFilterState(
    val type: Int = 0, // Surge XML fu_type
    val sg2Type: Int = FxpImporter.mapSurgeFilterToSg2(type), // SG2_FLT_* 0..10
    val subType: Int = 0,
    val cutoff: Int = 96, // 0..127
    val resonance: Int = 16, // 0..127
    val envDepth: Int = 0, // -64..63
)

data class SurgeAdsrState(
    val attack: Int = 8, // 0..127
    val decay: Int = 64, // 0..127
    val sustain: Int = 127, // 0..127
    val release: Int = 40, // 0..127
)

data class SurgeLfoState(
    val index: Int, // 0..2
    val shape: Int = 0,
    val rate: Int = 48, // 0..127
    val depth: Int = 0, // 0..127
    val phase: Int = 0, // 0..127
    val deform: Int = 64, // 0..127
    val unipolar: Boolean = false,
)

data class SurgeSceneState(
    val sceneIndex: Int, // 0=A, 1=B
    val active: Boolean = sceneIndex == 0,
    val oscs: List<SurgeOscState> = List(3) { SurgeOscState(it) },
    val fmRouting: Int = 0, // 0=Off, 1=2->1, 2=3->2, 3=Ring/2+3->1
    val fmDepth: Int = 0, // 0..127
    val ring12: Int = 0, // 0..127
    val ring23: Int = 0, // 0..127
    val noiseLevel: Int = 0, // 0..127
    val noiseColor: Int = 64, // 0..127 (0=dark, 64=white, 127=bright)
    val wsType: Int = 0, // Surge XML ws_type
    val sg2WsType: Int = FxpImporter.mapSurgeWsToSg2(wsType), // SG2_WS_* 0..5
    val wsDrive: Int = 0, // 0..127
    val feedback: Int = 0, // 0..127
    val filterConfig: Int = 0, // 0..7
    val filter1: SurgeFilterState = SurgeFilterState(type = 1, cutoff = 100, resonance = 18),
    val filter2: SurgeFilterState = SurgeFilterState(type = 0, cutoff = 90, resonance = 16),
    val filterBalance: Int = 0, // -64..63
    val f2OffsetMode: Boolean = false,
    val fegDepth: Int = 0, // -64..63
    val aeg: SurgeAdsrState = SurgeAdsrState(),
    val feg: SurgeAdsrState = SurgeAdsrState(attack = 4, decay = 56, sustain = 48, release = 36),
    val lfos: List<SurgeLfoState> = List(3) { SurgeLfoState(it) },
    val pitchSemi: Int = 0, // -48..48
    val drift: Int = 0, // 0..127
)

data class SurgeFxSlotState(
    val slotIndex: Int, // 0..7 (fx1..fx8)
    val surgeType: Int = 0,
    val itType: Int = 0, // FrankenLucca IT_* ID
    val a: Int = 64,
    val b: Int = 64,
    val c: Int = 64,
    val mix: Int = 0,
)

data class SurgeMacroState(
    val index: Int, // 0..7 -> CC 56..63
    val cc: Int = 56 + index,
    val name: String = "M${index + 1}",
    val value: Int = 64, // 0..127 UI value
    val signed100: Int = 0, // -100..100 for ul_mac_v / ULP2 META & MODQ
    val bipolar: Boolean = false,
    val present: Boolean = false,
)

/** FrankenLucca `ul_ulp2_smat_ent_t` (6 bytes: `src, dst, curve, pol, amt, flags`). */
data class SmatRouteEntry(
    val slotIndex: Int,
    val src: Int,
    val dst: Int,
    val amt: Int, // -100..100
    val curve: Int = 0, // SM_CRV_LIN..STEP
    val pol: Int = 0, // SM_POL_BI..GATE
    val flags: Int = 0, // bit 0: SM_FLG_BYPASS
)

data class SurgeStepSeqState(
    val steps: Int = 16,
    val rate: Int = 64,
    val flags: Int = 0,
    val values: IntArray = IntArray(16), // -100..100
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SurgeStepSeqState) return false
        return steps == other.steps && rate == other.rate && flags == other.flags && values.contentEquals(other.values)
    }

    override fun hashCode(): Int {
        var result = steps
        result = 31 * result + rate
        result = 31 * result + flags
        result = 31 * result + values.contentHashCode()
        return result
    }
}

/** Wavetable payload associated with `(scene, osc)` ready for `WTBL` and `ED_CRV op 128`. */
data class SurgeWavetableEntry(
    val scene: Int, // 0=A, 1=B
    val osc: Int, // 0..2
    val refName: String,
    val source: WavetableSourceKind,
    val format: WavetableFormat?,
    val vawtBytes: ByteArray,
    val waveSize: Int,
    val waveCount: Int,
    val flags: Int,
    val fnv1aHash: Long,
    val resolvedPath: String = "",
) {
    /** Canonical 23-char wavetable name for `ul_ulp2_wtbl_ent_t.wt_name[24]`. */
    val firmwareShortName: String
        get() = refName.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.')
            .trim()
            .ifEmpty { "S${if (scene == 0) 'A' else 'B'}_OSC${osc + 1}" }
            .take(23)

    /**
     * Builds an `ED_CRV op 83 sub 5` (`[83, 5, trk, scene, osc, h0..h4]`) cache-probe SysEx frame
     * to bind an already-cached wavetable by its 32-bit FNV-1a hash before streaming `.wt` bytes.
     */
    fun toEdCrvOp83CacheBindFrame(track: Int = 0): ByteArray =
        FxpImporter.buildOp83CacheBindFrame(
            track = track,
            scene = scene,
            osc = osc,
            wtHash = fnv1aHash,
        )

    /**
     * Packages `[wt_hash: u32 LE][wt_name: 24B null-padded ASCII][vawtBytes]` into `ED_CRV op 83`
     * (`0x53`) `WT_LOAD_BIND` (`kind = 2`) Begin (`2`) / Chunk (`3`, <= 490B raw, 7-for-8 packed) / Commit (`4`)
     * SysEx frames matching `editor_crv.c` (`ed_crv_v250_op83`) byte-for-byte.
     */
    fun toEdCrvOp83Transfer(track: Int = 0, targetSlot: Int = scene * 3 + osc): EdCrvOp83Transfer {
        val safeTrk = track.coerceIn(0, 3)
        val safeScene = scene.coerceIn(0, 1)
        val safeOsc = osc.coerceIn(0, 2)
        val streamBuf = ByteArray(28 + vawtBytes.size)
        val bb = ByteBuffer.wrap(streamBuf).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0, fnv1aHash.toInt())
        FxpImporter.writeFixedCStringPublic(streamBuf, 4, 24, firmwareShortName)
        System.arraycopy(vawtBytes, 0, streamBuf, 28, vawtBytes.size)

        val arg0 = (safeTrk and 3) or ((safeScene and 1) shl 2) or ((safeOsc and 3) shl 3)
        val frames = FxpImporter.buildOp83StreamFrames(
            kind = FxpImporter.OP83_KIND_WT_LOAD_BIND,
            arg0 = arg0,
            payload = streamBuf,
            label = firmwareShortName,
        )
        val beginFrame = frames.first()
        val commitFrame = frames.last()
        val chunkFrames = frames.subList(1, frames.size - 1)
        return EdCrvOp83Transfer(
            op = FxpImporter.OP_ED_CRV_PRESET_STREAM,
            track = safeTrk,
            slot = targetSlot,
            scene = safeScene,
            osc = safeOsc,
            name = refName,
            vawtBytes = vawtBytes,
            streamPayload = streamBuf,
            cacheBindFrame = toEdCrvOp83CacheBindFrame(safeTrk),
            beginFrame = beginFrame,
            chunkFrames = chunkFrames,
            commitFrame = commitFrame,
            packedSysExChunks = frames,
        )
    }

    fun toEdCrvOp128Transfer(track: Int = 0, targetSlot: Int = scene * 3 + osc): EdCrvOp83Transfer =
        toEdCrvOp83Transfer(track = track, targetSlot = targetSlot)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SurgeWavetableEntry) return false
        return scene == other.scene &&
            osc == other.osc &&
            refName == other.refName &&
            source == other.source &&
            format == other.format &&
            waveSize == other.waveSize &&
            waveCount == other.waveCount &&
            flags == other.flags &&
            fnv1aHash == other.fnv1aHash &&
            resolvedPath == other.resolvedPath &&
            vawtBytes.contentEquals(other.vawtBytes)
    }

    override fun hashCode(): Int {
        var result = scene
        result = 31 * result + osc
        result = 31 * result + refName.hashCode()
        result = 31 * result + source.hashCode()
        result = 31 * result + (format?.hashCode() ?: 0)
        result = 31 * result + waveSize
        result = 31 * result + waveCount
        result = 31 * result + flags
        result = 31 * result + fnv1aHash.hashCode()
        result = 31 * result + resolvedPath.hashCode()
        result = 31 * result + vawtBytes.contentHashCode()
        return result
    }
}

data class EdCrvOp83Transfer(
    val op: Int,
    val track: Int,
    val slot: Int,
    val scene: Int,
    val osc: Int,
    val name: String,
    val vawtBytes: ByteArray,
    val streamPayload: ByteArray,
    val cacheBindFrame: ByteArray,
    val beginFrame: ByteArray,
    val chunkFrames: List<ByteArray>,
    val commitFrame: ByteArray,
    val packedSysExChunks: List<ByteArray>,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EdCrvOp83Transfer) return false
        return op == other.op &&
            track == other.track &&
            slot == other.slot &&
            scene == other.scene &&
            osc == other.osc &&
            name == other.name &&
            vawtBytes.contentEquals(other.vawtBytes) &&
            streamPayload.contentEquals(other.streamPayload) &&
            cacheBindFrame.contentEquals(other.cacheBindFrame) &&
            beginFrame.contentEquals(other.beginFrame) &&
            commitFrame.contentEquals(other.commitFrame) &&
            packedSysExChunks.size == other.packedSysExChunks.size &&
            packedSysExChunks.indices.all { packedSysExChunks[it].contentEquals(other.packedSysExChunks[it]) }
    }

    override fun hashCode(): Int {
        var result = op
        result = 31 * result + track
        result = 31 * result + slot
        result = 31 * result + scene
        result = 31 * result + osc
        result = 31 * result + name.hashCode()
        result = 31 * result + vawtBytes.contentHashCode()
        result = 31 * result + streamPayload.contentHashCode()
        result = 31 * result + cacheBindFrame.contentHashCode()
        result = 31 * result + beginFrame.contentHashCode()
        result = 31 * result + commitFrame.contentHashCode()
        return result
    }
}

typealias EdCrvOp128Transfer = EdCrvOp83Transfer

data class SurgeMeta(
    val name: String,
    val author: String,
    val category: String,
    val comment: String,
    val cat2: Cat2,
)

data class ImportedSurgePatch(
    val meta: SurgeMeta,
    val sceneMode: SurgeSceneMode,
    val splitKey: Int,
    val sceneMix: Int, // 0..127
    val character: Int, // 0..2
    val polyLimit: Int, // 1..64
    val sceneA: SurgeSceneState,
    val sceneB: SurgeSceneState,
    val fxSlots: List<SurgeFxSlotState>,
    val fxSends: IntArray, // [DIST, CHOR, DLY, REV] 0..127
    val macros: List<SurgeMacroState>, // 8 macros (CC 56..63)
    val smatRoutes: List<SmatRouteEntry>, // up to 40 SMAT routes
    val stepSeq: SurgeStepSeqState,
    val wavetables: List<SurgeWavetableEntry>,
    val ulp2Bytes: ByteArray,
) {
    /**
     * Returns `ED_CRV op 83` Begin (`2`) / Chunk (`3`) / Commit (`4`) SysEx frames for [ulp2Bytes]:
     * - `importToLib = false` -> `kind = 0` (`ULP2_APPLY` directly to [track])
     * - `importToLib = true` -> `kind = 1` (`ULP2_IMPORT_DISK_MEM` + apply to [track])
     */
    fun ulp2SysExFrames(track: Int = 0, importToLib: Boolean = false): List<ByteArray> =
        FxpImporter.buildOp83StreamFrames(
            kind = if (importToLib) FxpImporter.OP83_KIND_ULP2_IMPORT_MEM else FxpImporter.OP83_KIND_ULP2_APPLY,
            arg0 = track.coerceIn(0, 3),
            payload = ulp2Bytes,
            label = meta.name,
        )

    /** Returns all resolved/extracted `.wt` payloads packaged as `[28B prefix + wtBytes]` `op 83` transfers. */
    fun edCrvOp83Transfers(track: Int = 0): List<EdCrvOp83Transfer> =
        wavetables.filter { it.vawtBytes.isNotEmpty() }
            .mapIndexed { idx, wt -> wt.toEdCrvOp83Transfer(track = track, targetSlot = idx) }

    fun edCrvOp128Transfers(track: Int = 0): List<EdCrvOp83Transfer> = edCrvOp83Transfers(track)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ImportedSurgePatch) return false
        return meta == other.meta &&
            sceneMode == other.sceneMode &&
            splitKey == other.splitKey &&
            sceneMix == other.sceneMix &&
            character == other.character &&
            polyLimit == other.polyLimit &&
            sceneA == other.sceneA &&
            sceneB == other.sceneB &&
            fxSlots == other.fxSlots &&
            fxSends.contentEquals(other.fxSends) &&
            macros == other.macros &&
            smatRoutes == other.smatRoutes &&
            stepSeq == other.stepSeq &&
            wavetables == other.wavetables &&
            ulp2Bytes.contentEquals(other.ulp2Bytes)
    }

    override fun hashCode(): Int {
        var result = meta.hashCode()
        result = 31 * result + sceneMode.hashCode()
        result = 31 * result + splitKey
        result = 31 * result + sceneMix
        result = 31 * result + character
        result = 31 * result + polyLimit
        result = 31 * result + sceneA.hashCode()
        result = 31 * result + sceneB.hashCode()
        result = 31 * result + fxSlots.hashCode()
        result = 31 * result + fxSends.contentHashCode()
        result = 31 * result + macros.hashCode()
        result = 31 * result + smatRoutes.hashCode()
        result = 31 * result + stepSeq.hashCode()
        result = 31 * result + wavetables.hashCode()
        result = 31 * result + ulp2Bytes.contentHashCode()
        return result
    }
}

/** Decoded `ULP2` binary container view matching `ul_preset_v2.h` (`16B ul_ulp2_hdr_t` + `80B ul_ulp1_rec_t` + TLV). */
data class DecodedUlp2(
    val version: Int,
    val flags: Int,
    val engine: Int,
    val cat2: Int,
    val reserved: Int,
    val payloadSize: Int,
    val ulp1Base: ByteArray,
    val chunks: Map<String, ByteArray>,
) {
    val engineId: Int get() = ulp1Base[4].toInt() and 0xFF
    val ulp1Name: String
        get() {
            var end = 68
            while (end < 80 && ulp1Base[end] != 0.toByte()) end++
            return String(ulp1Base, 68, end - 68, Charsets.US_ASCII)
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedUlp2) return false
        return version == other.version &&
            flags == other.flags &&
            engine == other.engine &&
            cat2 == other.cat2 &&
            reserved == other.reserved &&
            payloadSize == other.payloadSize &&
            ulp1Base.contentEquals(other.ulp1Base) &&
            chunks.keys == other.chunks.keys &&
            chunks.all { (k, v) -> other.chunks[k]?.contentEquals(v) == true }
    }

    override fun hashCode(): Int {
        var result = version
        result = 31 * result + flags
        result = 31 * result + engine
        result = 31 * result + cat2
        result = 31 * result + reserved
        result = 31 * result + payloadSize
        result = 31 * result + ulp1Base.contentHashCode()
        return result
    }
}

/**
 * Real-time Surge XT `.fxp` (Steinberg `CcnK`/`FPCh`/`FBCh` + `sub3` binary or raw `<patch>` XML)
 * importer and `ULP2` binary serializer aligned byte-for-byte with `ul_preset_v2.h` and `ul_surge2_state.h`.
 */
class FxpImporter(
    private val wavetableResolver: WavetableResolver = WavetableResolver(),
) {
    fun importBytes(
        bytes: ByteArray,
        fileNameHint: String = "",
        folderHint: String = "",
    ): ImportedSurgePatch {
        require(bytes.isNotEmpty()) { "Empty .fxp payload" }

        val extracted = unwrapContainer(bytes, depth = 0)
        val doc = parseXmlSecure(extracted.xmlBytes)
        val root = doc.documentElement
        require(root.tagName == "patch") { "Expected <patch> root element, got <${root.tagName}>" }

        val params = readParametersMap(root)
        val metaEl = firstChildElement(root, "meta")
        val rawName = metaEl?.getAttribute("name")?.trim().orEmpty()
            .ifEmpty { extracted.prgName }
            .ifEmpty { fileNameHint.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.') }
            .ifEmpty { "SURGE PATCH" }
        val rawAuthor = metaEl?.getAttribute("author")?.trim().orEmpty()
        val rawCategory = metaEl?.getAttribute("category")?.trim().orEmpty()
        val rawComment = metaEl?.getAttribute("comment")?.trim().orEmpty()
        val cat2 = Cat2.fromSurgeCategory(rawCategory, folderHint)

        val sceneMode = SurgeSceneMode.fromSurgeXml(params["scene_mode"])
        val splitKey = paramInt(params["splitkey"], 60).coerceIn(0, 127)
        val sceneMix = paramNorm01To127(params["scene_mix"], defaultVal = 64)
        val character = paramInt(params["character"], 1).coerceIn(0, 2)
        val polyLimit = paramInt(params["polylimit"], 16).coerceIn(1, 64)

        val xmlWtRefs = readXmlWavetableInfo(root)
        val sceneA = parseScene(0, "a_", params, xmlWtRefs, active = true)
        val hasSceneBParams = params.keys.any { it.startsWith("b_") }
        val sceneBActive = sceneMode != SurgeSceneMode.SINGLE || hasSceneBParams
        val sceneB = parseScene(1, "b_", params, xmlWtRefs, active = sceneBActive)

        val fxSlots = parseFxSlots(params)
        val fxSends = computeMasterSends(fxSlots, params)
        val macros = parseMacros(root)
        val stepSeq = parseStepSeq(root, params)
        val smatRoutes = parseModRouting(root, sceneA, sceneB, stepSeq)

        val resolvedWavetables = resolveWavetables(
            sceneA = sceneA,
            sceneB = sceneB,
            sub3Blobs = extracted.sub3WtBlobs,
            trailingVawtBlobs = extracted.trailingVawtBlobs,
            xmlBlobs = xmlWtRefs,
        )

        val meta = SurgeMeta(
            name = rawName,
            author = rawAuthor,
            category = rawCategory,
            comment = rawComment,
            cat2 = cat2,
        )

        val ulp2 = serializeUlp2(
            meta = meta,
            sceneMode = sceneMode,
            splitKey = splitKey,
            sceneMix = sceneMix,
            sceneA = sceneA,
            sceneB = sceneB,
            fxSlots = fxSlots,
            fxSends = fxSends,
            macros = macros,
            smatRoutes = smatRoutes,
            stepSeq = stepSeq,
            wavetables = resolvedWavetables,
        )

        return ImportedSurgePatch(
            meta = meta,
            sceneMode = sceneMode,
            splitKey = splitKey,
            sceneMix = sceneMix,
            character = character,
            polyLimit = polyLimit,
            sceneA = sceneA,
            sceneB = sceneB,
            fxSlots = fxSlots,
            fxSends = fxSends,
            macros = macros,
            smatRoutes = smatRoutes,
            stepSeq = stepSeq,
            wavetables = resolvedWavetables,
            ulp2Bytes = ulp2,
        )
    }

    private data class UnwrappedFxp(
        val xmlBytes: ByteArray,
        val prgName: String,
        val sub3WtBlobs: Map<Pair<Int, Int>, ByteArray>,
        val trailingVawtBlobs: List<ByteArray>,
    )

    private data class XmlWtInfo(
        val refName: String = "",
        val embeddedVawt: ByteArray? = null,
        val format: WavetableFormat? = null,
    )

    private fun unwrapContainer(bytes: ByteArray, depth: Int): UnwrappedFxp {
        require(depth <= 4) { "Nested .fxp container depth exceeded" }

        if (bytes.size >= 60 && matchesAscii(bytes, 0, "CcnK")) {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
            val fxMagic = String(bytes, 8, 4, Charsets.US_ASCII)
            when (fxMagic) {
                "FPCh" -> {
                    val prgName = readNullTerminatedAscii(bytes, 28, 28)
                    val chunkSize = bb.getInt(56).toLong() and 0xFFFFFFFFL
                    val chunkStart = 60
                    require(chunkStart <= bytes.size && chunkSize > 0L) { "Invalid FPCh chunk header" }
                    val avail = bytes.size - chunkStart
                    val safeLen = minOf(chunkSize, avail.toLong()).toInt()
                    val chunk = bytes.copyOfRange(chunkStart, chunkStart + safeLen)
                    if (chunk.size >= 12 && matchesAscii(chunk, 0, "CcnK")) {
                        return unwrapContainer(chunk, depth + 1)
                    }
                    return unwrapSurgePayload(chunk, prgName)
                }
                "FBCh" -> {
                    require(bytes.size >= 160) { "Truncated FBCh bank container" }
                    val chunkSize = bb.getInt(156).toLong() and 0xFFFFFFFFL
                    val chunkStart = 160
                    require(chunkSize > 0L && chunkStart < bytes.size) { "Invalid FBCh chunk header" }
                    val safeLen = minOf(chunkSize, (bytes.size - chunkStart).toLong()).toInt()
                    val chunk = bytes.copyOfRange(chunkStart, chunkStart + safeLen)
                    if (chunk.size >= 12 && matchesAscii(chunk, 0, "CcnK")) {
                        return unwrapContainer(chunk, depth + 1)
                    }
                    return unwrapSurgePayload(chunk, "")
                }
                else -> throw IllegalArgumentException("Unsupported Steinberg FXP magic: $fxMagic (expected FPCh/FBCh)")
            }
        }
        return unwrapSurgePayload(bytes, "")
    }

    private fun unwrapSurgePayload(payload: ByteArray, prgName: String): UnwrappedFxp {
        if (payload.size >= 32 && matchesAscii(payload, 0, "sub3")) {
            val le = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
            var xmlSize = le.getInt(4).toLong() and 0xFFFFFFFFL
            var order = ByteOrder.LITTLE_ENDIAN
            val remain = (payload.size - 32).toLong()
            if (xmlSize == 0L || xmlSize > remain) {
                val be = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
                val swapped = be.getInt(4).toLong() and 0xFFFFFFFFL
                if (swapped in 1L..remain) {
                    xmlSize = swapped
                    order = ByteOrder.BIG_ENDIAN
                }
            }
            require(xmlSize in 1L..remain) { "Invalid Surge sub3 xmlsize=$xmlSize" }
            val ordered = ByteBuffer.wrap(payload).order(order)
            val wtSizes = IntArray(6) { i ->
                (ordered.getInt(8 + i * 4).toLong() and 0xFFFFFFFFL).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            }
            val xmlStart = 32
            val xmlEnd = xmlStart + xmlSize.toInt()
            val xmlBytes = trimTrailingNulls(payload.copyOfRange(xmlStart, xmlEnd))

            val wtMap = LinkedHashMap<Pair<Int, Int>, ByteArray>()
            var pos = xmlEnd
            for (scene in 0..1) {
                for (osc in 0..2) {
                    val sz = wtSizes[scene * 3 + osc]
                    if (sz > 0 && pos + sz <= payload.size) {
                        val slice = payload.copyOfRange(pos, pos + sz)
                        WavetableResolver.normalizeToVawt(slice)?.let { normalized ->
                            wtMap[scene to osc] = normalized
                        }
                        pos += sz
                    }
                }
            }
            val trailing = if (wtMap.isEmpty() && pos < payload.size) {
                WavetableResolver.extractRawVawtSegments(payload, pos, payload.size)
            } else {
                emptyList()
            }
            return UnwrappedFxp(xmlBytes, prgName, wtMap, trailing)
        }

        // Raw XML or XML + trailing 'vawt' / zero-magic .wt segments following </patch>
        val patchClose = indexOfAscii(payload, "</patch>")
        return if (patchClose >= 0) {
            val xmlEnd = patchClose + "</patch>".length
            val xmlStart = indexOfAscii(payload, "<?xml").takeIf { it in 0 until xmlEnd }
                ?: indexOfAscii(payload, "<patch").takeIf { it in 0 until xmlEnd }
                ?: 0
            val xmlBytes = payload.copyOfRange(xmlStart, xmlEnd)
            val trailing = if (xmlEnd < payload.size) {
                WavetableResolver.extractRawVawtSegments(payload, xmlEnd, payload.size)
            } else {
                emptyList()
            }
            UnwrappedFxp(xmlBytes, prgName, emptyMap(), trailing)
        } else {
            UnwrappedFxp(trimTrailingNulls(payload), prgName, emptyMap(), emptyList())
        }
    }

    private fun parseXmlSecure(xmlBytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            isXIncludeAware = false
            setExpandEntityReferences(false)
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "") }
            runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "") }
        }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
        val start = if (xmlBytes.size >= 3 &&
            xmlBytes[0] == 0xEF.toByte() &&
            xmlBytes[1] == 0xBB.toByte() &&
            xmlBytes[2] == 0xBF.toByte()
        ) 3 else 0
        return builder.parse(ByteArrayInputStream(xmlBytes, start, xmlBytes.size - start))
    }

    private fun readParametersMap(root: Element): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        val paramsEl = firstChildElement(root, "parameters") ?: return map
        val children = paramsEl.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType != Node.ELEMENT_NODE) continue
            val el = n as Element
            val valAttr = el.getAttribute("value")
            if (valAttr.isNotEmpty()) {
                map[el.tagName] = valAttr
            } else if (el.textContent.isNotBlank()) {
                map[el.tagName] = el.textContent.trim()
            }
        }
        return map
    }

    private fun readXmlWavetableInfo(root: Element): Map<Pair<Int, Int>, XmlWtInfo> {
        val out = LinkedHashMap<Pair<Int, Int>, XmlWtInfo>()
        fun record(scene: Int, osc: Int, ref: String, blobText: String?) {
            val key = scene.coerceIn(0, 1) to osc.coerceIn(0, 2)
            val decoded = blobText?.let { WavetableResolver.decodeEmbeddedBlob(it) }
            val prev = out[key]
            out[key] = XmlWtInfo(
                refName = ref.ifBlank { prev?.refName.orEmpty() },
                embeddedVawt = decoded?.second ?: prev?.embeddedVawt,
                format = decoded?.first ?: prev?.format,
            )
        }

        val stack = ArrayDeque<Element>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val el = stack.removeLast()
            val tag = el.tagName.lowercase()
            if (tag == "wavetable" || tag == "wt") {
                val sc = el.getAttribute("scene").let {
                    when (it.lowercase()) {
                        "b", "1" -> 1
                        else -> 0
                    }
                }
                val osc = el.getAttribute("osc").toIntOrNull()
                    ?: el.getAttribute("i").toIntOrNull()
                    ?: 0
                val ref = el.getAttribute("path").ifBlank { el.getAttribute("name") }
                    .ifBlank { el.getAttribute("wavetable") }
                val blob = el.getAttribute("data").ifBlank { el.textContent }
                record(sc, osc, ref, blob)
            } else if (tag.endsWith("_wt") || tag.endsWith("_wavetable")) {
                val sc = if (tag.startsWith("b_")) 1 else 0
                val osc = when {
                    tag.contains("osc1") -> 0
                    tag.contains("osc2") -> 1
                    tag.contains("osc3") -> 2
                    else -> 0
                }
                val ref = el.getAttribute("path").ifBlank { el.getAttribute("name") }
                    .ifBlank { el.getAttribute("value") }
                val blob = el.getAttribute("data").ifBlank { el.textContent }
                record(sc, osc, ref, blob)
            } else if (tag == "osc") {
                val sc = if (el.getAttribute("scene").lowercase() in setOf("b", "1")) 1 else 0
                val osc = el.getAttribute("index").toIntOrNull() ?: el.getAttribute("i").toIntOrNull() ?: 0
                val ref = el.getAttribute("wt_path").ifBlank { el.getAttribute("wt_name") }
                    .ifBlank { el.getAttribute("wavetable") }
                val blob = el.getAttribute("data").ifBlank { el.textContent }
                if (ref.isNotBlank() || blob.isNotBlank()) {
                    record(sc, osc, ref, blob)
                }
            } else {
                val wtAttr = el.getAttribute("wt_path").ifBlank { el.getAttribute("wt_name") }
                    .ifBlank { el.getAttribute("wavetable") }
                if (wtAttr.isNotBlank() && (tag.contains("osc1") || tag.contains("osc2") || tag.contains("osc3"))) {
                    val sc = if (tag.startsWith("b_")) 1 else 0
                    val osc = when {
                        tag.contains("osc1") -> 0
                        tag.contains("osc2") -> 1
                        else -> 2
                    }
                    record(sc, osc, wtAttr, null)
                }
            }

            val children = el.childNodes
            for (i in 0 until children.length) {
                val n = children.item(i)
                if (n.nodeType == Node.ELEMENT_NODE) stack.addLast(n as Element)
            }
        }
        return out
    }

    private fun parseScene(
        sceneIndex: Int,
        prefix: String,
        params: Map<String, String>,
        xmlWtRefs: Map<Pair<Int, Int>, XmlWtInfo>,
        active: Boolean,
    ): SurgeSceneState {
        val oscs = (0..2).map { oi ->
            val onum = oi + 1
            val op = "${prefix}osc${onum}_"
            val type = paramInt(params["${op}type"], 0).coerceIn(0, 11)
            val sg2Type = mapSurgeOscToSg2(type)
            val rawPitch = paramFloat(params["${op}pitch"], 0f)
            val pitchSemi = rawPitch.roundToInt().coerceIn(-48, 48)
            val fineAttr = params["${op}fine"] ?: params["${op}detune"]
            val fineCents = if (fineAttr != null) {
                paramFloat(fineAttr, 0f).let { f ->
                    if (abs(f) <= 1f) (f * 50f).roundToInt() else f.roundToInt()
                }.coerceIn(-50, 50)
            } else {
                ((rawPitch - pitchSemi) * 100f).roundToInt().coerceIn(-50, 50)
            }
            val octave = paramInt(params["${op}octave"], 0).coerceIn(-3, 3)
            val uniVoices = paramInt(params["${op}unison_voices"], 1).coerceIn(1, 8)
            val uniDetune = paramNorm01To127(params["${op}unison_detune"], 12)
            val level = paramNorm01To127(params["${prefix}level_o$onum"], if (oi == 0) 127 else 0)
            val pan = paramBipolarToSigned64(params["${prefix}pan_o$onum"], 0)
            val mute = paramBool(params["${prefix}mute_o$onum"], defaultVal = oi > 0)
            val solo = paramBool(params["${prefix}solo_o$onum"], defaultVal = false)
            val keytrack = paramBool(params["${op}keytrack"], defaultVal = true)
            val retrigger = paramBool(params["${op}retrigger"], defaultVal = false)
            val filterRoute = paramInt(params["${prefix}route_o$onum"], 1).coerceIn(0, 2)
            val pArr = IntArray(7) { pi ->
                val raw = params["${op}param$pi"]
                if (raw == null) {
                    if (pi == 0) 64 else 0
                } else {
                    val f = raw.toFloatOrNull() ?: 0f
                    if (f < 0f) {
                        ((f.coerceIn(-1f, 1f) + 1f) * 0.5f * 127f).roundToInt().coerceIn(0, 127)
                    } else if (f > 1f) {
                        ((f / 100f).coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
                    } else {
                        (f * 127f).roundToInt().coerceIn(0, 127)
                    }
                }
            }
            val wtRef = params["${op}wt"]?.takeIf { it.isNotBlank() }
                ?: params["${op}wavetable"]?.takeIf { it.isNotBlank() }
                ?: xmlWtRefs[sceneIndex to oi]?.refName.orEmpty()
            val oscActive = !mute && level > 0
            SurgeOscState(
                oscIndex = oi,
                type = type,
                sg2Type = sg2Type,
                active = oscActive,
                pitchSemi = pitchSemi,
                fineCents = fineCents,
                octave = octave,
                unisonVoices = uniVoices,
                unisonDetune = uniDetune,
                level = level,
                pan = pan,
                mute = mute,
                solo = solo,
                keytrack = keytrack,
                retrigger = retrigger,
                filterRoute = filterRoute,
                params = pArr,
                wavetableRef = wtRef,
            )
        }

        val fmRouting = paramInt(params["${prefix}fm_switch"], 0).coerceIn(0, 3)
        val fmDepth = paramNorm01To127(params["${prefix}fm_depth"], 0)
        val ring12 = paramNorm01To127(params["${prefix}level_ring_12"], 0)
        val ring23 = paramNorm01To127(params["${prefix}level_ring_23"], 0)
        val noiseLevel = paramNorm01To127(params["${prefix}level_noise"], 0)
        val noiseColor = paramBipolarTo127(params["${prefix}noise_color"], 64)
        val wsType = paramInt(params["${prefix}ws_type"], 0).coerceIn(0, 15)
        val sg2WsType = mapSurgeWsToSg2(wsType)
        val wsDrive = run {
            val raw = params["${prefix}ws_drive"]?.toFloatOrNull()
            when {
                raw == null -> 0
                raw in -24f..24f && (raw < 0f || raw > 1f) ->
                    (((raw + 24f) / 48f) * 127f).roundToInt().coerceIn(0, 127)
                else -> (raw.coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
            }
        }
        val feedback = paramAbsNormTo127(params["${prefix}feedback"], 0)
        val filterConfig = paramInt(params["${prefix}filter_configuration"], 0).coerceIn(0, 7)

        val fegDepth = run {
            val f = params["${prefix}feg_depth"]?.toFloatOrNull() ?: 0f
            if (abs(f) <= 1f) (f * 63f).roundToInt().coerceIn(-64, 63)
            else ((f / 70f).coerceIn(-1f, 1f) * 63f).roundToInt().coerceIn(-64, 63)
        }

        val f1Type = paramInt(params["${prefix}filter1_type"], 1).coerceIn(0, 31)
        val f1 = SurgeFilterState(
            type = f1Type,
            sg2Type = mapSurgeFilterToSg2(f1Type),
            subType = paramInt(params["${prefix}filter1_subtype"], 0).coerceIn(0, 15),
            cutoff = paramCutoffTo127(params["${prefix}filter1_cutoff"], 100),
            resonance = paramNorm01To127(params["${prefix}filter1_resonance"], 18),
            envDepth = fegDepth,
        )
        val f2Type = paramInt(params["${prefix}filter2_type"], 0).coerceIn(0, 31)
        val f2 = SurgeFilterState(
            type = f2Type,
            sg2Type = mapSurgeFilterToSg2(f2Type),
            subType = paramInt(params["${prefix}filter2_subtype"], 0).coerceIn(0, 15),
            cutoff = paramCutoffTo127(params["${prefix}filter2_cutoff"], 90),
            resonance = paramNorm01To127(params["${prefix}filter2_resonance"], 16),
            envDepth = paramBipolarToSigned64(params["${prefix}f2_env_depth"], 0),
        )
        val filterBalance = paramBipolarToSigned64(params["${prefix}filter_balance"], 0)
        val f2Offset = paramBool(params["${prefix}f2_cutoff_is_offset"], false)

        val aeg = SurgeAdsrState(
            attack = paramEnvTimeTo127(params["${prefix}env1_attack"], 8),
            decay = paramEnvTimeTo127(params["${prefix}env1_decay"], 64),
            sustain = paramNorm01To127(params["${prefix}env1_sustain"], 127),
            release = paramEnvTimeTo127(params["${prefix}env1_release"], 40),
        )
        val feg = SurgeAdsrState(
            attack = paramEnvTimeTo127(params["${prefix}env2_attack"], 4),
            decay = paramEnvTimeTo127(params["${prefix}env2_decay"], 56),
            sustain = paramNorm01To127(params["${prefix}env2_sustain"], 48),
            release = paramEnvTimeTo127(params["${prefix}env2_release"], 36),
        )

        val lfos = (0..2).map { li ->
            val lp = "${prefix}lfo${li + 1}_"
            SurgeLfoState(
                index = li,
                shape = paramInt(params["${lp}shape"], 0).coerceIn(0, 15),
                rate = paramLfoRateTo127(params["${lp}rate"], 48),
                depth = paramNorm01To127(params["${lp}magnitude"], 127),
                phase = paramNorm01To127(params["${lp}phase"], 0),
                deform = paramBipolarTo127(params["${lp}deform"], 64),
                unipolar = paramBool(params["${lp}unipolar"], false),
            )
        }

        val scenePitch = paramFloat(params["${prefix}pitch"], 0f).roundToInt().coerceIn(-48, 48)
        val sceneDrift = paramNorm01To127(params["${prefix}drift"], if (oscs.any { !it.retrigger }) 18 else 0)

        return SurgeSceneState(
            sceneIndex = sceneIndex,
            active = active,
            oscs = oscs,
            fmRouting = fmRouting,
            fmDepth = fmDepth,
            ring12 = ring12,
            ring23 = ring23,
            noiseLevel = noiseLevel,
            noiseColor = noiseColor,
            wsType = wsType,
            sg2WsType = sg2WsType,
            wsDrive = wsDrive,
            feedback = feedback,
            filterConfig = filterConfig,
            filter1 = f1,
            filter2 = f2,
            filterBalance = filterBalance,
            f2OffsetMode = f2Offset,
            fegDepth = fegDepth,
            aeg = aeg,
            feg = feg,
            lfos = lfos,
            pitchSemi = scenePitch,
            drift = sceneDrift,
        )
    }

    private fun parseFxSlots(params: Map<String, String>): List<SurgeFxSlotState> {
        return (0..7).map { idx ->
            val fp = "fx${idx + 1}_"
            val st = paramInt(params["${fp}type"], 0).coerceIn(0, 31)
            val it = mapSurgeFxToIt(st)
            val a = paramFxTo127(params["${fp}p0"], 64)
            val b = paramFxTo127(params["${fp}p1"], 64)
            val c = paramFxTo127(params["${fp}p2"], 64)
            val mixRaw = params["${fp}return"] ?: params["${fp}mix"] ?: params["${fp}p11"]
            val mix = if (st == 0) 0 else paramNorm01To127(mixRaw, 84)
            SurgeFxSlotState(slotIndex = idx, surgeType = st, itType = it, a = a, b = b, c = c, mix = mix)
        }
    }

    private fun computeMasterSends(fxSlots: List<SurgeFxSlotState>, params: Map<String, String>): IntArray {
        val sends = IntArray(4) // [DIST, CHOR, DLY, REV]
        for (slot in fxSlots) {
            if (slot.surgeType == 0) continue
            val lvl = slot.mix.coerceIn(0, 127)
            when (slot.surgeType) {
                5, 15, 25, 26 -> sends[0] = maxOf(sends[0], lvl)
                9, 20 -> sends[1] = maxOf(sends[1], lvl)
                1 -> sends[2] = maxOf(sends[2], lvl)
                2, 11, 22, 27 -> sends[3] = maxOf(sends[3], lvl)
            }
        }
        params["fx_send1_return"]?.toFloatOrNull()?.let { v ->
            sends[2] = maxOf(sends[2], (v.coerceIn(0f, 1f) * 127f).roundToInt())
        }
        params["fx_send2_return"]?.toFloatOrNull()?.let { v ->
            sends[3] = maxOf(sends[3], (v.coerceIn(0f, 1f) * 127f).roundToInt())
        }
        return sends
    }

    private fun parseMacros(root: Element): List<SurgeMacroState> {
        val out = MutableList(8) { SurgeMacroState(index = it) }
        val ccEl = firstChildElement(root, "customcontroller") ?: return out
        val children = ccEl.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType != Node.ELEMENT_NODE) continue
            val el = n as Element
            if (el.tagName != "entry") continue
            val idx = el.getAttribute("i").toIntOrNull() ?: continue
            if (idx !in 0..7) continue
            val bipolar = el.getAttribute("b") == "1" || el.getAttribute("b").equals("true", ignoreCase = true)
            val raw = el.getAttribute("value").toFloatOrNull() ?: if (bipolar) 0f else 0.5f
            val val127 = if (bipolar) {
                ((raw.coerceIn(-1f, 1f) + 1f) * 0.5f * 127f).roundToInt().coerceIn(0, 127)
            } else {
                (raw.coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
            }
            val signed100 = if (bipolar) {
                (raw.coerceIn(-1f, 1f) * 100f).roundToInt().coerceIn(-100, 100)
            } else {
                (raw.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)
            }
            val name = el.getAttribute("name").trim().ifEmpty { "M${idx + 1}" }
            out[idx] = SurgeMacroState(
                index = idx,
                cc = 56 + idx,
                name = name,
                value = val127,
                signed100 = signed100,
                bipolar = bipolar,
                present = true,
            )
        }
        return out
    }

    private fun parseStepSeq(root: Element, params: Map<String, String>): SurgeStepSeqState {
        val values = IntArray(16)
        var steps = 16
        var rate = paramLfoRateTo127(params["a_lfo1_rate"], 64)
        var flags = 0

        val stepRoot = firstChildElement(root, "stepdata") ?: firstChildElement(root, "stepsequencer")
        if (stepRoot != null) {
            val lfoEl = firstChildElement(stepRoot, "lfo") ?: stepRoot
            lfoEl.getAttribute("steps").toIntOrNull()?.let { steps = it.coerceIn(1, 16) }
            lfoEl.getAttribute("rate").takeIf { it.isNotBlank() }?.let { rate = paramLfoRateTo127(it, rate) }
            lfoEl.getAttribute("loop_start").toIntOrNull()?.let { flags = flags or 1 }
            lfoEl.getAttribute("shuffle").toFloatOrNull()?.let { if (it > 0f) flags = flags or 2 }
            for (s in 0 until 16) {
                lfoEl.getAttribute("step$s").toFloatOrNull()?.let { v ->
                    values[s] = (v.coerceIn(-1f, 1f) * 100f).roundToInt().coerceIn(-100, 100)
                }
            }
            val children = lfoEl.childNodes
            for (i in 0 until children.length) {
                val n = children.item(i)
                if (n.nodeType != Node.ELEMENT_NODE) continue
                val el = n as Element
                if (el.tagName == "step" || el.tagName == "entry") {
                    val idx = el.getAttribute("i").toIntOrNull() ?: el.getAttribute("index").toIntOrNull() ?: continue
                    if (idx in 0..15) {
                        val v = el.getAttribute("v").toFloatOrNull()
                            ?: el.getAttribute("value").toFloatOrNull()
                            ?: 0f
                        values[idx] = (v.coerceIn(-1f, 1f) * 100f).roundToInt().coerceIn(-100, 100)
                    }
                }
            }
        }
        return SurgeStepSeqState(steps = steps, rate = rate, flags = flags, values = values)
    }

    private fun parseModRouting(
        root: Element,
        sceneA: SurgeSceneState,
        sceneB: SurgeSceneState,
        stepSeq: SurgeStepSeqState,
    ): List<SmatRouteEntry> {
        val routes = ArrayList<SmatRouteEntry>(SMAT_MAX_SLOTS)

        fun addRoute(rawSrc: String, rawDst: String, rawDepth: Float, muted: Boolean, scene: Int) {
            if (routes.size >= SMAT_MAX_SLOTS) return
            val srcId = mapSurgeModSource(rawSrc)
            val dstId = mapSurgeModDest(rawDst, scene)
            if (srcId == 0 || dstId == 0) return
            val amt = scaleSurgeModDepth(rawDst, rawDepth)
            val curve = if (srcId == SM_SRC_SLFO) SM_CRV_STEP else SM_CRV_LIN
            val pol = if (isUnipolarSource(srcId)) SM_POL_UNI else SM_POL_BI
            routes.add(
                SmatRouteEntry(
                    slotIndex = routes.size,
                    src = srcId,
                    dst = dstId,
                    amt = amt,
                    curve = curve,
                    pol = pol,
                    flags = if (muted) 1 else 0,
                )
            )
        }

        // 1. Real Surge XT XML: <modrouting source="..." depth="..."/> nested inside parameter nodes under <parameters>
        val paramsEl = firstChildElement(root, "parameters")
        if (paramsEl != null) {
            val pChildren = paramsEl.childNodes
            for (i in 0 until pChildren.length) {
                if (routes.size >= SMAT_MAX_SLOTS) break
                val pn = pChildren.item(i)
                if (pn.nodeType != Node.ELEMENT_NODE) continue
                val paramEl = pn as Element
                val dstName = paramEl.tagName
                val scene = if (dstName.startsWith("b_")) 1 else 0
                val rChildren = paramEl.childNodes
                for (j in 0 until rChildren.length) {
                    if (routes.size >= SMAT_MAX_SLOTS) break
                    val rn = rChildren.item(j)
                    if (rn.nodeType != Node.ELEMENT_NODE) continue
                    val mrEl = rn as Element
                    if (mrEl.tagName != "modrouting") continue
                    val rawSrc = mrEl.getAttribute("source").ifBlank { mrEl.getAttribute("src") }
                    val rawDepth = mrEl.getAttribute("depth").ifBlank { mrEl.getAttribute("amt") }.toFloatOrNull() ?: 0f
                    val muted = mrEl.getAttribute("muted") == "1" || mrEl.getAttribute("muted").equals("true", ignoreCase = true)
                    val entryScene = mrEl.getAttribute("scene").toIntOrNull() ?: scene
                    addRoute(rawSrc, dstName, rawDepth, muted, entryScene)
                }
            }
        }

        // 2. Top-level <modrouting><entry source="..." destination="..." depth="..."/></modrouting>
        val modEl = firstChildElement(root, "modrouting")
        if (modEl != null) {
            val children = modEl.childNodes
            for (i in 0 until children.length) {
                if (routes.size >= SMAT_MAX_SLOTS) break
                val n = children.item(i)
                if (n.nodeType != Node.ELEMENT_NODE) continue
                val el = n as Element
                if (el.tagName != "entry") continue
                val rawSrc = el.getAttribute("source").ifBlank { el.getAttribute("src") }
                val rawDst = el.getAttribute("destination").ifBlank { el.getAttribute("dst") }
                val rawDepth = el.getAttribute("depth").ifBlank { el.getAttribute("amt") }.toFloatOrNull() ?: 0f
                val muted = el.getAttribute("muted") == "1" || el.getAttribute("muted").equals("true", ignoreCase = true)
                val scene = el.getAttribute("scene").toIntOrNull() ?: if (rawDst.startsWith("b_")) 1 else 0
                addRoute(rawSrc, rawDst, rawDepth, muted, scene)
            }
        }

        // 3. Implicit FEG / step-seq routes when not explicitly present
        if (routes.size < SMAT_MAX_SLOTS && sceneA.fegDepth != 0 &&
            routes.none { it.src == SM_SRC_ENV2 && it.dst == SM_DST_CUT }
        ) {
            routes.add(
                SmatRouteEntry(
                    slotIndex = routes.size,
                    src = SM_SRC_ENV2,
                    dst = SM_DST_CUT,
                    amt = (sceneA.fegDepth * 100 / 63).coerceIn(-100, 100),
                    curve = SM_CRV_LIN,
                    pol = SM_POL_UNI,
                )
            )
        }
        if (routes.size < SMAT_MAX_SLOTS && sceneB.fegDepth != 0 &&
            routes.none { it.src == SM_SRC_ENV2 && it.dst == SM_DST_CUT2 }
        ) {
            routes.add(
                SmatRouteEntry(
                    slotIndex = routes.size,
                    src = SM_SRC_ENV2,
                    dst = SM_DST_CUT2,
                    amt = (sceneB.fegDepth * 100 / 63).coerceIn(-100, 100),
                    curve = SM_CRV_LIN,
                    pol = SM_POL_UNI,
                )
            )
        }
        if (routes.size < SMAT_MAX_SLOTS && stepSeq.values.any { it != 0 } &&
            routes.none { it.src == SM_SRC_SLFO }
        ) {
            routes.add(
                SmatRouteEntry(
                    slotIndex = routes.size,
                    src = SM_SRC_SLFO,
                    dst = SM_DST_CUT,
                    amt = 25,
                    curve = SM_CRV_STEP,
                    pol = SM_POL_BI,
                )
            )
        }
        return routes
    }

    private fun resolveWavetables(
        sceneA: SurgeSceneState,
        sceneB: SurgeSceneState,
        sub3Blobs: Map<Pair<Int, Int>, ByteArray>,
        trailingVawtBlobs: List<ByteArray>,
        xmlBlobs: Map<Pair<Int, Int>, XmlWtInfo>,
    ): List<SurgeWavetableEntry> {
        val entries = ArrayList<SurgeWavetableEntry>()
        val allOscs = ArrayList<Pair<Int, SurgeOscState>>(6)
        for (o in sceneA.oscs) allOscs.add(0 to o)
        if (sceneB.active) {
            for (o in sceneB.oscs) allOscs.add(1 to o)
        }

        val wtOscKeys = allOscs
            .filter { (_, o) -> o.type == 2 || o.type == 7 || o.wavetableRef.isNotBlank() }
            .map { (sc, o) -> sc to o.oscIndex }
        val trailingMap = LinkedHashMap<Pair<Int, Int>, ByteArray>()
        if (sub3Blobs.isEmpty() && trailingVawtBlobs.isNotEmpty()) {
            for (i in trailingVawtBlobs.indices) {
                val targetKey = wtOscKeys.getOrNull(i) ?: ((i / 3).coerceIn(0, 1) to (i % 3))
                trailingMap[targetKey] = trailingVawtBlobs[i]
            }
        }

        for ((scene, osc) in allOscs) {
            val key = scene to osc.oscIndex
            val embeddedBytes = sub3Blobs[key] ?: xmlBlobs[key]?.embeddedVawt ?: trailingMap[key]
            val refName = osc.wavetableRef.ifBlank { xmlBlobs[key]?.refName.orEmpty() }
            val isWtOsc = osc.type == 2 || osc.type == 7

            if (embeddedBytes != null) {
                val hdr = WavetableResolver.parseVawtHeader(embeddedBytes)
                if (hdr != null) {
                    val label = refName.ifBlank { "S${if (scene == 0) 'A' else 'B'}_OSC${osc.oscIndex + 1}" }
                    entries.add(
                        SurgeWavetableEntry(
                            scene = scene,
                            osc = osc.oscIndex,
                            refName = label,
                            source = WavetableSourceKind.EMBEDDED,
                            format = WavetableFormat.VAWT,
                            vawtBytes = embeddedBytes,
                            waveSize = hdr.waveSize,
                            waveCount = hdr.waveCount,
                            flags = hdr.flags,
                            fnv1aHash = WavetableResolver.fnv1a32(embeddedBytes),
                        )
                    )
                    continue
                }
            }

            if (refName.isNotBlank()) {
                val resolved = wavetableResolver.resolveToVawt(refName)
                if (resolved != null) {
                    entries.add(
                        SurgeWavetableEntry(
                            scene = scene,
                            osc = osc.oscIndex,
                            refName = refName,
                            source = WavetableSourceKind.INDEX_RESOLVED,
                            format = resolved.format,
                            vawtBytes = resolved.vawtBytes,
                            waveSize = resolved.header.waveSize,
                            waveCount = resolved.header.waveCount,
                            flags = resolved.header.flags,
                            fnv1aHash = resolved.fnv1aHash,
                            resolvedPath = resolved.resolvedPath,
                        )
                    )
                } else if (isWtOsc) {
                    entries.add(
                        SurgeWavetableEntry(
                            scene = scene,
                            osc = osc.oscIndex,
                            refName = refName,
                            source = WavetableSourceKind.UNRESOLVED,
                            format = null,
                            vawtBytes = ByteArray(0),
                            waveSize = 0,
                            waveCount = 0,
                            flags = 0,
                            fnv1aHash = WavetableResolver.fnv1a32(refName.toByteArray(Charsets.UTF_8)),
                        )
                    )
                }
            }
        }
        return entries
    }

    private fun serializeUlp2(
        meta: SurgeMeta,
        sceneMode: SurgeSceneMode,
        splitKey: Int,
        sceneMix: Int,
        sceneA: SurgeSceneState,
        sceneB: SurgeSceneState,
        fxSlots: List<SurgeFxSlotState>,
        fxSends: IntArray,
        macros: List<SurgeMacroState>,
        smatRoutes: List<SmatRouteEntry>,
        stepSeq: SurgeStepSeqState,
        wavetables: List<SurgeWavetableEntry>,
    ): ByteArray {
        val monoBit = if (meta.cat2 == Cat2.BASS && sceneMode == SurgeSceneMode.SINGLE) 1 else 0
        val ulp1Base = buildUlp1Base(meta, monoBit, sceneMode, splitKey, sceneMix, sceneA, sceneB, fxSlots, fxSends)

        val chunks = ArrayList<Pair<String, ByteArray>>(5)
        chunks.add("META" to encodeMetaChunk(meta, macros))
        if (wavetables.isNotEmpty()) {
            chunks.add("WTBL" to encodeWtblChunk(wavetables))
        }
        if (smatRoutes.isNotEmpty()) {
            chunks.add("SMAT" to encodeSmatChunk(smatRoutes))
        }
        chunks.add("MODQ" to encodeModqChunk(macros, stepSeq, sceneA))
        chunks.add("SX2P" to encodeSx2pChunk(sceneMode, splitKey, sceneMix, sceneA, sceneB))

        val payloadSize = chunks.sumOf { 8 + it.second.size }
        val out = ByteArray(ULP2_HEADER_SIZE + ULP1_SIZE + payloadSize)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

        // 16-byte ul_ulp2_hdr_t matching ul_preset_v2.h
        out[0] = 'U'.code.toByte()
        out[1] = 'L'.code.toByte()
        out[2] = 'P'.code.toByte()
        out[3] = '2'.code.toByte()
        bb.putShort(4, ULP2_VERSION.toShort())

        var flags = 0
        if (monoBit != 0) flags = flags or ULP2_FLG_MONO
        flags = flags or ((meta.cat2.id and 0x1F) shl ULP2_FLG_CAT2_SH)
        if (smatRoutes.isNotEmpty()) flags = flags or ULP2_FLG_HAS_SMAT
        if (wavetables.isNotEmpty()) flags = flags or ULP2_FLG_HAS_WT
        flags = flags or ULP2_FLG_HAS_SX2P
        bb.putShort(6, flags.toShort())

        out[8] = ENGINE_ID_SURGE.toByte()
        out[9] = meta.cat2.id.coerceIn(0, 255).toByte()
        bb.putShort(10, 0.toShort()) // rsv
        bb.putInt(12, payloadSize)

        // 80-byte ul_ulp1_rec_t immediately following 16B header
        System.arraycopy(ulp1Base, 0, out, ULP2_HEADER_SIZE, ULP1_SIZE)

        // TLV stream starting at offset 96
        var pos = ULP2_HEADER_SIZE + ULP1_SIZE
        for ((tag, payload) in chunks) {
            out[pos] = tag[0].code.toByte()
            out[pos + 1] = tag[1].code.toByte()
            out[pos + 2] = tag[2].code.toByte()
            out[pos + 3] = tag[3].code.toByte()
            bb.putInt(pos + 4, payload.size)
            System.arraycopy(payload, 0, out, pos + 8, payload.size)
            pos += 8 + payload.size
        }
        return out
    }

    private fun buildUlp1Base(
        meta: SurgeMeta,
        monoBit: Int,
        sceneMode: SurgeSceneMode,
        splitKey: Int,
        sceneMix: Int,
        sceneA: SurgeSceneState,
        sceneB: SurgeSceneState,
        fxSlots: List<SurgeFxSlotState>,
        fxSends: IntArray,
    ): ByteArray {
        val rec = ByteArray(ULP1_SIZE)
        val bb = ByteBuffer.wrap(rec).order(ByteOrder.LITTLE_ENDIAN)
        rec[0] = 'U'.code.toByte()
        rec[1] = 'L'.code.toByte()
        rec[2] = 'P'.code.toByte()
        rec[3] = '1'.code.toByte()
        rec[4] = ENGINE_ID_SURGE.toByte()
        val legacyCat = meta.cat2.toLegacyCat() and 0x0F
        rec[5] = (monoBit or (legacyCat shl 1)).toByte()
        rec[6] = abs(sceneA.fegDepth).coerceIn(0, 63).let { (it * 2).coerceIn(0, 127) }.toByte()
        rec[7] = 0 // trim_off

        // e[8] for #53 SURGE: [mode, shape, sub, unis, cut, res, drive, flt]
        val osc1 = sceneA.oscs[0]
        val osc2 = sceneA.oscs[1]
        val sgMode = mapSurgeOscToLegacySgMode(osc1.type)
        val shape = osc1.params[0].coerceIn(0, 127)
        val sub = if (!osc2.mute && osc2.level > 0) (osc2.level / 2).coerceIn(0, 127) else 0
        val unis = if (osc1.unisonVoices > 1) {
            ((osc1.unisonVoices - 1) * 16 + (osc1.unisonDetune / 4)).coerceIn(24, 127)
        } else 0
        val cut = sceneA.filter1.cutoff.coerceIn(0, 127)
        val res = sceneA.filter1.resonance.coerceIn(0, 127)
        val drive = sceneA.wsDrive.coerceIn(0, 127)
        val fltMode = when (sceneA.filter1.type) {
            4, 5 -> 127
            6 -> 64
            else -> 0
        }
        val eVals = intArrayOf(sgMode, shape, sub, unis, cut, res, drive, fltMode)
        for (i in 0 until 8) {
            bb.putShort(8 + i * 2, eVals[i].toShort())
        }

        rec[24] = sceneA.aeg.attack.coerceIn(0, 127).toByte()
        rec[25] = sceneA.aeg.decay.coerceIn(0, 127).toByte()
        rec[26] = sceneA.aeg.sustain.coerceIn(0, 127).toByte()
        rec[27] = sceneA.aeg.release.coerceIn(0, 127).toByte()

        for (i in 0 until 4) {
            rec[28 + i] = fxSends[i].coerceIn(0, 127).toByte()
        }

        rec[32] = mapSurgeFilterToF2(sceneA.filter2.type).toByte()
        rec[33] = sceneA.filter2.cutoff.coerceIn(0, 127).toByte()
        rec[34] = sceneA.filter2.resonance.coerceIn(0, 127).toByte()
        rec[35] = (sceneA.wsDrive / 4).coerceIn(0, 127).toByte()
        rec[36] = abs(sceneA.fegDepth).coerceIn(0, 127).toByte()

        rec[37] = mapSurgeWsToFoldType(sceneA.wsType).toByte()
        rec[38] = (if (sceneA.wsType == 0) 0 else sceneA.wsDrive).coerceIn(0, 127).toByte()
        rec[39] = sub.coerceIn(0, 127).toByte()
        rec[40] = if (osc2.octave < 0) 1 else 0
        rec[41] = sceneA.drift.coerceIn(0, 127).toByte()

        val duActive = sceneMode != SurgeSceneMode.SINGLE && sceneB.active
        rec[42] = (if (duActive) mapSurgeOscToDualEng(sceneB.oscs[0].type) else 0).toByte()
        rec[43] = (if (sceneMode == SurgeSceneMode.KEY_SPLIT) 4 else 0).toByte()
        rec[44] = (if (duActive) sceneMix else 0).coerceIn(0, 127).toByte()
        rec[45] = sceneB.oscs[0].params[0].coerceIn(0, 127).toByte()
        rec[46] = (if (sceneMode == SurgeSceneMode.KEY_SPLIT) splitKey else sceneB.fmDepth).coerceIn(0, 127).toByte()
        rec[47] = 0

        val activeInserts = fxSlots.filter { it.itType != 0 }.take(3)
        for (slotIdx in 0 until 3) {
            val ins = activeInserts.getOrNull(slotIdx)
            val off = 48 + slotIdx * 5
            if (ins != null) {
                rec[off] = ins.itType.coerceIn(0, 50).toByte()
                rec[off + 1] = ins.a.coerceIn(0, 127).toByte()
                rec[off + 2] = ins.b.coerceIn(0, 127).toByte()
                rec[off + 3] = ins.c.coerceIn(0, 127).toByte()
                rec[off + 4] = ins.mix.coerceIn(0, 127).toByte()
            }
        }

        val asciiName = meta.name.uppercase()
            .filter { it.code in 32..126 }
            .take(11)
        for (i in asciiName.indices) {
            rec[68 + i] = asciiName[i].code.toByte()
        }
        return rec
    }

    /** `ul_ulp2_meta_t` (`79` bytes exact: `u8 name_len, char[32], u8 auth_len, char[20], u8 tag_len, char[16], u8 macros[8]`). */
    private fun encodeMetaChunk(
        meta: SurgeMeta,
        macros: List<SurgeMacroState>,
    ): ByteArray {
        val out = ByteArray(ULP2_META_SIZE)
        val nameLen = writeFixedCString(out, 1, 32, meta.name)
        out[0] = nameLen.toByte()
        val authLen = writeFixedCString(out, 34, 20, meta.author)
        out[33] = authLen.toByte()
        val tagLen = writeFixedCString(out, 55, 16, meta.category)
        out[54] = tagLen.toByte()
        for (i in 0 until 8) {
            val mv = (macros.getOrNull(i)?.signed100 ?: 0).coerceIn(-100, 100)
            out[71 + i] = mv.toByte()
        }
        return out
    }

    /** `WTBL` (`1 + count * 30` bytes: `u8 count`, each `{u8 scene, u8 osc, u32 wt_hash, char[24] wt_name}`). */
    private fun encodeWtblChunk(wavetables: List<SurgeWavetableEntry>): ByteArray {
        val list = wavetables.take(6)
        val out = ByteArray(1 + list.size * ULP2_WTBL_ENTRY_SIZE)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        out[0] = list.size.toByte()
        var pos = 1
        for (wt in list) {
            out[pos] = wt.scene.coerceIn(0, 1).toByte()
            out[pos + 1] = wt.osc.coerceIn(0, 2).toByte()
            bb.putInt(pos + 2, wt.fnv1aHash.toInt())
            writeFixedCString(out, pos + 6, 24, wt.firmwareShortName)
            pos += ULP2_WTBL_ENTRY_SIZE
        }
        return out
    }

    /** `SMAT` (`1 + count * 6` bytes: `u8 count`, each `{u8 src, u8 dst, u8 curve, u8 pol, i8 amt, u8 flags}`). */
    private fun encodeSmatChunk(routes: List<SmatRouteEntry>): ByteArray {
        val list = routes.take(SMAT_MAX_SLOTS)
        val out = ByteArray(1 + list.size * ULP2_SMAT_ENTRY_SIZE)
        out[0] = list.size.toByte()
        var pos = 1
        for (r in list) {
            out[pos] = r.src.coerceIn(0, 127).toByte()
            out[pos + 1] = r.dst.coerceIn(0, 127).toByte()
            out[pos + 2] = r.curve.coerceIn(0, 4).toByte()
            out[pos + 3] = r.pol.coerceIn(0, 3).toByte()
            out[pos + 4] = r.amt.coerceIn(-100, 100).toByte()
            out[pos + 5] = (r.flags and 0xFF).toByte()
            pos += ULP2_SMAT_ENTRY_SIZE
        }
        return out
    }

    /** `ul_ulp2_modq_t` (`14` bytes exact). */
    private fun encodeModqChunk(
        macros: List<SurgeMacroState>,
        stepSeq: SurgeStepSeqState,
        sceneA: SurgeSceneState,
    ): ByteArray {
        val out = ByteArray(ULP2_MODQ_SIZE)
        val lfo2 = sceneA.lfos.getOrNull(1) ?: SurgeLfoState(1)
        out[0] = lfo2.rate.coerceIn(0, 127).toByte()
        out[1] = mapSurgeLfoShapeToLfo2Wave(lfo2.shape).toByte()
        out[2] = lfo2.depth.coerceIn(0, 127).toByte()
        out[3] = (if (stepSeq.flags and 1 != 0) 2 else 1).toByte() // MSEG_LOOP=2 or MSEG_ONE=1
        out[4] = stepSeq.rate.coerceIn(0, 127).toByte()
        var validMask = 0
        for (i in 0 until 8) {
            val m = macros.getOrNull(i)
            if (m != null && m.present) {
                validMask = validMask or (1 shl i)
            }
            out[6 + i] = (m?.signed100 ?: 0).coerceIn(-100, 100).toByte()
        }
        out[5] = validMask.toByte()
        return out
    }

    /**
     * `ul_sx2_cfg_t` (`122` bytes exact = `4 + 2 * sizeof(ul_sx2_scene_t)` where `sizeof(ul_sx2_scene_t) = 3 * 11 + 26 = 59`).
     */
    private fun encodeSx2pChunk(
        sceneMode: SurgeSceneMode,
        splitKey: Int,
        sceneMix: Int,
        sceneA: SurgeSceneState,
        sceneB: SurgeSceneState,
    ): ByteArray {
        val bos = ByteArrayOutputStream(SX2P_CFG_SIZE)
        bos.write(2) // version = 2
        bos.write(sceneMode.id and 0xFF) // 0=Single, 1=Dual, 2=KeySplit, 3=ChSplit
        bos.write(splitKey.coerceIn(0, 127))
        bos.write(sceneMix.coerceIn(0, 127))
        writeSx2Scene(bos, sceneA)
        writeSx2Scene(bos, sceneB)
        return bos.toByteArray()
    }

    private fun writeSx2Scene(bos: ByteArrayOutputStream, sc: SurgeSceneState) {
        // 3 * ul_sx2_osc_t (11 bytes each = 33 bytes)
        for (oi in 0 until 3) {
            val o = sc.oscs.getOrElse(oi) { SurgeOscState(oi) }
            bos.write(o.sg2Type.coerceIn(0, 11))
            bos.write(if (o.active) 1 else 0)
            bos.write(o.unisonVoices.coerceIn(1, 8))
            bos.write(o.unisonDetune.coerceIn(0, 127))
            bos.write(o.level.coerceIn(0, 127))
            val combinedPitch = (o.pitchSemi + o.octave * 12).coerceIn(-48, 48)
            bos.write(combinedPitch and 0xFF)
            bos.write(o.fineCents.coerceIn(-50, 50) and 0xFF)
            bos.write((o.params[0].coerceIn(0, 127) - 64).coerceIn(-64, 63) and 0xFF) // shape
            bos.write((o.params[1].coerceIn(0, 127) - 64).coerceIn(-64, 63) and 0xFF) // p1
            bos.write((o.params[2].coerceIn(0, 127) - 64).coerceIn(-64, 63) and 0xFF) // p2
            bos.write((o.params[3].coerceIn(0, 127) - 64).coerceIn(-64, 63) and 0xFF) // p3
        }
        // 26-byte scene tail
        val fmMode = when {
            sc.fmRouting in 1..2 -> sc.fmRouting
            sc.fmRouting == 3 || sc.ring12 > 0 -> 3
            else -> 0
        }
        bos.write(fmMode and 0x03)
        bos.write(sc.fmDepth.coerceIn(0, 127))
        bos.write(sc.noiseLevel.coerceIn(0, 127))
        bos.write(sc.noiseColor.coerceIn(0, 127))
        bos.write(sc.filterConfig.coerceIn(0, 7))
        bos.write(sc.filter1.sg2Type.coerceIn(0, 10))
        bos.write(sc.filter1.cutoff.coerceIn(0, 127))
        bos.write(sc.filter1.resonance.coerceIn(0, 127))
        bos.write(sc.filter1.envDepth.coerceIn(-64, 63) and 0xFF)
        bos.write(sc.filter2.sg2Type.coerceIn(0, 10))
        bos.write(sc.filter2.cutoff.coerceIn(0, 127))
        bos.write(sc.filter2.resonance.coerceIn(0, 127))
        bos.write(sc.filter2.envDepth.coerceIn(-64, 63) and 0xFF)
        bos.write(sc.filterBalance.coerceIn(-64, 63) and 0xFF)
        bos.write(sc.sg2WsType.coerceIn(0, 5))
        bos.write(sc.wsDrive.coerceIn(0, 127))
        bos.write(sc.aeg.attack.coerceIn(0, 127))
        bos.write(sc.aeg.decay.coerceIn(0, 127))
        bos.write(sc.aeg.sustain.coerceIn(0, 127))
        bos.write(sc.aeg.release.coerceIn(0, 127))
        bos.write(sc.feg.attack.coerceIn(0, 127))
        bos.write(sc.feg.decay.coerceIn(0, 127))
        bos.write(sc.feg.sustain.coerceIn(0, 127))
        bos.write(sc.feg.release.coerceIn(0, 127))
        bos.write(sc.pitchSemi.coerceIn(-48, 48) and 0xFF)
        bos.write(sc.drift.coerceIn(0, 127))
    }

    companion object {
        const val ENGINE_ID_SURGE = 53
        const val OP_ED_CRV_PRESET_STREAM = 83 // 0x53: Universal Preset Catalog & Binary Stream (7-bit safe)
        const val OP_ED_CRV_SURGE2_INSPECT = 84 // 0x54: #53 SURGE v2 Scene A/B Inspector (7-bit safe)
        const val OP83_SUB_BEGIN = 2
        const val OP83_SUB_CHUNK = 3
        const val OP83_SUB_COMMIT = 4
        const val OP83_SUB_BIND_HASH = 5
        const val OP83_KIND_ULP2_APPLY = 0
        const val OP83_KIND_ULP2_IMPORT_MEM = 1
        const val OP83_KIND_WT_LOAD_BIND = 2
        const val OP83_KIND_WT_CACHE_PUT = 3
        const val OP83_MAX_CHUNK_RAW = 490 // <= 560 packed bytes -> frame <= 568 <= 640B sx_frame cap
        const val ULP1_SIZE = 80
        const val ULP2_HEADER_SIZE = 16
        const val ULP2_VERSION = 1
        const val ULP2_META_SIZE = 79
        const val ULP2_WTBL_ENTRY_SIZE = 30
        const val ULP2_SMAT_ENTRY_SIZE = 6
        const val ULP2_MODQ_SIZE = 14
        const val SX2P_OSC_SIZE = 11
        const val SX2P_SCENE_SIZE = 3 * SX2P_OSC_SIZE + 26 // 59 bytes (`ul_sx2_scene_t`)
        const val SX2P_CFG_SIZE = 4 + 2 * SX2P_SCENE_SIZE // 122 bytes (`sizeof(ul_sx2_cfg_t)`)
        const val SMAT_MAX_SLOTS = 40

        const val ULP2_FLG_MONO = 1 shl 0
        const val ULP2_FLG_CAT2_SH = 1
        const val ULP2_FLG_HAS_SMAT = 1 shl 6
        const val ULP2_FLG_HAS_WT = 1 shl 7
        const val ULP2_FLG_HAS_SX2P = 1 shl 8

        // FrankenLucca ul_smat_state.h SM_CRV_*
        const val SM_CRV_LIN = 0
        const val SM_CRV_EXP = 1
        const val SM_CRV_LOG = 2
        const val SM_CRV_SCURVE = 3
        const val SM_CRV_STEP = 4

        // FrankenLucca ul_smat_state.h SM_POL_*
        const val SM_POL_BI = 0
        const val SM_POL_UNI = 1
        const val SM_POL_ABS = 2
        const val SM_POL_GATE = 3

        // FrankenLucca ul_smat_state.h SM_SRC_*
        const val SM_SRC_OFF = 0
        const val SM_SRC_LFO = 1
        const val SM_SRC_ENV = 2
        const val SM_SRC_VEL = 3
        const val SM_SRC_KEY = 4
        const val SM_SRC_RAND = 5
        const val SM_SRC_MODW = 6
        const val SM_SRC_AT = 7
        const val SM_SRC_EXPR = 8
        const val SM_SRC_LFO2 = 11
        const val SM_SRC_CYC = 14
        const val SM_SRC_ENV2 = 15
        const val SM_SRC_POLY_AT = 16
        const val SM_SRC_SLIDE = 17
        const val SM_SRC_TIDE1 = 19
        const val SM_SRC_TIDE2 = 20
        const val SM_SRC_TIDE3 = 21
        const val SM_SRC_MAC1 = 34
        const val SM_SRC_GATE = 39
        const val SM_SRC_CV = 41
        const val SM_SRC_MSEG = 42
        const val SM_SRC_ALT = 51
        const val SM_SRC_SLFO = 53
        const val SM_SRC_MAC6 = 54
        const val SM_SRC_KMPX1 = 57
        const val SM_SRC_KMPX2 = 58
        const val SM_SRC_PATHX = 60
        const val SM_SRC_PATHY = 61
        const val SM_SRC_CHAOS = 62

        // FrankenLucca ul_smat_state.h SM_DST_*
        const val SM_DST_OFF = 0
        const val SM_DST_PITCH = 1
        const val SM_DST_CUT = 2
        const val SM_DST_SHP = 3
        const val SM_DST_AMP = 4
        const val SM_DST_PAN = 5
        const val SM_DST_LEVEL = 6
        const val SM_DST_DIST = 7
        const val SM_DST_CHO = 8
        const val SM_DST_DLY = 9
        const val SM_DST_REV = 10
        const val SM_DST_LFO1_RTE = 11
        const val SM_DST_LFO1_DEP = 13
        const val SM_DST_LFO2_RTE = 14
        const val SM_DST_LFO2_DEP = 15
        const val SM_DST_ATK = 16
        const val SM_DST_DEC = 17
        const val SM_DST_SUS = 18
        const val SM_DST_REL = 19
        const val SM_DST_E1 = 20
        const val SM_DST_E5 = 24
        const val SM_DST_E6 = 25
        const val SM_DST_E7 = 26
        const val SM_DST_CUT2 = 28
        const val SM_DST_RES2 = 29
        const val SM_DST_BLEND2 = 30
        const val SM_DST_SUB_LVL = 31
        const val SM_DST_INS1_MIX = 40
        const val SM_DST_INS2_MIX = 44
        const val SM_DST_FM_AMT = 70
        const val SM_DST_FOLD = 71
        const val SM_DST_RING = 72
        const val SM_DST_EB_MIX = 77
        const val SM_DST_EB_SHP = 78
        const val SM_DST_EB_XMOD = 79
        const val SM_DST_EB_COAR = 80
        const val SM_DST_INS3_MIX = 87

        /** Decodes a `ULP2` byte array back into its 16-byte header, 80-byte `ULP1` base, and TLV chunks. */
        fun decodeUlp2(bytes: ByteArray): DecodedUlp2 {
            require(bytes.size >= ULP2_HEADER_SIZE + ULP1_SIZE) { "Buffer too small for ULP2" }
            require(matchesAscii(bytes, 0, "ULP2")) { "Missing ULP2 magic header" }
            require(matchesAscii(bytes, ULP2_HEADER_SIZE, "ULP1")) { "Missing 80B ULP1 base at offset $ULP2_HEADER_SIZE" }

            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val version = bb.getShort(4).toInt() and 0xFFFF
            val flags = bb.getShort(6).toInt() and 0xFFFF
            val engine = bytes[8].toInt() and 0xFF
            val cat2 = bytes[9].toInt() and 0xFF
            val rsv = bb.getShort(10).toInt() and 0xFFFF
            val payloadSz = bb.getInt(12)
            require(payloadSz >= 0 && ULP2_HEADER_SIZE + ULP1_SIZE + payloadSz <= bytes.size) {
                "Invalid ULP2 payload_sz=$payloadSz for size=${bytes.size}"
            }

            val ulp1 = bytes.copyOfRange(ULP2_HEADER_SIZE, ULP2_HEADER_SIZE + ULP1_SIZE)
            val chunks = LinkedHashMap<String, ByteArray>()
            var pos = ULP2_HEADER_SIZE + ULP1_SIZE
            val end = pos + payloadSz
            while (pos + 8 <= end) {
                val tag = String(bytes, pos, 4, Charsets.US_ASCII)
                val len = bb.getInt(pos + 4)
                require(len >= 0 && pos + 8 + len <= end) { "Invalid TLV chunk length for $tag: $len" }
                chunks[tag] = bytes.copyOfRange(pos + 8, pos + 8 + len)
                pos += 8 + len
            }
            return DecodedUlp2(
                version = version,
                flags = flags,
                engine = engine,
                cat2 = cat2,
                reserved = rsv,
                payloadSize = payloadSz,
                ulp1Base = ulp1,
                chunks = chunks,
            )
        }

        /** Surge XT XML `osc_type` (0..11) -> `ul_surge2_state.h` `SG2_*` (`0..11`). */
        fun mapSurgeOscToSg2(oscType: Int): Int = when (oscType) {
            0 -> 0 // SG2_CLAS
            1 -> 4 // SG2_SINE
            2 -> 2 // SG2_WTBL
            3 -> 10 // SG2_SHNOISE
            4 -> 11 // SG2_AUDIOIN
            5 -> 6 // SG2_FM3
            6 -> 5 // SG2_FM2
            7 -> 3 // SG2_WINDW
            8 -> 1 // SG2_MODRN
            9 -> 7 // SG2_STRING
            10 -> 8 // SG2_TWIST
            11 -> 9 // SG2_ALIAS
            else -> 0
        }

        /** Surge XT XML `osc_type` (0..11) -> legacy `ULP1` `SG_*` (`0..5`). */
        fun mapSurgeOscToLegacySgMode(oscType: Int): Int = when (oscType) {
            0, 1 -> 0 // SG_CLAS
            2 -> 5 // SG_WTBL
            3, 11 -> 3 // SG_ALIAS
            5, 6 -> 4 // SG_FM3
            7 -> 2 // SG_WINDW
            8 -> 1 // SG_MODRN
            else -> 0
        }

        fun mapSurgeOscToDualEng(oscType: Int): Int = when (oscType) {
            2, 7 -> 2 // DU_WTBL
            5, 6 -> 3 // DU_FM2
            0 -> 6 // DU_SAWS
            3, 11 -> 7 // DU_NOISE
            9 -> 4 // DU_PLUCK
            10 -> 5 // DU_PRISM
            else -> 1 // DU_VA
        }

        /** Surge XT XML `fu_type` -> `ul_surge2_state.h` `SG2_FLT_*` (`0..10`). */
        fun mapSurgeFilterToSg2(filterType: Int): Int = when (filterType) {
            0, 1 -> 0 // SG2_FLT_LP12
            2 -> 1 // SG2_FLT_LP24
            3, 10 -> 2 // SG2_FLT_LADDER
            4, 5 -> 6 // SG2_FLT_HP
            6 -> 7 // SG2_FLT_BP
            7 -> 8 // SG2_FLT_NOTCH
            8, 19 -> 9 // SG2_FLT_COMB
            9, 16, 17, 18 -> 10 // SG2_FLT_WARP
            11, 12 -> 3 // SG2_FLT_OBXD
            13, 14 -> 4 // SG2_FLT_K35
            15 -> 5 // SG2_FLT_DIODE
            else -> 0
        }

        /** Surge XT XML `fu_type` -> `duell_chain.c` `F2_*` (`0..18`). */
        fun mapSurgeFilterToF2(filterType: Int): Int = when (filterType) {
            0 -> 0 // F2_OFF
            1 -> 1 // F2_LP
            2, 3, 10 -> 5 // F2_LADDER
            4, 5 -> 3 // F2_HP
            6 -> 2 // F2_BP
            7 -> 4 // F2_NOTCH
            8 -> 6 // F2_COMB
            9 -> 11 // F2_ZPLANE
            11 -> 7 // F2_OBXD12
            12 -> 8 // F2_OBXD24
            13, 14 -> 9 // F2_K35
            15 -> 10 // F2_DIODE
            16 -> 13 // F2_CWARP
            17 -> 14 // F2_RWARP
            18 -> 15 // F2_TRIPL
            19 -> 12 // F2_COMB_BIP
            else -> 1 // F2_LP
        }

        /** Surge XT XML `ws_type` -> `ul_surge2_state.h` `SG2_WS_*` (`0..5`). */
        fun mapSurgeWsToSg2(wsType: Int): Int = when (wsType) {
            0 -> 0 // SG2_WS_OFF
            1 -> 1 // SG2_WS_TANH
            2 -> 3 // SG2_WS_FOLD
            3 -> 2 // SG2_WS_ASYM
            4 -> 4 // SG2_WS_SINE
            in 5..15 -> 5 // SG2_WS_FUZZ
            else -> 0
        }

        fun mapSurgeWsToFoldType(wsType: Int): Int = when (wsType) {
            1 -> 5 // AR_SHP_SOFT
            2 -> 0 // AR_SHP_FOLD
            3 -> 1 // AR_SHP_ASYM
            4 -> 2 // AR_SHP_SIN
            5 -> 3 // AR_SHP_WEST
            in 6..15 -> 4 // AR_SHP_CHEB
            else -> 0
        }

        fun mapSurgeLfoShapeToLfo2Wave(shape: Int): Int = when (shape) {
            0 -> 0 // SIN
            1 -> 1 // TRI
            2 -> 3 // SQR
            3 -> 2 // SAW
            4, 5 -> 4 // S&H
            6, 7, 8, 9 -> 6 // SHAP
            else -> 0
        }

        fun mapSurgeFxToIt(surgeFxType: Int): Int = when (surgeFxType) {
            0 -> 0 // IT_OFF
            1 -> 33 // IT_DELAY
            2, 11, 22, 27 -> 47 // IT_CONVL
            3 -> 40 // IT_PHAS8
            4 -> 43 // IT_ROTRY
            5 -> 39 // IT_DSTR
            6, 16 -> 19 // IT_EQ3
            7 -> 29 // IT_FREQS
            8 -> 21 // IT_COMP
            9 -> 8 // IT_CHORUS
            10 -> 15 // IT_FRMT
            12 -> 7 // IT_FLANGER
            13 -> 12 // IT_RING
            14 -> 37 // IT_TDRIVE
            15 -> 49 // IT_NNTUBE
            17, 21 -> 24 // IT_COMB
            18, 23 -> 42 // IT_TAPE2
            19 -> 44 // IT_EXCIT
            20 -> 18 // IT_JUNO
            24 -> 13 // IT_SUB
            25 -> 9 // IT_SFLD
            26 -> 1 // IT_SOFT
            else -> 0
        }

        /** Maps Surge XT `ms_*` enum IDs (`ModulationSource.h`) or string names to `SM_SRC_*`. */
        fun mapSurgeModSource(raw: String): Int {
            val s = raw.trim().lowercase()
            s.toIntOrNull()?.let { id ->
                return when (id) {
                    0 -> SM_SRC_OFF
                    1, 9 -> SM_SRC_VEL // ms_velocity
                    2, 10 -> SM_SRC_KEY // ms_keytrack
                    3, 36 -> SM_SRC_POLY_AT // ms_polyaftertouch
                    4, 8 -> SM_SRC_AT // ms_aftertouch
                    5, 15 -> SM_SRC_CV // ms_pitchbend
                    6, 37 -> SM_SRC_SLIDE // ms_timbre
                    7 -> SM_SRC_MODW // ms_modwheel
                    11 -> SM_SRC_ENV // ms_ampeg (AEG)
                    12 -> SM_SRC_ENV2 // ms_filtereg (FEG)
                    13 -> SM_SRC_RAND // ms_random
                    14 -> SM_SRC_ALT // ms_alternate
                    16 -> SM_SRC_LFO // LFO1
                    17 -> SM_SRC_LFO2 // LFO2
                    18 -> SM_SRC_KMPX1 // LFO3
                    19 -> SM_SRC_KMPX2 // LFO4
                    20 -> SM_SRC_SLFO // LFO5
                    21 -> SM_SRC_CYC // LFO6
                    22 -> SM_SRC_TIDE1 // SLFO1 / MSEG
                    23 -> SM_SRC_TIDE2 // SLFO2
                    24 -> SM_SRC_TIDE3 // SLFO3
                    25 -> SM_SRC_PATHX // SLFO4
                    26 -> SM_SRC_PATHY // SLFO5
                    27 -> SM_SRC_CHAOS // SLFO6
                    in 28..32 -> SM_SRC_MAC1 + (id - 28) // Macro 1..5
                    in 33..35 -> SM_SRC_MAC6 + (id - 33) // Macro 6..8
                    else -> SM_SRC_LFO
                }
            }
            return when {
                s.contains("macro1") || s == "ctrl1" || s == "m1" -> SM_SRC_MAC1
                s.contains("macro2") || s == "ctrl2" || s == "m2" -> SM_SRC_MAC1 + 1
                s.contains("macro3") || s == "ctrl3" || s == "m3" -> SM_SRC_MAC1 + 2
                s.contains("macro4") || s == "ctrl4" || s == "m4" -> SM_SRC_MAC1 + 3
                s.contains("macro5") || s == "ctrl5" || s == "m5" -> SM_SRC_MAC1 + 4
                s.contains("macro6") || s == "ctrl6" || s == "m6" -> SM_SRC_MAC6
                s.contains("macro7") || s == "ctrl7" || s == "m7" -> SM_SRC_MAC6 + 1
                s.contains("macro8") || s == "ctrl8" || s == "m8" -> SM_SRC_MAC6 + 2
                s.contains("slfo1") || s == "scene_lfo1" -> SM_SRC_TIDE1
                s.contains("slfo2") || s == "scene_lfo2" -> SM_SRC_TIDE2
                s.contains("slfo3") || s == "scene_lfo3" -> SM_SRC_TIDE3
                s.contains("step") -> SM_SRC_SLFO
                s.contains("mseg") -> SM_SRC_MSEG
                s.contains("lfo1") -> SM_SRC_LFO
                s.contains("lfo2") -> SM_SRC_LFO2
                s.contains("lfo3") -> SM_SRC_KMPX1
                s.contains("lfo4") -> SM_SRC_KMPX2
                s.contains("env1") || s.contains("ampeg") || s == "aeg" -> SM_SRC_ENV
                s.contains("env2") || s.contains("filtereg") || s == "feg" -> SM_SRC_ENV2
                s.contains("poly") -> SM_SRC_POLY_AT
                s.contains("aftertouch") || s == "at" -> SM_SRC_AT
                s.contains("modwheel") || s == "mw" -> SM_SRC_MODW
                s.contains("vel") -> SM_SRC_VEL
                s.contains("key") -> SM_SRC_KEY
                s.contains("timbre") || s.contains("slide") || s.contains("cc74") -> SM_SRC_SLIDE
                s.contains("pitch") || s.contains("bend") -> SM_SRC_CV
                s.contains("rand") -> SM_SRC_RAND
                s.contains("alt") -> SM_SRC_ALT
                s.contains("expr") || s.contains("breath") -> SM_SRC_EXPR
                s.contains("gate") || s.contains("sustain") -> SM_SRC_GATE
                else -> SM_SRC_OFF
            }
        }

        fun mapSurgeModDest(raw: String, scene: Int = 0): Int {
            val s = raw.trim().lowercase()
            if (s.isEmpty()) return SM_DST_OFF
            val isB = scene == 1 || s.startsWith("b_")
            if (isB) {
                return when {
                    s.contains("filter1_cutoff") || s.contains("filter2_cutoff") -> SM_DST_CUT2
                    s.contains("filter1_resonance") || s.contains("filter2_resonance") -> SM_DST_RES2
                    s.contains("pitch") -> SM_DST_EB_COAR
                    s.contains("param0") || s.contains("shape") -> SM_DST_EB_SHP
                    s.contains("fm_depth") -> SM_DST_EB_XMOD
                    s.contains("level") || s.contains("mix") || s.contains("volume") -> SM_DST_EB_MIX
                    else -> SM_DST_EB_SHP
                }
            }
            return when {
                s.contains("filter1_cutoff") || s == "cutoff" -> SM_DST_CUT
                s.contains("filter2_cutoff") -> SM_DST_CUT2
                s.contains("filter1_resonance") -> SM_DST_E5
                s.contains("filter2_resonance") -> SM_DST_RES2
                s.contains("filter_balance") -> SM_DST_BLEND2
                s.contains("ws_drive") || s.contains("waveshaper") -> SM_DST_FOLD
                s.contains("fm_depth") -> SM_DST_FM_AMT
                s.contains("ring") -> SM_DST_RING
                s.contains("osc1_param0") || s.contains("shape") -> SM_DST_SHP
                s.contains("osc1_param1") || s.contains("osc2_param0") -> SM_DST_E1
                s.contains("osc1_param2") -> SM_DST_E1 + 1
                s.contains("osc1_param3") -> SM_DST_E1 + 2
                s.contains("osc1_pitch") || s.endsWith("_pitch") || s == "pitch" -> SM_DST_PITCH
                s.contains("level_o2") -> SM_DST_SUB_LVL
                s.contains("pan") -> SM_DST_PAN
                s.contains("volume") || s.contains("vca") || s.contains("amp") -> SM_DST_AMP
                s.contains("lfo1_rate") -> SM_DST_LFO1_RTE
                s.contains("lfo1_magnitude") -> SM_DST_LFO1_DEP
                s.contains("lfo2_rate") -> SM_DST_LFO2_RTE
                s.contains("lfo2_magnitude") -> SM_DST_LFO2_DEP
                s.contains("env1_attack") -> SM_DST_ATK
                s.contains("env1_decay") -> SM_DST_DEC
                s.contains("env1_sustain") -> SM_DST_SUS
                s.contains("env1_release") -> SM_DST_REL
                s.contains("fx1") -> SM_DST_INS1_MIX
                s.contains("fx2") -> SM_DST_INS2_MIX
                s.contains("fx3") -> SM_DST_INS3_MIX
                s.contains("feedback") -> SM_DST_E6
                else -> SM_DST_E1
            }
        }

        private fun scaleSurgeModDepth(rawDst: String, depth: Float): Int {
            val s = rawDst.lowercase()
            val norm = when {
                abs(depth) <= 1.0f -> depth * 100f
                s.contains("cutoff") -> (depth / 60f) * 100f
                s.contains("pitch") -> (depth / 24f) * 100f
                s.contains("drive") -> (depth / 24f) * 100f
                else -> (depth / 12f) * 100f
            }
            return norm.roundToInt().coerceIn(-100, 100)
        }

        private fun isUnipolarSource(srcId: Int): Boolean =
            srcId in setOf(SM_SRC_ENV, SM_SRC_ENV2, SM_SRC_VEL, SM_SRC_MODW, SM_SRC_AT, SM_SRC_POLY_AT, SM_SRC_EXPR, SM_SRC_GATE)

        private fun paramInt(raw: String?, defaultVal: Int): Int =
            raw?.trim()?.toFloatOrNull()?.roundToInt() ?: defaultVal

        private fun paramFloat(raw: String?, defaultVal: Float): Float =
            raw?.trim()?.toFloatOrNull() ?: defaultVal

        private fun paramBool(raw: String?, defaultVal: Boolean): Boolean {
            val s = raw?.trim()?.lowercase() ?: return defaultVal
            return s == "1" || s == "true" || s == "yes"
        }

        private fun paramNorm01To127(raw: String?, defaultVal: Int): Int {
            val f = raw?.trim()?.toFloatOrNull() ?: return defaultVal
            return (f.coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
        }

        private fun paramAbsNormTo127(raw: String?, defaultVal: Int): Int {
            val f = raw?.trim()?.toFloatOrNull() ?: return defaultVal
            return (abs(f).coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
        }

        private fun paramBipolarTo127(raw: String?, defaultVal: Int): Int {
            val f = raw?.trim()?.toFloatOrNull() ?: return defaultVal
            return ((f.coerceIn(-1f, 1f) + 1f) * 0.5f * 127f).roundToInt().coerceIn(0, 127)
        }

        private fun paramBipolarToSigned64(raw: String?, defaultVal: Int): Int {
            val f = raw?.trim()?.toFloatOrNull() ?: return defaultVal
            return (f.coerceIn(-1f, 1f) * 63f).roundToInt().coerceIn(-64, 63)
        }

        private fun paramCutoffTo127(raw: String?, defaultVal: Int): Int {
            val f = raw?.trim()?.toFloatOrNull() ?: return defaultVal
            return (((f + 60f) / 130f).coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
        }

        private fun paramEnvTimeTo127(raw: String?, defaultVal: Int): Int {
            val f = raw?.trim()?.toFloatOrNull() ?: return defaultVal
            return (((f + 8f) / 13f).coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
        }

        private fun paramLfoRateTo127(raw: String?, defaultVal: Int): Int {
            val f = raw?.trim()?.toFloatOrNull() ?: return defaultVal
            return (((f + 7f) / 16f).coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
        }

        private fun paramFxTo127(raw: String?, defaultVal: Int): Int {
            val f = raw?.trim()?.toFloatOrNull() ?: return defaultVal
            return if (f < 0f) {
                if (f < -1f) (((f + 60f) / 120f).coerceIn(0f, 1f) * 127f).roundToInt().coerceIn(0, 127)
                else ((f + 1f) * 0.5f * 127f).roundToInt().coerceIn(0, 127)
            } else if (f > 1f) {
                (f / 60f).coerceIn(0f, 1f).let { (it * 127f).roundToInt().coerceIn(0, 127) }
            } else {
                (f * 127f).roundToInt().coerceIn(0, 127)
            }
        }

        /**
         * Builds `ED_CRV op 83` (`0x53`) Begin (`sub=2`), Chunk (`sub=3`, max 490B raw per slice),
         * and Commit (`sub=4`) SysEx frames matching `editor_crv.c` (`ed_crv_v250_op83`).
         */
        fun buildOp83StreamFrames(
            kind: Int,
            arg0: Int,
            payload: ByteArray,
            label: String = "",
            maxChunkRaw: Int = OP83_MAX_CHUNK_RAW,
        ): List<ByteArray> {
            val safeKind = kind.coerceIn(0, 3)
            val safeArg0 = arg0 and 0x7F
            val total = payload.size
            val chunkCap = maxChunkRaw.coerceIn(7, OP83_MAX_CHUNK_RAW)
            val frames = ArrayList<ByteArray>((total / chunkCap) + 3)

            // sub == 2 (Begin): F0 7D 46 4C 63 [83, 2, kind(0..3), arg0, total_lo7, total_mid7, total_hi7] F7
            frames.add(
                byteArrayOf(
                    WorkstationSysEx.SYSEX_START,
                    WorkstationSysEx.ID_NON_COMMERCIAL,
                    WorkstationSysEx.HDR_F,
                    WorkstationSysEx.HDR_L,
                    WorkstationSysEx.CMD_C,
                    OP_ED_CRV_PRESET_STREAM.toByte(),
                    OP83_SUB_BEGIN.toByte(),
                    safeKind.toByte(),
                    safeArg0.toByte(),
                    (total and 0x7F).toByte(),
                    ((total ushr 7) and 0x7F).toByte(),
                    ((total ushr 14) and 0x7F).toByte(),
                    WorkstationSysEx.SYSEX_END,
                )
            )

            // sub == 3 (Chunk): F0 7D 46 4C 63 [83, 3, chunk_idx_lo7, chunk_idx_hi7, <7-for-8 packed...>] F7
            var off = 0
            var chunkIdx = 0
            while (off < total) {
                val sliceLen = minOf(chunkCap, total - off)
                val packed = pack7For8(payload, off, sliceLen)
                val frame = ByteArray(10 + packed.size)
                frame[0] = WorkstationSysEx.SYSEX_START
                frame[1] = WorkstationSysEx.ID_NON_COMMERCIAL
                frame[2] = WorkstationSysEx.HDR_F
                frame[3] = WorkstationSysEx.HDR_L
                frame[4] = WorkstationSysEx.CMD_C
                frame[5] = OP_ED_CRV_PRESET_STREAM.toByte()
                frame[6] = OP83_SUB_CHUNK.toByte()
                frame[7] = (chunkIdx and 0x7F).toByte()
                frame[8] = ((chunkIdx ushr 7) and 0x7F).toByte()
                System.arraycopy(packed, 0, frame, 9, packed.size)
                frame[frame.lastIndex] = WorkstationSysEx.SYSEX_END
                frames.add(frame)
                off += sliceLen
                chunkIdx++
            }

            // sub == 4 (Commit): F0 7D 46 4C 63 [83, 4, 0, <label_ascii <= 32>] F7
            val cleanLabel = label.trim()
                .map { ch -> if (ch.code in 0x20..0x7E) ch.code.toByte() else '_'.code.toByte() }
                .take(32)
            val commit = ByteArray(9 + cleanLabel.size)
            commit[0] = WorkstationSysEx.SYSEX_START
            commit[1] = WorkstationSysEx.ID_NON_COMMERCIAL
            commit[2] = WorkstationSysEx.HDR_F
            commit[3] = WorkstationSysEx.HDR_L
            commit[4] = WorkstationSysEx.CMD_C
            commit[5] = OP_ED_CRV_PRESET_STREAM.toByte()
            commit[6] = OP83_SUB_COMMIT.toByte()
            commit[7] = 0
            for (i in cleanLabel.indices) {
                commit[8 + i] = cleanLabel[i]
            }
            commit[commit.lastIndex] = WorkstationSysEx.SYSEX_END
            frames.add(commit)
            return frames
        }

        /**
         * Builds `ED_CRV op 83 sub 5` (`[83, 5, trk&3, scene&1, osc&3, h0, h1, h2, h3, h4]`)
         * to bind an already-cached wavetable by 32-bit FNV-1a hash before streaming `.wt`.
         */
        fun buildOp83CacheBindFrame(track: Int, scene: Int, osc: Int, wtHash: Long): ByteArray {
            val h = wtHash and 0xFFFFFFFFL
            return byteArrayOf(
                WorkstationSysEx.SYSEX_START,
                WorkstationSysEx.ID_NON_COMMERCIAL,
                WorkstationSysEx.HDR_F,
                WorkstationSysEx.HDR_L,
                WorkstationSysEx.CMD_C,
                OP_ED_CRV_PRESET_STREAM.toByte(),
                OP83_SUB_BIND_HASH.toByte(),
                (track and 3).toByte(),
                (scene and 1).toByte(),
                (osc and 3).toByte(),
                (h and 0x7FL).toByte(),
                ((h ushr 7) and 0x7FL).toByte(),
                ((h ushr 14) and 0x7FL).toByte(),
                ((h ushr 21) and 0x7FL).toByte(),
                ((h ushr 28) and 0x0FL).toByte(),
                WorkstationSysEx.SYSEX_END,
            )
        }

        /**
         * 7-for-8 MIDI SysEx bit-packer matching `editor_crv.c:ed_crv83_unpack7`:
         * For each group of `grp = min(7, rem)`:
         * - Byte 0 = `sum_{j=0..grp-1} (((src[j] >> 7) & 1) << j)` (unused bits >= grp are 0)
         * - Bytes `1..grp` = `src[j] & 0x7F`
         */
        fun pack7For8(raw: ByteArray, offset: Int = 0, length: Int = raw.size - offset): ByteArray {
            val safeOff = offset.coerceIn(0, raw.size)
            val safeLen = length.coerceIn(0, raw.size - safeOff)
            if (safeLen == 0) return ByteArray(0)
            val out = ByteArrayOutputStream(safeLen + (safeLen + 6) / 7)
            var pos = 0
            while (pos < safeLen) {
                val grp = minOf(7, safeLen - pos)
                var mask = 0
                for (j in 0 until grp) {
                    val b = raw[safeOff + pos + j].toInt() and 0xFF
                    if ((b and 0x80) != 0) mask = mask or (1 shl j)
                }
                out.write(mask)
                for (j in 0 until grp) {
                    out.write(raw[safeOff + pos + j].toInt() and 0x7F)
                }
                pos += grp
            }
            return out.toByteArray()
        }

        internal fun writeFixedCStringPublic(dst: ByteArray, offset: Int, cap: Int, text: String): Int =
            writeFixedCString(dst, offset, cap, text)

        private fun writeFixedCString(dst: ByteArray, offset: Int, cap: Int, text: String): Int {
            val raw = text.trim().toByteArray(Charsets.UTF_8)
            val maxCopy = minOf(raw.size, cap)
            for (i in 0 until maxCopy) {
                val b = raw[i].toInt() and 0xFF
                dst[offset + i] = if (b in 32..126) b.toByte() else '_'.code.toByte()
            }
            for (i in maxCopy until cap) {
                dst[offset + i] = 0
            }
            return maxCopy
        }

        private fun firstChildElement(parent: Element, name: String): Element? {
            val children = parent.childNodes
            for (i in 0 until children.length) {
                val n = children.item(i)
                if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == name) {
                    return n
                }
            }
            return null
        }

        private fun readNullTerminatedAscii(bytes: ByteArray, offset: Int, maxLen: Int): String {
            val end = minOf(bytes.size, offset + maxLen)
            var len = 0
            while (offset + len < end && bytes[offset + len] != 0.toByte()) {
                len++
            }
            return String(bytes, offset, len, Charsets.US_ASCII).trim()
        }

        private fun trimTrailingNulls(bytes: ByteArray): ByteArray {
            var end = bytes.size
            while (end > 0 && bytes[end - 1] == 0.toByte()) end--
            return if (end == bytes.size) bytes else bytes.copyOfRange(0, end)
        }

        private fun matchesAscii(bytes: ByteArray, offset: Int, tag: String): Boolean {
            if (offset < 0 || offset + tag.length > bytes.size) return false
            for (i in tag.indices) {
                if (bytes[offset + i] != tag[i].code.toByte()) return false
            }
            return true
        }

        private fun indexOfAscii(haystack: ByteArray, needle: String): Int {
            val n = needle.toByteArray(Charsets.US_ASCII)
            if (n.isEmpty() || haystack.size < n.size) return -1
            val limit = haystack.size - n.size
            outer@ for (i in 0..limit) {
                for (j in n.indices) {
                    if (haystack[i + j] != n[j]) continue@outer
                }
                return i
            }
            return -1
        }
    }
}
