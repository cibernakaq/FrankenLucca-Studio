// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.dsp

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Triple-ABI Felucca / Heavy (`hvcc`) / Faust User DSP `.wasm` validator,
 * `.felucca_meta` & Faust JSON parser, curated asset + `dsp/` storage manager,
 * and JNI test bridge to native `UserDspWasm` (`wasm3`) + `RtNeuralInsert` (ARM64 NEON).
 */
object UserDspNative {
    const val VAL_I32 = 0x7F
    const val VAL_I64 = 0x7E
    const val VAL_F32 = 0x7D
    const val VAL_F64 = 0x7C
    const val SHARED_DSP_DIR_PATH = "/sdcard/Documents/felucca_unleashed/dsp"
    const val CHANNEL_ALL = 0
    const val CHANNEL_MPE = 17
    const val CHANNEL_ACTIVE = 18
    private const val MAX_SIDECAR_JSON_BYTES = 512 * 1024

    @Volatile
    var onParamChanged: ((idx: Int, v01: Float) -> Unit)? = null

    fun setParam(idx: Int, v01: Float) {
        if (idx !in 0..7) return
        val clamped = v01.coerceIn(0f, 1f)
        onParamChanged?.invoke(idx, clamped)
    }

    enum class WasmDspAbi(val id: Int, val badge: String) {
        FELUCCA(0, "FELUCCA ABI"),
        HVCC_HEAVY(1, "HEAVY hvcc"),
        FAUST_WASM(2, "FAUST WASM");

        companion object {
            fun fromId(id: Int): WasmDspAbi? = entries.firstOrNull { it.id == id }
        }
    }

    data class ParamMeta(
        val idx: Int,
        val name: String,
        val min: Float = 0f,
        val max: Float = 1f,
        val default01: Float = 0.5f,
        val cc: Int = -1,
    )

    data class WasmMeta(
        val name: String = "",
        val source: String = "",
        val hasMidi: Boolean = false,
        val params: List<ParamMeta> = emptyList(),
    )

    data class CuratedDspEntry(
        val fileName: String,
        val title: String,
        val category: String,
    )

    val CURATED_PROCEDURAL_DSP: List<CuratedDspEntry> = listOf(
        CuratedDspEntry("wood_knock_modal.wasm", "Wood Knock", "Modal"),
        CuratedDspEntry("leaf_wind_aero.wasm", "Leaf Wind", "Aero"),
        CuratedDspEntry("glass_shatter_shards.wasm", "Glass Shatter", "Impact"),
        CuratedDspEntry("exhausted_panting.wasm", "Panting", "Vocal"),
        CuratedDspEntry("dog_whimper.wasm", "Dog Whimper", "Creature"),
        CuratedDspEntry("chalkboard_nails.wasm", "Nails Board", "Friction"),
        CuratedDspEntry("creaking_door.wasm", "Creak Door", "Friction"),
        CuratedDspEntry("thunder_lightning.wasm", "Thunder", "Nature"),
        CuratedDspEntry("rooster_crow.wasm", "Rooster", "Creature"),
        CuratedDspEntry("child_giggle.wasm", "Child Giggle", "Vocal"),
        CuratedDspEntry("tin_roof_rain.wasm", "Tin Rain", "Nature"),
        CuratedDspEntry("bubbling_stream.wasm", "Brook", "Nature"),
    )

    val CURATED_FAUST_DSP: List<CuratedDspEntry> = listOf(
        CuratedDspEntry("creaking_door_faust.wasm", "[FAUST] Door", "Faust"),
        CuratedDspEntry("rooster_crow_faust.wasm", "[FAUST] Rooster", "Faust"),
        CuratedDspEntry("thunder_storm_faust.wasm", "[FAUST] Thunder", "Faust"),
        CuratedDspEntry("glass_chimes_faust.wasm", "[FAUST] Chimes", "Faust"),
        CuratedDspEntry("bamboo_wind_faust.wasm", "[FAUST] Bamboo", "Faust"),
        CuratedDspEntry("rain_tin_roof_faust.wasm", "[FAUST] TinRain", "Faust"),
        CuratedDspEntry("wood_knock_faust.wasm", "[FAUST] Wood", "Faust"),
        CuratedDspEntry("bubbling_brook_faust.wasm", "[FAUST] Brook", "Faust"),
    )

    val CURATED_PLUGDATA_DSP: List<CuratedDspEntry> = listOf(
        CuratedDspEntry("pd_fm_bell_hvcc.wasm", "[PD] FM Bell", "PlugData"),
        CuratedDspEntry("pd_sub_acid_hvcc.wasm", "[PD] Sub Acid", "PlugData"),
        CuratedDspEntry("pd_karplus_pluck_hvcc.wasm", "[PD] Karplus", "PlugData"),
        CuratedDspEntry("pd_wind_chime_hvcc.wasm", "[PD] Chime", "PlugData"),
    )

