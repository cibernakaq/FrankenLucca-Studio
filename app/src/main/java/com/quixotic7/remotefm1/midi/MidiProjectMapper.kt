// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Musical role inferred for a MIDI track or channel. */
enum class MidiRole(val label: String) {
    DRUM("Drums"),
    BASS("Bass"),
    LEAD("Lead"),
    CHORDS_PAD("Chords / Pad"),
    ARP_FX("Arp / FX"),
    EMPTY("Empty"),
}

/** Strategy for mapping N MIDI tracks/channels onto Felucca's 8 live synth tracks (`T1..T8`) + optional 16-ch GM Bus. */
enum class MidiMappingStrategy(val label: String) {
    AUTO_SMART("Auto Smart 8-Track"),
    CUSTOM_MULTI_MAP("Pick / Merge Tracks"),
    MERGE_ROLES("Merge by Role"),
    LONG_SONG_SPLIT("Split Long Song"),
    HYBRID_16CH("8 Synth + 8 GM Bus"),
}

/** Step grid quantization mode for `.mid` -> Felucca conversion. */
enum class MidiQuantizeMode(val label: String) {
    AUTO("Auto"),
    SIXTEENTH("1/16"),
    EIGHTH("1/8"),
    QUARTER("1/4"),
}

/** Target Felucca track slot (`T1..T8`), `GM_BUS` backing synth, or excluded (`SKIP`). */
enum class MidiTrackTarget(val trackIndex: Int, val label: String) {
    T1(0, "T1"),
    T2(1, "T2"),
    T3(2, "T3"),
    T4(3, "T4"),
    T5(4, "T5"),
    T6(5, "T6"),
    T7(6, "T7"),
    T8(7, "T8"),
    GM_BUS(8, "GM"),
    SKIP(-1, "Off");

    companion object {
        fun forTrackIndex(idx: Int): MidiTrackTarget = when (idx) {
            0 -> T1
            1 -> T2
            2 -> T3
            3 -> T4
            4 -> T5
            5 -> T6
            6 -> T7
            7 -> T8
            8 -> GM_BUS
            else -> SKIP
        }
    }
}

/** Suggested Felucca Unleashed engine + optional preset hint for a GM program or drum track. */
data class FeluccaEngineHint(
    val engineId: Int,
    val engineName: String,
    val presetHint: Int = 0,
    val presetName: String = "",
)

/** Analyzed logical MIDI source (either a single-channel track or one split channel from Type 0). */
data class MidiSourceChannelInfo(
    val sourceId: String,
    val trackIndex: Int,
    val channel: Int,
    val name: String,
    val program: Int,
    val noteCount: Int,
    val minNote: Int,
    val maxNote: Int,
    val peakPolyphony: Int,
    val totalSixteenthSteps: Int,
    val role: MidiRole,
    val suggestedEngine: FeluccaEngineHint,
)

/** High-level summary of a parsed SMF file before/during import planning. */
data class MidiFileSummary(
    val format: Int,
    val ppqn: Int,
    val bpm: Double,
    val timeSigNum: Int,
    val timeSigDen: Int,
    val rawTrackCount: Int,
    val sourceCount: Int,
    val totalSixteenthSteps: Int,
    val totalBars: Int,
    val exceedsSinglePattern: Boolean,
)

/** Full interactive import plan inspecting an [SmfFile] and holding per-source assignments. */
data class MidiImportPlan(
    val fileSummary: MidiFileSummary,
    val sources: List<MidiSourceChannelInfo>,
    val assignments: Map<String, MidiTrackTarget>,
    val strategy: MidiMappingStrategy,
    val quantizeMode: MidiQuantizeMode,
    val assignGmEngines: Boolean,
) {
    fun mergedCountFor(target: MidiTrackTarget): Int =
        if (target == MidiTrackTarget.SKIP || target == MidiTrackTarget.GM_BUS) 0 else assignments.values.count { it == target }

    fun gmBusCount(): Int = assignments.values.count { it == MidiTrackTarget.GM_BUS }
}

/** One Felucca sequencer step (`step_t` equivalent). */
data class FeluccaStep(
    val notes: List<Int> = emptyList(),
    val time: StepTime = StepTime.REST,
    val vel: Int = 96,
    val accent: Boolean = false,
    val slide: Boolean = false,
    val ratchet: Int = 1,
    val nudge: Int = 0,
    val drumHitMask: Int = 0,
    val drumAccMask: Int = 0,
) {
    enum class StepTime(val raw: Int) {
        NOTE(0),
        TIE(1),
        REST(2),
    }

    val isEmpty: Boolean
        get() = time == StepTime.REST && notes.isEmpty() && drumHitMask == 0
}

/** One converted Felucca track (`T1..T4`) inside a pattern slot. */
data class FeluccaTrackData(
    val trackIndex: Int,
    val name: String,
    val isDrum: Boolean,
    val engineId: Int?,
    val presetHint: Int? = null,
    val stepDiv: Int = MidiProjectMapper.SDIV_SIXTEENTH,
    val stepLen: Int = 16,
    val steps: List<FeluccaStep> = emptyList(),
    val sourceIds: List<String> = emptyList(),
    val droppedNotes: Int = 0,
)

/** One pattern slot (`0..7`) holding 8 tracks (`T1..T8`) up to 1024 steps each. */
data class FeluccaPatternSlot(
    val slotIndex: Int,
    val tracks: List<FeluccaTrackData>,
)

/** One `SONG Chain` row (`chain_row_t` equivalent, `CHAIN_SILENT = 8`). */
data class FeluccaSongChainRow(
    val slotByTrack: List<Int>,
    val repeat: Int = 1,
)

/** Conversion telemetry summarizing polyphony thinning, merges, and slot segmentation. */
data class MidiImportTelemetry(
    val totalSourceNotes: Int,
    val keptNotes: Int,
    val droppedNotes: Int,
    val mergedTrackCount: Int,
    val slotCount: Int,
    val overflowTruncatedSteps: Int,
    val gmBusChannelCount: Int = 0,
)

/** Complete mapped result ready for firmware upload, SysEx `op 125` transfer, or `.mid` re-export. */
data class MidiImportResult(
    val bpm: Double,
    val timeSigNum: Int,
    val timeSigDen: Int,
    val tracks: List<FeluccaTrackData>,
    val slots: List<FeluccaPatternSlot>,
    val songChain: List<FeluccaSongChainRow>,
    val normalizedSmf: SmfFile,
    val telemetry: MidiImportTelemetry,
    val gmBusSources: List<MidiSourceChannelInfo> = emptyList(),
)

/**
 * Analyzes Standard MIDI Files (1, 4, 8, or 9+ tracks, Type 0 or Type 1) and maps them deterministically
 * onto Felucca Unleashed's 8-track × 1024-step × 4-voice + 8-lane DRUM architecture, plus bidirectional export.
 */
object MidiProjectMapper {
    const val NTRK = 8
    const val MAX_STEPS_PER_SLOT = 1024
    const val MAX_SLOTS = 8
    const val CHAIN_SILENT = 8
    const val MAX_POLY_PER_STEP = 4
    const val ACCENT_VEL_THRESHOLD = 112

    // core.h / params.c N_DIV indices
    const val SDIV_QUARTER = 0
    const val SDIV_EIGHTH = 1
    const val SDIV_SIXTEENTH = 2
    const val SDIV_THIRTYSECOND = 3

    // Felucca Unleashed engine IDs (core.h)
    const val ENG_ANALOG = 0
    const val ENG_SAMPLE = 4
    const val ENG_WHEEL = 7
    const val ENG_PHYS = 9
    const val ENG_DRUM = 10
    const val ENG_FM6 = 12
    const val ENG_STRINGS = 16
    const val ENG_JUNO = 26
    const val ENG_P5 = 32
    const val ENG_PLAITS = 35
    const val ENG_RINGS = 37
    const val ENG_PHYS2 = 51
    const val ENG_VOXPRO = 52
    const val ENG_VAPRO = 56
    const val ENG_FRODHES = 58
    const val ENG_BSMONO = 59
    const val ENG_VITALIS = 61

