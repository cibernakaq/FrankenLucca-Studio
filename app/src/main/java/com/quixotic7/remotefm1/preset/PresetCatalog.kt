// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.preset

import android.content.Context
import android.content.SharedPreferences
import com.quixotic7.remotefm1.folder.Fs
import com.quixotic7.remotefm1.folder.RemoteFolder
import com.quixotic7.remotefm1.folder.RemoteFolderHost
import com.quixotic7.remotefm1.ui.faceplate.PanelFeed
import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.faceplate.resolveFrankenLuccaEngineAlias
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** Eight Flagship-First Workstation Engine Families grouping all 72 consolidated FrankenLucca Unleashed engines. */
enum class WorkstationEngineFamily(val label: String) {
    WAVETABLE_HYBRID_ENSEMBLE("Flagship Hybrid & Wavetable"),
    VIRTUAL_ANALOG_CLASSICS("Virtual Analog & Classics"),
    FM_PHASE_CHAOS("FM, Phase & Chaos"),
    PHYSICAL_KEYS_ORGANS("Physical Modeling, Winds & Keys"),
    GRANULAR_SAMPLER_VOCODER("Granular, Sampler & Vocoder"),
    BIO_ORGANIC_PERCUSSION("Bio-Acoustic, Organic & Percussion"),
    MODULAR_AI_WASM("Modular, AI & User WASM"),
    SPECTRAL_EXPERIMENTAL("Spectral & Experimental");

    companion object {
        fun resolveEngineAlias(engineId: Int): Int = resolveFrankenLuccaEngineAlias(engineId)

        fun fromCatalogFamily(raw: String, engineId: Int = -1): WorkstationEngineFamily {
            val s = raw.trim().lowercase()
            return when {
                s.contains("flagship") || s.contains("wavetable") -> WAVETABLE_HYBRID_ENSEMBLE
                s.contains("virtual analog") || s.contains("classics") || s.contains("polysynth") -> VIRTUAL_ANALOG_CLASSICS
                s.contains("fm,") || s.contains("phase") || s.contains("chaos") -> FM_PHASE_CHAOS
                s.contains("bio-acoustic") || s.contains("organic") || s.contains("percussion") || s.contains("drum") -> BIO_ORGANIC_PERCUSSION
                s.contains("physical") || s.contains("winds") || s.contains("keys") || s.contains("organs") -> PHYSICAL_KEYS_ORGANS
                s.contains("granular") || s.contains("sampler") || s.contains("vocoder") -> GRANULAR_SAMPLER_VOCODER
                s.contains("modular") || s.contains("wasm") || s.contains("ai") -> MODULAR_AI_WASM
                s.contains("spectral") || s.contains("experimental") || s.contains("microsound") -> SPECTRAL_EXPERIMENTAL
                else -> fromEngineId(engineId)
            }
        }

        fun fromEngineId(engineId: Int): WorkstationEngineFamily = when (resolveEngineAlias(engineId)) {
            53, 61, 29, 55, 57, 70, 17, 22, 15, 21, 68 -> WAVETABLE_HYBRID_ENSEMBLE
            32, 48, 26, 18, 56, 41, 42, 59, 44, 45, 0, 16, 23, 3 -> VIRTUAL_ANALOG_CLASSICS
            46, 12, 1, 31, 27, 77, 71, 69 -> FM_PHASE_CHAOS
            58, 7, 85, 89, 51, 72, 74, 82, 86, 37, 36, 38, 66, 65 -> PHYSICAL_KEYS_ORGANS
            50, 39, 4, 13, 60, 52, 54, 79, 19, 47 -> GRANULAR_SAMPLER_VOCODER
            62, 73, 64, 34, 40, 10 -> BIO_ORGANIC_PERCUSSION
            35, 88, 67, 84, 63 -> MODULAR_AI_WASM
            75, 76, 78, 80, 81, 83, 87, 90, 91, 92, 93, 94, 95, 96 -> SPECTRAL_EXPERIMENTAL
            else -> WAVETABLE_HYBRID_ENSEMBLE
        }
    }
}

enum class PresetSource(val label: String) {
    FACTORY("Factory ROM"),
    SURGE_BASE("Surge Base"),
    SURGE_FULL("Surge Full"),
    USER("User"),
    SURGE_LOCAL("Surge XT Folder"),
}

enum class SourceFilter(val label: String) {
    ALL("All"),
    FACTORY("Factory"),
    SURGE("Surge"),
    SURGE_BASE("Surge Base"),
    SURGE_FULL("Surge Full"),
    USER("User"),
    SURGE_LOCAL("Surge Folder"),
    META_PRESETS("Meta (.f12)"),
    FAVORITES("Favorites");

    fun matches(preset: CatalogPreset, favorites: Set<String>): Boolean = when (this) {
        ALL -> true
        FACTORY -> preset.source == PresetSource.FACTORY
        SURGE -> preset.source == PresetSource.SURGE_BASE || preset.source == PresetSource.SURGE_FULL
        SURGE_BASE -> preset.source == PresetSource.SURGE_BASE
        SURGE_FULL -> preset.source == PresetSource.SURGE_FULL
        USER -> preset.source == PresetSource.USER
        SURGE_LOCAL -> preset.source == PresetSource.SURGE_LOCAL
        META_PRESETS -> preset.isMetaPreset
        FAVORITES -> preset.id in favorites
    }
}

data class CatalogEngine(
    val id: Int,
    val name: String,
    val familyRaw: String,
    val family: WorkstationEngineFamily,
    val rank: Int,
    val presetCount: Int,
)

data class CatalogPreset(
    val id: String,
    val name: String,
    val shortName: String,
    val source: PresetSource,
    val engineId: Int,
    val engineName: String,
    val family: WorkstationEngineFamily,
    val cat2: Cat2,
    val author: String = "",
    val categoryRaw: String = "",
    val tags: String = "",
    val catTop: String = "",
    val subcat: String = "",
    val tagsList: List<String> = emptyList(),
    val tagsMask: Int = 0,
    val factoryIndex: Int = -1,
    val bankFile: String = "",
    val bankIndex: Int = -1,
    val libIndex: Int = -1,
    val filePath: String = "",
    val wtRefs: List<String> = emptyList(),
    val wtHashes: List<Long> = emptyList(),
    val sceneMode: Int = 0,
    val smatCount: Int = 0,
    val oscTypes: List<Int> = emptyList(),
    val fxIds: List<Int> = emptyList(),
    val isMetaPreset: Boolean = false,
    val trackCount: Int = 1,
    val hasPattern: Boolean = false,
    val hasFx: Boolean = false,
)

data class SurgeLocalFxpEntry(
    val relativePath: String,
    val folderHint: String = "",
    val byteLoader: () -> ByteArray?,
)

enum class ApplyMethod {
    ROM_ED_PRESET,
    ROM_P600_EXT,
    FIRMWARE_LIB_INDEX,
    STREAM_ULP2,
    STREAM_FXP_TRANSPILER,
    STREAM_F12,
    STREAM_ULP3,
}

data class ApplyPresetResult(
    val ok: Boolean,
    val presetId: String,
    val method: ApplyMethod,
    val framesSent: Int,
    val wavetablesBound: Int = 0,
    val wavetablesStreamed: Int = 0,
    val error: String = "",
)

/** Parsed `ED_CRV op 83` or `op 84` SysEx reply from firmware (`editor_crv.c`). */
sealed class PresetSysExReply {
    data class Op83LibSummary(
        val libCount: Int,
        val wtUsed: Int,
        val engineCount: Int,
        val activeCat: Int,
        val sx2Mask: Int,
    ) : PresetSysExReply()

    data class Op83LibLoadAck(
        val ok: Boolean,
        val track: Int,
        val libIndex: Int,
        val engineId: Int,
    ) : PresetSysExReply()

    data class Op83StreamBeginAck(
        val ok: Boolean,
        val kind: Int,
        val arg0: Int,
        val totalBytes: Int,
    ) : PresetSysExReply()

    data class Op83StreamChunkAck(
        val ok: Boolean,
        val chunkIndex: Int,
        val bytesReceived: Int,
    ) : PresetSysExReply()

    data class Op83StreamCommitAck(
        val ok: Boolean,
        val kind: Int,
        val result: Int,
    ) : PresetSysExReply()

    data class Op83BindWtAck(
        val ok: Boolean,
        val track: Int,
        val scene: Int,
        val osc: Int,
        val cacheSlot: Int,
    ) : PresetSysExReply()

    data class Op84Summary(
        val track: Int,
        val sx2Active: Boolean,
        val sceneMode: Int,
        val splitKey: Int,
        val sceneMix: Int,
        val sceneAOscTypes: List<Int>,
        val sceneAFlt1Type: Int,
        val sceneAFlt1Cutoff: Int,
        val sceneAFlt1Res: Int,
        val sceneBOscTypes: List<Int>,
        val wtSlotA0: Int, // -1 if unbound
        val wtSlotB0: Int, // -1 if unbound
    ) : PresetSysExReply()

    data class Op84SetFieldAck(
        val ok: Boolean,
        val track: Int,
        val fieldId: Int,
        val rawValue: Int,
        val sx2Active: Boolean,
    ) : PresetSysExReply()

    data class Op87MetaQueryReply(
        val ok: Boolean,
        val protoVersion: Int,
        val ntrk: Int,
        val maxCap: Int,
        val f12Size: Int,
        val ulp3Size: Int,
        val rxLen: Int,
        val rxSeq: Int,
    ) : PresetSysExReply()

    data class Op87UploadAck(
        val sub: Int,
        val ok: Boolean,
        val rc: Int,
        val seq: Int,
        val rxLen: Int,
        val applied: Boolean = false,
    ) : PresetSysExReply()

    data class Op87CommitAck(
        val sub: Int,
        val ok: Boolean,
        val rc: Int,
        val rxLen: Int,
    ) : PresetSysExReply()

    data class Op87ExportChunk(
        val sub: Int,
        val ok: Boolean,
        val rc: Int,
        val totalLen: Int,
        val offset: Int,
        val data: ByteArray,
    ) : PresetSysExReply()

    data class Op87NlockVarState(
        val trk: Int,
        val varIndex: Int,
        val active: Boolean,
        val eMask: Int,
        val eValues: List<Int>,
        val envMask: Int,
        val envValues: List<Int>,
        val cutOff: Int,
        val resOff: Int,
        val panOff: Int,
        val tuneSt: Int,
        val velScale: Int,
        val fxSendOff: Int,
        val dualSubEng: Int,
        val routeTrk: Int,
        val label: String,
    ) : PresetSysExReply()

    data class Op87NlockSummary(
        val trk: Int,
        val actMask: Int,
        val eovrMask: Int,
        val hasNlock: Boolean,
        val hasEovr: Boolean,
        val routeCount: Int,
    ) : PresetSysExReply()

    data class Op87NlockAck(
        val sub: Int,
        val trk: Int,
        val ok: Boolean,
        val arg0: Int = 0,
        val arg1: Int = 0,
        val arg2: Int = 0,
    ) : PresetSysExReply()

    data class StepStateReply(
        val trk: Int,
        val stepIndex: Int,
        val noteCount: Int,
        val notes: List<Int>,
        val time: Int,
        val flags: Int,
        val vel: Int,
        val hitMask: Int,
        val accMask: Int,
        val chance: Int,
        val ratchet: Int,
        val nudge: Int,
        val cond: Int,
    ) : PresetSysExReply()
}

/** Persistence abstraction for starred preset IDs (SharedPreferences on Android, in-memory in JVM tests). */
interface FavoritesStore {
    fun load(): Set<String>
    fun save(ids: Set<String>)
}

class InMemoryFavoritesStore(initial: Set<String> = emptySet()) : FavoritesStore {
    private var stored: Set<String> = initial.toSet()
    override fun load(): Set<String> = stored
    override fun save(ids: Set<String>) {
        stored = ids.toSet()
    }
}

class PrefsFavoritesStore(
    private val prefs: SharedPreferences,
    private val key: String = KEY_FAVORITES,
) : FavoritesStore {
    override fun load(): Set<String> = prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()
    override fun save(ids: Set<String>) {
        prefs.edit().putStringSet(key, ids.toSet()).apply()
    }

    companion object {
        const val KEY_FAVORITES = "preset_favorites_v1"
    }
}

/**
 * Thread-safe, Compose-observable unified preset catalog covering all 70 built-in ROM engines,
 * Surge XT Base (`641`) & Full (`3,563`) banks, user `/data/presets/` files, mounted Surge XT `.fxp`
 * trees, `Favorites ★`, multi-criteria query filtering, and `ED_PRESET` / `ED_CRV op 83 & 84` SysEx dispatch.
 */