    val CURATED_DSP_MODULES: List<CuratedDspEntry> = CURATED_PROCEDURAL_DSP + listOf(
        CuratedDspEntry("demo_sine.wasm", "Demo Sine", "Synth"),
    ) + CURATED_FAUST_DSP + CURATED_PLUGDATA_DSP

    data class AbiReport(
        val ok: Boolean,
        val sizeBytes: Int,
        val hash32: Int,
        val hash7: Int,
        val memoryExported: Boolean,
        val exports: Set<String>,
        val errors: List<String>,
        val abi: WasmDspAbi? = null,
        val hasMidi: Boolean = false,
        val hasTransport: Boolean = false,
        val meta: WasmMeta = WasmMeta(),
    )

    private class Reader(private val data: ByteArray, private var pos: Int = 0) {
        val remaining: Int get() = data.size - pos
        fun u8(): Int {
            if (pos >= data.size) throw IllegalArgumentException("WASM underrun")
            return data[pos++].toInt() and 0xFF
        }
        fun bytes(n: Int): ByteArray {
            if (n < 0 || pos + n > data.size) throw IllegalArgumentException("WASM underrun ($n)")
            val out = data.copyOfRange(pos, pos + n)
            pos += n
            return out
        }
        fun u32(): Int {
            var v = 0
            var sh = 0
            for (i in 0 until 5) {
                val b = u8()
                v = v or ((b and 0x7F) shl sh)
                if ((b and 0x80) == 0) return v
                sh += 7
            }
            throw IllegalArgumentException("LEB128 u32 overflow")
        }
        fun name(): String = String(bytes(u32()), Charsets.UTF_8)
    }

    private fun hasWasmHeader(bytes: ByteArray): Boolean =
        bytes.size >= 8 &&
            bytes[0] == 0x00.toByte() &&
            bytes[1] == 0x61.toByte() &&
            bytes[2] == 0x73.toByte() &&
            bytes[3] == 0x6D.toByte() &&
            ((bytes[4].toInt() and 0xFF) or
                ((bytes[5].toInt() and 0xFF) shl 8) or
                ((bytes[6].toInt() and 0xFF) shl 16) or
                ((bytes[7].toInt() and 0xFF) shl 24)) == 1

    /** Computes deterministic 32-bit FNV-1a hash of [bytes]. */
    fun fnv1a32(bytes: ByteArray): Int {
        var h = 0x811c9dc5.toInt()
        for (b in bytes) {
            h = h xor (b.toInt() and 0xFF)
            h *= 0x01000193
        }
        return h
    }