    // eng_drum.c DRUM_LANE_NOTE[NLANE=8]: KICK, SNARE, CLAP, HAT CL, HAT OP, TOM, RIM, BELL
    val DRUM_LANE_NOTE: IntArray = intArrayOf(36, 38, 39, 42, 46, 45, 37, 56)

    // drum_voice.c DV_TYPE_LANE[DVT_COUNT=12]
    private val DV_TYPE_LANE: IntArray = intArrayOf(0, 0, 1, 2, 3, 4, 5, 5, 6, 6, 7, 7)

    // eng_drum.c DRUM_GM[47] for GM notes 35..81 -> DVT_* index (0..11)
    private val DRUM_GM_DVT: IntArray = intArrayOf(
        0, 0, 8, 2, 3, 2,         // 35..40: Kick2, Kick1, SideStick, Snare1, Clap, Snare2
        6, 4, 6, 4, 6, 5,         // 41..46: LowFloorTom, CHH, HighFloorTom, PedalHH, LowTom, OHH
        6, 6, 11, 6, 11, 11,      // 47..52: LowMidTom, HiMidTom, Crash1, HighTom, Ride1, Chinese
        10, 4, 11, 10, 11, 9,     // 53..58: RideBell, Tamb, Splash, Cowbell, Crash2, VibraSlap
        11, 7, 7, 7, 7, 7,        // 59..64: Ride2, HiBongo, LoBongo, MuteHiConga, OpenHiConga, LoConga
        6, 6, 10, 10, 4, 4,       // 65..70: HiTimbale, LoTimbale, HiAgogo, LoAgogo, Cabasa, Maracas
        9, 9, 4, 4, 9, 9,         // 71..76: ShortWhistle, LongWhistle, ShortGuiro, LongGuiro, Claves, HiWoodBlk
        9, 7, 7, 10, 10           // 77..81: LoWoodBlk, MuteCuica, OpenCuica, MuteTriangle, OpenTriangle
    )

    /** Exact port of `eng_drum.c` `drum_lane(note)` mapping any MIDI note to lane `0..7`. */
    fun gmNoteToDrumLane(note: Int): Int {
        val n = if (note in 35..81) note else 36 + ((note + 120 - 36) % 12)
        val dvt = DRUM_GM_DVT[n - 35]
        return DV_TYPE_LANE[dvt]
    }

    /** Suggests the best matching Felucca engine + preset hint for a GM Program (`0..127`) or drum channel. */
    fun suggestEngineForGm(program: Int, isDrum: Boolean): FeluccaEngineHint {
        if (isDrum) return FeluccaEngineHint(ENG_DRUM, "DRUM", 0, "STD")
        val p = if (program in 0..127) program else 80
        return when (p) {
            4, 5 -> FeluccaEngineHint(ENG_FRODHES, "FRODHES", 0, "RHODES")
            in 0..7 -> FeluccaEngineHint(ENG_SAMPLE, "SAMPLE", 0, "PIANO")
            in 8..15 -> FeluccaEngineHint(ENG_FM6, "FM6", 0, "BELL/MALLET")
            in 16..23 -> FeluccaEngineHint(ENG_WHEEL, "WHEEL", 0, "ORGAN")
            in 24..31 -> FeluccaEngineHint(ENG_PHYS, "PHYS", 0, "PLUCK/GTR")
            in 32..39 -> FeluccaEngineHint(ENG_BSMONO, "BS-MONO", 0, "BASS")
            in 40..51 -> FeluccaEngineHint(ENG_STRINGS, "STRINGS", 0, "STRINGS")
            in 52..54 -> FeluccaEngineHint(ENG_VOXPRO, "VOX PRO", 0, "CHOIR/VOX")
            55 -> FeluccaEngineHint(ENG_STRINGS, "STRINGS", 0, "ORCH HIT")
            in 56..63 -> FeluccaEngineHint(ENG_JUNO, "JUNO", 0, "BRASS")
            in 64..71 -> FeluccaEngineHint(ENG_PHYS2, "PHYS 2", 0, "REED")
            79 -> FeluccaEngineHint(ENG_PHYS2, "PHYS 2", 4, "OCARNA")
            in 72..78 -> FeluccaEngineHint(ENG_PHYS2, "PHYS 2", 2, "FLUTE")
            in 80..87 -> FeluccaEngineHint(ENG_VAPRO, "VA PRO", 0, "LEAD")
            in 88..95 -> FeluccaEngineHint(ENG_VITALIS, "VITALIS", 0, "PAD")
            in 96..103 -> FeluccaEngineHint(ENG_VITALIS, "VITALIS", 0, "FX")
            in 104..111 -> FeluccaEngineHint(ENG_RINGS, "RINGS", 0, "ETHNIC")
            in 112..119 -> FeluccaEngineHint(ENG_DRUM, "DRUM", 0, "PERC")
            else -> FeluccaEngineHint(ENG_VAPRO, "VA PRO", 0, "SYNTH")
        }
    }

    /** Reverse maps a Felucca engine ID to a clean General MIDI Program (`0..127`) for `.mid` export. */
    fun engineToGmProgram(engineId: Int?): Int = when (engineId) {
        ENG_SAMPLE -> 0        // Acoustic Grand Piano
        ENG_FRODHES -> 4       // Electric Piano 1
        ENG_WHEEL -> 16        // Drawbar Organ
        ENG_PHYS -> 25         // Acoustic Guitar
        ENG_BSMONO, 28 -> 38   // Synth Bass 1
        ENG_STRINGS, 43 -> 48  // String Ensemble 1
        ENG_VOXPRO, 54 -> 52   // Choir Aahs
        ENG_JUNO, ENG_P5 -> 62 // Synth Brass 1
        ENG_PHYS2 -> 79        // Ocarina / Woodwind
        ENG_VAPRO, 24 -> 81    // Lead 2 (Sawtooth)
        ENG_VITALIS -> 89      // Pad 2 (Warm)
        ENG_FM6, 46 -> 11      // Vibraphone / FM
        ENG_RINGS, ENG_PLAITS -> 107 // Koto / Modal
        else -> 80             // Lead 1 (Square)
    }

    private data class SourceSlice(
        val info: MidiSourceChannelInfo,
        val notes: List<SmfNote>,
    )

    /** Suggests `HYBRID_16CH` by default for 9..16 track multi-instrument arrangements, else `AUTO_SMART`. */
    fun suggestedStrategyFor(smf: SmfFile): MidiMappingStrategy {
        val count = extractSourceSlices(smf).size
        return if (count in (NTRK + 1)..16) MidiMappingStrategy.HYBRID_16CH else MidiMappingStrategy.AUTO_SMART
    }