class PresetCatalog(
    private val favoritesStore: FavoritesStore = InMemoryFavoritesStore(),
    val wavetableResolver: WavetableResolver = WavetableResolver(),
) {
    private val lock = Any()

    private val factoryEnginesList = ArrayList<CatalogEngine>(80)
    private val engineNameById = HashMap<Int, String>(80)
    private val engineFamilyById = HashMap<Int, WorkstationEngineFamily>(80)

    private val factoryPresets = ArrayList<CatalogPreset>(2200)
    private val surgeCatalogPresets = ArrayList<CatalogPreset>(3600)
    private var surgeCatalogIsFull = false
    private val surgeBankKeyIndex = HashMap<String, CatalogPreset>(3600)

    private val userPresets = ArrayList<CatalogPreset>(512)
    private val surgeLocalPresets = ArrayList<CatalogPreset>(4096)

    private val presetByteLoaders = ConcurrentHashMap<String, () -> ByteArray?>()
    private val bankByteLoaders = ConcurrentHashMap<String, () -> ByteArray?>()
    private val cachedWtHashes = ConcurrentHashMap.newKeySet<Long>()

    private val _engines = MutableStateFlow<List<CatalogEngine>>(emptyList())
    val engines: StateFlow<List<CatalogEngine>> = _engines.asStateFlow()

    private val _presets = MutableStateFlow<List<CatalogPreset>>(emptyList())
    val presets: StateFlow<List<CatalogPreset>> = _presets.asStateFlow()

    private val _favorites = MutableStateFlow(favoritesStore.load())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    /** Loads `assets/packs/factory_catalog.json` (55 consolidated engines + presets, resolving legacy aliases). */
    fun loadFactoryCatalogJson(jsonText: String): Int {
        val root = JSONObject(jsonText)
        val enginesArr = root.optJSONArray("engines")
        val presetsArr = root.optJSONArray("presets")

        val parsedEngines = ArrayList<CatalogEngine>(enginesArr?.length() ?: 0)
        val nameMap = HashMap<Int, String>(80)
        val famMap = HashMap<Int, WorkstationEngineFamily>(80)

        if (enginesArr != null) {
            for (i in 0 until enginesArr.length()) {
                val obj = enginesArr.getJSONObject(i)
                val rawId = obj.getInt("id")
                val id = WorkstationEngineFamily.resolveEngineAlias(rawId)
                if (rawId != id) continue
                val name = obj.optString("name", "ENG $id")
                val familyRaw = obj.optString("family", "")
                val fam = WorkstationEngineFamily.fromCatalogFamily(familyRaw, id)
                val rank = obj.optInt("rank", i)
                val npresets = obj.optInt("npresets", 0)
                if (nameMap.containsKey(id)) continue
                parsedEngines.add(
                    CatalogEngine(
                        id = id,
                        name = name,
                        familyRaw = familyRaw,
                        family = fam,
                        rank = rank,
                        presetCount = npresets,
                    )
                )
                nameMap[id] = name
                famMap[id] = fam
            }
            for (i in 0 until enginesArr.length()) {
                val obj = enginesArr.getJSONObject(i)
                val id = WorkstationEngineFamily.resolveEngineAlias(obj.getInt("id"))
                if (nameMap.containsKey(id)) continue
                val name = obj.optString("name", "ENG $id")
                val familyRaw = obj.optString("family", "")
                val fam = WorkstationEngineFamily.fromCatalogFamily(familyRaw, id)
                val rank = obj.optInt("rank", i)
                val npresets = obj.optInt("npresets", 0)
                parsedEngines.add(
                    CatalogEngine(
                        id = id,
                        name = name,
                        familyRaw = familyRaw,
                        family = fam,
                        rank = rank,
                        presetCount = npresets,
                    )
                )
                nameMap[id] = name
                famMap[id] = fam
            }
            parsedEngines.sortBy { it.rank }
        }

        val parsedPresets = ArrayList<CatalogPreset>(presetsArr?.length() ?: 0)
        if (presetsArr != null) {
            for (i in 0 until presetsArr.length()) {
                val obj = presetsArr.getJSONObject(i)
                val rawEngId = obj.getInt("engine")
                val engId = WorkstationEngineFamily.resolveEngineAlias(rawEngId)
                val engName = nameMap[engId] ?: obj.optString("engine_name", "ENG $engId")
                val familyRaw = obj.optString("family", "")
                val fam = famMap[engId] ?: WorkstationEngineFamily.fromCatalogFamily(familyRaw, engId)
                val idx = obj.getInt("index")
                val name = obj.optString("name", "PRESET $idx")
                val cat2Id = obj.optInt("cat2", 0)
                val catName = obj.optString("cat_name", "")
                val cat2 = Cat2.fromId(cat2Id).let {
                    if (it == Cat2.NONE && catName.isNotBlank()) Cat2.fromSurgeCategory(catName) else it
                }
                val catTop = obj.optString("cat_top", "").ifBlank { CatalogTaxonomy.fromCat2(cat2).first }
                val subcat = obj.optString("subcat", "").ifBlank { CatalogTaxonomy.fromCat2(cat2).second }
                val tagsList = jsonStringList(obj.optJSONArray("tags"))
                val tagsMask = obj.optInt("tags_mask", 0)
                parsedPresets.add(
                    CatalogPreset(
                        id = "rom:$engId:$idx",
                        name = name,
                        shortName = name.take(12),
                        source = PresetSource.FACTORY,
                        engineId = engId,
                        engineName = engName,
                        family = fam,
                        cat2 = cat2,
                        categoryRaw = catName,
                        tags = tagsList.joinToString(" "),
                        catTop = catTop,
                        subcat = subcat,
                        tagsList = tagsList,
                        tagsMask = tagsMask,
                        factoryIndex = idx,
                    )
                )
            }
        }

        synchronized(lock) {
            factoryEnginesList.clear()
            factoryEnginesList.addAll(parsedEngines)
            engineNameById.clear()
            engineNameById.putAll(nameMap)
            engineFamilyById.clear()
            engineFamilyById.putAll(famMap)
            factoryPresets.clear()
            factoryPresets.addAll(parsedPresets)
            rebuildLocked()
        }
        return parsedPresets.size
    }

    /**
     * Loads `surge_catalog.json` (`factory_base`, 641 presets) or `surge_full_catalog.json`
     * (`full_expansion`, 3,563 presets). Full expansion supersedes base catalog entries cleanly.
     */
    fun loadSurgeCatalogJson(jsonText: String, isFullExpansion: Boolean? = null): Int {
        val root = JSONObject(jsonText)
        val packTag = root.optString("pack", "").lowercase()
        val isFull = isFullExpansion ?: (packTag.contains("full") || root.optInt("count", 0) > 1000)
        val src = if (isFull) PresetSource.SURGE_FULL else PresetSource.SURGE_BASE
        val engId = root.optInt("engine", FxpImporter.ENGINE_ID_SURGE)
        val engName = root.optString("engine_name", "SURGE")
        val presetsArr = root.optJSONArray("presets") ?: return 0

        val parsed = ArrayList<CatalogPreset>(presetsArr.length())
        for (i in 0 until presetsArr.length()) {
            val obj = presetsArr.getJSONObject(i)
            val bank = obj.optString("bank", "")
            val index = obj.optInt("index", i)
            val name = obj.optString("name", "SURGE $index")
            val shortName = obj.optString("short_name", name.take(12))
            val author = obj.optString("author", "")
            val categoryRaw = obj.optString("category", "")
            val cat2Id = obj.optInt("cat2", 0)
            val cat2 = Cat2.fromId(cat2Id).let {
                if (it == Cat2.NONE && categoryRaw.isNotBlank()) Cat2.fromSurgeCategory(categoryRaw) else it
            }
            val tags = obj.optString("tags", "")
            val (inferredTop, inferredSub) = CatalogTaxonomy.fromSurgeCategory(categoryRaw, cat2)
            val tagsList = tags.split(Regex("[,;\\s]+")).map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct()
            val sceneMode = obj.optInt("scene_mode", 0)
            val smatCount = obj.optInt("smat_count", 0)
            val wtList = jsonStringList(obj.optJSONArray("wt"))
            val oscList = jsonIntList(obj.optJSONArray("osc"))
            val fxList = jsonIntList(obj.optJSONArray("fx"))
            val id = canonicalBankPresetId(bank, index)
            parsed.add(
                CatalogPreset(
                    id = id,
                    name = name,
                    shortName = shortName,
                    source = src,
                    engineId = engId,
                    engineName = engName,
                    family = WorkstationEngineFamily.WAVETABLE_HYBRID_ENSEMBLE,
                    cat2 = cat2,
                    author = author,
                    categoryRaw = categoryRaw,
                    tags = tags,
                    catTop = inferredTop,
                    subcat = inferredSub,
                    tagsList = tagsList,
                    bankFile = bank,
                    bankIndex = index,
                    filePath = if (bank.isNotEmpty()) "presets/$bank" else "",
                    wtRefs = wtList,
                    sceneMode = sceneMode,
                    smatCount = smatCount,
                    oscTypes = oscList,
                    fxIds = fxList,
                )
            )
        }

        synchronized(lock) {
            // Do not downgrade an already-loaded full catalog back to base unless explicitly cleared.
            if (surgeCatalogIsFull && !isFull && surgeCatalogPresets.isNotEmpty()) {
                return surgeCatalogPresets.size
            }
            surgeCatalogIsFull = isFull
            surgeCatalogPresets.clear()
            surgeCatalogPresets.addAll(parsed)
            surgeBankKeyIndex.clear()
            for (p in parsed) {
                surgeBankKeyIndex[bankKey(p.bankFile, p.bankIndex)] = p
            }
            rebuildLocked()
        }
        return parsed.size
    }

    /** Registers a bank byte loader (e.g., for `SX_BASSES.u2p` on internal storage or assets). */
    fun registerBankLoader(bankFileName: String, loader: () -> ByteArray?) {
        bankByteLoaders[bankFileName.substringAfterLast('/').substringAfterLast('\\').lowercase()] = loader
    }

    /** Registers a wavetable directory or loader map into [wavetableResolver]. */
    fun indexWavetableDirectory(dir: File, validateHeaders: Boolean = false): Int =
        wavetableResolver.indexDirectory(dir, validateHeaders = validateHeaders)

    /**
     * Scans a local preset directory (e.g. `filesDir/frankenlucca_data/presets` or `/sdcard/...`)
     * for `.u2p`, `.u1p`, `.ulb`, `.u2b`, and `.fxp` files. Registers bank byte loaders for Surge
     * catalog banks and parses any custom/user presets into [PresetSource.USER].
     */
    fun scanPresetDirectory(
        dir: File,
        source: PresetSource = PresetSource.USER,
        replaceExistingUser: Boolean = true,
    ): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        val children = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: return 0
        val discovered = ArrayList<CatalogPreset>()
        val catalogBanksSnapshot: Set<String>
        synchronized(lock) {
            catalogBanksSnapshot = surgeBankKeyIndex.keys.toHashSet()
        }

        for (file in children) {
            if (!file.isFile || file.name.startsWith(".")) continue
            val lower = file.name.lowercase()
            if (lower.endsWith(".u2p") || lower.endsWith(".u1p") || lower.endsWith(".ulb") ||
                lower.endsWith(".u2b") || lower.endsWith(".f12") || lower.endsWith(".u3p")
            ) {
                val isMeta = lower.endsWith(".f12") || lower.endsWith(".u3p")
                if (!isMeta) {
                    registerBankLoader(file.name) { runCatching { file.readBytes() }.getOrNull() }
                }
                val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
                val parsed = parsePresetContainerBytes(file.name, bytes, source, file.absolutePath)
                for (p in parsed) {
                    val key = bankKey(file.name, p.bankIndex)
                    if (!isMeta && p.bankIndex >= 0 && key in catalogBanksSnapshot) {
                        presetByteLoaders[p.id] = { extractRecordSliceFromFile(file, p.bankIndex) }
                    } else {
                        discovered.add(p)
                        presetByteLoaders[p.id] = {
                            if (p.bankIndex >= 0 && !p.isMetaPreset) extractRecordSliceFromFile(file, p.bankIndex)
                            else runCatching { file.readBytes() }.getOrNull()
                        }
                    }
                }
            } else if (lower.endsWith(".fxp")) {
                val bytes = runCatching { file.readBytes() }.getOrNull() ?: continue
                val meta = extractFxpQuickMeta(bytes, file.name, file.parentFile?.name.orEmpty())
                val preset = CatalogPreset(
                    id = "user:${file.absolutePath.lowercase()}",
                    name = meta.name,
                    shortName = meta.name.take(12),
                    source = source,
                    engineId = FxpImporter.ENGINE_ID_SURGE,
                    engineName = engineNameFor(FxpImporter.ENGINE_ID_SURGE),
                    family = WorkstationEngineFamily.WAVETABLE_HYBRID_ENSEMBLE,
                    cat2 = meta.cat2,
                    author = meta.author,
                    categoryRaw = meta.category,
                    tags = meta.tags,
                    filePath = file.absolutePath,
                    wtRefs = meta.wtRefs,
                    sceneMode = meta.sceneMode,
                )
                discovered.add(preset)
                presetByteLoaders[preset.id] = { runCatching { file.readBytes() }.getOrNull() }
            }
        }

        synchronized(lock) {
            if (source == PresetSource.USER) {
                if (replaceExistingUser) userPresets.clear()
                userPresets.addAll(discovered)
            } else if (source == PresetSource.SURGE_LOCAL) {
                surgeLocalPresets.addAll(discovered)
            }
            rebuildLocked()
        }
        return discovered.size
    }

    /**
     * Scans a mounted SAF / POSIX [RemoteFolder] `/data/presets` directory (`data/felucca_unleashed/presets`).
     */
    fun scanRemoteFolderPresets(
        folder: RemoteFolder,
        folderPath: String = "data/felucca_unleashed/presets",
        replaceExistingUser: Boolean = false,
    ): Int {
        val listOut = arrayOfNulls<ByteArray>(1)
        val cnt = folder.list(folderPath, listOut)
        if (cnt <= 0 || listOut[0] == null) return 0
        val entries = Fs.unpack(listOut[0]!!)
        val discovered = ArrayList<CatalogPreset>()
        val catalogBanksSnapshot: Set<String>
        synchronized(lock) {
            catalogBanksSnapshot = surgeBankKeyIndex.keys.toHashSet()
        }

        for (entry in entries) {
            if (entry.dir) continue
            val name = entry.text
            val lower = name.lowercase()
            if (!lower.endsWith(".u2p") && !lower.endsWith(".u1p") && !lower.endsWith(".ulb") &&
                !lower.endsWith(".u2b") && !lower.endsWith(".fxp") &&
                !lower.endsWith(".f12") && !lower.endsWith(".u3p")
            ) {
                continue
            }
            val relPath = "$folderPath/$name"
            val loader: () -> ByteArray? = { readRemoteFolderBytes(folder, relPath) }
            val isMeta = lower.endsWith(".f12") || lower.endsWith(".u3p")
            if (!lower.endsWith(".fxp") && !isMeta) {
                registerBankLoader(name, loader)
            }
            val bytes = loader() ?: continue
            if (lower.endsWith(".fxp")) {
                val meta = extractFxpQuickMeta(bytes, name, "")
                val preset = CatalogPreset(
                    id = "user:rfm:${relPath.lowercase()}",
                    name = meta.name,
                    shortName = meta.name.take(12),
                    source = PresetSource.USER,
                    engineId = FxpImporter.ENGINE_ID_SURGE,
                    engineName = engineNameFor(FxpImporter.ENGINE_ID_SURGE),
                    family = WorkstationEngineFamily.WAVETABLE_HYBRID_ENSEMBLE,
                    cat2 = meta.cat2,
                    author = meta.author,
                    categoryRaw = meta.category,
                    tags = meta.tags,
                    filePath = relPath,
                    wtRefs = meta.wtRefs,
                    sceneMode = meta.sceneMode,
                )
                discovered.add(preset)
                presetByteLoaders[preset.id] = loader
            } else {
                val parsed = parsePresetContainerBytes(name, bytes, PresetSource.USER, relPath)
                for (p in parsed) {
                    val key = bankKey(name, p.bankIndex)
                    if (!isMeta && p.bankIndex >= 0 && key in catalogBanksSnapshot) {
                        presetByteLoaders[p.id] = {
                            loader()?.let { bankBytes -> extractRecordFromContainer(bankBytes, p.bankIndex) }
                        }
                    } else {
                        discovered.add(p)
                        presetByteLoaders[p.id] = {
                            loader()?.let { b -> if (p.bankIndex >= 0 && !p.isMetaPreset) extractRecordFromContainer(b, p.bankIndex) else b }
                        }
                    }
                }
            }
        }

        synchronized(lock) {
            if (replaceExistingUser) userPresets.clear()
            for (p in discovered) {
                if (userPresets.none { it.id == p.id }) userPresets.add(p)
            }
            rebuildLocked()
        }
        return discovered.size
    }

    /**
     * Indexes mounted original Surge XT `.fxp` patches (`patches_factory`, `patches_3rdparty`, etc.)
     * into [PresetSource.SURGE_LOCAL] with lazy byte loaders.
     */
    fun indexMountedSurgeFxpFiles(
        entries: List<SurgeLocalFxpEntry>,
        replaceExisting: Boolean = true,
    ): Int {
        val indexed = ArrayList<CatalogPreset>(entries.size)
        for (entry in entries) {
            val raw = entry.byteLoader() ?: continue
            val normPath = entry.relativePath.replace('\\', '/').trimStart('/')
            val fileName = normPath.substringAfterLast('/')
            val folderHint = entry.folderHint.ifBlank { normPath.substringBeforeLast('/', "") }
            val meta = runCatching { extractFxpQuickMeta(raw, fileName, folderHint) }.getOrNull() ?: continue
            val id = "fxp:${normPath.lowercase()}"
            val preset = CatalogPreset(
                id = id,
                name = meta.name,
                shortName = meta.name.take(12),
                source = PresetSource.SURGE_LOCAL,
                engineId = FxpImporter.ENGINE_ID_SURGE,
                engineName = engineNameFor(FxpImporter.ENGINE_ID_SURGE),
                family = WorkstationEngineFamily.WAVETABLE_HYBRID_ENSEMBLE,
                cat2 = meta.cat2,
                author = meta.author,
                categoryRaw = meta.category.ifBlank { folderHint },
                tags = meta.tags,
                filePath = normPath,
                wtRefs = meta.wtRefs,
                sceneMode = meta.sceneMode,
            )
            indexed.add(preset)
            presetByteLoaders[id] = entry.byteLoader
        }

        synchronized(lock) {
            if (replaceExisting) surgeLocalPresets.clear()
            surgeLocalPresets.addAll(indexed)
            rebuildLocked()
        }
        return indexed.size
    }

    fun clearMountedSurgeLocal() {
        synchronized(lock) {
            for (p in surgeLocalPresets) {
                presetByteLoaders.remove(p.id)
            }
            surgeLocalPresets.clear()
            rebuildLocked()
        }
    }

    fun clearUserPresets() {
        synchronized(lock) {
            for (p in userPresets) {
                presetByteLoaders.remove(p.id)
            }
            userPresets.clear()
            rebuildLocked()
        }
    }

    /** Parses `ULB2`, `ULP2`, `ULB1`, `ULP1`, `F12T`, or `ULP3` bytes into [CatalogPreset] items. */
    fun parsePresetContainerBytes(
        fileName: String,
        bytes: ByteArray,
        source: PresetSource = PresetSource.USER,
        filePath: String = fileName,
    ): List<CatalogPreset> {
        if (bytes.size < 8) return emptyList()
        val magic = asciiMagic(bytes, 0)
        return when (magic) {
            "F12T" -> {
                val single = parseF12Container(bytes, fileName, source, filePath)
                if (single != null) listOf(single) else emptyList()
            }
            "ULP3" -> {
                val single = parseUlp3Container(bytes, fileName, source, filePath)
                if (single != null) listOf(single) else emptyList()
            }
            "ULB2" -> {
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val count = bb.getShort(4).toInt() and 0xFFFF
                val ver = bb.getShort(6).toInt() and 0xFFFF
                if (ver !in 0..1 || count == 0) return emptyList()
                val out = ArrayList<CatalogPreset>(count)
                var pos = 8
                for (idx in 0 until count) {
                    val recLen = measureUlp2RecordLength(bytes, pos) ?: break
                    val slice = bytes.copyOfRange(pos, pos + recLen)
                    parseSingleUlp2Record(slice, fileName, idx, source, filePath)?.let { out.add(it) }
                    pos += recLen
                }
                out
            }
            "ULP2" -> {
                val single = parseSingleUlp2Record(bytes, fileName, -1, source, filePath)
                if (single != null) listOf(single) else emptyList()
            }
            "ULB1" -> {
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val count = bb.getShort(4).toInt() and 0xFFFF
                val recSz = bb.getShort(6).toInt() and 0xFFFF
                if (recSz != FxpImporter.ULP1_SIZE || count == 0) return emptyList()
                val out = ArrayList<CatalogPreset>(count)
                for (idx in 0 until count) {
                    val off = 8 + idx * recSz
                    if (off + recSz > bytes.size) break
                    val slice = bytes.copyOfRange(off, off + recSz)
                    parseSingleUlp1Record(slice, fileName, idx, source, filePath)?.let { out.add(it) }
                }
                out
            }
            "ULP1" -> {
                val single = parseSingleUlp1Record(bytes, fileName, -1, source, filePath)
                if (single != null) listOf(single) else emptyList()
            }
            else -> emptyList()
        }
    }

    private fun parseF12Container(
        bytes: ByteArray,
        fileName: String,
        source: PresetSource,
        filePath: String,
    ): CatalogPreset? {
        if (bytes.size < 16 || asciiMagic(bytes, 0) != "F12T") return null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val ver = bb.getShort(4).toInt() and 0xFFFF
        val ntrk = bb.getShort(6).toInt() and 0xFFFF
        val totalLen = bb.getInt(8).toLong() and 0xFFFFFFFFL
        val crcGot = bb.getInt(12).toLong() and 0xFFFFFFFFL
        if (ver != 1 || ntrk !in 1..8 || totalLen < 16L || totalLen > bytes.size.toLong()) return null
        val total = totalLen.toInt()
        if (computeHeaderCrc32(bytes, total, 12) != crcGot) return null

        var projName = ""
        var primaryEngId = 0
        var hasEngine = false
        var hasPattern = false
        var hasFx = false
        var pos = 16
        while (pos + 8 <= total) {
            val tag = asciiMagic(bytes, pos)
            val clen = bb.getInt(pos + 4).toLong() and 0xFFFFFFFFL
            val dataStart = pos + 8
            if (clen > (total - dataStart).toLong()) return null
            val dlen = clen.toInt()
            when (tag) {
                "CORE" -> {
                    if (dlen >= 12) {
                        val gCount = bb.getShort(dataStart).toInt() and 0xFFFF
                        val coreNtrk = bytes[dataStart + 9].toInt() and 0xFF
                        val nameOff = dataStart + 12 + gCount * 2 + coreNtrk
                        if (nameOff + 1 <= dataStart + dlen) {
                            val cap = minOf(12, dataStart + dlen - nameOff)
                            projName = readAsciiFixed(bytes, nameOff, cap)
                        }
                    }
                }
                "TRKS" -> {
                    var sp = dataStart
                    val sEnd = dataStart + dlen
                    while (sp + 8 <= sEnd) {
                        val stag = asciiMagic(bytes, sp)
                        val slen = bb.getInt(sp + 4).toLong() and 0xFFFFFFFFL
                        val sd = sp + 8
                        if (slen > (sEnd - sd).toLong()) break
                        val sdLen = slen.toInt()
                        if (stag == "TRK0" && sdLen >= 10) {
                            val engReq = bytes[sd + 1].toInt() and 0xFF
                            if (!hasEngine) {
                                primaryEngId = WorkstationEngineFamily.resolveEngineAlias(engReq)
                                hasEngine = true
                            }
                            val pCount = bb.getShort(sd + 8).toInt() and 0xFFFF
                            val stCntOff = sd + 10 + pCount * 2 + 128 + 2
                            if (stCntOff + 2 <= sd + sdLen) {
                                val stCnt = bb.getShort(stCntOff).toInt() and 0xFFFF
                                if (stCnt > 0) hasPattern = true
                            }
                        }
                        sp = sd + sdLen
                    }
                }
                "SEQX" -> {
                    var sp = dataStart
                    val sEnd = dataStart + dlen
                    while (sp + 8 <= sEnd) {
                        val stag = asciiMagic(bytes, sp)
                        val slen = bb.getInt(sp + 4).toLong() and 0xFFFFFFFFL
                        val sd = sp + 8
                        if (slen > (sEnd - sd).toLong()) break
                        val sdLen = slen.toInt()
                        if (stag == "SKSS" && sdLen >= 2) {
                            if ((bb.getShort(sd).toInt() and 0xFFFF) > 0) hasPattern = true
                        }
                        sp = sd + sdLen
                    }
                }
                "ENGX" -> if (dlen > 0) hasFx = true
            }
            pos = dataStart + dlen
        }

        val displayName = projName.ifBlank { fileName.substringBeforeLast('.') }
        val resolvedEng = if (hasEngine) primaryEngId else 0
        return CatalogPreset(
            id = "user:meta:${filePath.lowercase()}",
            name = displayName,
            shortName = displayName.take(12),
            source = source,
            engineId = resolvedEng,
            engineName = engineNameFor(resolvedEng),
            family = engineFamilyFor(resolvedEng),
            cat2 = Cat2.SPLIT,
            categoryRaw = "F12 Project",
            tags = "F12 ${ntrk}T",
            filePath = filePath,
            isMetaPreset = true,
            trackCount = ntrk,
            hasPattern = hasPattern,
            hasFx = hasFx,
        )
    }

    private fun parseUlp3Container(
        bytes: ByteArray,
        fileName: String,
        source: PresetSource,
        filePath: String,
    ): CatalogPreset? {
        if (bytes.size < 16 || asciiMagic(bytes, 0) != "ULP3") return null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val ver = bb.getShort(4).toInt() and 0xFFFF
        val nparts = bytes[6].toInt() and 0xFF
        val payloadSz = bb.getInt(8).toLong() and 0xFFFFFFFFL
        val crcGot = bb.getInt(12).toLong() and 0xFFFFFFFFL
        if (ver != 1 || nparts !in 1..8 || payloadSz > (bytes.size - 16).toLong()) return null
        val total = 16 + payloadSz.toInt()
        if (computeHeaderCrc32(bytes, total, 12) != crcGot) return null

        var name = ""
        var author = ""
        var tags = ""
        var cat2 = Cat2.SPLIT
        var primaryEngId = 0
        var hasEngine = false
        var hasPattern = false
        var hasFx = false
        var sceneMode = 0
        val wtRefs = ArrayList<String>()
        val wtHashes = ArrayList<Long>()
        val oscTypes = ArrayList<Int>(3)

        var pos = 16
        while (pos + 8 <= total) {
            val tag = asciiMagic(bytes, pos)
            val clen = bb.getInt(pos + 4).toLong() and 0xFFFFFFFFL
            val dataStart = pos + 8
            if (clen > (total - dataStart).toLong()) return null
            val dlen = clen.toInt()
            when (tag) {
                "META" -> if (dlen >= 72) {
                    val nl = (bytes[dataStart].toInt() and 0xFF).coerceAtMost(32)
                    val al = (bytes[dataStart + 33].toInt() and 0xFF).coerceAtMost(20)
                    val tl = (bytes[dataStart + 54].toInt() and 0xFF).coerceAtMost(16)
                    if (nl > 0) name = readAsciiFixed(bytes, dataStart + 1, nl)
                    if (al > 0) author = readAsciiFixed(bytes, dataStart + 34, al)
                    if (tl > 0) tags = readAsciiFixed(bytes, dataStart + 55, tl)
                    val c2 = Cat2.fromId(bytes[dataStart + 71].toInt() and 0xFF)
                    if (c2 != Cat2.NONE) cat2 = c2
                }
                "PART" -> if (dlen >= 20) {
                    val engRaw = bytes[dataStart + 10].toInt() and 0xFF
                    if (!hasEngine) {
                        primaryEngId = WorkstationEngineFamily.resolveEngineAlias(engRaw)
                        hasEngine = true
                    }
                    val np = bb.getShort(dataStart + 16).toInt() and 0xFFFF
                    // Sub-TLVs follow PART header (18B + np*2 + ins2*2 + 2) — scan safely for WTBL/SX2P tags
                    val subScanStart = dataStart + 18 + np * 2
                    var sp = subScanStart
                    val sEnd = dataStart + dlen
                    while (sp + 8 <= sEnd) {
                        val stag = asciiMagic(bytes, sp)
                        if (stag == "DUEL" || stag == "SX2P" || stag == "WTBL" ||
                            stag == "H8CF" || stag == "SGTX" || stag == "FM6P" || stag == "EXTE"
                        ) {
                            val slen = bb.getInt(sp + 4).toLong() and 0xFFFFFFFFL
                            val sd = sp + 8
                            if (slen <= (sEnd - sd).toLong()) {
                                val sdLen = slen.toInt()
                                if (stag == "WTBL" && sdLen >= 1) {
                                    val wtbl = bytes.copyOfRange(sd, sd + sdLen)
                                    for (w in parseWtblChunk(wtbl)) {
                                        if (w.wtName.isNotBlank()) wtRefs.add(w.wtName)
                                        if (w.wtHash != 0L) wtHashes.add(w.wtHash)
                                    }
                                } else if (stag == "SX2P" && sdLen >= 4 + 3 * FxpImporter.SX2P_OSC_SIZE) {
                                    sceneMode = bytes[sd + 1].toInt() and 0xFF
                                    if (oscTypes.isEmpty()) {
                                        for (oi in 0 until 3) {
                                            oscTypes.add(bytes[sd + 4 + oi * FxpImporter.SX2P_OSC_SIZE].toInt() and 0xFF)
                                        }
                                    }
                                }
                                sp = sd + sdLen
                                continue
                            }
                        }
                        sp++
                    }
                }
                "FXGL" -> if (dlen > 0) hasFx = true
                "ARPP" -> if (dlen >= 1) {
                    val cnt = bytes[dataStart].toInt() and 0xFF
                    var ap = dataStart + 1
                    val aEnd = dataStart + dlen
                    for (pi in 0 until cnt) {
                        val partFixed = 1 + 16 + 11
                        if (ap + partFixed + 2 > aEnd) break
                        val scnt = bb.getShort(ap + partFixed).toInt() and 0xFFFF
                        if (scnt > 0) {
                            hasPattern = true
                            break
                        }
                        ap += partFixed + 2
                    }
                }
            }
            pos = dataStart + dlen
        }

        val displayName = name.ifBlank { fileName.substringBeforeLast('.') }
        val resolvedEng = if (hasEngine) primaryEngId else 0
        return CatalogPreset(
            id = "user:meta:${filePath.lowercase()}",
            name = displayName,
            shortName = displayName.take(12),
            source = source,
            engineId = resolvedEng,
            engineName = engineNameFor(resolvedEng),
            family = engineFamilyFor(resolvedEng),
            cat2 = cat2,
            author = author,
            categoryRaw = "ULP3 Meta",
            tags = tags.ifBlank { "ULP3 ${nparts}T" },
            filePath = filePath,
            wtRefs = wtRefs,
            wtHashes = wtHashes,
            sceneMode = sceneMode,
            oscTypes = oscTypes,
            isMetaPreset = true,
            trackCount = nparts,
            hasPattern = hasPattern,
            hasFx = hasFx,
        )
    }

    private fun parseSingleUlp2Record(
        bytes: ByteArray,
        fileName: String,
        bankIndex: Int,
        source: PresetSource,
        filePath: String,
    ): CatalogPreset? {
        val decoded = runCatching { FxpImporter.decodeUlp2(bytes) }.getOrNull() ?: return null
        val engId = decoded.engineId.let { if (it >= 128) decoded.engine else it }
        val engName = engineNameFor(engId)
        val fam = engineFamilyFor(engId)

        var fullName = decoded.ulp1Name.ifBlank { fileName.substringBeforeLast('.') }
        var author = ""
        var tags = ""
        decoded.chunks["META"]?.let { meta ->
            if (meta.size >= FxpImporter.ULP2_META_SIZE) {
                val nl = (meta[0].toInt() and 0xFF).coerceAtMost(32)
                val al = (meta[33].toInt() and 0xFF).coerceAtMost(20)
                val tl = (meta[54].toInt() and 0xFF).coerceAtMost(16)
                if (nl > 0) {
                    val s = readAsciiFixed(meta, 1, nl)
                    if (s.isNotBlank()) fullName = s
                }
                if (al > 0) author = readAsciiFixed(meta, 34, al)
                if (tl > 0) tags = readAsciiFixed(meta, 55, tl)
            }
        }

        val wtRefs = ArrayList<String>()
        val wtHashes = ArrayList<Long>()
        decoded.chunks["WTBL"]?.let { wtbl ->
            for (w in parseWtblChunk(wtbl)) {
                if (w.wtName.isNotBlank()) wtRefs.add(w.wtName)
                if (w.wtHash != 0L) wtHashes.add(w.wtHash)
            }
        }

        val smatCount = decoded.chunks["SMAT"]?.let { if (it.isNotEmpty()) it[0].toInt() and 0xFF else 0 } ?: 0
        var sceneMode = 0
        val oscTypes = ArrayList<Int>(3)
        decoded.chunks["SX2P"]?.let { sx2 ->
            if (sx2.size >= 4 + 3 * FxpImporter.SX2P_OSC_SIZE) {
                sceneMode = sx2[1].toInt() and 0xFF
                for (oi in 0 until 3) {
                    oscTypes.add(sx2[4 + oi * FxpImporter.SX2P_OSC_SIZE].toInt() and 0xFF)
                }
            }
        }

        var cat2 = Cat2.fromId(decoded.cat2)
        if (cat2 == Cat2.NONE) {
            val legacyCat = (decoded.ulp1Base[5].toInt() ushr 1) and 0x0F
            cat2 = legacyCatToCat2(legacyCat)
        }
        if (cat2 == Cat2.NONE && tags.isNotBlank()) {
            cat2 = Cat2.fromSurgeCategory(tags)
        }

        val id = if (bankIndex >= 0) canonicalBankPresetId(fileName, bankIndex) else "user:${filePath.lowercase()}"
        return CatalogPreset(
            id = id,
            name = fullName,
            shortName = decoded.ulp1Name.ifBlank { fullName.take(12) },
            source = source,
            engineId = engId,
            engineName = engName,
            family = fam,
            cat2 = cat2,
            author = author,
            categoryRaw = tags,
            tags = tags,
            bankFile = if (bankIndex >= 0) fileName else "",
            bankIndex = bankIndex,
            filePath = filePath,
            wtRefs = wtRefs,
            wtHashes = wtHashes,
            sceneMode = sceneMode,
            smatCount = smatCount,
            oscTypes = oscTypes,
        )
    }

    private fun parseSingleUlp1Record(
        bytes: ByteArray,
        fileName: String,
        bankIndex: Int,
        source: PresetSource,
        filePath: String,
    ): CatalogPreset? {
        if (bytes.size < FxpImporter.ULP1_SIZE || asciiMagic(bytes, 0) != "ULP1") return null
        val engId = bytes[4].toInt() and 0xFF
        val engName = engineNameFor(engId)
        val fam = engineFamilyFor(engId)
        val legacyCat = (bytes[5].toInt() ushr 1) and 0x0F
        val cat2 = legacyCatToCat2(legacyCat)
        val rawName = readAsciiFixed(bytes, 68, 12).ifBlank { fileName.substringBeforeLast('.') }
        val id = if (bankIndex >= 0) canonicalBankPresetId(fileName, bankIndex) else "user:${filePath.lowercase()}"
        return CatalogPreset(
            id = id,
            name = rawName,
            shortName = rawName.take(12),
            source = source,
            engineId = engId,
            engineName = engName,
            family = fam,
            cat2 = cat2,
            bankFile = if (bankIndex >= 0) fileName else "",
            bankIndex = bankIndex,
            filePath = filePath,
        )
    }

    // ---- Favorites ★ -------------------------------------------------------------------------

    fun isFavorite(presetId: String): Boolean = presetId in _favorites.value

    fun setFavorite(presetId: String, favorite: Boolean) {
        synchronized(lock) {
            val next = _favorites.value.toMutableSet()
            val changed = if (favorite) next.add(presetId) else next.remove(presetId)
            if (changed) {
                favoritesStore.save(next)
                _favorites.value = next
                _revision.value++
            }
        }
    }

    fun toggleFavorite(presetId: String): Boolean {
        synchronized(lock) {
            val next = _favorites.value.toMutableSet()
            val added = if (presetId in next) {
                next.remove(presetId)
                false
            } else {
                next.add(presetId)
                true
            }
            favoritesStore.save(next)
            _favorites.value = next
            _revision.value++
            return added
        }
    }

    // ---- Multi-Criteria Filtering, Counts & Navigation ---------------------------------------

    /**
     * Filters presets across [source], [cat2], [engineId], [family], and [query].
     * Supports plain substring search plus Surge XT qualifiers:
     * `AUTH=` / `AUTHOR=`, `CAT=` / `CATEGORY=`, `ENG=` / `ENGINE=`, `TAG=` / `TAGS=`, `WT=`.
     */
    fun filter(
        source: SourceFilter = SourceFilter.ALL,
        cat2: Cat2? = null,
        engineId: Int? = null,
        family: WorkstationEngineFamily? = null,
        query: String = "",
        sortAz: Boolean = true,
        catTop: String? = null,
        subcat: String? = null,
        tag: String? = null,
    ): List<CatalogPreset> {
        val snapshot = _presets.value
        val favs = _favorites.value
        val parsedQuery = parseQuery(query)
        val filtered = snapshot.filter { p ->
            matches(p, source, favs, cat2, engineId, family, parsedQuery, catTop, subcat, tag)
        }
        return if (!sortAz) filtered else filtered.sortedWith(
            compareBy<CatalogPreset>(
                { !it.name.equals("INIT", ignoreCase = true) && !it.name.endsWith(" INIT", ignoreCase = true) },
                { it.name.uppercase() },
                { it.engineId },
                { it.factoryIndex },
            ),
        )
    }

    /** Returns live preset counts per top-level Surge-style taxonomy category. */
    fun countByCatTop(
        source: SourceFilter = SourceFilter.ALL,
        engineId: Int? = null,
        family: WorkstationEngineFamily? = null,
        query: String = "",
        tag: String? = null,
    ): Map<String, Int> {
        val snapshot = _presets.value
        val favs = _favorites.value
        val parsedQuery = parseQuery(query)
        val counts = LinkedHashMap<String, Int>()
        for (p in snapshot) {
            if (matches(p, source, favs, cat2 = null, engineId = engineId, family = family, query = parsedQuery, tag = tag)) {
                val key = p.catTop.ifBlank { CatalogTaxonomy.fromCat2(p.cat2).first }
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        return counts
    }

    /** Returns live preset counts per subcategory inside [catTop]. */
    fun countBySubcat(
        source: SourceFilter = SourceFilter.ALL,
        catTop: String? = null,
        engineId: Int? = null,
        family: WorkstationEngineFamily? = null,
        query: String = "",
        tag: String? = null,
    ): Map<String, Int> {
        val snapshot = _presets.value
        val favs = _favorites.value
        val parsedQuery = parseQuery(query)
        val counts = LinkedHashMap<String, Int>()
        for (p in snapshot) {
            if (matches(p, source, favs, cat2 = null, engineId = engineId, family = family, query = parsedQuery, catTop = catTop, tag = tag)) {
                val key = p.subcat.ifBlank { CatalogTaxonomy.fromCat2(p.cat2).second }
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        return counts
    }

    /** Returns live preset counts per character tag under active filters. */
    fun countByTag(
        source: SourceFilter = SourceFilter.ALL,
        catTop: String? = null,
        subcat: String? = null,
        engineId: Int? = null,
        family: WorkstationEngineFamily? = null,
        query: String = "",
    ): Map<String, Int> {
        val snapshot = _presets.value
        val favs = _favorites.value
        val parsedQuery = parseQuery(query)
        val counts = LinkedHashMap<String, Int>()
        for (p in snapshot) {
            if (!matches(p, source, favs, cat2 = null, engineId = engineId, family = family, query = parsedQuery, catTop = catTop, subcat = subcat)) {
                continue
            }
            for (t in p.tagsList) {
                counts[t] = (counts[t] ?: 0) + 1
            }
        }
        return counts
    }

    /** Returns live preset counts per [Cat2] under the remaining active filters. */
    fun countByCat2(
        source: SourceFilter = SourceFilter.ALL,
        engineId: Int? = null,
        family: WorkstationEngineFamily? = null,
        query: String = "",
    ): Map<Cat2, Int> {
        val snapshot = _presets.value
        val favs = _favorites.value
        val parsedQuery = parseQuery(query)
        val counts = LinkedHashMap<Cat2, Int>()
        for (p in snapshot) {
            if (matches(p, source, favs, cat2 = null, engineId = engineId, family = family, query = parsedQuery)) {
                counts[p.cat2] = (counts[p.cat2] ?: 0) + 1
            }
        }
        return counts
    }

    /** Returns live preset counts per engine ID under the remaining active filters. */
    fun countByEngine(
        source: SourceFilter = SourceFilter.ALL,
        cat2: Cat2? = null,
        family: WorkstationEngineFamily? = null,
        query: String = "",
    ): Map<Int, Int> {
        val snapshot = _presets.value
        val favs = _favorites.value
        val parsedQuery = parseQuery(query)
        val counts = LinkedHashMap<Int, Int>()
        for (p in snapshot) {
            if (matches(p, source, favs, cat2 = cat2, engineId = null, family = family, query = parsedQuery)) {
                counts[p.engineId] = (counts[p.engineId] ?: 0) + 1
            }
        }
        return counts
    }

    /** Returns live preset counts per [SourceFilter] under the remaining active filters. */
    fun countBySource(
        cat2: Cat2? = null,
        engineId: Int? = null,
        family: WorkstationEngineFamily? = null,
        query: String = "",
    ): Map<SourceFilter, Int> {
        val snapshot = _presets.value
        val favs = _favorites.value
        val parsedQuery = parseQuery(query)
        val counts = LinkedHashMap<SourceFilter, Int>()
        for (sf in SourceFilter.entries) counts[sf] = 0
        for (p in snapshot) {
            if (!matches(p, SourceFilter.ALL, favs, cat2 = cat2, engineId = engineId, family = family, query = parsedQuery)) {
                continue
            }
            for (sf in SourceFilter.entries) {
                if (sf.matches(p, favs)) {
                    counts[sf] = (counts[sf] ?: 0) + 1
                }
            }
        }
        return counts
    }

    /** Steps `◀ Prev / Next ▶` wrapping cleanly inside [filteredList]. */
    fun stepAdjacent(
        filteredList: List<CatalogPreset>,
        currentId: String?,
        delta: Int,
    ): CatalogPreset? {
        if (filteredList.isEmpty()) return null
        val curIdx = if (currentId == null) -1 else filteredList.indexOfFirst { it.id == currentId }
        if (curIdx < 0) {
            return if (delta >= 0) filteredList.first() else filteredList.last()
        }
        val size = filteredList.size
        val nextIdx = ((curIdx + delta) % size + size) % size
        return filteredList[nextIdx]
    }

    // ---- Preset Application & ED_CRV op 83/84 SysEx Dispatch ---------------------------------

    fun invalidateWtCache() {
        cachedWtHashes.clear()
    }

    fun markWtCached(wtHash: Long) {
        if (wtHash != 0L) cachedWtHashes.add(wtHash)
    }

    /**
     * Dispatches a preset onto [track] (`0..3`):
     * - Built-in ROM preset -> `ED_TRACK (0x1B)` + `ED_PRESET (0x08)` (or Guru-600 `0x09` for P600 `>= 128`)
     * - Firmware library slot (`libIndex >= 0`) -> fast `ED_CRV op 83 sub 1`
     * - `.fxp` file -> `FxpImporter.importBytes()` + `WavetableResolver` + `op 83 sub 5` / `kind=2` + `kind=0` (`ULP2_APPLY`)
     * - `ULP2` / `ULB2` / `ULP1` / `ULB1` -> extracts record, binds/streams missing `.wt` via `op 83 sub 5` / `kind=2`, streams `ULP2`/`ULP1` via `op 83 kind=0`
     */
    fun applyPreset(
        preset: CatalogPreset,
        track: Int = 0,
        sendSysEx: (ByteArray) -> Boolean,
        readBytesFn: ((CatalogPreset) -> ByteArray?)? = null,
        preferStream: Boolean = false,
        isWtCachedFn: ((Long) -> Boolean)? = null,
    ): ApplyPresetResult {
        val trk = track.coerceIn(0, 7)
        var framesSent = 0
        fun send(frame: ByteArray): Boolean {
            val ok = sendSysEx(frame)
            if (ok) framesSent++
            return ok
        }

        // 1. Built-in ROM preset
        if (preset.source == PresetSource.FACTORY && preset.factoryIndex >= 0) {
            if (!send(buildTrackSelectSysEx(trk))) {
                return ApplyPresetResult(false, preset.id, ApplyMethod.ROM_ED_PRESET, framesSent, error = "ED_TRACK send failed")
            }
            val method = if (preset.engineId == ENGINE_ID_P600 && preset.factoryIndex >= 128) {
                ApplyMethod.ROM_P600_EXT
            } else {
                ApplyMethod.ROM_ED_PRESET
            }
            val ok = send(buildRomPresetSysEx(preset.engineId, preset.factoryIndex))
            return ApplyPresetResult(
                ok = ok,
                presetId = preset.id,
                method = method,
                framesSent = framesSent,
                error = if (ok) "" else "ED_PRESET send failed",
            )
        }

        // 2. Known firmware fs1.lib_recs slot (fast single-frame recall)
        if (preset.libIndex >= 0 && !preferStream) {
            val ok = send(buildOp83LibLoadFrame(trk, preset.libIndex))
            return ApplyPresetResult(
                ok = ok,
                presetId = preset.id,
                method = ApplyMethod.FIRMWARE_LIB_INDEX,
                framesSent = framesSent,
                error = if (ok) "" else "op 83 sub 1 send failed",
            )
        }

        // 3. Load raw bytes (from caller callback or registered disk/bank loader)
        val raw = readBytesFn?.invoke(preset) ?: loadPresetBytes(preset)
            ?: return ApplyPresetResult(
                ok = false,
                presetId = preset.id,
                method = ApplyMethod.STREAM_ULP2,
                framesSent = framesSent,
                error = "Preset bytes unavailable for ${preset.name}",
            )

        val magic = asciiMagic(raw, 0)
        if (magic == "F12T" || preset.filePath.endsWith(".f12", ignoreCase = true)) {
            val frames = buildOp87F12UploadFrames(raw)
            for (frame in frames) {
                if (!send(frame)) {
                    return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_F12, framesSent, error = "F12 stream failed")
                }
            }
            return ApplyPresetResult(
                ok = true,
                presetId = preset.id,
                method = ApplyMethod.STREAM_F12,
                framesSent = framesSent,
            )
        }
        if (magic == "ULP3" || preset.filePath.endsWith(".u3p", ignoreCase = true)) {
            val frames = buildOp87Ulp3UploadFrames(raw)
            for (frame in frames) {
                if (!send(frame)) {
                    return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_ULP3, framesSent, error = "ULP3 stream failed")
                }
            }
            return ApplyPresetResult(
                ok = true,
                presetId = preset.id,
                method = ApplyMethod.STREAM_ULP3,
                framesSent = framesSent,
            )
        }

        val isFxp = preset.source == PresetSource.SURGE_LOCAL ||
            preset.filePath.endsWith(".fxp", ignoreCase = true) ||
            magic == "CcnK" ||
            magic == "sub3" ||
            looksLikeSurgeXml(raw)

        if (isFxp) {
            val folderHint = preset.categoryRaw.ifBlank { preset.filePath.substringBeforeLast('/', "") }
            val imported = runCatching {
                FxpImporter(wavetableResolver).importBytes(
                    bytes = raw,
                    fileNameHint = preset.filePath.ifBlank { preset.name },
                    folderHint = folderHint,
                )
            }.getOrElse { e ->
                return ApplyPresetResult(
                    ok = false,
                    presetId = preset.id,
                    method = ApplyMethod.STREAM_FXP_TRANSPILER,
                    framesSent = framesSent,
                    error = "FXP import failed: ${e.message}",
                )
            }

            var wtBound = 0
            var wtStreamed = 0
            for (wt in imported.wavetables) {
                if (wt.vawtBytes.isEmpty()) continue
                if (!send(wt.toEdCrvOp83CacheBindFrame(trk))) {
                    return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_FXP_TRANSPILER, framesSent, wtBound, wtStreamed, "op 83 sub 5 failed")
                }
                wtBound++
                val alreadyCached = isWtCachedFn?.invoke(wt.fnv1aHash) ?: (wt.fnv1aHash in cachedWtHashes)
                if (!alreadyCached) {
                    val xfer = wt.toEdCrvOp83Transfer(trk)
                    for (frame in xfer.packedSysExChunks) {
                        if (!send(frame)) {
                            return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_FXP_TRANSPILER, framesSent, wtBound, wtStreamed, "WT stream failed")
                        }
                    }
                    cachedWtHashes.add(wt.fnv1aHash)
                    wtStreamed++
                }
            }

            val ulp2Frames = imported.ulp2SysExFrames(track = trk, importToLib = false)
            for (frame in ulp2Frames) {
                if (!send(frame)) {
                    return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_FXP_TRANSPILER, framesSent, wtBound, wtStreamed, "ULP2 stream failed")
                }
            }
            return ApplyPresetResult(
                ok = true,
                presetId = preset.id,
                method = ApplyMethod.STREAM_FXP_TRANSPILER,
                framesSent = framesSent,
                wavetablesBound = wtBound,
                wavetablesStreamed = wtStreamed,
            )
        }

        // 4. ULP2 / ULB2 / ULP1 / ULB1 binary container
        val recordBytes = if (preset.bankIndex >= 0 && (asciiMagic(raw, 0) == "ULB2" || asciiMagic(raw, 0) == "ULB1")) {
            extractRecordFromContainer(raw, preset.bankIndex)
                ?: return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_ULP2, framesSent, error = "Bank index ${preset.bankIndex} out of range")
        } else {
            raw
        }

        var wtBound = 0
        var wtStreamed = 0
        if (asciiMagic(recordBytes, 0) == "ULP2") {
            val decoded = runCatching { FxpImporter.decodeUlp2(recordBytes) }.getOrNull()
            val wtbl = decoded?.chunks?.get("WTBL")
            if (wtbl != null) {
                for (entry in parseWtblChunk(wtbl)) {
                    val resolved = wavetableResolver.resolveToVawt(entry.wtName, entry.wtHash.takeIf { it != 0L })
                    val targetHash = resolved?.fnv1aHash ?: entry.wtHash
                    if (targetHash != 0L) {
                        if (!send(FxpImporter.buildOp83CacheBindFrame(trk, entry.scene, entry.osc, targetHash))) {
                            return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_ULP2, framesSent, wtBound, wtStreamed, "op 83 sub 5 failed")
                        }
                        wtBound++
                    }
                    if (resolved != null) {
                        val alreadyCached = isWtCachedFn?.invoke(resolved.fnv1aHash) ?: (resolved.fnv1aHash in cachedWtHashes)
                        if (!alreadyCached) {
                            val wtEntry = SurgeWavetableEntry(
                                scene = entry.scene,
                                osc = entry.osc,
                                refName = entry.wtName.ifBlank { resolved.refName },
                                source = resolved.source,
                                format = resolved.format,
                                vawtBytes = resolved.vawtBytes,
                                waveSize = resolved.header.waveSize,
                                waveCount = resolved.header.waveCount,
                                flags = resolved.header.flags,
                                fnv1aHash = resolved.fnv1aHash,
                                resolvedPath = resolved.resolvedPath,
                            )
                            val xfer = wtEntry.toEdCrvOp83Transfer(trk)
                            for (frame in xfer.packedSysExChunks) {
                                if (!send(frame)) {
                                    return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_ULP2, framesSent, wtBound, wtStreamed, "WT stream failed")
                                }
                            }
                            cachedWtHashes.add(resolved.fnv1aHash)
                            wtStreamed++
                        }
                    }
                }
            }
        }

        val streamFrames = FxpImporter.buildOp83StreamFrames(
            kind = FxpImporter.OP83_KIND_ULP2_APPLY,
            arg0 = trk,
            payload = recordBytes,
            label = preset.name,
        )
        for (frame in streamFrames) {
            if (!send(frame)) {
                return ApplyPresetResult(false, preset.id, ApplyMethod.STREAM_ULP2, framesSent, wtBound, wtStreamed, "ULP2 stream failed")
            }
        }
        return ApplyPresetResult(
            ok = true,
            presetId = preset.id,
            method = ApplyMethod.STREAM_ULP2,
            framesSent = framesSent,
            wavetablesBound = wtBound,
            wavetablesStreamed = wtStreamed,
        )
    }

    /** Reads raw bytes for [preset] from registered file/bank/asset loaders. */
    fun loadPresetBytes(preset: CatalogPreset): ByteArray? {
        presetByteLoaders[preset.id]?.invoke()?.let { return it }
        if (preset.bankFile.isNotEmpty() && preset.bankIndex >= 0) {
            val bankKey = preset.bankFile.substringAfterLast('/').substringAfterLast('\\').lowercase()
            val bankBytes = bankByteLoaders[bankKey]?.invoke()
            if (bankBytes != null) {
                return extractRecordFromContainer(bankBytes, preset.bankIndex)
            }
        }
        if (preset.filePath.isNotEmpty()) {
            val f = File(preset.filePath)
            if (f.isFile) {
                return if (preset.bankIndex >= 0) extractRecordSliceFromFile(f, preset.bankIndex)
                else runCatching { f.readBytes() }.getOrNull()
            }
        }
        return null
    }

    // ---- Internal Helpers --------------------------------------------------------------------

    private fun rebuildLocked() {
        val merged = ArrayList<CatalogPreset>(
            factoryPresets.size + surgeCatalogPresets.size + userPresets.size + surgeLocalPresets.size
        )
        merged.addAll(factoryPresets)
        merged.addAll(surgeCatalogPresets)
        merged.addAll(userPresets)
        merged.addAll(surgeLocalPresets)
        _engines.value = factoryEnginesList.toList()
        _presets.value = merged
        _revision.value++
    }

    private fun engineNameFor(engineId: Int): String =
        engineNameById[engineId] ?: DEFAULT_ENGINE_NAMES[engineId] ?: "ENG $engineId"

    private fun engineFamilyFor(engineId: Int): WorkstationEngineFamily =
        engineFamilyById[engineId] ?: WorkstationEngineFamily.fromEngineId(engineId)

    private fun matches(
        p: CatalogPreset,
        source: SourceFilter,
        favs: Set<String>,
        cat2: Cat2?,
        engineId: Int?,
        family: WorkstationEngineFamily?,
        query: ParsedQuery,
        catTop: String? = null,
        subcat: String? = null,
        tag: String? = null,
    ): Boolean {
        if (!source.matches(p, favs)) return false
        if (cat2 != null && cat2 != Cat2.NONE && p.cat2 != cat2) return false
        if (!catTop.isNullOrBlank()) {
            val pt = p.catTop.ifBlank { CatalogTaxonomy.fromCat2(p.cat2).first }
            if (!pt.equals(catTop, ignoreCase = true)) return false
        }
        if (!subcat.isNullOrBlank()) {
            val ps = p.subcat.ifBlank { CatalogTaxonomy.fromCat2(p.cat2).second }
            if (!ps.equals(subcat, ignoreCase = true)) return false
        }
        if (!tag.isNullOrBlank()) {
            val hit = p.tagsList.any { it.equals(tag, ignoreCase = true) } ||
                p.tags.contains(tag, ignoreCase = true)
            if (!hit) return false
        }
        if (engineId != null && p.engineId != engineId) return false
        if (family != null && p.family != family) return false
        if (!query.isEmpty) {
            if (query.author != null && !p.author.contains(query.author, ignoreCase = true)) return false
            if (query.category != null) {
                val qCat = query.category
                val hit = p.cat2.label.contains(qCat, ignoreCase = true) ||
                    p.categoryRaw.contains(qCat, ignoreCase = true)
                if (!hit) return false
            }
            if (query.engine != null) {
                val qEng = query.engine
                val num = qEng.toIntOrNull()
                val hit = (num != null && p.engineId == num) ||
                    p.engineName.contains(qEng, ignoreCase = true)
                if (!hit) return false
            }
            if (query.tag != null) {
                val qTag = query.tag
                val hit = p.tags.contains(qTag, ignoreCase = true) ||
                    p.categoryRaw.contains(qTag, ignoreCase = true) ||
                    p.wtRefs.any { it.contains(qTag, ignoreCase = true) }
                if (!hit) return false
            }
            if (query.wavetable != null) {
                val qWt = query.wavetable
                if (p.wtRefs.none { it.contains(qWt, ignoreCase = true) }) return false
            }
            for (term in query.terms) {
                val hit = p.name.contains(term, ignoreCase = true) ||
                    p.shortName.contains(term, ignoreCase = true) ||
                    p.author.contains(term, ignoreCase = true) ||
                    p.engineName.contains(term, ignoreCase = true) ||
                    p.cat2.label.contains(term, ignoreCase = true) ||
                    p.categoryRaw.contains(term, ignoreCase = true) ||
                    p.tags.contains(term, ignoreCase = true) ||
                    p.bankFile.contains(term, ignoreCase = true) ||
                    p.wtRefs.any { it.contains(term, ignoreCase = true) }
                if (!hit) return false
            }
        }
        return true
    }

    private data class ParsedQuery(
        val author: String? = null,
        val category: String? = null,
        val engine: String? = null,
        val tag: String? = null,
        val wavetable: String? = null,
        val terms: List<String> = emptyList(),
    ) {
        val isEmpty: Boolean
            get() = author == null && category == null && engine == null && tag == null && wavetable == null && terms.isEmpty()
    }

    private fun parseQuery(raw: String): ParsedQuery {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedQuery()
        val tokens = tokenizeQuery(trimmed)
        var author: String? = null
        var category: String? = null
        var engine: String? = null
        var tag: String? = null
        var wt: String? = null
        val terms = ArrayList<String>()

        for (tok in tokens) {
            val sepIdx = tok.indexOfFirst { it == '=' || it == ':' }
            if (sepIdx > 0 && sepIdx < tok.lastIndex) {
                val k = tok.substring(0, sepIdx).trim().uppercase()
                val v = tok.substring(sepIdx + 1).trim().trim('"', '\'')
                if (v.isNotEmpty()) {
                    when (k) {
                        "AUTH", "AUTHOR" -> { author = v; continue }
                        "CAT", "CATEGORY" -> { category = v; continue }
                        "ENG", "ENGINE" -> { engine = v; continue }
                        "TAG", "TAGS" -> { tag = v; continue }
                        "WT", "WAVETABLE" -> { wt = v; continue }
                    }
                }
            }
            val clean = tok.trim('"', '\'')
            if (clean.isNotEmpty()) terms.add(clean)
        }
        return ParsedQuery(author = author, category = category, engine = engine, tag = tag, wavetable = wt, terms = terms)
    }

    private fun tokenizeQuery(input: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quoteChar: Char? = null
        for (ch in input) {
            when {
                quoteChar != null -> {
                    if (ch == quoteChar) quoteChar = null
                    else cur.append(ch)
                }
                ch == '"' || ch == '\'' -> quoteChar = ch
                ch.isWhitespace() -> {
                    if (cur.isNotEmpty()) {
                        out.add(cur.toString())
                        cur.setLength(0)
                    }
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    companion object {
        const val ENGINE_ID_P600 = 48
        const val ASSET_FACTORY_CATALOG = "packs/factory_catalog.json"
        const val ASSET_SURGE_CATALOG = "packs/surge_catalog.json"
        const val OP_ED_CRV_FS1_SYNC = 73
        const val OP_ED_CRV_PRESET_STREAM = FxpImporter.OP_ED_CRV_PRESET_STREAM // 83
        const val OP_ED_CRV_SURGE2_INSPECT = FxpImporter.OP_ED_CRV_SURGE2_INSPECT // 84
        const val OP_ED_CRV_META_NLOCK = 87
        const val OP87_CHUNK_RAW_BYTES = 128

        // ED_CRV op 84 field IDs matching editor_crv.c:ed_crv_v250_op84
        const val SX2_FIELD_SCENE_MODE = 0
        const val SX2_FIELD_SPLIT_KEY = 1
        const val SX2_FIELD_SCENE_MIX = 2
        const val SX2_FIELD_ACTIVE = 3

        fun sx2SceneField(scene: Int, offset: Int): Int = 16 + (scene and 1) * 20 + offset
        fun sx2OscField(scene: Int, osc: Int, offset: Int): Int = 56 + ((scene and 1) * 3 + osc.coerceIn(0, 2)) * 12 + offset

        fun android(ctx: Context): PresetCatalog {
            val prefs = ctx.applicationContext.getSharedPreferences("rfm1", Context.MODE_PRIVATE)
            val catalog = PresetCatalog(favoritesStore = PrefsFavoritesStore(prefs))
            runCatching {
                ctx.assets.open(ASSET_FACTORY_CATALOG).use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()?.let { catalog.loadFactoryCatalogJson(it) }
            runCatching {
                ctx.assets.open(ASSET_SURGE_CATALOG).use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()?.let { catalog.loadSurgeCatalogJson(it, isFullExpansion = false) }
            return catalog
        }

        // ---- SysEx Frame Builders ------------------------------------------------------------

        /** Standard editor track select: `F0 7D 46 4C 1B <trk & 7> F7` (`ED_TRACK = 27`). */
        fun buildTrackSelectSysEx(track: Int): ByteArray = byteArrayOf(
            WorkstationSysEx.SYSEX_START,
            WorkstationSysEx.ID_NON_COMMERCIAL,
            WorkstationSysEx.HDR_F,
            WorkstationSysEx.HDR_L,
            0x1B, // ED_TRACK
            (track and 0x07).toByte(),
            WorkstationSysEx.SYSEX_END,
        )

        /**
         * Built-in ROM preset select (`editor.c:ED_PRESET = 0x08`), or Guru-600 extended P600
         * preset frame (`0xF0 7D 47 36 09 lo7 hi7 F7`) when `engineId == 48 && presetIndex >= 128`.
         */
        fun buildRomPresetSysEx(engineId: Int, presetIndex: Int): ByteArray {
            if (engineId == ENGINE_ID_P600 && presetIndex >= 128) {
                val d = presetIndex.coerceIn(0, 254)
                return byteArrayOf(
                    WorkstationSysEx.SYSEX_START,
                    WorkstationSysEx.ID_NON_COMMERCIAL,
                    0x47,
                    0x36,
                    0x09,
                    (d and 0x7F).toByte(),
                    ((d ushr 7) and 0x7F).toByte(),
                    WorkstationSysEx.SYSEX_END,
                )
            }
            return byteArrayOf(
                WorkstationSysEx.SYSEX_START,
                WorkstationSysEx.ID_NON_COMMERCIAL,
                WorkstationSysEx.HDR_F,
                WorkstationSysEx.HDR_L,
                0x08, // ED_PRESET
                (engineId and 0x7F).toByte(),
                (presetIndex and 0x7F).toByte(),
                WorkstationSysEx.SYSEX_END,
            )
        }

        /** Triggers firmware `/data/` rescan (`ED_CRV op 73 sub 6 act=1`). */
        fun buildFs1RescanSysEx(): ByteArray = byteArrayOf(
            WorkstationSysEx.SYSEX_START,
            WorkstationSysEx.ID_NON_COMMERCIAL,
            WorkstationSysEx.HDR_F,
            WorkstationSysEx.HDR_L,
            WorkstationSysEx.CMD_C,
            OP_ED_CRV_FS1_SYNC.toByte(),
            0x06,
            0x01,
            WorkstationSysEx.SYSEX_END,
        )

        /** `ED_CRV op 83 sub 0`: Library Summary Query `[83, 0]`. */
        fun buildOp83LibraryQueryFrame(): ByteArray = byteArrayOf(
            WorkstationSysEx.SYSEX_START,
            WorkstationSysEx.ID_NON_COMMERCIAL,
            WorkstationSysEx.HDR_F,
            WorkstationSysEx.HDR_L,
            WorkstationSysEx.CMD_C,
            OP_ED_CRV_PRESET_STREAM.toByte(),
            0x00,
            WorkstationSysEx.SYSEX_END,
        )

        /** `ED_CRV op 83 sub 1`: Load unified external library preset `[83, 1, trk, idx_lo7, idx_hi7]`. */
        fun buildOp83LibLoadFrame(track: Int, libIndex: Int): ByteArray {
            val safeIdx = libIndex.coerceAtLeast(0)
            return byteArrayOf(
                WorkstationSysEx.SYSEX_START,
                WorkstationSysEx.ID_NON_COMMERCIAL,
                WorkstationSysEx.HDR_F,
                WorkstationSysEx.HDR_L,
                WorkstationSysEx.CMD_C,
                OP_ED_CRV_PRESET_STREAM.toByte(),
                0x01,
                (track and 0x07).toByte(),
                (safeIdx and 0x7F).toByte(),
                ((safeIdx ushr 7) and 0x7F).toByte(),
                WorkstationSysEx.SYSEX_END,
            )
        }

        /** `ED_CRV op 84 sub 0`: Query `#53 SURGE v2` Scene A/B inspector state `[84, 0, trk]`. */
        fun buildOp84QueryFrame(track: Int): ByteArray = byteArrayOf(
            WorkstationSysEx.SYSEX_START,
            WorkstationSysEx.ID_NON_COMMERCIAL,
            WorkstationSysEx.HDR_F,
            WorkstationSysEx.HDR_L,
            WorkstationSysEx.CMD_C,
            OP_ED_CRV_SURGE2_INSPECT.toByte(),
            0x00,
            (track and 0x07).toByte(),
            WorkstationSysEx.SYSEX_END,
        )

        /** `ED_CRV op 84 sub 1`: Set `#53 SURGE v2` field `[84, 1, trk, field_id, val_lo7, val_hi7]`. */
        fun buildOp84SetFieldFrame(track: Int, fieldId: Int, rawValue: Int): ByteArray {
            val clamped = rawValue.coerceIn(0, 16383)
            return byteArrayOf(
                WorkstationSysEx.SYSEX_START,
                WorkstationSysEx.ID_NON_COMMERCIAL,
                WorkstationSysEx.HDR_F,
                WorkstationSysEx.HDR_L,
                WorkstationSysEx.CMD_C,
                OP_ED_CRV_SURGE2_INSPECT.toByte(),
                0x01,
                (track and 0x07).toByte(),
                (fieldId and 0x7F).toByte(),
                (clamped and 0x7F).toByte(),
                ((clamped ushr 7) and 0x7F).toByte(),
                WorkstationSysEx.SYSEX_END,
            )
        }

        private fun edCrvFrame(op: Int, vararg args: Int): ByteArray {
            val out = ByteArray(7 + args.size)
            out[0] = WorkstationSysEx.SYSEX_START
            out[1] = WorkstationSysEx.ID_NON_COMMERCIAL
            out[2] = WorkstationSysEx.HDR_F
            out[3] = WorkstationSysEx.HDR_L
            out[4] = WorkstationSysEx.CMD_C
            out[5] = (op and 0x7F).toByte()
            for (i in args.indices) {
                out[6 + i] = (args[i] and 0x7F).toByte()
            }
            out[out.lastIndex] = WorkstationSysEx.SYSEX_END
            return out
        }

        // ---- ED_CRV op 87 ns=0 (.f12 & ULP3 chunked transport) ------------------------------

        /** `ED_CRV op 87 ns=0 sub=0`: Query `.f12` / `ULP3` buffer capacities and current project sizes. */
        fun buildOp87MetaQueryFrame(): ByteArray =
            edCrvFrame(OP_ED_CRV_META_NLOCK, 0, 0)

        /** `ED_CRV op 87 ns=0 sub=1`: Upload one 7-bit packed `.f12` chunk. */
        fun buildOp87F12WriteChunkFrame(
            seq: Int,
            rawBytes: ByteArray,
            rawOffset: Int = 0,
            rawLength: Int = rawBytes.size - rawOffset,
        ): ByteArray {
            val safeSeq = seq.coerceIn(0, 0x3FFF)
            val safeOff = rawOffset.coerceIn(0, rawBytes.size)
            val safeLen = rawLength.coerceIn(0, minOf(OP87_CHUNK_RAW_BYTES, rawBytes.size - safeOff))
            val packed = WorkstationSysEx.pack7Bit(rawBytes, safeOff, safeLen)
            val args = IntArray(6 + packed.size)
            args[0] = 0 // ns = 0
            args[1] = 1 // sub = 1 (.f12 chunk upload)
            args[2] = safeSeq and 0x7F
            args[3] = (safeSeq ushr 7) and 0x7F
            args[4] = safeLen and 0x7F
            args[5] = (safeLen ushr 7) and 0x7F
            for (i in packed.indices) args[6 + i] = packed[i]
            return edCrvFrame(OP_ED_CRV_META_NLOCK, *args)
        }

        /** `ED_CRV op 87 ns=0 sub=2`: Commit & apply uploaded `.f12` buffer on firmware. */
        fun buildOp87F12ApplyFrame(): ByteArray =
            edCrvFrame(OP_ED_CRV_META_NLOCK, 0, 2)

        /** Builds sequential `op 87 ns=0 sub=1` upload frames followed by `sub=2` apply for `.f12` bytes. */
        fun buildOp87F12UploadFrames(
            f12Bytes: ByteArray,
            chunkSize: Int = OP87_CHUNK_RAW_BYTES,
        ): List<ByteArray> {
            val safeChunk = chunkSize.coerceIn(16, 256)
            val frames = ArrayList<ByteArray>((f12Bytes.size / safeChunk) + 2)
            var off = 0
            var seq = 0
            while (off < f12Bytes.size) {
                val len = minOf(safeChunk, f12Bytes.size - off)
                frames.add(buildOp87F12WriteChunkFrame(seq, f12Bytes, off, len))
                off += len
                seq++
            }
            frames.add(buildOp87F12ApplyFrame())
            return frames
        }

        /** `ED_CRV op 87 ns=0 sub=3`: Request exported `.f12` chunk at 21-bit [offset] (`req` 1..128). */
        fun buildOp87F12ExportChunkFrame(offset: Int, reqBytes: Int = OP87_CHUNK_RAW_BYTES): ByteArray {
            val safeOff = offset.coerceIn(0, 0x1F_FFFF)
            val safeReq = reqBytes.coerceIn(1, 128)
            return edCrvFrame(
                OP_ED_CRV_META_NLOCK,
                0,
                3,
                safeOff and 0x7F,
                (safeOff ushr 7) and 0x7F,
                (safeOff ushr 14) and 0x7F,
                safeReq and 0x7F,
                (safeReq ushr 7) and 0x7F,
            )
        }

        /** `ED_CRV op 87 ns=0 sub=4`: Upload one `ULP3` chunk (with `fin = true` on final chunk to apply). */
        fun buildOp87Ulp3WriteChunkFrame(
            seq: Int,
            rawBytes: ByteArray,
            rawOffset: Int = 0,
            rawLength: Int = rawBytes.size - rawOffset,
            fin: Boolean = false,
        ): ByteArray {
            val safeSeq = seq.coerceIn(0, 0x3FFF)
            val safeOff = rawOffset.coerceIn(0, rawBytes.size)
            val safeLen = rawLength.coerceIn(0, minOf(OP87_CHUNK_RAW_BYTES, rawBytes.size - safeOff))
            val packed = WorkstationSysEx.pack7Bit(rawBytes, safeOff, safeLen)
            val args = IntArray(7 + packed.size)
            args[0] = 0 // ns = 0
            args[1] = 4 // sub = 4 (ULP3 chunk upload + apply)
            args[2] = safeSeq and 0x7F
            args[3] = (safeSeq ushr 7) and 0x7F
            args[4] = safeLen and 0x7F
            args[5] = (safeLen ushr 7) and 0x7F
            args[6] = if (fin) 1 else 0
            for (i in packed.indices) args[7 + i] = packed[i]
            return edCrvFrame(OP_ED_CRV_META_NLOCK, *args)
        }

        /** Builds sequential `op 87 ns=0 sub=4` frames (setting `fin = true` on the last chunk). */
        fun buildOp87Ulp3UploadFrames(
            ulp3Bytes: ByteArray,
            chunkSize: Int = OP87_CHUNK_RAW_BYTES,
        ): List<ByteArray> {
            val safeChunk = chunkSize.coerceIn(16, 256)
            if (ulp3Bytes.isEmpty()) {
                return listOf(buildOp87Ulp3WriteChunkFrame(0, ulp3Bytes, 0, 0, fin = true))
            }
            val frames = ArrayList<ByteArray>((ulp3Bytes.size / safeChunk) + 1)
            var off = 0
            var seq = 0
            while (off < ulp3Bytes.size) {
                val len = minOf(safeChunk, ulp3Bytes.size - off)
                val isLast = (off + len) >= ulp3Bytes.size
                frames.add(buildOp87Ulp3WriteChunkFrame(seq, ulp3Bytes, off, len, fin = isLast))
                off += len
                seq++
            }
            return frames
        }

        /** `ED_CRV op 87 ns=0 sub=5`: Request exported `ULP3` chunk at 21-bit [offset] (`req` 1..128, `trackMask` 0 = active). */
        fun buildOp87Ulp3ExportChunkFrame(
            offset: Int,
            reqBytes: Int = OP87_CHUNK_RAW_BYTES,
            trackMask: Int = 0,
        ): ByteArray {
            val safeOff = offset.coerceIn(0, 0x1F_FFFF)
            val safeReq = reqBytes.coerceIn(1, 128)
            return edCrvFrame(
                OP_ED_CRV_META_NLOCK,
                0,
                5,
                safeOff and 0x7F,
                (safeOff ushr 7) and 0x7F,
                (safeOff ushr 14) and 0x7F,
                safeReq and 0x7F,
                (safeReq ushr 7) and 0x7F,
                trackMask and 0x7F,
            )
        }

        /** Exports `.f12` (`isUlp3 = false`) or `ULP3` (`isUlp3 = true`) from firmware via `ED_CRV op 87 ns=0`. */
        suspend fun exportMetaFromFirmware(
            feed: PanelFeed,
            isUlp3: Boolean = false,
            trackMask: Int = 0,
        ): Result<ByteArray> = exportMetaFromFirmware(
            sendSysEx = { feed.sysexToFirmware(it) },
            getListener = { feed.telemPoller.onPresetReply },
            setListener = { feed.telemPoller.onPresetReply = it },
            isUlp3 = isUlp3,
            trackMask = trackMask,
        )

        internal suspend fun exportMetaFromFirmware(
            sendSysEx: (ByteArray) -> Boolean,
            getListener: () -> ((PresetSysExReply) -> Unit)?,
            setListener: (((PresetSysExReply) -> Unit)?) -> Unit,
            isUlp3: Boolean = false,
            trackMask: Int = 0,
            timeoutMs: Long = 2_500L,
        ): Result<ByteArray> = runCatching {
            val targetSub = if (isUlp3) 5 else 3
            val out = ByteArrayOutputStream()
            var offset = 0
            var expectedTotal = -1
            val prevListener = getListener()
            try {
                while (true) {
                    val reqFrame = if (isUlp3) {
                        buildOp87Ulp3ExportChunkFrame(offset, OP87_CHUNK_RAW_BYTES, trackMask)
                    } else {
                        buildOp87F12ExportChunkFrame(offset, OP87_CHUNK_RAW_BYTES)
                    }
                    var chunkReply: PresetSysExReply.Op87ExportChunk? = null
                    var lastErr: Throwable? = null
                    for (attempt in 0 until 3) {
                        val deferred = CompletableDeferred<PresetSysExReply.Op87ExportChunk>()
                        setListener { r ->
                            prevListener?.invoke(r)
                            if (r is PresetSysExReply.Op87ExportChunk &&
                                r.sub == targetSub &&
                                r.offset == offset &&
                                !deferred.isCompleted
                            ) {
                                deferred.complete(r)
                            }
                        }
                        if (!sendSysEx(reqFrame)) {
                            throw IllegalStateException("Firmware MIDI SysEx channel unavailable")
                        }
                        try {
                            chunkReply = withTimeout(timeoutMs) { deferred.await() }
                            break
                        } catch (t: Throwable) {
                            lastErr = t
                        }
                    }
                    val reply = chunkReply ?: throw (lastErr ?: IllegalStateException("Timed out exporting meta-preset"))
                    if (!reply.ok || reply.totalLen <= 0) {
                        throw IllegalStateException("Firmware rejected meta export (rc=${reply.rc})")
                    }
                    expectedTotal = reply.totalLen
                    if (reply.data.isEmpty()) break
                    out.write(reply.data)
                    offset += reply.data.size
                    if (offset >= expectedTotal) break
                }
            } finally {
                setListener(prevListener)
            }
            val bytes = out.toByteArray()
            require(expectedTotal > 0 && bytes.size == expectedTotal) {
                "Meta export incomplete (${bytes.size} / $expectedTotal bytes)"
            }
            bytes
        }

        // ---- ED_CRV op 87 ns=1 (NOTE LOCK v2) & ED_TRACK_STEP (0x1E) -------------------------

        /** `ED_CRV op 87 ns=1 sub=0`: Query `NOTE LOCK v2` variation `0..15` on [trk] (`0..7`). */
        fun buildOp87NlockQueryVarFrame(trk: Int, varIndex: Int): ByteArray =
            edCrvFrame(OP_ED_CRV_META_NLOCK, 1, 0, trk.coerceIn(0, 7), varIndex.coerceIn(0, 15))

        /** `ED_CRV op 87 ns=1 sub=1`: Write `NOTE LOCK v2` variation `0..15` on [trk] (`0..7`). */
        fun buildOp87NlockSetVarFrame(
            trk: Int,
            varIndex: Int,
            active: Boolean,
            eMask: Int,
            eValues: List<Int>,
            envMask: Int,
            envValues: List<Int>,
            cutOff: Int,
            resOff: Int,
            panOff: Int,
            tuneSt: Int,
            velScale: Int = 100,
            fxSendOff: Int = 0,
            dualSubEng: Int = 127,
            routeTrk: Int = 127,
            label: String = "",
        ): ByteArray {
            val cleanLabel = label.take(7).map { it.code and 0x7F }
            val args = IntArray(2 + 36 + cleanLabel.size + if (cleanLabel.isNotEmpty()) 1 else 0)
            args[0] = 1 // ns = 1
            args[1] = 1 // sub = 1
            args[2] = trk.coerceIn(0, 7)
            args[3] = varIndex.coerceIn(0, 15)
            args[4] = if (active) 1 else 0
            val em = eMask and 0xFF
            args[5] = em and 0x7F
            args[6] = (em ushr 7) and 0x01
            for (k in 0 until 8) {
                val u = (eValues.getOrElse(k) { 0 }.coerceIn(-8192, 8191) + 8192) and 0x3FFF
                args[7 + k * 2] = u and 0x7F
                args[8 + k * 2] = (u ushr 7) and 0x7F
            }
            args[23] = envMask and 0x0F
            for (k in 0 until 4) {
                args[24 + k] = envValues.getOrElse(k) { 0 }.coerceIn(0, 127)
            }
            args[28] = (cutOff.coerceIn(-64, 63) + 64) and 0x7F
            args[29] = (resOff.coerceIn(-64, 63) + 64) and 0x7F
            args[30] = (panOff.coerceIn(-64, 63) + 64) and 0x7F
            args[31] = (tuneSt.coerceIn(-24, 24) + 24) and 0x7F
            val vs = velScale.coerceIn(25, 200)
            args[32] = vs and 0x7F
            args[33] = (vs ushr 7) and 0x01
            args[34] = (fxSendOff.coerceIn(-64, 63) + 64) and 0x7F
            args[35] = if (dualSubEng in 0..126) dualSubEng else 127
            args[36] = if (routeTrk in 0..7) routeTrk else 127
            for (i in cleanLabel.indices) {
                args[37 + i] = cleanLabel[i]
            }
            if (cleanLabel.isNotEmpty()) {
                args[37 + cleanLabel.size] = 0
            }
            return edCrvFrame(OP_ED_CRV_META_NLOCK, *args)
        }

        /** `ED_CRV op 87 ns=1 sub=2`: Bind MIDI note (or range) to `varId` (`0` = unbind, `1..16` = VAR 1..16). */
        fun buildOp87NlockBindNoteFrame(
            trk: Int,
            loNote: Int,
            hiNote: Int = loNote,
            varId: Int,
        ): ByteArray = edCrvFrame(
            OP_ED_CRV_META_NLOCK,
            1,
            2,
            trk.coerceIn(0, 7),
            loNote.coerceIn(0, 127),
            hiNote.coerceIn(0, 127),
            varId.coerceIn(0, 16),
        )

        /** `ED_CRV op 87 ns=1 sub=3`: Set `routeTrk` (`0..7` or `127` = self) on variation `0..15`. */
        fun buildOp87NlockSetRouteFrame(
            trk: Int,
            varIndex: Int,
            routeTrk: Int,
            dualSubEng: Int = 127,
        ): ByteArray = edCrvFrame(
            OP_ED_CRV_META_NLOCK,
            1,
            3,
            trk.coerceIn(0, 7),
            varIndex.coerceIn(0, 15),
            if (routeTrk in 0..7) routeTrk else 127,
            if (dualSubEng in 0..126) dualSubEng else 127,
        )

        /** `ED_CRV op 87 ns=1 sub=4`: Query active variation bitmasks & route count on [trk]. */
        fun buildOp87NlockSummaryFrame(trk: Int): ByteArray =
            edCrvFrame(OP_ED_CRV_META_NLOCK, 1, 4, trk.coerceIn(0, 7))

        /** `ED_CRV op 87 ns=1 sub=5`: Clear NOTE LOCK v2 (`mode`: 0=track all, 1=single var, 2=all vars). */
        fun buildOp87NlockClearFrame(trk: Int, mode: Int = 1, varIndex: Int = 0): ByteArray =
            edCrvFrame(
                OP_ED_CRV_META_NLOCK,
                1,
                5,
                trk.coerceIn(0, 7),
                mode.coerceIn(0, 2),
                varIndex.coerceIn(0, 15),
            )

        /** `ED_TRACK_STEP` (`0x1E`) query for `(trk, stepIndex 0..63)`. */
        fun buildTrackStepQueryFrame(trk: Int, stepIndex: Int): ByteArray = byteArrayOf(
            WorkstationSysEx.SYSEX_START,
            WorkstationSysEx.ID_NON_COMMERCIAL,
            WorkstationSysEx.HDR_F,
            WorkstationSysEx.HDR_L,
            0x1E, // ED_TRACK_STEP
            (trk and 0x07).toByte(),
            (stepIndex.coerceIn(0, 127) and 0x7F).toByte(),
            WorkstationSysEx.SYSEX_END,
        )

        /** `ED_TRACK_STEP` (`0x1E`) full 15-byte step write for `(trk, stepIndex 0..63)`. */
        fun buildTrackStepSetFrame(
            trk: Int,
            stepIndex: Int,
            noteCount: Int,
            notes: List<Int>,
            time: Int,
            flags: Int,
            vel: Int,
            hitMask: Int = 0,
            accMask: Int = 0,
            chance: Int = 100,
            ratchet: Int = 1,
            nudge: Int = 0,
            cond: Int = 0,
        ): ByteArray = byteArrayOf(
            WorkstationSysEx.SYSEX_START,
            WorkstationSysEx.ID_NON_COMMERCIAL,
            WorkstationSysEx.HDR_F,
            WorkstationSysEx.HDR_L,
            0x1E, // ED_TRACK_STEP
            (trk and 0x07).toByte(),
            (stepIndex.coerceIn(0, 127) and 0x7F).toByte(),
            noteCount.coerceIn(0, 4).toByte(),
            (notes.getOrElse(0) { 60 }.coerceIn(0, 127)).toByte(),
            (notes.getOrElse(1) { 0 }.coerceIn(0, 127)).toByte(),
            (notes.getOrElse(2) { 0 }.coerceIn(0, 127)).toByte(),
            (notes.getOrElse(3) { 0 }.coerceIn(0, 127)).toByte(),
            time.coerceIn(0, 2).toByte(),
            (flags and 0x03).toByte(),
            vel.coerceIn(1, 127).toByte(),
            (hitMask and 0x7F).toByte(),
            (accMask and 0x7F).toByte(),
            (((hitMask ushr 7) and 1) or (((accMask ushr 7) and 1) shl 1)).toByte(),
            chance.coerceIn(0, 100).toByte(),
            ratchet.coerceIn(1, 8).toByte(),
            (nudge.coerceIn(-8, 7) + 8).toByte(),
            cond.coerceIn(0, 17).toByte(),
            WorkstationSysEx.SYSEX_END,
        )

        private fun readU21(msg: ByteArray, off: Int): Int =
            (msg[off].toInt() and 0x7F) or
                ((msg[off + 1].toInt() and 0x7F) shl 7) or
                ((msg[off + 2].toInt() and 0x7F) shl 14)

        /** Parses `ED_CRV op 87` (`.f12`/`ULP3` transport & `NOTE LOCK v2`) SysEx replies. */
        fun parseOp87Reply(msg: ByteArray): PresetSysExReply? {
            if (msg.size < 9) return null
            if (msg[0] != WorkstationSysEx.SYSEX_START || msg.last() != WorkstationSysEx.SYSEX_END) return null
            if (msg[1] != WorkstationSysEx.ID_NON_COMMERCIAL ||
                msg[2] != WorkstationSysEx.HDR_F ||
                msg[3] != WorkstationSysEx.HDR_L ||
                msg[4] != WorkstationSysEx.CMD_C
            ) return null
            if ((msg[5].toInt() and 0x7F) != OP_ED_CRV_META_NLOCK) return null

            val b6 = msg[6].toInt() and 0x7F
            val b7 = msg[7].toInt() and 0x7F

            // NOTE LOCK v2 sub=0 reply is 51 bytes (`[87, 0, ti, vi, active, ...]` where b6 == 0 and size >= 50)
            if (b6 == 0 && msg.size >= 50) {
                val eMask = (msg[10].toInt() and 0x7F) or ((msg[11].toInt() and 0x01) shl 7)
                val eVals = List(8) { k ->
                    val u = (msg[12 + k * 2].toInt() and 0x7F) or ((msg[13 + k * 2].toInt() and 0x7F) shl 7)
                    u - 8192
                }
                val envMask = msg[28].toInt() and 0x0F
                val envVals = List(4) { k -> msg[29 + k].toInt() and 0x7F }
                val cutOff = (msg[33].toInt() and 0x7F) - 64
                val resOff = (msg[34].toInt() and 0x7F) - 64
                val panOff = (msg[35].toInt() and 0x7F) - 64
                val tuneSt = (msg[36].toInt() and 0x7F) - 24
                val velScale = (msg[37].toInt() and 0x7F) or ((msg[38].toInt() and 0x01) shl 7)
                val fxSendOff = (msg[39].toInt() and 0x7F) - 64
                val dualSubEng = msg[40].toInt() and 0x7F
                val routeTrk = msg[41].toInt() and 0x7F
                val label = readAsciiFixed(msg, 42, minOf(8, msg.lastIndex - 42))
                return PresetSysExReply.Op87NlockVarState(
                    trk = b7.coerceIn(0, 7),
                    varIndex = (msg[8].toInt() and 0x7F).coerceIn(0, 15),
                    active = (msg[9].toInt() and 1) != 0,
                    eMask = eMask,
                    eValues = eVals,
                    envMask = envMask,
                    envValues = envVals,
                    cutOff = cutOff,
                    resOff = resOff,
                    panOff = panOff,
                    tuneSt = tuneSt,
                    velScale = velScale,
                    fxSendOff = fxSendOff,
                    dualSubEng = dualSubEng,
                    routeTrk = routeTrk,
                    label = label,
                )
            }

            // ns = 0 (.f12 / ULP3 chunked transport) always emits `[87, 0, sub, rc, ...]` with msg.size >= 13
            if (b6 == 0 && msg.size >= 13 && (b7 != 1 || msg.size >= 15)) {
                val rc = msg[8].toInt() and 0x7F
                return when (b7) {
                    0 -> {
                        if (msg.size < 26) return null
                        PresetSysExReply.Op87MetaQueryReply(
                            ok = rc == 0,
                            protoVersion = msg[9].toInt() and 0x7F,
                            ntrk = msg[10].toInt() and 0x7F,
                            maxCap = readU21(msg, 11),
                            f12Size = readU21(msg, 14),
                            ulp3Size = readU21(msg, 17),
                            rxLen = readU21(msg, 20),
                            rxSeq = (msg[23].toInt() and 0x7F) or ((msg[24].toInt() and 0x7F) shl 7),
                        )
                    }
                    1 -> {
                        if (msg.size < 15) return null
                        PresetSysExReply.Op87UploadAck(
                            sub = 1,
                            ok = rc == 0,
                            rc = rc,
                            seq = (msg[9].toInt() and 0x7F) or ((msg[10].toInt() and 0x7F) shl 7),
                            rxLen = readU21(msg, 11),
                        )
                    }
                    2 -> {
                        if (msg.size < 13) return null
                        PresetSysExReply.Op87CommitAck(
                            sub = 2,
                            ok = rc == 0,
                            rc = rc,
                            rxLen = readU21(msg, 9),
                        )
                    }
                    3, 5 -> {
                        if (msg.size < 18) return null
                        val totalLen = readU21(msg, 9)
                        val offset = readU21(msg, 12)
                        val actual = (msg[15].toInt() and 0x7F) or ((msg[16].toInt() and 0x7F) shl 7)
                        val packedLen = (msg.lastIndex - 17).coerceAtLeast(0)
                        val data = if (rc == 0 && actual > 0 && packedLen > 0) {
                            WorkstationSysEx.unpack7Bit(msg, 17, packedLen, expectedRawLength = actual)
                        } else {
                            ByteArray(0)
                        }
                        PresetSysExReply.Op87ExportChunk(
                            sub = b7,
                            ok = rc == 0,
                            rc = rc,
                            totalLen = totalLen,
                            offset = offset,
                            data = data,
                        )
                    }
                    4 -> {
                        if (msg.size < 16) return null
                        PresetSysExReply.Op87UploadAck(
                            sub = 4,
                            ok = rc == 0,
                            rc = rc,
                            seq = (msg[9].toInt() and 0x7F) or ((msg[10].toInt() and 0x7F) shl 7),
                            rxLen = readU21(msg, 11),
                            applied = (msg[14].toInt() and 1) != 0,
                        )
                    }
                    else -> null
                }
            }

            // NOTE LOCK v2 replies for sub 1..5 (`[87, sub, trk, ...]`)
            return when (b6) {
                1 -> {
                    if (msg.size < 13) return null
                    val vi = msg[8].toInt() and 0x7F
                    val rc = msg[9].toInt() and 0x7F
                    val active = msg[10].toInt() and 0x7F
                    PresetSysExReply.Op87NlockAck(sub = 1, trk = b7.coerceIn(0, 7), ok = rc == 0, arg0 = vi, arg1 = active)
                }
                2 -> {
                    if (msg.size < 15) return null
                    val lo = msg[8].toInt() and 0x7F
                    val vid = msg[10].toInt() and 0x7F
                    val rc = msg[11].toInt() and 0x7F
                    PresetSysExReply.Op87NlockAck(sub = 2, trk = b7.coerceIn(0, 7), ok = rc == 0, arg0 = lo, arg1 = vid)
                }
                3 -> {
                    if (msg.size < 13) return null
                    val vi = msg[8].toInt() and 0x7F
                    val routeTrk = msg[9].toInt() and 0x7F
                    val dualSub = msg[10].toInt() and 0x7F
                    PresetSysExReply.Op87NlockAck(sub = 3, trk = b7.coerceIn(0, 7), ok = true, arg0 = vi, arg1 = routeTrk, arg2 = dualSub)
                }
                4 -> {
                    if (msg.size < 18) return null
                    val actMask = (msg[8].toInt() and 0x7F) or
                        ((msg[9].toInt() and 0x7F) shl 7) or
                        ((msg[10].toInt() and 0x03) shl 14)
                    val eovrMask = (msg[11].toInt() and 0x7F) or
                        ((msg[12].toInt() and 0x7F) shl 7) or
                        ((msg[13].toInt() and 0x03) shl 14)
                    PresetSysExReply.Op87NlockSummary(
                        trk = b7.coerceIn(0, 7),
                        actMask = actMask,
                        eovrMask = eovrMask,
                        hasNlock = (msg[14].toInt() and 0x7F) != 0,
                        hasEovr = (msg[15].toInt() and 0x7F) != 0,
                        routeCount = msg[16].toInt() and 0x7F,
                    )
                }
                5 -> {
                    if (msg.size < 12) return null
                    PresetSysExReply.Op87NlockAck(
                        sub = 5,
                        trk = b7.coerceIn(0, 7),
                        ok = true,
                        arg0 = msg[8].toInt() and 0x7F,
                        arg1 = msg[9].toInt() and 0x7F,
                    )
                }
                else -> null
            }
        }

        /** Parses `ED_TRACK_STEP` (`0x1E`) SysEx replies into [PresetSysExReply.StepStateReply]. */
        fun parseStepReply(msg: ByteArray): PresetSysExReply.StepStateReply? {
            if (msg.size < 23) return null
            if (msg[0] != WorkstationSysEx.SYSEX_START || msg.last() != WorkstationSysEx.SYSEX_END) return null
            if (msg[1] != WorkstationSysEx.ID_NON_COMMERCIAL ||
                msg[2] != WorkstationSysEx.HDR_F ||
                msg[3] != WorkstationSysEx.HDR_L ||
                (msg[4].toInt() and 0x7F) != 0x1E
            ) return null
            val hitLo = msg[15].toInt() and 0x7F
            val accLo = msg[16].toInt() and 0x7F
            val hi = msg[17].toInt() and 0x03
            return PresetSysExReply.StepStateReply(
                trk = (msg[5].toInt() and 0x7F).coerceIn(0, 7),
                stepIndex = msg[6].toInt() and 0x7F,
                noteCount = (msg[7].toInt() and 0x7F).coerceIn(0, 4),
                notes = List(4) { i -> msg[8 + i].toInt() and 0x7F },
                time = (msg[12].toInt() and 0x7F).coerceIn(0, 2),
                flags = msg[13].toInt() and 0x03,
                vel = (msg[14].toInt() and 0x7F).coerceIn(1, 127),
                hitMask = hitLo or ((hi and 1) shl 7),
                accMask = accLo or (((hi ushr 1) and 1) shl 7),
                chance = (msg[18].toInt() and 0x7F).coerceIn(0, 100),
                ratchet = (msg[19].toInt() and 0x7F).coerceIn(1, 8),
                nudge = (msg[20].toInt() and 0x0F) - 8,
                cond = (msg[21].toInt() and 0x7F).coerceIn(0, 11),
            )
        }

        /** IEEE-802.3 CRC32 matching `ul_f12_hdr_crc32` (with 4 zero bytes at [crcOffset]). */
        fun computeHeaderCrc32(bytes: ByteArray, totalLen: Int = bytes.size, crcOffset: Int = 12): Long {
            val len = minOf(totalLen, bytes.size)
            val crc = CRC32()
            if (crcOffset > 0 && crcOffset <= len) {
                crc.update(bytes, 0, crcOffset)
            }
            val zero4 = ByteArray(4)
            crc.update(zero4, 0, 4)
            val after = crcOffset + 4
            if (len > after) {
                crc.update(bytes, after, len - after)
            }
            return crc.value and 0xFFFF_FFFFL
        }

        /** Parses `ED_CRV op 83`, `op 84`, `op 87`, or `ED_TRACK_STEP` (`0x1E`) replies emitted by firmware. */
        fun parseOp83Or84Reply(msg: ByteArray): PresetSysExReply? {
            if (msg.size < 8) return null
            if (msg[0] != WorkstationSysEx.SYSEX_START || msg.last() != WorkstationSysEx.SYSEX_END) return null
            if (msg[1] != WorkstationSysEx.ID_NON_COMMERCIAL ||
                msg[2] != WorkstationSysEx.HDR_F ||
                msg[3] != WorkstationSysEx.HDR_L
            ) return null
            if ((msg[4].toInt() and 0x7F) == 0x1E) {
                return parseStepReply(msg)
            }
            if (msg[4] != WorkstationSysEx.CMD_C) return null
            val op = msg[5].toInt() and 0x7F
            val sub = msg[6].toInt() and 0x7F
            return when (op) {
                OP_ED_CRV_META_NLOCK -> parseOp87Reply(msg)
                OP_ED_CRV_PRESET_STREAM -> when (sub) {
                    0 -> {
                        if (msg.size < 14) return null
                        PresetSysExReply.Op83LibSummary(
                            libCount = (msg[7].toInt() and 0x7F) or ((msg[8].toInt() and 0x7F) shl 7),
                            wtUsed = msg[9].toInt() and 0x7F,
                            engineCount = msg[10].toInt() and 0x7F,
                            activeCat = msg[11].toInt() and 0x7F,
                            sx2Mask = msg[12].toInt() and 0x7F,
                        )
                    }
                    1 -> {
                        if (msg.size < 13) return null
                        PresetSysExReply.Op83LibLoadAck(
                            ok = (msg[7].toInt() and 0x7F) != 0,
                            track = msg[8].toInt() and 0x7F,
                            libIndex = (msg[9].toInt() and 0x7F) or ((msg[10].toInt() and 0x7F) shl 7),
                            engineId = msg[11].toInt() and 0x7F,
                        )
                    }
                    2 -> {
                        if (msg.size < 14) return null
                        PresetSysExReply.Op83StreamBeginAck(
                            ok = (msg[7].toInt() and 0x7F) != 0,
                            kind = msg[8].toInt() and 0x7F,
                            arg0 = msg[9].toInt() and 0x7F,
                            totalBytes = (msg[10].toInt() and 0x7F) or
                                ((msg[11].toInt() and 0x7F) shl 7) or
                                ((msg[12].toInt() and 0x7F) shl 14),
                        )
                    }
                    3 -> {
                        if (msg.size < 14) return null
                        PresetSysExReply.Op83StreamChunkAck(
                            ok = (msg[7].toInt() and 0x7F) != 0,
                            chunkIndex = (msg[8].toInt() and 0x7F) or ((msg[9].toInt() and 0x7F) shl 7),
                            bytesReceived = (msg[10].toInt() and 0x7F) or
                                ((msg[11].toInt() and 0x7F) shl 7) or
                                ((msg[12].toInt() and 0x7F) shl 14),
                        )
                    }
                    4 -> {
                        if (msg.size < 12) return null
                        PresetSysExReply.Op83StreamCommitAck(
                            ok = (msg[7].toInt() and 0x7F) != 0,
                            kind = msg[8].toInt() and 0x7F,
                            result = (msg[9].toInt() and 0x7F) or ((msg[10].toInt() and 0x7F) shl 7),
                        )
                    }
                    5 -> {
                        if (msg.size < 13) return null
                        PresetSysExReply.Op83BindWtAck(
                            ok = (msg[7].toInt() and 0x7F) != 0,
                            track = msg[8].toInt() and 0x7F,
                            scene = msg[9].toInt() and 0x7F,
                            osc = msg[10].toInt() and 0x7F,
                            cacheSlot = msg[11].toInt() and 0x7F,
                        )
                    }
                    else -> null
                }
                OP_ED_CRV_SURGE2_INSPECT -> when (sub) {
                    0 -> {
                        if (msg.size < 24) return null
                        PresetSysExReply.Op84Summary(
                            track = msg[7].toInt() and 0x7F,
                            sx2Active = (msg[8].toInt() and 0x7F) != 0,
                            sceneMode = msg[9].toInt() and 0x7F,
                            splitKey = msg[10].toInt() and 0x7F,
                            sceneMix = msg[11].toInt() and 0x7F,
                            sceneAOscTypes = listOf(
                                msg[12].toInt() and 0x7F,
                                msg[13].toInt() and 0x7F,
                                msg[14].toInt() and 0x7F,
                            ),
                            sceneAFlt1Type = msg[15].toInt() and 0x7F,
                            sceneAFlt1Cutoff = msg[16].toInt() and 0x7F,
                            sceneAFlt1Res = msg[17].toInt() and 0x7F,
                            sceneBOscTypes = listOf(
                                msg[18].toInt() and 0x7F,
                                msg[19].toInt() and 0x7F,
                                msg[20].toInt() and 0x7F,
                            ),
                            wtSlotA0 = (msg[21].toInt() and 0x7F) - 1,
                            wtSlotB0 = (msg[22].toInt() and 0x7F) - 1,
                        )
                    }
                    1 -> {
                        if (msg.size < 15) return null
                        PresetSysExReply.Op84SetFieldAck(
                            ok = (msg[7].toInt() and 0x7F) == 0,
                            track = msg[8].toInt() and 0x7F,
                            fieldId = msg[9].toInt() and 0x7F,
                            rawValue = (msg[10].toInt() and 0x7F) or ((msg[11].toInt() and 0x7F) shl 7),
                            sx2Active = (msg[12].toInt() and 0x7F) != 0,
                        )
                    }
                    else -> null
                }
                else -> null
            }
        }

        // ---- Binary Bank / FXP Extraction Helpers --------------------------------------------

        fun canonicalBankPresetId(bankFile: String, bankIndex: Int): String =
            "bank:${bankFile.substringAfterLast('/').substringAfterLast('\\').lowercase()}:$bankIndex"

        private fun bankKey(bankFile: String, bankIndex: Int): String =
            "${bankFile.substringAfterLast('/').substringAfterLast('\\').lowercase()}#$bankIndex"

        /** Extracts all `ULP2` records from a `ULB2` bank byte array. */
        fun extractUlb2Records(bytes: ByteArray): List<ByteArray> {
            if (bytes.size < 8 || asciiMagic(bytes, 0) != "ULB2") return emptyList()
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val count = bb.getShort(4).toInt() and 0xFFFF
            val ver = bb.getShort(6).toInt() and 0xFFFF
            if (ver !in 0..1 || count == 0) return emptyList()
            val out = ArrayList<ByteArray>(count)
            var pos = 8
            for (i in 0 until count) {
                val len = measureUlp2RecordLength(bytes, pos) ?: break
                out.add(bytes.copyOfRange(pos, pos + len))
                pos += len
            }
            return out
        }

        /** Extracts a single `ULP2` or `ULP1` record at [targetIndex] from a `ULB2` or `ULB1` bank. */
        fun extractRecordFromContainer(bytes: ByteArray, targetIndex: Int): ByteArray? {
            if (targetIndex < 0 || bytes.size < 8) return null
            val magic = asciiMagic(bytes, 0)
            if (magic == "ULB2") {
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val count = bb.getShort(4).toInt() and 0xFFFF
                val ver = bb.getShort(6).toInt() and 0xFFFF
                if (ver !in 0..1 || targetIndex >= count) return null
                var pos = 8
                for (i in 0 until count) {
                    val len = measureUlp2RecordLength(bytes, pos) ?: return null
                    if (i == targetIndex) return bytes.copyOfRange(pos, pos + len)
                    pos += len
                }
                return null
            }
            if (magic == "ULB1") {
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val count = bb.getShort(4).toInt() and 0xFFFF
                val recSz = bb.getShort(6).toInt() and 0xFFFF
                if (recSz != FxpImporter.ULP1_SIZE || targetIndex >= count) return null
                val off = 8 + targetIndex * recSz
                if (off + recSz > bytes.size) return null
                return bytes.copyOfRange(off, off + recSz)
            }
            return null
        }

        private fun extractRecordSliceFromFile(file: File, targetIndex: Int): ByteArray? {
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
            return extractRecordFromContainer(bytes, targetIndex)
        }

        private fun measureUlp2RecordLength(bytes: ByteArray, pos: Int): Int? {
            val minRec = FxpImporter.ULP2_HEADER_SIZE + FxpImporter.ULP1_SIZE
            if (pos < 0 || pos + minRec > bytes.size) return null
            if (asciiMagic(bytes, pos) != "ULP2") return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val payloadSz = bb.getInt(pos + 12)
            if (payloadSz < 0 || pos + minRec + payloadSz > bytes.size) return null
            var recLen = minRec + payloadSz
            if (pos + recLen + 68 <= bytes.size && asciiMagic(bytes, pos + recLen) == "SGTX") {
                recLen += 68
            }
            return recLen
        }

        data class WtblChunkEntry(
            val scene: Int,
            val osc: Int,
            val wtHash: Long,
            val wtName: String,
        )

        fun parseWtblChunk(wtbl: ByteArray): List<WtblChunkEntry> {
            if (wtbl.isEmpty()) return emptyList()
            val cnt = (wtbl[0].toInt() and 0xFF).coerceAtMost(6)
            val out = ArrayList<WtblChunkEntry>(cnt)
            val bb = ByteBuffer.wrap(wtbl).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until cnt) {
                val off = 1 + i * FxpImporter.ULP2_WTBL_ENTRY_SIZE
                if (off + FxpImporter.ULP2_WTBL_ENTRY_SIZE > wtbl.size) break
                val sc = wtbl[off].toInt() and 0xFF
                val osc = wtbl[off + 1].toInt() and 0xFF
                val hash = bb.getInt(off + 2).toLong() and 0xFFFFFFFFL
                val name = readAsciiFixed(wtbl, off + 6, 24)
                out.add(WtblChunkEntry(scene = sc, osc = osc, wtHash = hash, wtName = name))
            }
            return out
        }

        data class FxpQuickMeta(
            val name: String,
            val author: String,
            val category: String,
            val tags: String,
            val cat2: Cat2,
            val sceneMode: Int,
            val wtRefs: List<String>,
        )

        /**
         * Fast, XXE-safe metadata extractor for Steinberg `.fxp` (`CcnK`/`FPCh`/`sub3`) or Surge XML.
         */
        fun extractFxpQuickMeta(
            bytes: ByteArray,
            fileNameHint: String = "",
            folderHint: String = "",
        ): FxpQuickMeta {
            var prgName = ""
            var payload = bytes
            var depth = 0
            while (depth < 4 && payload.size >= 60 && asciiMagic(payload, 0) == "CcnK") {
                val bb = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
                val magic = asciiMagic(payload, 8)
                if (magic == "FPCh") {
                    if (prgName.isEmpty()) prgName = readAsciiFixed(payload, 28, 28)
                    val sz = (bb.getInt(56).toLong() and 0xFFFFFFFFL).coerceAtMost((payload.size - 60).toLong()).toInt()
                    payload = payload.copyOfRange(60, 60 + sz)
                } else if (magic == "FBCh" && payload.size >= 160) {
                    val sz = (bb.getInt(156).toLong() and 0xFFFFFFFFL).coerceAtMost((payload.size - 160).toLong()).toInt()
                    payload = payload.copyOfRange(160, 160 + sz)
                } else {
                    break
                }
                depth++
            }
            if (payload.size >= 32 && asciiMagic(payload, 0) == "sub3") {
                val le = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
                var xmlSz = le.getInt(4).toLong() and 0xFFFFFFFFL
                val rem = (payload.size - 32).toLong()
                if (xmlSz == 0L || xmlSz > rem) {
                    val be = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
                    val sw = be.getInt(4).toLong() and 0xFFFFFFFFL
                    if (sw in 1L..rem) xmlSz = sw
                }
                if (xmlSz in 1L..rem) {
                    payload = payload.copyOfRange(32, 32 + xmlSz.toInt())
                }
            } else {
                val close = indexOfAscii(payload, "</patch>")
                if (close >= 0) {
                    val end = close + "</patch>".length
                    val start = indexOfAscii(payload, "<?xml").takeIf { it in 0 until end }
                        ?: indexOfAscii(payload, "<patch").takeIf { it in 0 until end }
                        ?: 0
                    payload = payload.copyOfRange(start, end)
                }
            }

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
            }
            val builder = factory.newDocumentBuilder()
            val startOff = if (payload.size >= 3 &&
                payload[0] == 0xEF.toByte() && payload[1] == 0xBB.toByte() && payload[2] == 0xBF.toByte()
            ) 3 else 0
            val doc = builder.parse(ByteArrayInputStream(payload, startOff, payload.size - startOff))
            val root = doc.documentElement
            val metaNode = root.getElementsByTagName("meta").item(0) as? org.w3c.dom.Element
            val name = metaNode?.getAttribute("name")?.trim().orEmpty()
                .ifEmpty { prgName }
                .ifEmpty { fileNameHint.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.') }
                .ifEmpty { "SURGE PATCH" }
            val author = metaNode?.getAttribute("author")?.trim().orEmpty()
            val category = metaNode?.getAttribute("category")?.trim().orEmpty()
            val comment = metaNode?.getAttribute("comment")?.trim().orEmpty()
            val cat2 = Cat2.fromSurgeCategory(category, folderHint)

            var sceneMode = 0
            val wtRefs = LinkedHashSet<String>()
            val paramsEl = root.getElementsByTagName("parameters").item(0)
            if (paramsEl != null) {
                val children = paramsEl.childNodes
                for (i in 0 until children.length) {
                    val el = children.item(i) as? org.w3c.dom.Element ?: continue
                    when (el.tagName) {
                        "scene_mode" -> sceneMode = SurgeSceneMode.fromSurgeXml(el.getAttribute("value")).id
                        else -> {
                            val wt = el.getAttribute("wt_name").ifBlank { el.getAttribute("wt_path") }
                            if (wt.isNotBlank()) wtRefs.add(wt)
                        }
                    }
                }
            }
            val wtNodes = root.getElementsByTagName("wavetable")
            for (i in 0 until wtNodes.length) {
                val el = wtNodes.item(i) as? org.w3c.dom.Element ?: continue
                val wt = el.getAttribute("path").ifBlank { el.getAttribute("name") }
                if (wt.isNotBlank()) wtRefs.add(wt)
            }
            val tags = listOf(category, comment).filter { it.isNotBlank() }.joinToString(" · ")
            return FxpQuickMeta(
                name = name,
                author = author,
                category = category,
                tags = tags,
                cat2 = cat2,
                sceneMode = sceneMode,
                wtRefs = wtRefs.toList(),
            )
        }

        private fun readRemoteFolderBytes(folder: RemoteFolder, relPath: String): ByteArray? {
            val st = LongArray(3)
            if (folder.stat(relPath, st) != 0 || st[2] != 0L) return null
            val size = st[0]
            if (size <= 0L || size > 16L * 1024L * 1024L) return null
            val out = ByteArrayOutputStream(size.toInt())
            val buf = ByteBuffer.allocate(minOf(65536, size.toInt()))
            var offset = 0L
            while (offset < size) {
                buf.clear()
                val n = folder.read(relPath, offset, buf, buf.capacity())
                if (n <= 0) break
                out.write(buf.array(), 0, n)
                offset += n
            }
            return out.toByteArray()
        }

        private fun legacyCatToCat2(c1: Int): Cat2 = when (c1) {
            1 -> Cat2.BASS
            2 -> Cat2.LEAD
            3 -> Cat2.PAD
            4 -> Cat2.PLUCK
            5 -> Cat2.KEYS
            6 -> Cat2.DRUM
            7 -> Cat2.FX
            8 -> Cat2.OTHER
            9 -> Cat2.INIT
            else -> Cat2.NONE
        }

        private fun asciiMagic(bytes: ByteArray, offset: Int): String {
            if (offset < 0 || offset + 4 > bytes.size) return ""
            return String(bytes, offset, 4, Charsets.US_ASCII)
        }

        private fun readAsciiFixed(bytes: ByteArray, offset: Int, cap: Int): String {
            val end = minOf(bytes.size, offset + cap)
            var len = 0
            while (offset + len < end && bytes[offset + len] != 0.toByte()) len++
            return String(bytes, offset, len, Charsets.US_ASCII).trim()
        }

        private fun looksLikeSurgeXml(bytes: ByteArray): Boolean {
            val head = String(bytes, 0, minOf(bytes.size, 128), Charsets.US_ASCII)
            return head.contains("<patch") || head.contains("<?xml")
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

        private fun jsonStringList(arr: org.json.JSONArray?): List<String> {
            if (arr == null || arr.length() == 0) return emptyList()
            return List(arr.length()) { i -> arr.optString(i, "") }.filter { it.isNotEmpty() }
        }

        private fun jsonIntList(arr: org.json.JSONArray?): List<Int> {
            if (arr == null || arr.length() == 0) return emptyList()
            return List(arr.length()) { i -> arr.optInt(i, 0) }
        }

        private val DEFAULT_ENGINE_NAMES = mapOf(
            0 to "ANALOG", 2 to "PHASE", 3 to "LOFI", 4 to "SAMPLE", 5 to "VOICE", 6 to "TRIO", 7 to "WHEEL",
            8 to "GRAIN", 9 to "PHYS", 10 to "DRUM", 11 to "NOISE", 12 to "FM6", 13 to "SLICE", 14 to "ADPCM",
            15 to "VPS", 16 to "STRINGS", 17 to "WSEQ", 18 to "CS80", 19 to "DRONE", 20 to "SUPER", 21 to "TERRAIN",
            22 to "VECTOR", 23 to "SID", 24 to "PROPHET", 25 to "PL:LIT", 26 to "JUNO", 27 to "CZ", 28 to "ACID",
            29 to "WAVE", 30 to "STRETCH", 31 to "TONE", 32 to "P5 REV4", 33 to "ADDTV", 34 to "DRUM-X", 35 to "PLAITS",
            36 to "ELEM", 37 to "RINGS", 38 to "BRAIDS", 39 to "BEADS", 40 to "HEX", 41 to "SEM", 42 to "HADES",
            43 to "ENSEMB", 44 to "RODEO", 45 to "MARE", 46 to "FMX", 47 to "HYBRID", 48 to "P600", 49 to "DWAVE",
            50 to "GRNSM", 51 to "PHYS 2", 52 to "VOX PRO", 53 to "SURGE", 54 to "LYRIC-VOX", 55 to "HYPER8",
            56 to "VA PRO", 57 to "SEEDS", 58 to "FRODHES", 59 to "BS-MONO", 60 to "GRIMM", 61 to "VITALIS",
            62 to "FAUNA", 63 to "USER DSP", 64 to "NOISE PRO", 65 to "PULSAR", 66 to "SCANNED", 67 to "NEURAL",
            68 to "MOSAIC", 69 to "ATTRACTOR", 70 to "SPECTRA",
            71 to "TZFM-LPG", 72 to "WIND-BOW", 73 to "TEXTURA",
            74 to "BRASS-LIP", 75 to "SUBHARM", 76 to "GENDYN", 77 to "CHEBYSHEV", 78 to "GLISSON",
            79 to "LPC-BEND", 80 to "BYTEBEAT", 81 to "PHASE-VOC", 82 to "PLATE-2D", 83 to "WAVELET",
            84 to "RAVE-AI", 85 to "TAPE-TRON", 86 to "COLLIDE-NL", 87 to "SWARM-3D",
            88 to "MODULAR-X", 89 to "PIANO-PM", 90 to "ADDITIVE-64",
            91 to "WASSERSTEIN", 92 to "PHISEM", 93 to "ITER-MOD", 94 to "QUANTUM",
            95 to "PORT-HAM", 96 to "MORPHO-RD",
        )
    }
}

/** Surge XT-style hierarchical Preset Taxonomy v2 helpers (12 top categories, 54 subcategories). */
object CatalogTaxonomy {
    val TOP_ORDER: List<String> = listOf(
        "BASS", "LEAD", "PAD", "KEYS", "PLUCK", "BRASS/WIND",
        "STRINGS", "VOCAL", "DRUM/PERC", "SEQ/ARP", "FX/ATMOS", "INIT",
    )

    fun fromCat2(cat2: Cat2): Pair<String, String> = when (cat2) {
        Cat2.BASS -> "BASS" to "ANALOG BASS"
        Cat2.LEAD, Cat2.POLY -> "LEAD" to "SOLO LEAD"
        Cat2.PAD, Cat2.CHORD -> "PAD" to "WARM PAD"
        Cat2.KEYS, Cat2.ORGAN -> "KEYS" to if (cat2 == Cat2.ORGAN) "ORGAN" else "SYNTH KEYS"
        Cat2.PLUCK -> "PLUCK" to "PLUCK"
        Cat2.BRASS -> "BRASS/WIND" to "BRASS"
        Cat2.WIND -> "BRASS/WIND" to "FLUTE/REED"
        Cat2.STRING -> "STRINGS" to "STRINGS"
        Cat2.VOCAL -> "VOCAL" to "FORMANT"
        Cat2.DRUM, Cat2.PERC -> "DRUM/PERC" to if (cat2 == Cat2.PERC) "PERCUSSION" else "KIT"
        Cat2.SEQ -> "SEQ/ARP" to "SEQUENCE"
        Cat2.FX -> "FX/ATMOS" to "TEXTURE"
        Cat2.INIT -> "INIT" to "INIT"
        else -> "KEYS" to "SYNTH KEYS"
    }

    fun fromSurgeCategory(raw: String, fallbackCat2: Cat2 = Cat2.NONE): Pair<String, String> {
        val s = raw.trim().lowercase()
        if (s.isEmpty()) return fromCat2(fallbackCat2)
        val top = when {
            s.contains("bass") -> "BASS"
            s.contains("lead") -> "LEAD"
            s.contains("pad") || s.contains("drone") -> "PAD"
            s.contains("key") || s.contains("piano") || s.contains("organ") || s.contains("bell") || s.contains("mallet") -> "KEYS"
            s.contains("pluck") || s.contains("guitar") || s.contains("harp") -> "PLUCK"
            s.contains("brass") || s.contains("horn") || s.contains("wind") || s.contains("flute") || s.contains("reed") -> "BRASS/WIND"
            s.contains("string") || s.contains("cello") || s.contains("violin") -> "STRINGS"
            s.contains("vox") || s.contains("vocal") || s.contains("choir") || s.contains("voice") -> "VOCAL"
            s.contains("drum") || s.contains("perc") || s.contains("kick") || s.contains("snare") || s.contains("hat") -> "DRUM/PERC"
            s.contains("seq") || s.contains("arp") || s.contains("rhythmic") -> "SEQ/ARP"
            s.contains("fx") || s.contains("sfx") || s.contains("atmos") || s.contains("texture") || s.contains("noise") -> "FX/ATMOS"
            s.contains("init") || s.contains("template") -> "INIT"
            else -> fromCat2(fallbackCat2).first
        }
        val sub = when {
            s.contains("/") -> raw.substringAfter("/").trim().uppercase().take(16).ifBlank { fromCat2(fallbackCat2).second }
            s.contains("acid") -> "ACID"
            s.contains("sub") -> "SUB"
            s.contains("reese") -> "REESE"
            s.contains("sync") -> "SYNC LEAD"
            s.contains("ambient") -> "AMBIENT PAD"
            s.contains("e-piano") || s.contains("rhodes") -> "E-PIANO"
            else -> fromCat2(fallbackCat2).second
        }
        return top to sub
    }
}