    /**
     * Bounds-checked WASM custom section reader. Returns the UTF-8 payload of [sectionName]
     * (e.g. `.felucca_meta`) or `null` if absent or malformed.
     */
    fun extractCustomSection(bytes: ByteArray, sectionName: String = ".felucca_meta"): String? {
        if (!hasWasmHeader(bytes) || sectionName.isEmpty()) return null
        return runCatching {
            val r = Reader(bytes, 8)
            while (r.remaining > 0) {
                val sid = r.u8()
                val slen = r.u32()
                if (slen < 0 || slen > r.remaining) return null
                val payload = r.bytes(slen)
                if (sid == 0) {
                    val sr = Reader(payload)
                    val nm = sr.name()
                    if (nm == sectionName) {
                        return String(sr.bytes(sr.remaining), Charsets.UTF_8)
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun parseMidiCtrlNumber(raw: String): Int {
        val low = raw.lowercase()
        val idx = low.indexOf("ctrl")
        if (idx < 0) return -1
        var p = idx + 4
        while (p < low.length && (low[p] == ' ' || low[p] == ':' || low[p] == '\t')) p++
        val start = p
        while (p < low.length && low[p].isDigit()) p++
        if (p == start) return -1
        val v = low.substring(start, p).toIntOrNull() ?: return -1
        return if (v in 0..127) v else -1
    }

    private fun normalizeDefault01(rawDef: Float, min: Float, max: Float): Float {
        if (!rawDef.isFinite()) return 0.5f
        if (max > min && rawDef in min..max) {
            return ((rawDef - min) / (max - min)).coerceIn(0f, 1f)
        }
        return rawDef.coerceIn(0f, 1f)
    }

    private fun walkFaustUi(
        node: Any?,
        outParams: MutableList<ParamMeta>,
        midiFlag: BooleanArray,
        depth: Int = 0,
    ) {
        if (depth > 16 || node == null) return
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    walkFaustUi(node.opt(i), outParams, midiFlag, depth + 1)
                }
            }
            is JSONObject -> {
                val items = node.optJSONArray("items")
                if (items != null) {
                    walkFaustUi(items, outParams, midiFlag, depth + 1)
                }
                val wt = node.optString("type", "")
                val isCtrl = wt == "hslider" || wt == "vslider" || wt == "nentry" || wt == "button" || wt == "checkbox"
                if (!isCtrl) return

                val label = node.optString("label", "").ifBlank {
                    node.optString("address", "").substringAfterLast('/')
                }
                val idx = node.optInt("index", outParams.size)
                val minV = node.optDouble("min", 0.0).toFloat()
                val maxV = node.optDouble("max", 1.0).toFloat()
                val initV = if (node.has("init")) node.optDouble("init", minV.toDouble()).toFloat() else minV

                var cc = -1
                val metaArr = node.optJSONArray("meta")
                if (metaArr != null) {
                    for (m in 0 until metaArr.length()) {
                        val mo = metaArr.optJSONObject(m) ?: continue
                        val midiStr = mo.optString("midi", "")
                        if (midiStr.isNotEmpty()) {
                            val parsed = parseMidiCtrlNumber(midiStr)
                            if (parsed >= 0) {
                                cc = parsed
                                midiFlag[0] = true
                            }
                            val mLow = midiStr.lowercase()
                            if ("clock" in mLow || "start" in mLow || "stop" in mLow || "transport" in mLow ||
                                "chanpress" in mLow || "keypress" in mLow || "polypress" in mLow) {
                                midiFlag[0] = true
                            }
                        }
                    }
                }

                val low = label.lowercase()
                if (low == "freq" || low == "gain" || low == "gate") {
                    midiFlag[0] = true
                    return
                }
                if (low == "clock" || low == "chanpress" || low == "aftertouch" || low == "pressure" ||
                    low == "bpm" || low == "tempo" || low == "clock_bpm" ||
                    low == "transport" || low == "transport_play" || low == "playing") {
                    midiFlag[0] = true
                }
                if (outParams.size < 8) {
                    outParams.add(
                        ParamMeta(
                            idx = idx,
                            name = label.ifBlank { "Param ${outParams.size + 1}" },
                            min = minV,
                            max = maxV,
                            default01 = normalizeDefault01(initV, minV, maxV),
                            cc = cc,
                        )
                    )
                }
            }
        }
    }

    /**
     * Parses `.felucca_meta` JSON, Faust companion JSON (`ui` items with `address`/`label`/`min`/`max`/`init`/`meta`),
     * or Heavy `parameters` JSON into [WasmMeta].
     */
    fun parseMetaJson(json: String?): WasmMeta {
        if (json.isNullOrBlank()) return WasmMeta()
        return runCatching {
            val root = JSONObject(json)
            val name = root.optString("name", "")
            val source = root.optString("source", "")
            var hasMidi = root.optBoolean("midi", false)
            val params = mutableListOf<ParamMeta>()

            val pArr = root.optJSONArray("params")
            val uiArr = root.optJSONArray("ui")
            val paramsObj = root.optJSONObject("parameters")

            when {
                pArr != null -> {
                    val count = minOf(pArr.length(), 8)
                    for (i in 0 until count) {
                        val po = pArr.optJSONObject(i) ?: continue
                        val pName = po.optString("name", "").ifBlank { po.optString("label", "Param ${i + 1}") }
                        val minV = po.optDouble("min", 0.0).toFloat()
                        val maxV = po.optDouble("max", 1.0).toFloat()
                        val rawDef = when {
                            po.has("def") && !po.isNull("def") -> po.optDouble("def", 0.5).toFloat()
                            po.has("init") && !po.isNull("init") -> po.optDouble("init", 0.5).toFloat()
                            po.has("default") && !po.isNull("default") -> po.optDouble("default", 0.5).toFloat()
                            else -> 0.5f * (minV + maxV)
                        }
                        val cc = if (po.has("cc") && !po.isNull("cc")) po.optInt("cc", -1) else -1
                        val idx = when {
                            po.has("idx") && !po.isNull("idx") -> po.optInt("idx", i)
                            po.has("index") && !po.isNull("index") -> po.optInt("index", i)
                            else -> i
                        }
                        val low = pName.lowercase()
                        if (low == "freq" || low == "gain" || low == "gate") hasMidi = true
                        params.add(
                            ParamMeta(
                                idx = idx,
                                name = pName,
                                min = minV,
                                max = maxV,
                                default01 = normalizeDefault01(rawDef, minV, maxV),
                                cc = cc,
                            )
                        )
                    }
                }
                uiArr != null -> {
                    val midiFlag = booleanArrayOf(hasMidi)
                    walkFaustUi(uiArr, params, midiFlag)
                    hasMidi = midiFlag[0]
                }
                paramsObj != null -> {
                    val src = paramsObj.optJSONObject("in") ?: paramsObj
                    val keys = src.keys()
                    var slot = 0
                    while (keys.hasNext() && slot < 8) {
                        val key = keys.next()
                        val po = src.optJSONObject(key) ?: continue
                        val disp = po.optString("display", "").ifBlank { key }
                        val minV = po.optDouble("min", 0.0).toFloat()
                        val maxV = po.optDouble("max", 1.0).toFloat()
                        val rawDef = if (po.has("default") && !po.isNull("default")) {
                            po.optDouble("default", 0.5 * (minV + maxV)).toFloat()
                        } else {
                            0.5f * (minV + maxV)
                        }
                        params.add(
                            ParamMeta(
                                idx = slot,
                                name = disp,
                                min = minV,
                                max = maxV,
                                default01 = normalizeDefault01(rawDef, minV, maxV),
                                cc = -1,
                            )
                        )
                        slot++
                    }
                }
            }
            WasmMeta(
                name = name,
                source = if (source.isNotEmpty()) source else if (uiArr != null) "faust" else if (paramsObj != null) "hvcc" else "",
                hasMidi = hasMidi,
                params = params,
            )
        }.getOrElse { WasmMeta() }
    }

    private fun mergeMeta(embedded: WasmMeta, sidecar: WasmMeta): WasmMeta = WasmMeta(
        name = sidecar.name.ifBlank { embedded.name },
        source = sidecar.source.ifBlank { embedded.source },
        hasMidi = embedded.hasMidi || sidecar.hasMidi,
        params = if (sidecar.params.isNotEmpty()) sidecar.params else embedded.params,
    )

    /**
     * Validates a `.wasm` binary against all 3 supported User DSP ABIs (`FELUCCA`, `HVCC_HEAVY`, `FAUST_WASM`)
     * on the JVM without requiring native code, and parses `.felucca_meta` / optional [sidecarMetaJson].
     */
    @JvmOverloads
    fun validateWasmAbi(bytes: ByteArray, sidecarMetaJson: String? = null): AbiReport {
        val hash32 = fnv1a32(bytes)
        val hash7 = hash32 and 0x7F
        val errors = mutableListOf<String>()
        if (bytes.size < 8 ||
            bytes[0] != 0x00.toByte() ||
            bytes[1] != 0x61.toByte() ||
            bytes[2] != 0x73.toByte() ||
            bytes[3] != 0x6D.toByte()
        ) {
            return AbiReport(false, bytes.size, hash32, hash7, false, emptySet(), listOf("Missing WASM magic"))
        }
        val ver = (bytes[4].toInt() and 0xFF) or
            ((bytes[5].toInt() and 0xFF) shl 8) or
            ((bytes[6].toInt() and 0xFF) shl 16) or
            ((bytes[7].toInt() and 0xFF) shl 24)
        if (ver != 1) {
            return AbiReport(false, bytes.size, hash32, hash7, false, emptySet(), listOf("Unsupported WASM version $ver"))
        }

        val types = mutableListOf<Pair<List<Int>, List<Int>>>()
        val importFuncTypes = mutableListOf<Int>()
        val funcTypes = mutableListOf<Int>()
        var memories = 0
        var memoryImported = false
        val exports = linkedMapOf<String, Pair<Int, Int>>()
        var embeddedMetaJson: String? = null

        try {
            val r = Reader(bytes, 8)
            while (r.remaining > 0) {
                val sid = r.u8()
                val slen = r.u32()
                val sr = Reader(r.bytes(slen))
                when (sid) {
                    0 -> {
                        val nm = sr.name()
                        if (nm == ".felucca_meta") {
                            embeddedMetaJson = String(sr.bytes(sr.remaining), Charsets.UTF_8)
                        }
                    }
                    1 -> {
                        val cnt = sr.u32()
                        repeat(cnt) {
                            if (sr.u8() != 0x60) throw IllegalArgumentException("Invalid type form")
                            val np = sr.u32()
                            val p = List(np) { sr.u8() }
                            val nr = sr.u32()
                            val res = List(nr) { sr.u8() }
                            types.add(p to res)
                        }
                    }
                    2 -> {
                        val cnt = sr.u32()
                        repeat(cnt) {
                            sr.name()
                            sr.name()
                            val kind = sr.u8()
                            when (kind) {
                                0 -> importFuncTypes.add(sr.u32())
                                1 -> { sr.u8(); val f = sr.u8(); sr.u32(); if ((f and 1) != 0) sr.u32() }
                                2 -> {
                                    val f = sr.u8()
                                    sr.u32()
                                    if ((f and 1) != 0) sr.u32()
                                    memories++
                                    memoryImported = true
                                }
                                3 -> { sr.u8(); sr.u8() }
                                else -> throw IllegalArgumentException("Unknown import kind $kind")
                            }
                        }
                    }
                    3 -> {
                        val cnt = sr.u32()
                        repeat(cnt) { funcTypes.add(sr.u32()) }
                    }
                    5 -> {
                        val cnt = sr.u32()
                        repeat(cnt) {
                            val flags = sr.u8()
                            sr.u32()
                            if ((flags and 1) != 0) sr.u32()
                            memories++
                        }
                    }
                    7 -> {
                        val cnt = sr.u32()
                        repeat(cnt) {
                            val nm = sr.name()
                            val kind = sr.u8()
                            val idx = sr.u32()
                            exports[nm] = kind to idx
                        }
                    }
                }
            }
        } catch (e: Exception) {
            errors.add("Malformed WASM: ${e.message}")
            return AbiReport(false, bytes.size, hash32, hash7, false, exports.keys.toSet(), errors)
        }

        val meta = mergeMeta(parseMetaJson(embeddedMetaJson), parseMetaJson(sidecarMetaJson))

        if (memories == 0) errors.add("No linear memory declared")
        val memExp = memoryImported || (exports["memory"]?.let { it.first == 2 && it.second == 0 } ?: false)
        if (!memExp) errors.add("Linear memory not exported as 'memory'")

        val allFuncs = importFuncTypes + funcTypes
        fun funcSig(name: String): Pair<List<Int>, List<Int>>? {
            val exp = exports[name] ?: return null
            if (exp.first != 0) return null
            val ti = allFuncs.getOrNull(exp.second) ?: return null
            return types.getOrNull(ti)
        }

        // 1) FELUCCA ABI
        val hasAnyFelucca = listOf("fl_dsp_init", "fl_dsp_set_param", "fl_dsp_process").any { it in exports }
        val flInitSig = funcSig("fl_dsp_init")
        val flParamSig = funcSig("fl_dsp_set_param")
        val flProcSig = funcSig("fl_dsp_process")
        val flMidiSig = funcSig("fl_dsp_midi")
        val flTransportSig = funcSig("fl_dsp_transport")

        // 2) HEAVY hvcc ABI
        val hvNewName = exports.keys.firstOrNull { nm ->
            exports[nm]?.first == 0 && (
                nm == "hv_new" ||
                    (nm.startsWith("hv_") && nm.endsWith("_new") && !nm.endsWith("_new_with_options"))
                )
        }
        val hvNewSig = hvNewName?.let { funcSig(it) }
        val hvProcName = when {
            "hv_process" in exports -> "hv_process"
            "hv_processInline" in exports -> "hv_processInline"
            else -> null
        }
        val hvProcSig = hvProcName?.let { funcSig(it) }

        // 3) FAUST WASM ABI
        val faustInitName = when {
            "init" in exports -> "init"
            "instanceInit" in exports -> "instanceInit"
            else -> null
        }
        val faustInitSig = faustInitName?.let { funcSig(it) }
        val faustComputeSig = funcSig("compute")
        val faustSetParamSig = funcSig("setParamValue")

        var detectedAbi: WasmDspAbi? = null
        var hasMidi = meta.hasMidi
        var hasTransport = false

        if (hasAnyFelucca) {
            val required = mapOf(
                "fl_dsp_init" to (listOf(VAL_I32) to emptyList<Int>()),
                "fl_dsp_set_param" to (listOf(VAL_I32, VAL_F32) to emptyList<Int>()),
                "fl_dsp_process" to (listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32, VAL_I32) to emptyList<Int>()),
            )
            var feluccaOk = true
            for ((name, sig) in required) {
                val exp = exports[name]
                if (exp == null) {
                    errors.add("Missing export '$name'")
                    feluccaOk = false
                    continue
                }
                if (exp.first != 0) {
                    errors.add("Export '$name' is not a function")
                    feluccaOk = false
                    continue
                }
                val actual = funcSig(name)
                if (actual != sig) {
                    errors.add("Export '$name' signature mismatch")
                    feluccaOk = false
                }
            }
            if (feluccaOk) {
                detectedAbi = WasmDspAbi.FELUCCA
                if (flMidiSig == (listOf(VAL_I32, VAL_I32, VAL_I32) to emptyList<Int>())) {
                    hasMidi = true
                }
                if (flTransportSig != null) {
                    if (flTransportSig == (listOf(VAL_F32, VAL_I32, VAL_F32) to emptyList<Int>())) {
                        hasTransport = true
                    } else {
                        errors.add("Export 'fl_dsp_transport' signature mismatch")
                    }
                }
            }
        } else if (hvNewName != null || hvProcName != null) {
            if (hvNewName == null || hvNewSig == null) {
                errors.add("Missing Heavy constructor 'hv_new' / 'hv_*_new'")
            } else {
                val newOk = hvNewSig.first.size == 1 &&
                    (hvNewSig.first[0] == VAL_F64 || hvNewSig.first[0] == VAL_F32 || hvNewSig.first[0] == VAL_I32) &&
                    hvNewSig.second == listOf(VAL_I32)
                if (!newOk) errors.add("Heavy constructor '$hvNewName' signature mismatch")
            }
            if (hvProcName == null || hvProcSig == null) {
                errors.add("Missing Heavy process export 'hv_process' or 'hv_processInline'")
            } else {
                val procOk = hvProcSig.first == listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32) &&
                    (hvProcSig.second.isEmpty() || hvProcSig.second == listOf(VAL_I32))
                if (!procOk) errors.add("Heavy export '$hvProcName' signature mismatch")
            }
            if (errors.isEmpty() || (errors.none { it.startsWith("Missing") || it.startsWith("Heavy") })) {
                detectedAbi = WasmDspAbi.HVCC_HEAVY
                if ("hv_sendMessageToReceiverV" in exports ||
                    "hv_sendMessageToReceiverFF" in exports ||
                    "hv_sendMessageToReceiverFFF" in exports
                ) {
                    hasMidi = true
                }
            }
        } else if (faustInitName != null || "compute" in exports || "setParamValue" in exports) {
            if (faustInitName == null || faustInitSig != (listOf(VAL_I32, VAL_I32) to emptyList<Int>())) {
                errors.add("Missing or invalid Faust 'init'/'instanceInit(i32, i32)'")
            }
            if (faustComputeSig != (listOf(VAL_I32, VAL_I32, VAL_I32, VAL_I32) to emptyList<Int>())) {
                errors.add("Missing or invalid Faust 'compute(i32, i32, i32, i32)'")
            }
            val fSetOk = faustSetParamSig != null &&
                faustSetParamSig.first.size == 3 &&
                faustSetParamSig.first[0] == VAL_I32 &&
                faustSetParamSig.first[1] == VAL_I32 &&
                (faustSetParamSig.first[2] == VAL_F32 || faustSetParamSig.first[2] == VAL_F64) &&
                faustSetParamSig.second.isEmpty()
            if (!fSetOk) {
                errors.add("Missing or invalid Faust 'setParamValue(i32, i32, f32|f64)'")
            }
            if (errors.none { it.contains("Faust") }) {
                detectedAbi = WasmDspAbi.FAUST_WASM
            }
        } else {
            errors.add("Missing required ABI exports (fl_dsp_*, hv_*, or faust wasm)")
        }

        // Preserve non-null check for unused local vals
        if (flInitSig != null && flParamSig != null && flProcSig != null && detectedAbi == null) {
            detectedAbi = WasmDspAbi.FELUCCA
        }

        return AbiReport(
            ok = errors.isEmpty(),
            sizeBytes = bytes.size,
            hash32 = hash32,
            hash7 = hash7,
            memoryExported = memExp,
            exports = exports.keys.toSet(),
            errors = errors,
            abi = detectedAbi,
            hasMidi = hasMidi,
            hasTransport = hasTransport,
            meta = meta.copy(hasMidi = hasMidi),
        )
    }