    /** Inspects [smf] and produces an interactive [MidiImportPlan] with smart default assignments. */
    fun analyze(
        smf: SmfFile,
        strategy: MidiMappingStrategy = MidiMappingStrategy.AUTO_SMART,
        quantizeMode: MidiQuantizeMode = MidiQuantizeMode.AUTO,
        assignGmEngines: Boolean = true,
        customAssignments: Map<String, MidiTrackTarget>? = null,
    ): MidiImportPlan {
        val slices = extractSourceSlices(smf)
        val infos = slices.map { it.info }
        val maxSixteenth = infos.maxOfOrNull { it.totalSixteenthSteps } ?: 16
        val ts = smf.initialTimeSig
        val stepsPerBar = ((16.0 * ts.numerator) / ts.denominator.coerceAtLeast(1)).roundToInt().coerceAtLeast(1)
        val totalBars = ceil(maxSixteenth.toDouble() / stepsPerBar).toInt().coerceAtLeast(1)

        val effectiveStrategy = if (customAssignments != null &&
            strategy != MidiMappingStrategy.LONG_SONG_SPLIT &&
            strategy != MidiMappingStrategy.HYBRID_16CH
        ) {
            MidiMappingStrategy.CUSTOM_MULTI_MAP
        } else {
            strategy
        }

        val assignments = when (effectiveStrategy) {
            MidiMappingStrategy.CUSTOM_MULTI_MAP -> {
                val base = planAutoSmart(infos)
                infos.associate { s -> s.sourceId to (customAssignments?.get(s.sourceId) ?: base[s.sourceId] ?: MidiTrackTarget.SKIP) }
            }
            MidiMappingStrategy.MERGE_ROLES -> planMergeByRole(infos)
            MidiMappingStrategy.HYBRID_16CH -> {
                val base = planHybrid16Ch(infos)
                if (customAssignments != null && customAssignments.isNotEmpty()) {
                    infos.associate { s -> s.sourceId to (customAssignments[s.sourceId] ?: base[s.sourceId] ?: MidiTrackTarget.GM_BUS) }
                } else {
                    base
                }
            }
            MidiMappingStrategy.AUTO_SMART, MidiMappingStrategy.LONG_SONG_SPLIT -> {
                if (customAssignments != null && customAssignments.isNotEmpty()) {
                    val base = planAutoSmart(infos)
                    infos.associate { s -> s.sourceId to (customAssignments[s.sourceId] ?: base[s.sourceId] ?: MidiTrackTarget.SKIP) }
                } else {
                    planAutoSmart(infos)
                }
            }
        }

        val summary = MidiFileSummary(
            format = smf.format,
            ppqn = smf.ppqn,
            bpm = smf.initialBpm,
            timeSigNum = ts.numerator,
            timeSigDen = ts.denominator,
            rawTrackCount = smf.tracks.size,
            sourceCount = infos.size,
            totalSixteenthSteps = maxSixteenth,
            totalBars = totalBars,
            exceedsSinglePattern = maxSixteenth > MAX_STEPS_PER_SLOT,
        )

        return MidiImportPlan(
            fileSummary = summary,
            sources = infos,
            assignments = assignments,
            strategy = effectiveStrategy,
            quantizeMode = quantizeMode,
            assignGmEngines = assignGmEngines,
        )
    }

    /** Executes mapping from [smf] using [plan] (or default [analyze]) into Felucca pattern/song structures. */
    fun mapToProject(
        smf: SmfFile,
        plan: MidiImportPlan = analyze(smf),
        existingTrackEngines: List<Int> = List(NTRK) { ENG_ANALOG },
        engineOverrides: Map<Int, Int> = emptyMap(),
        presetOverrides: Map<Int, Int> = emptyMap(),
    ): MidiImportResult {
        val slices = extractSourceSlices(smf)
        val sliceById = slices.associateBy { it.info.sourceId }
        val ppqn = smf.ppqn.coerceAtLeast(24)

        val maxRawSixteenths = slices.maxOfOrNull { it.info.totalSixteenthSteps } ?: 16
        val splitSong = plan.strategy == MidiMappingStrategy.LONG_SONG_SPLIT ||
            (plan.quantizeMode != MidiQuantizeMode.AUTO && maxRawSixteenths > MAX_STEPS_PER_SLOT && plan.strategy == MidiMappingStrategy.LONG_SONG_SPLIT)

        val stepDiv = resolveStepDiv(plan.quantizeMode, maxRawSixteenths, splitSong)
        val ticksPerStep = ticksPerStepForDiv(ppqn, stepDiv)
        val ts = smf.initialTimeSig
        val stepsPerBar = stepsPerBarForDiv(ts.numerator, ts.denominator, stepDiv)

        val maxTick = slices.maxOfOrNull { sl ->
            sl.notes.maxOfOrNull { it.startTick + max(1L, it.durationTicks) } ?: 0L
        } ?: 0L
        val rawTotalSteps = max(16, ceil(maxTick / ticksPerStep).toInt())
        val alignedTotalSteps = alignStepCount(rawTotalSteps, stepsPerBar)

        val slotCount: Int
        val maxProcessableSteps: Int
        val overflowTruncatedSteps: Int
        if (plan.strategy == MidiMappingStrategy.LONG_SONG_SPLIT) {
            val neededSlots = ceil(alignedTotalSteps.toDouble() / MAX_STEPS_PER_SLOT).toInt().coerceAtLeast(1)
            slotCount = neededSlots.coerceAtMost(MAX_SLOTS)
            maxProcessableSteps = slotCount * MAX_STEPS_PER_SLOT
            overflowTruncatedSteps = (alignedTotalSteps - maxProcessableSteps).coerceAtLeast(0)
        } else {
            slotCount = 1
            maxProcessableSteps = MAX_STEPS_PER_SLOT
            overflowTruncatedSteps = (alignedTotalSteps - MAX_STEPS_PER_SLOT).coerceAtLeast(0)
        }

        // Group source slices by target track index 0..7
        val sourcesPerTrack = Array(NTRK) { ArrayList<SourceSlice>() }
        val gmBusSlices = ArrayList<SourceSlice>()
        for (info in plan.sources) {
            val tgt = plan.assignments[info.sourceId] ?: MidiTrackTarget.SKIP
            if (tgt.trackIndex in 0 until NTRK) {
                sliceById[info.sourceId]?.let { sourcesPerTrack[tgt.trackIndex].add(it) }
            } else if (tgt == MidiTrackTarget.GM_BUS) {
                sliceById[info.sourceId]?.let { gmBusSlices.add(it) }
            }
        }

        var totalSourceNotes = 0
        var totalKeptNotes = 0
        var totalDroppedNotes = 0
        var mergedTrackCount = 0

        val slotTracks = Array(slotCount) { ArrayList<FeluccaTrackData>(NTRK) }

        for (ti in 0 until NTRK) {
            val assigned = sourcesPerTrack[ti]
            if (assigned.size > 1) mergedTrackCount++
            totalSourceNotes += assigned.sumOf { it.notes.size }

            val isDrumTrack = assigned.isNotEmpty() && assigned.all { it.info.role == MidiRole.DRUM }
            val primarySource = assigned.maxByOrNull { it.notes.size }
            val engineHint = primarySource?.info?.suggestedEngine
            val customEng = engineOverrides[ti]
            val resolvedEngineId = when {
                customEng != null -> customEng
                plan.assignGmEngines -> if (isDrumTrack) ENG_DRUM else engineHint?.engineId
                else -> existingTrackEngines.getOrNull(ti)
            }
            val customPrst = presetOverrides[ti]
            val resolvedPresetHint: Int? = when {
                customPrst != null -> customPrst
                plan.assignGmEngines -> engineHint?.presetHint
                else -> null
            }
            val trackName = when {
                assigned.isEmpty() -> "T${ti + 1}"
                assigned.size == 1 -> assigned[0].info.name.ifBlank { "T${ti + 1}" }
                isDrumTrack -> "Drums (${assigned.size})"
                else -> assigned.joinToString("+") { it.info.name.take(8) }.take(24)
            }

            // Convert all notes across [0 until maxProcessableSteps] into steps first, then slice into slots.
            val totalStepsThisRun = min(alignedTotalSteps, maxProcessableSteps)
            val fullConversion = convertSlicesToSteps(
                slices = assigned,
                isDrumTrack = isDrumTrack,
                ticksPerStep = ticksPerStep,
                totalSteps = totalStepsThisRun,
            )
            totalKeptNotes += fullConversion.keptNotes
            totalDroppedNotes += fullConversion.droppedNotes

            for (sIdx in 0 until slotCount) {
                val startStep = sIdx * MAX_STEPS_PER_SLOT
                val endStep = min(totalStepsThisRun, startStep + MAX_STEPS_PER_SLOT)
                val slotSteps = if (startStep < endStep && assigned.isNotEmpty()) {
                    fullConversion.steps.subList(startStep, endStep).toList()
                } else {
                    List(16) { FeluccaStep() }
                }
                val slotLen = if (assigned.isEmpty()) 16 else slotSteps.size.coerceIn(1, MAX_STEPS_PER_SLOT)
                slotTracks[sIdx].add(
                    FeluccaTrackData(
                        trackIndex = ti,
                        name = trackName,
                        isDrum = isDrumTrack,
                        engineId = resolvedEngineId,
                        presetHint = resolvedPresetHint,
                        stepDiv = stepDiv,
                        stepLen = slotLen,
                        steps = slotSteps,
                        sourceIds = assigned.map { it.info.sourceId },
                        droppedNotes = if (sIdx == 0) fullConversion.droppedNotes else 0,
                    )
                )
            }
        }

        val slots = (0 until slotCount).map { sIdx ->
            FeluccaPatternSlot(slotIndex = sIdx, tracks = slotTracks[sIdx])
        }

        val songChain = if (slotCount > 1) {
            slots.map { slot ->
                val laneSlots = slot.tracks.map { trk ->
                    val hasAnyEvent = trk.steps.any { !it.isEmpty }
                    if (hasAnyEvent) slot.slotIndex else CHAIN_SILENT
                }
                FeluccaSongChainRow(slotByTrack = laneSlots, repeat = 1)
            }
        } else {
            emptyList()
        }

        val isHybrid = plan.strategy == MidiMappingStrategy.HYBRID_16CH || gmBusSlices.isNotEmpty()
        val normalizedSmf = if (isHybrid) {
            val keptSlices = slices.filter { (plan.assignments[it.info.sourceId] ?: MidiTrackTarget.SKIP) != MidiTrackTarget.SKIP }
            val safeBpm = smf.initialBpm.coerceIn(20.0, 400.0)
            val mpq = (60_000_000.0 / safeBpm).roundToInt()
            val smfTracks = keptSlices.mapIndexed { idx, sl ->
                val ch = sl.info.channel.coerceIn(0, 15)
                val progs = if (ch == 9 || sl.info.program !in 0..127) emptyList() else listOf(SmfProgramChange(0L, ch, sl.info.program))
                SmfTrack(
                    index = idx + 1,
                    name = sl.info.name.ifBlank { "Track ${idx + 1}" },
                    channelsUsed = setOf(ch),
                    programChanges = progs,
                    notes = sl.notes,
                )
            }
            SmfFile(
                format = 1,
                ppqn = ppqn,
                tracks = smfTracks,
                tempoMap = listOf(SmfTempoEvent(0L, mpq, safeBpm)),
                timeSignatures = listOf(SmfTimeSig(0L, ts.numerator.coerceIn(1, 32), ts.denominator)),
            )
        } else if (songChain.isNotEmpty()) {
            exportSongChainToSmf(
                slots = slots,
                songChain = songChain,
                bpm = smf.initialBpm,
                tsNum = ts.numerator,
                tsDen = ts.denominator,
                format = 1,
            )
        } else {
            exportPatternToSmf(
                tracks = slots[0].tracks,
                bpm = smf.initialBpm,
                tsNum = ts.numerator,
                tsDen = ts.denominator,
                format = 1,
            )
        }

        val gmBusChannelsUsed = gmBusSlices.map { it.info.channel }.toSet().size

        return MidiImportResult(
            bpm = smf.initialBpm,
            timeSigNum = ts.numerator,
            timeSigDen = ts.denominator,
            tracks = slots[0].tracks,
            slots = slots,
            songChain = songChain,
            normalizedSmf = normalizedSmf,
            telemetry = MidiImportTelemetry(
                totalSourceNotes = totalSourceNotes,
                keptNotes = totalKeptNotes,
                droppedNotes = totalDroppedNotes,
                mergedTrackCount = mergedTrackCount,
                slotCount = slotCount,
                overflowTruncatedSteps = overflowTruncatedSteps,
                gmBusChannelCount = gmBusChannelsUsed,
            ),
            gmBusSources = gmBusSlices.map { it.info },
        )
    }