    /** Generates a standalone zero-import demo sine/insert `.wasm` binary (matching `dsp2felucca.py --demo-sine`). */
    fun buildDemoSineWasm(): ByteArray {
        fun u32(n: Int): ByteArray {
            val out = ByteArrayOutputStream()
            var v = n
            while (true) {
                val b = v and 0x7F
                v = v ushr 7
                if (v != 0) out.write(b or 0x80) else { out.write(b); break }
            }
            return out.toByteArray()
        }
        fun s32(n: Int): ByteArray {
            val out = ByteArrayOutputStream()
            var v = n
            while (true) {
                val b = v and 0x7F
                v = v shr 7
                val done = (v == 0 && (b and 0x40) == 0) || (v == -1 && (b and 0x40) != 0)
                out.write(if (done) b else (b or 0x80))
                if (done) break
            }
            return out.toByteArray()
        }
        fun f32(v: Float): ByteArray = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array()
        fun sec(id: Int, payload: ByteArray): ByteArray = ByteArrayOutputStream().apply {
            write(id); write(u32(payload.size)); write(payload)
        }.toByteArray()
        fun str(s: String): ByteArray = s.toByteArray(Charsets.UTF_8).let { u32(it.size) + it }
        fun i32c(v: Int) = byteArrayOf(0x41) + s32(v)
        fun f32c(v: Float) = byteArrayOf(0x43) + f32(v)
        fun f32Store(off: Int = 0) = byteArrayOf(0x38, 0x02) + u32(off)
        fun f32Load(off: Int = 0) = byteArrayOf(0x2A, 0x02) + u32(off)
        fun lget(i: Int) = byteArrayOf(0x20) + u32(i)
        fun lset(i: Int) = byteArrayOf(0x21) + u32(i)
        fun ltee(i: Int) = byteArrayOf(0x22) + u32(i)

        val typeSec = sec(
            1,
            u32(3) +
                byteArrayOf(0x60, 1, VAL_I32.toByte(), 0) +
                byteArrayOf(0x60, 2, VAL_I32.toByte(), VAL_F32.toByte(), 0) +
                byteArrayOf(0x60, 5, VAL_I32.toByte(), VAL_I32.toByte(), VAL_I32.toByte(), VAL_I32.toByte(), VAL_I32.toByte(), 0),
        )
        val funcSec = sec(3, u32(3) + byteArrayOf(0, 1, 2))
        val memSec = sec(5, u32(1) + byteArrayOf(0x01) + u32(2) + u32(2))
        val expPayload = ByteArrayOutputStream().apply {
            write(u32(4))
            write(str("memory")); write(0x02); write(u32(0))
            write(str("fl_dsp_init")); write(0x00); write(u32(0))
            write(str("fl_dsp_set_param")); write(0x00); write(u32(1))
            write(str("fl_dsp_process")); write(0x00); write(u32(2))
        }.toByteArray()
        val expSec = sec(7, expPayload)

        val b0 = ByteArrayOutputStream().apply {
            write(0x00)
            write(lget(0)); write(i32c(0)); write(0x4C)
            write(byteArrayOf(0x04, 0x40)); write(i32c(48000)); write(lset(0)); write(0x0B)
            write(i32c(0)); write(lget(0)); write(0xB2); write(f32Store(0))
            write(i32c(0)); write(f32c(0f)); write(f32Store(4))
            write(i32c(0)); write(f32c(0.5f)); write(f32Store(16))
            write(i32c(0)); write(f32c(0.35f)); write(f32Store(20))
            write(i32c(0)); write(f32c(1.0f)); write(f32Store(24))
            write(0x0B)
        }.toByteArray()

        val b1 = ByteArrayOutputStream().apply {
            write(0x00)
            write(lget(0)); write(i32c(8)); write(0x49)
            write(byteArrayOf(0x04, 0x40))
            write(i32c(16)); write(lget(0)); write(i32c(2)); write(byteArrayOf(0x74, 0x6A))
            write(lget(1)); write(f32c(1.0f)); write(0x96); write(f32c(0.0f)); write(0x97)
            write(f32Store(0))
            write(0x0B); write(0x0B)
        }.toByteArray()

        val b2 = ByteArrayOutputStream().apply {
            write(u32(2))
            write(u32(2)); write(VAL_I32)
            write(u32(6)); write(VAL_F32)
            write(lget(4)); write(i32c(0)); write(0x4C)
            write(byteArrayOf(0x04, 0x40, 0x0F, 0x0B))
            write(f32c(2.0f))
            write(f32c(110.0f)); write(i32c(0)); write(f32Load(16)); write(f32c(770.0f)); write(byteArrayOf(0x94.toByte(), 0x92.toByte()))
            write(0x94)
            write(i32c(0)); write(f32Load(0)); write(f32c(1.0f)); write(0x97)
            write(0x95); write(lset(8))
            write(i32c(0)); write(f32Load(4)); write(lset(7))
            write(i32c(0)); write(f32Load(20)); write(f32c(0.5f)); write(0x94); write(lset(9))
            write(i32c(0)); write(f32Load(24)); write(lset(10))
            write(i32c(0)); write(lset(5))
            write(byteArrayOf(0x03, 0x40))
            write(lget(5)); write(i32c(2)); write(0x74); write(lset(6))
            write(lget(7)); write(f32c(1.0f)); write(lget(7)); write(byteArrayOf(0x8B.toByte(), 0x93.toByte()))
            write(0x94); write(f32c(4.0f)); write(0x94); write(ltee(11))
            write(f32c(0.775f)); write(f32c(0.225f)); write(lget(11)); write(byteArrayOf(0x8B.toByte(), 0x94.toByte(), 0x92.toByte(), 0x94.toByte()))
            write(lget(9)); write(0x94); write(lset(12))
            write(lget(2)); write(lget(6)); write(0x6A)
            write(lget(0)); write(0x45); write(byteArrayOf(0x04, VAL_F32.toByte()))
            write(f32c(0.0f)); write(0x05)
            write(lget(0)); write(lget(6)); write(0x6A); write(f32Load(0)); write(lget(10)); write(0x94)
            write(0x0B); write(lget(12)); write(0x92); write(f32Store(0))
            write(lget(3)); write(lget(6)); write(0x6A)
            write(lget(1)); write(0x45); write(byteArrayOf(0x04, VAL_F32.toByte()))
            write(f32c(0.0f)); write(0x05)
            write(lget(1)); write(lget(6)); write(0x6A); write(f32Load(0)); write(lget(10)); write(0x94)
            write(0x0B); write(lget(12)); write(0x92); write(f32Store(0))
            write(lget(7)); write(lget(8)); write(0x92); write(ltee(7))
            write(f32c(1.0f)); write(0x60); write(byteArrayOf(0x04, 0x40))
            write(lget(7)); write(f32c(2.0f)); write(0x93); write(lset(7)); write(0x0B)
            write(lget(5)); write(i32c(1)); write(0x6A); write(ltee(5))
            write(lget(4)); write(0x48); write(byteArrayOf(0x0D, 0x00)); write(0x0B)
            write(i32c(0)); write(lget(7)); write(f32Store(4)); write(0x0B)
        }.toByteArray()

        val codePayload = ByteArrayOutputStream().apply {
            write(u32(3))
            for (b in listOf(b0, b1, b2)) {
                write(u32(b.size)); write(b)
            }
        }.toByteArray()
        val codeSec = sec(10, codePayload)

        return ByteArrayOutputStream().apply {
            write(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00))
            write(typeSec); write(funcSec); write(memSec); write(expSec); write(codeSec)
        }.toByteArray()
    }

    /** Returns the app's `dsp/` directory for User DSP `.wasm` files, creating it if needed. */
    fun dspDir(filesDir: File): File = File(filesDir, "dsp").apply { if (!exists()) mkdirs() }

    /** Lists `.wasm` files inside `filesDir/dsp/`. */
    fun listUserWasmFiles(filesDir: File): List<File> =
        dspDir(filesDir).listFiles { f -> f.isFile && f.extension.equals("wasm", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

    /**
     * Scans `/sdcard/Documents/felucca_unleashed/dsp/` for user `.wasm` modules,
     * gracefully returning an empty list if unmounted or permission is unavailable.
     */
    fun listSharedDspWasmFiles(sharedDir: File = File(SHARED_DSP_DIR_PATH)): List<File> =
        runCatching {
            if (!sharedDir.isDirectory || !sharedDir.canRead()) return emptyList()
            sharedDir.listFiles { f -> f.isFile && f.extension.equals("wasm", ignoreCase = true) }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
        }.getOrElse { emptyList() }

    /** Merges `filesDir/dsp/` and shared `/sdcard/Documents/felucca_unleashed/dsp/` without duplicate file names. */
    fun listAllUserWasmFiles(filesDir: File, sharedDir: File = File(SHARED_DSP_DIR_PATH)): List<File> {
        val merged = linkedMapOf<String, File>()
        for (f in listUserWasmFiles(filesDir)) {
            merged[f.name.lowercase()] = f
        }
        for (f in listSharedDspWasmFiles(sharedDir)) {
            merged.putIfAbsent(f.name.lowercase(), f)
        }
        return merged.values.sortedBy { it.name.lowercase() }
    }

    /** Reads an optional companion `.json` sidecar file next to [wasmFile] if present. */
    fun readSidecarJson(wasmFile: File): String? = runCatching {
        val parent = wasmFile.parentFile ?: return null
        val jsonFile = File(parent, "${wasmFile.nameWithoutExtension}.json")
        if (!jsonFile.isFile || !jsonFile.canRead() || jsonFile.length() !in 1L..MAX_SIDECAR_JSON_BYTES) return null
        jsonFile.readText(Charsets.UTF_8)
    }.getOrNull()

    /** Copies/imports a `.wasm` binary (plus optional [sidecarJson]) into `filesDir/dsp/`,
     *  and optionally mirrors to [workspaceDspDir] (non-fatal if unwritable). */
    @JvmOverloads
    fun importWasmToDspDir(
        filesDir: File,
        name: String,
        bytes: ByteArray,
        sidecarJson: String? = null,
        workspaceDspDir: File? = null,
    ): File {
        val rawName = File(name).name.ifBlank { "imported.wasm" }
        val safeName = if (rawName.endsWith(".wasm", ignoreCase = true)) rawName else "$rawName.wasm"
        val dir = dspDir(filesDir)
        val outFile = File(dir, safeName)
        outFile.writeBytes(bytes)
        if (!sidecarJson.isNullOrBlank()) {
            val jsonFile = File(dir, "${outFile.nameWithoutExtension}.json")
            jsonFile.writeText(sidecarJson, Charsets.UTF_8)
        }
        if (workspaceDspDir != null && workspaceDspDir.absolutePath != dir.absolutePath) {
            runCatching {
                if (!workspaceDspDir.exists()) workspaceDspDir.mkdirs()
                val mirrorFile = File(workspaceDspDir, safeName)
                mirrorFile.writeBytes(bytes)
                if (!sidecarJson.isNullOrBlank()) {
                    File(workspaceDspDir, "${outFile.nameWithoutExtension}.json")
                        .writeText(sidecarJson, Charsets.UTF_8)
                }
            }
        }
        return outFile
    }

    /** Ensures a starter `demo_sine.wasm` exists in `filesDir/dsp/` for instant offline testing. */
    fun ensureDemoWasm(filesDir: File): File {
        val f = File(dspDir(filesDir), "demo_sine.wasm")
        if (!f.isFile || f.length() == 0L) {
            f.writeBytes(buildDemoSineWasm())
        }
        return f
    }

    fun validateAndTestNative(bytes: ByteArray, param0: Float = 0.5f, param1: Float = 0.8f): JSONObject {
        com.quixotic7.remotefm1.NativeLibs.loadCore()
        return JSONObject(nativeValidateAndTestWasm(bytes, param0, param1))
    }

    @JvmOverloads
    fun testWasmMidiNative(
        bytes: ByteArray,
        metaJson: String = "",
        note: Int = 60,
        velocity: Int = 110,
        pitchBend14: Int = 8192,
        cc1: Int = 64,
        frames: Int = 512,
    ): JSONObject {
        com.quixotic7.remotefm1.NativeLibs.loadCore()
        return JSONObject(nativeTestWasmMidi(bytes, metaJson, note, velocity, pitchBend14, cc1, frames))
    }

    fun neuralProcessBlockNative(model: Int, drive01: Float, bias01: Float, left: FloatArray, right: FloatArray? = null): Boolean {
        com.quixotic7.remotefm1.NativeLibs.loadCore()
        return nativeNeuralProcessBlock(model, drive01, bias01, left, right)
    }

    @JvmStatic
    external fun nativeValidateAndTestWasm(bytes: ByteArray, param0: Float, param1: Float): String

    @JvmStatic
    external fun nativeTestWasmMidi(
        bytes: ByteArray,
        metaJson: String,
        note: Int,
        velocity: Int,
        pitchBend14: Int,
        cc1: Int,
        frames: Int,
    ): String

    @JvmStatic
    external fun nativeNeuralProcessBlock(model: Int, drive01: Float, bias01: Float, left: FloatArray, right: FloatArray?): Boolean
}