    /** Exports a single 8-track Felucca pattern (`T1..T8`) to an [SmfFile] (`480 PPQN`). */
    fun exportPatternToSmf(
        tracks: List<FeluccaTrackData>,
        bpm: Double = 120.0,
        tsNum: Int = 4,
        tsDen: Int = 4,
        format: Int = 1,
        ppqn: Int = SmfFile.DEFAULT_PPQN,
    ): SmfFile {
        val melodicChannels = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7)
        var nextMelodicChIdx = 0

        val smfTracks = ArrayList<SmfTrack>(NTRK)
        for (idx in 0 until NTRK) {
            val trk = tracks.firstOrNull { it.trackIndex == idx } ?: continue
            val ch = if (trk.isDrum || trk.engineId == ENG_DRUM) {
                9
            } else {
                val c = melodicChannels[nextMelodicChIdx % melodicChannels.size]
                nextMelodicChIdx++
                c
            }
            val notes = renderTrackStepsToSmfNotes(trk, ch, tickOffset = 0L, ppqn = ppqn)
            val progs = if (ch == 9) emptyList() else listOf(SmfProgramChange(0L, ch, engineToGmProgram(trk.engineId)))
            smfTracks.add(
                SmfTrack(
                    index = idx + 1,
                    name = trk.name.ifBlank { "T${idx + 1}" },
                    channelsUsed = if (notes.isNotEmpty() || ch == 9) setOf(ch) else setOf(ch),
                    programChanges = progs,
                    notes = notes,
                )
            )
        }

        val safeBpm = bpm.coerceIn(20.0, 400.0)
        val mpq = (60_000_000.0 / safeBpm).roundToInt()
        return SmfFile(
            format = if (format == 0) 0 else 1,
            ppqn = ppqn,
            tracks = smfTracks,
            tempoMap = listOf(SmfTempoEvent(0L, mpq, safeBpm)),
            timeSignatures = listOf(SmfTimeSig(0L, tsNum.coerceIn(1, 32), tsDen)),
        )
    }

    /** Exports an entire multi-slot `SONG Chain` (`slots` + `songChain`) to a continuous [SmfFile] (`480 PPQN`). */
    fun exportSongChainToSmf(
        slots: List<FeluccaPatternSlot>,
        songChain: List<FeluccaSongChainRow>,
        bpm: Double = 120.0,
        tsNum: Int = 4,
        tsDen: Int = 4,
        format: Int = 1,
        ppqn: Int = SmfFile.DEFAULT_PPQN,
    ): SmfFile {
        if (songChain.isEmpty()) {
            val first = slots.firstOrNull()?.tracks ?: emptyList()
            return exportPatternToSmf(first, bpm, tsNum, tsDen, format, ppqn)
        }

        val slotMap = slots.associateBy { it.slotIndex }
        val trackNotes = Array(NTRK) { ArrayList<SmfNote>() }
        val trackDrumFlag = BooleanArray(NTRK)
        val trackEngine = arrayOfNulls<Int>(NTRK)
        val trackName = Array(NTRK) { "T${it + 1}" }

        for (slot in slots) {
            for (trk in slot.tracks) {
                val ti = trk.trackIndex.coerceIn(0, NTRK - 1)
                if (trk.isDrum || trk.engineId == ENG_DRUM) trackDrumFlag[ti] = true
                if (trackEngine[ti] == null && trk.engineId != null) trackEngine[ti] = trk.engineId
                if (trackName[ti] == "T${ti + 1}" && trk.name.isNotBlank()) trackName[ti] = trk.name
            }
        }

        val trackChannels = IntArray(NTRK)
        var nextMel = 0
        for (ti in 0 until NTRK) {
            trackChannels[ti] = if (trackDrumFlag[ti]) 9 else nextMel++
        }

        var cursorTick = 0L
        for (row in songChain) {
            // Clock track matching song_chain.c chain_clock(): first non-silent track, or 1 bar (16 * 1/16).
            var clockDurationTicks = (16.0 * ticksPerStepForDiv(ppqn, SDIV_SIXTEENTH)).roundToInt().toLong()
            for (ti in 0 until NTRK) {
                val sIdx = row.slotByTrack.getOrElse(ti) { CHAIN_SILENT }
                if (sIdx < CHAIN_SILENT) {
                    val trk = slotMap[sIdx]?.tracks?.firstOrNull { it.trackIndex == ti }
                    if (trk != null) {
                        clockDurationTicks = (trk.stepLen.coerceIn(1, MAX_STEPS_PER_SLOT) *
                            ticksPerStepForDiv(ppqn, trk.stepDiv)).roundToInt().toLong()
                        break
                    }
                }
            }

            val reps = row.repeat.coerceIn(1, 99)
            repeat(reps) {
                for (ti in 0 until NTRK) {
                    val sIdx = row.slotByTrack.getOrElse(ti) { CHAIN_SILENT }
                    if (sIdx < CHAIN_SILENT) {
                        val trk = slotMap[sIdx]?.tracks?.firstOrNull { it.trackIndex == ti }
                        if (trk != null) {
                            trackNotes[ti].addAll(
                                renderTrackStepsToSmfNotes(trk, trackChannels[ti], cursorTick, ppqn)
                            )
                        }
                    }
                }
                cursorTick += clockDurationTicks
            }
        }

        val smfTracks = ArrayList<SmfTrack>(NTRK)
        for (ti in 0 until NTRK) {
            val ch = trackChannels[ti]
            val progs = if (ch == 9) emptyList() else listOf(SmfProgramChange(0L, ch, engineToGmProgram(trackEngine[ti])))
            smfTracks.add(
                SmfTrack(
                    index = ti + 1,
                    name = trackName[ti],
                    channelsUsed = setOf(ch),
                    programChanges = progs,
                    notes = trackNotes[ti],
                )
            )
        }

        val safeBpm = bpm.coerceIn(20.0, 400.0)
        val mpq = (60_000_000.0 / safeBpm).roundToInt()
        return SmfFile(
            format = if (format == 0) 0 else 1,
            ppqn = ppqn,
            tracks = smfTracks,
            tempoMap = listOf(SmfTempoEvent(0L, mpq, safeBpm)),
            timeSignatures = listOf(SmfTimeSig(0L, tsNum.coerceIn(1, 32), tsDen)),
        )
    }

    private fun renderTrackStepsToSmfNotes(
        trk: FeluccaTrackData,
        channel: Int,
        tickOffset: Long,
        ppqn: Int,
    ): List<SmfNote> {
        val out = ArrayList<SmfNote>()
        val stepTicks = ticksPerStepForDiv(ppqn, trk.stepDiv)
        val len = trk.stepLen.coerceIn(0, trk.steps.size)
        if (len == 0) return out

        val isDrum = channel == 9 || trk.isDrum
        if (isDrum) {
            for (s in 0 until len) {
                val st = trk.steps[s]
                if (st.drumHitMask == 0 && st.notes.isEmpty()) continue
                val baseTick = tickOffset + (s * stepTicks).roundToInt().toLong() +
                    ((st.nudge / 24.0) * stepTicks).roundToInt().toLong()
                val ratch = st.ratchet.coerceIn(1, 8)
                val subTicks = max(10L, (stepTicks / ratch).roundToInt().toLong())
                val dur = max(12L, (subTicks * 0.75).roundToInt().toLong())

                if (st.drumHitMask != 0) {
                    for (lane in 0 until 8) {
                        if ((st.drumHitMask and (1 shl lane)) != 0) {
                            val acc = (st.drumAccMask and (1 shl lane)) != 0 || st.accent
                            val vel = if (acc) 127 else st.vel.coerceIn(1, 127)
                            val gmNote = DRUM_LANE_NOTE[lane]
                            for (r in 0 until ratch) {
                                val t = max(0L, baseTick + r * subTicks)
                                out.add(SmfNote(9, gmNote, vel, t, dur))
                            }
                        }
                    }
                } else {
                    val vel = if (st.accent) max(st.vel, 118).coerceIn(1, 127) else st.vel.coerceIn(1, 127)
                    for (p in st.notes) {
                        for (r in 0 until ratch) {
                            val t = max(0L, baseTick + r * subTicks)
                            out.add(SmfNote(9, p.coerceIn(0, 127), vel, t, dur))
                        }
                    }
                }
            }
            return out
        }

        // Melodic track: consolidate consecutive ST_TIE steps into continuous Note On -> Note Off durations.
        var s = 0
        while (s < len) {
            val st = trk.steps[s]
            if (st.time == FeluccaStep.StepTime.NOTE && st.notes.isNotEmpty()) {
                val baseTick = max(
                    0L,
                    tickOffset + (s * stepTicks).roundToInt().toLong() +
                        ((st.nudge / 24.0) * stepTicks).roundToInt().toLong()
                )
                val ratch = st.ratchet.coerceIn(1, 8)
                val vel = if (st.accent) max(st.vel, 118).coerceIn(1, 127) else st.vel.coerceIn(1, 127)

                if (ratch > 1) {
                    val subTicks = max(8L, (stepTicks / ratch).roundToInt().toLong())
                    val dur = max(6L, (subTicks * 0.75).roundToInt().toLong())
                    for (p in st.notes.take(MAX_POLY_PER_STEP)) {
                        for (r in 0 until ratch) {
                            out.add(SmfNote(channel, p.coerceIn(0, 127), vel, baseTick + r * subTicks, dur))
                        }
                    }
                    s++
                } else {
                    for (p in st.notes.take(MAX_POLY_PER_STEP)) {
                        var tieEnd = s + 1
                        while (tieEnd < len &&
                            trk.steps[tieEnd].time == FeluccaStep.StepTime.TIE &&
                            p in trk.steps[tieEnd].notes
                        ) {
                            tieEnd++
                        }
                        val spanSteps = tieEnd - s
                        val gateFactor = if (spanSteps > 1) 0.98 else 0.85
                        val endTick = tickOffset + ((s + spanSteps) * stepTicks).roundToInt().toLong()
                        val dur = max(12L, ((endTick - baseTick) * gateFactor).roundToInt().toLong())
                        out.add(SmfNote(channel, p.coerceIn(0, 127), vel, baseTick, dur))
                    }
                    s++
                }
            } else {
                s++
            }
        }
        return out
    }

    private fun extractSourceSlices(smf: SmfFile): List<SourceSlice> {
        val ppqn = smf.ppqn.coerceAtLeast(24)
        val ticksPerSixteenth = ppqn / 4.0
        val out = ArrayList<SourceSlice>()

        for (trk in smf.tracks) {
            if (trk.notes.isEmpty()) continue
            val byChannel = trk.notes.groupBy { it.channel }.toSortedMap()
            val multiCh = byChannel.size > 1

            for ((ch, chNotes) in byChannel) {
                val sortedNotes = chNotes.sortedWith(compareBy<SmfNote> { it.startTick }.thenBy { it.note })
                val prog = trk.programChanges.firstOrNull { it.channel == ch }?.program
                    ?: if (!multiCh) (trk.primaryProgram ?: -1) else -1
                val baseName = trk.name.trim()
                val displayName = when {
                    baseName.isNotEmpty() && !multiCh -> baseName
                    baseName.isNotEmpty() && multiCh -> "$baseName (Ch ${ch + 1})"
                    ch == 9 -> "Drums (Ch 10)"
                    else -> "Track ${trk.index + 1} (Ch ${ch + 1})"
                }
                val minN = sortedNotes.minOf { it.note }
                val maxN = sortedNotes.maxOf { it.note }
                val maxEndTick = sortedNotes.maxOf { it.startTick + max(1L, it.durationTicks) }
                val total16 = max(1, ceil(maxEndTick / ticksPerSixteenth).toInt())
                val peakPoly = computePeakPolyphony(sortedNotes)
                val avgPoly = computeAveragePolyphony(sortedNotes)
                val role = classifyRole(
                    channel = ch,
                    name = displayName,
                    program = prog,
                    notes = sortedNotes,
                    peakPoly = peakPoly,
                    avgPoly = avgPoly,
                )
                val engineHint = suggestEngineForGm(prog, isDrum = role == MidiRole.DRUM)
                val sourceId = "t${trk.index}_ch$ch"
                out.add(
                    SourceSlice(
                        info = MidiSourceChannelInfo(
                            sourceId = sourceId,
                            trackIndex = trk.index,
                            channel = ch,
                            name = displayName,
                            program = prog,
                            noteCount = sortedNotes.size,
                            minNote = minN,
                            maxNote = maxN,
                            peakPolyphony = peakPoly,
                            totalSixteenthSteps = total16,
                            role = role,
                            suggestedEngine = engineHint,
                        ),
                        notes = sortedNotes,
                    )
                )
            }
        }
        return out
    }

    private fun classifyRole(
        channel: Int,
        name: String,
        program: Int,
        notes: List<SmfNote>,
        peakPoly: Int,
        avgPoly: Double,
    ): MidiRole {
        if (notes.isEmpty()) return MidiRole.EMPTY
        val lower = name.lowercase()
        val drumWords = listOf("drum", "perc", "kit", "kick", "snare", "hat", "clap", "rim", "808", "909", "bateria", "percus")
        if (channel == 9 || drumWords.any { it in lower } || (program in 112..119 && channel == 9)) {
            return MidiRole.DRUM
        }

        val avgPitch = notes.map { it.note }.average()
        val maxPitch = notes.maxOf { it.note }

        if (program in 32..39 || "bass" in lower || "bajo" in lower || "sub" in lower) {
            return MidiRole.BASS
        }
        if (maxPitch <= 55 && avgPitch < 48.0 && peakPoly <= 2) {
            return MidiRole.BASS
        }

        val chordWords = listOf("chord", "pad", "piano", "rhodes", "ep", "organ", "string", "keys", "acorde", "ensemble")
        if (avgPoly >= 1.55 || peakPoly >= 3 ||
            program in 0..7 || program in 16..23 || program in 48..55 || program in 88..95 ||
            chordWords.any { it in lower }
        ) {
            return MidiRole.CHORDS_PAD
        }

        val leadWords = listOf("lead", "melod", "ocarina", "flute", "sax", "brass", "solo", "vox", "synth")
        if (program in 56..87 || leadWords.any { it in lower } || (peakPoly <= 2 && avgPitch >= 54.0)) {
            return MidiRole.LEAD
        }

        if (program in 96..111 || "arp" in lower || "fx" in lower) {
            return MidiRole.ARP_FX
        }

        return when {
            avgPoly >= 1.4 -> MidiRole.CHORDS_PAD
            avgPitch < 50.0 -> MidiRole.BASS
            else -> MidiRole.LEAD
        }
    }

    private fun planAutoSmart(sources: List<MidiSourceChannelInfo>): Map<String, MidiTrackTarget> {
        if (sources.isEmpty()) return emptyMap()
        if (sources.size == 1) {
            return mapOf(sources[0].sourceId to MidiTrackTarget.T1)
        }
        if (sources.size <= NTRK) {
            // 2..8 tracks: deterministic 1:1 mapping; DRUM track keeps its slot and receives #10 DRUM engine.
            return sources.mapIndexed { idx, s -> s.sourceId to MidiTrackTarget.forTrackIndex(idx) }.toMap()
        }

        // 9+ tracks: Smart 8-Track Fold
        // - All DRUM / Ch10 merged to T8 (#10 DRUM)
        // - Primary Bass -> T1, Primary Lead -> T2
        // - Remaining melodic tracks fill T3..T7 (and T8 if no DRUM track exists), then fold overflow
        val out = LinkedHashMap<String, MidiTrackTarget>(sources.size)
        val drums = sources.filter { it.role == MidiRole.DRUM }
        val melodic = sources.filter { it.role != MidiRole.DRUM }

        val hasDrums = drums.isNotEmpty()
        for (d in drums) {
            out[d.sourceId] = MidiTrackTarget.T8
        }

        val bass = melodic.filter { it.role == MidiRole.BASS }
            .maxByOrNull { it.noteCount }
        val lead = melodic.filter { it.role == MidiRole.LEAD && it.sourceId != bass?.sourceId }
            .maxByOrNull { it.noteCount }

        if (bass != null) out[bass.sourceId] = MidiTrackTarget.T1
        if (lead != null) out[lead.sourceId] = MidiTrackTarget.T2

        val remaining = melodic.filter { it.sourceId !in out }
        val freeMelodicSlots = ArrayList<MidiTrackTarget>()
        if (bass == null) freeMelodicSlots.add(MidiTrackTarget.T1)
        if (lead == null) freeMelodicSlots.add(MidiTrackTarget.T2)
        for (ti in 2 until 7) freeMelodicSlots.add(MidiTrackTarget.forTrackIndex(ti))
        if (!hasDrums) freeMelodicSlots.add(MidiTrackTarget.T8)

        if (remaining.isNotEmpty()) {
            var idx = 0
            while (idx < remaining.size && idx < freeMelodicSlots.size) {
                out[remaining[idx].sourceId] = freeMelodicSlots[idx]
                idx++
            }
            val foldTargets = if (hasDrums) {
                listOf(MidiTrackTarget.T3, MidiTrackTarget.T4, MidiTrackTarget.T5, MidiTrackTarget.T6, MidiTrackTarget.T7)
            } else {
                listOf(MidiTrackTarget.T3, MidiTrackTarget.T4, MidiTrackTarget.T5, MidiTrackTarget.T6, MidiTrackTarget.T7, MidiTrackTarget.T8)
            }
            var foldCursor = 0
            while (idx < remaining.size) {
                out[remaining[idx].sourceId] = foldTargets[foldCursor % foldTargets.size]
                foldCursor++
                idx++
            }
        }
        return out
    }

    private fun planMergeByRole(sources: List<MidiSourceChannelInfo>): Map<String, MidiTrackTarget> {
        val out = LinkedHashMap<String, MidiTrackTarget>(sources.size)
        val hasDrums = sources.any { it.role == MidiRole.DRUM }
        for (s in sources) {
            out[s.sourceId] = when (s.role) {
                MidiRole.DRUM -> MidiTrackTarget.T8
                MidiRole.BASS -> MidiTrackTarget.T1
                MidiRole.CHORDS_PAD -> MidiTrackTarget.T2
                MidiRole.LEAD -> MidiTrackTarget.T3
                MidiRole.ARP_FX -> if (hasDrums) MidiTrackTarget.T4 else MidiTrackTarget.T8
                MidiRole.EMPTY -> MidiTrackTarget.SKIP
            }
        }
        return out
    }

    private fun planHybrid16Ch(sources: List<MidiSourceChannelInfo>): Map<String, MidiTrackTarget> {
        if (sources.isEmpty()) return emptyMap()
        if (sources.size <= NTRK) {
            return sources.mapIndexed { idx, s -> s.sourceId to MidiTrackTarget.forTrackIndex(idx) }.toMap()
        }

        val out = LinkedHashMap<String, MidiTrackTarget>(sources.size)
        val usedTracks = BooleanArray(NTRK)

        val drumHero = sources.filter { it.role == MidiRole.DRUM }.maxByOrNull { it.noteCount }
        if (drumHero != null) {
            out[drumHero.sourceId] = MidiTrackTarget.T8
            usedTracks[7] = true
        }

        val bassHero = sources.filter { it.role == MidiRole.BASS && it.sourceId !in out }.maxByOrNull { it.noteCount }
        if (bassHero != null) {
            out[bassHero.sourceId] = MidiTrackTarget.T1
            usedTracks[0] = true
        }

        val leadHero = sources.filter { it.role == MidiRole.LEAD && it.sourceId !in out }.maxByOrNull { it.noteCount }
        if (leadHero != null) {
            out[leadHero.sourceId] = MidiTrackTarget.T2
            usedTracks[1] = true
        }

        val chordHero = sources.filter { it.role == MidiRole.CHORDS_PAD && it.sourceId !in out }.maxByOrNull { it.noteCount }
        if (chordHero != null) {
            out[chordHero.sourceId] = MidiTrackTarget.T3
            usedTracks[2] = true
        }

        // Fill any remaining free T1..T8 slots 1:1 with top active tracks
        for (ti in 0 until NTRK) {
            if (usedTracks[ti]) continue
            val nextHero = sources.filter { it.sourceId !in out && it.role != MidiRole.EMPTY }.maxByOrNull { it.noteCount }
            if (nextHero != null) {
                out[nextHero.sourceId] = MidiTrackTarget.forTrackIndex(ti)
                usedTracks[ti] = true
            }
        }

        // Route ALL remaining tracks/channels (9..16) to 16-Channel GM Backing Bus
        for (s in sources) {
            if (s.sourceId !in out) {
                out[s.sourceId] = MidiTrackTarget.GM_BUS
            }
        }
        return out
    }

    private fun resolveStepDiv(mode: MidiQuantizeMode, maxSixteenths: Int, splitSong: Boolean): Int = when (mode) {
        MidiQuantizeMode.SIXTEENTH -> SDIV_SIXTEENTH
        MidiQuantizeMode.EIGHTH -> SDIV_EIGHTH
        MidiQuantizeMode.QUARTER -> SDIV_QUARTER
        MidiQuantizeMode.AUTO -> {
            if (splitSong || maxSixteenths <= MAX_STEPS_PER_SLOT) SDIV_SIXTEENTH
            else if (maxSixteenths <= MAX_STEPS_PER_SLOT * 2) SDIV_EIGHTH
            else SDIV_QUARTER
        }
    }

    private fun ticksPerStepForDiv(ppqn: Int, stepDiv: Int): Double = when (stepDiv) {
        SDIV_QUARTER -> ppqn.toDouble()
        SDIV_EIGHTH -> ppqn / 2.0
        SDIV_THIRTYSECOND -> ppqn / 8.0
        else -> ppqn / 4.0 // 1/16
    }

    private fun stepsPerBarForDiv(tsNum: Int, tsDen: Int, stepDiv: Int): Int {
        val quartersPerBar = 4.0 * tsNum.coerceIn(1, 32) / tsDen.coerceAtLeast(1)
        val stepsPerQuarter = when (stepDiv) {
            SDIV_QUARTER -> 1.0
            SDIV_EIGHTH -> 2.0
            SDIV_THIRTYSECOND -> 8.0
            else -> 4.0
        }
        return (quartersPerBar * stepsPerQuarter).roundToInt().coerceAtLeast(1)
    }

    private fun alignStepCount(rawSteps: Int, stepsPerBar: Int): Int {
        val minSteps = 16.coerceAtLeast(stepsPerBar)
        val clamped = rawSteps.coerceAtLeast(minSteps)
        val rem = clamped % stepsPerBar
        return if (rem == 0) clamped else clamped + (stepsPerBar - rem)
    }

    private data class TrackStepConversion(
        val steps: List<FeluccaStep>,
        val keptNotes: Int,
        val droppedNotes: Int,
    )

    private data class QuantizedNote(
        val note: Int,
        val velocity: Int,
        val startStep: Int,
        val endStepExclusive: Int,
        val nudge: Int,
    )

    private fun convertSlicesToSteps(
        slices: List<SourceSlice>,
        isDrumTrack: Boolean,
        ticksPerStep: Double,
        totalSteps: Int,
    ): TrackStepConversion {
        if (slices.isEmpty() || totalSteps <= 0) {
            return TrackStepConversion(List(16) { FeluccaStep() }, keptNotes = 0, droppedNotes = 0)
        }

        val allNotes = slices.flatMap { it.notes }
        if (isDrumTrack) {
            val hitMasks = IntArray(totalSteps)
            val accMasks = IntArray(totalSteps)
            val maxVels = IntArray(totalSteps) { 96 }
            val nudges = IntArray(totalSteps)
            val laneHitsPerStep = Array(totalSteps) { IntArray(8) }
            val hasHit = BooleanArray(totalSteps)

            var kept = 0
            for (n in allNotes) {
                val stepIdx = quantizeStartStep(n.startTick, ticksPerStep)
                if (stepIdx !in 0 until totalSteps) continue
                val lane = gmNoteToDrumLane(n.note)
                hitMasks[stepIdx] = hitMasks[stepIdx] or (1 shl lane)
                if (n.velocity >= ACCENT_VEL_THRESHOLD) {
                    accMasks[stepIdx] = accMasks[stepIdx] or (1 shl lane)
                }
                laneHitsPerStep[stepIdx][lane]++
                if (!hasHit[stepIdx]) {
                    hasHit[stepIdx] = true
                    maxVels[stepIdx] = n.velocity
                    val deltaTicks = n.startTick - stepIdx * ticksPerStep
                    nudges[stepIdx] = ((deltaTicks / ticksPerStep) * 24.0).roundToInt().coerceIn(-12, 12)
                } else {
                    maxVels[stepIdx] = max(maxVels[stepIdx], n.velocity)
                }
                kept++
            }

            val steps = List(totalSteps) { s ->
                if (hitMasks[s] == 0) {
                    FeluccaStep()
                } else {
                    val ratch = (laneHitsPerStep[s].maxOrNull() ?: 1).coerceIn(1, 8)
                    val noteList = ArrayList<Int>(4)
                    for (lane in 0 until 8) {
                        if ((hitMasks[s] and (1 shl lane)) != 0 && noteList.size < MAX_POLY_PER_STEP) {
                            noteList.add(DRUM_LANE_NOTE[lane])
                        }
                    }
                    FeluccaStep(
                        notes = noteList,
                        time = FeluccaStep.StepTime.NOTE,
                        vel = maxVels[s].coerceIn(1, 127),
                        accent = accMasks[s] != 0,
                        ratchet = ratch,
                        nudge = nudges[s],
                        drumHitMask = hitMasks[s],
                        drumAccMask = accMasks[s],
                    )
                }
            }
            return TrackStepConversion(steps, keptNotes = kept, droppedNotes = 0)
        }

        // Melodic / Harmonic Track Conversion (<= 4 voices/step, ties, accents, ratchets, intelligent thinning)
        val qNotes = ArrayList<QuantizedNote>(allNotes.size)
        val attacksAtStep = Array(totalSteps) { ArrayList<QuantizedNote>() }
        val pitchBurstAtStep = Array(totalSteps) { HashMap<Int, Int>() }

        for (n in allNotes) {
            val startStep = quantizeStartStep(n.startTick, ticksPerStep)
            if (startStep !in 0 until totalSteps) continue
            val endTick = n.startTick + max(1L, n.durationTicks)
            val rawEndStep = (endTick / ticksPerStep).roundToInt()
            val endStep = max(startStep + 1, rawEndStep).coerceAtMost(totalSteps)
            val deltaTicks = n.startTick - startStep * ticksPerStep
            val nudge = ((deltaTicks / ticksPerStep) * 24.0).roundToInt().coerceIn(-12, 12)

            val prevCount = pitchBurstAtStep[startStep][n.note] ?: 0
            pitchBurstAtStep[startStep][n.note] = prevCount + 1
            if (prevCount == 0) {
                val qn = QuantizedNote(
                    note = n.note,
                    velocity = n.velocity,
                    startStep = startStep,
                    endStepExclusive = endStep,
                    nudge = nudge,
                )
                qNotes.add(qn)
                attacksAtStep[startStep].add(qn)
            } else {
                // Repeated hit of the same pitch inside the same step becomes a sub-step ratchet burst!
                val existingIdx = attacksAtStep[startStep].indexOfFirst { it.note == n.note }
                if (existingIdx >= 0 && n.velocity > attacksAtStep[startStep][existingIdx].velocity) {
                    val old = attacksAtStep[startStep][existingIdx]
                    attacksAtStep[startStep][existingIdx] = old.copy(velocity = n.velocity)
                }
            }
        }

        // Active sustained notes carried across step boundaries; keyed by pitch.
        val activeSustained = LinkedHashMap<Int, QuantizedNote>()
        val steps = ArrayList<FeluccaStep>(totalSteps)
        var keptNotes = 0
        var droppedNotes = 0

        for (s in 0 until totalSteps) {
            // Expire notes whose duration ended at or before step s.
            val expIt = activeSustained.entries.iterator()
            while (expIt.hasNext()) {
                if (expIt.next().value.endStepExclusive <= s) {
                    expIt.remove()
                }
            }

            val attacks = attacksAtStep[s]
            if (attacks.isEmpty() && activeSustained.isEmpty()) {
                steps.add(FeluccaStep())
                continue
            }

            // Combine sustained tails + new attacks (new attacks supersede same-pitch tails).
            val combined = LinkedHashMap<Int, Pair<QuantizedNote, Boolean>>() // pitch -> (qn, isAttack)
            for ((pitch, qn) in activeSustained) {
                combined[pitch] = qn to false
            }
            for (att in attacks) {
                combined[att.note] = att to true
            }

            val chosen: List<Pair<QuantizedNote, Boolean>>
            if (combined.size <= MAX_POLY_PER_STEP) {
                chosen = combined.values.sortedBy { it.first.note }
            } else {
                chosen = selectTop4Voices(combined.values.toList())
                val chosenPitches = chosen.map { it.first.note }.toHashSet()
                for (att in attacks) {
                    if (att.note !in chosenPitches) {
                        droppedNotes++
                    }
                }
            }

            // Update activeSustained for next steps with the chosen voices that sustain past s+1.
            activeSustained.clear()
            for ((qn, _) in chosen) {
                if (qn.endStepExclusive > s + 1) {
                    activeSustained[qn.note] = qn
                }
            }

            val anyAttackChosen = chosen.any { it.second }
            if (anyAttackChosen) {
                val chosenAttacks = chosen.filter { it.second }.map { it.first }
                keptNotes += chosenAttacks.size
                val maxVel = chosenAttacks.maxOf { it.velocity }
                val ratch = chosenAttacks.maxOf { pitchBurstAtStep[s][it.note] ?: 1 }.coerceIn(1, 8)
                val nudge = chosenAttacks.first().nudge
                steps.add(
                    FeluccaStep(
                        notes = chosen.map { it.first.note },
                        time = FeluccaStep.StepTime.NOTE,
                        vel = maxVel.coerceIn(1, 127),
                        accent = maxVel >= ACCENT_VEL_THRESHOLD,
                        ratchet = ratch,
                        nudge = nudge,
                    )
                )
            } else {
                // Only sustained voices from previous step(s) -> ST_TIE
                val maxVel = chosen.maxOf { it.first.velocity }
                steps.add(
                    FeluccaStep(
                        notes = chosen.map { it.first.note },
                        time = FeluccaStep.StepTime.TIE,
                        vel = maxVel.coerceIn(1, 127),
                        accent = false,
                        ratchet = 1,
                        nudge = 0,
                    )
                )
            }
        }

        return TrackStepConversion(steps, keptNotes = keptNotes, droppedNotes = droppedNotes)
    }

    /**
     * Selects up to 4 voices when >4 simultaneous notes collide on a step:
     * 1. Lowest bass/root pitch,
     * 2. Highest melody pitch,
     * 3. Harmonic 3rds/5ths/7ths & newly attacking notes ranked by velocity.
     */
    private fun selectTop4Voices(candidates: List<Pair<QuantizedNote, Boolean>>): List<Pair<QuantizedNote, Boolean>> {
        if (candidates.size <= MAX_POLY_PER_STEP) return candidates.sortedBy { it.first.note }

        val minPitch = candidates.minOf { it.first.note }
        val maxPitch = candidates.maxOf { it.first.note }
        val lowest = candidates.first { it.first.note == minPitch }
        val highest = candidates.last { it.first.note == maxPitch }

        val picked = LinkedHashMap<Int, Pair<QuantizedNote, Boolean>>(MAX_POLY_PER_STEP)
        picked[lowest.first.note] = lowest
        picked[highest.first.note] = highest

        val remaining = candidates
            .filter { it.first.note !in picked }
            .sortedWith(
                compareByDescending<Pair<QuantizedNote, Boolean>> { it.second } // new attacks first
                    .thenByDescending { harmonicIntervalScore(it.first.note - minPitch) }
                    .thenByDescending { it.first.velocity }
                    .thenByDescending { it.first.note }
            )

        for (cand in remaining) {
            if (picked.size >= MAX_POLY_PER_STEP) break
            picked[cand.first.note] = cand
        }
        return picked.values.sortedBy { it.first.note }
    }

    /**
     * Maps [startTick] to a quantized step index while keeping sub-step ratchet bursts
     * (e.g. 16th-triplet or 32nd-note subdivisions `[0, 40, 80]` or `[0, 30, 60, 90]`) inside
     * their originating step, while snapping slightly-early humanized attacks (`< 22%` before next step) forward.
     */
    private fun quantizeStartStep(startTick: Long, ticksPerStep: Double): Int {
        val pos = startTick / ticksPerStep
        val floorStep = kotlin.math.floor(pos).toInt()
        val frac = pos - floorStep
        return if (frac > 0.78) floorStep + 1 else floorStep
    }

    private fun harmonicIntervalScore(semitonesAboveRoot: Int): Int {
        return when (abs(semitonesAboveRoot) % 12) {
            3, 4 -> 4  // minor / major 3rd
            10, 11 -> 3 // minor / major 7th
            7 -> 2     // perfect 5th
            0 -> 1     // octave
            else -> 0
        }
    }

    private fun computePeakPolyphony(notes: List<SmfNote>): Int {
        if (notes.isEmpty()) return 0
        val points = ArrayList<Pair<Long, Int>>(notes.size * 2)
        for (n in notes) {
            points.add(n.startTick to 1)
            points.add((n.startTick + max(1L, n.durationTicks)) to -1)
        }
        points.sortWith(compareBy<Pair<Long, Int>> { it.first }.thenBy { it.second })
        var cur = 0
        var peak = 0
        for ((_, d) in points) {
            cur += d
            if (cur > peak) peak = cur
        }
        return peak
    }

    private fun computeAveragePolyphony(notes: List<SmfNote>): Double {
        if (notes.isEmpty()) return 0.0
        val startCounts = HashMap<Long, Int>(notes.size)
        for (n in notes) {
            startCounts[n.startTick] = (startCounts[n.startTick] ?: 0) + 1
        }
        return notes.size.toDouble() / startCounts.size.coerceAtLeast(1)
    }
}
