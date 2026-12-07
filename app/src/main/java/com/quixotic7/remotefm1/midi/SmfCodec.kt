// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.midi

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A single Standard MIDI File note event with resolved start tick and duration. */
data class SmfNote(
    val channel: Int,
    val note: Int,
    val velocity: Int,
    val startTick: Long,
    val durationTicks: Long,
) {
    init {
        require(channel in 0..15) { "MIDI channel must be 0..15, got $channel" }
        require(note in 0..127) { "MIDI note must be 0..127, got $note" }
        require(velocity in 1..127) { "MIDI velocity must be 1..127, got $velocity" }
    }
}

/** Tempo change event (`FF 51 03 tt tt tt`). */
data class SmfTempoEvent(
    val tick: Long,
    val microsPerQuarter: Int,
    val bpm: Double = 60_000_000.0 / microsPerQuarter.coerceAtLeast(1),
)

/** Time signature event (`FF 58 04 nn dd cc bb`). */
data class SmfTimeSig(
    val tick: Long,
    val numerator: Int,
    val denominator: Int,
    val clocksPerClick: Int = 24,
    val thirtySecondsPerQuarter: Int = 8,
)

/** Program change event (`0xCn pp`). */
data class SmfProgramChange(
    val tick: Long,
    val channel: Int,
    val program: Int,
)

/** Control change event (`0xBn cc val`), e.g. CC64 sustain pedal. */
data class SmfControlEvent(
    val tick: Long,
    val channel: Int,
    val cc: Int,
    val value: Int,
)

/** 14-bit Pitch Bend event (`0xEn lsb msb`), centered at 8192 (`0..16383`). */
data class SmfPitchBendEvent(
    val tick: Long,
    val channel: Int,
    val value14: Int,
)

/** One track (`MTrk` chunk) parsed from or prepared for a Standard MIDI File. */
data class SmfTrack(
    val index: Int,
    val name: String = "",
    val channelsUsed: Set<Int> = emptySet(),
    val programChanges: List<SmfProgramChange> = emptyList(),
    val notes: List<SmfNote> = emptyList(),
    val sustainEvents: List<SmfControlEvent> = emptyList(),
    val pitchBends: List<SmfPitchBendEvent> = emptyList(),
    val tempoMap: List<SmfTempoEvent> = emptyList(),
    val timeSignatures: List<SmfTimeSig> = emptyList(),
) {
    val noteCount: Int get() = notes.size
    val minNote: Int? get() = notes.minOfOrNull { it.note }
    val maxNote: Int? get() = notes.maxOfOrNull { it.note }
    val hasDrums: Boolean get() = 9 in channelsUsed || notes.any { it.channel == 9 }

    val primaryChannel: Int
        get() = notes.groupingBy { it.channel }.eachCount().maxByOrNull { it.value }?.key
            ?: channelsUsed.firstOrNull()
            ?: 0

    val primaryProgram: Int?
        get() = programChanges.firstOrNull { it.channel == primaryChannel }?.program
            ?: programChanges.firstOrNull()?.program

    val peakPolyphony: Int
        get() {
            if (notes.isEmpty()) return 0
            val points = ArrayList<Pair<Long, Int>>(notes.size * 2)
            for (n in notes) {
                val start = n.startTick
                val end = n.startTick + max(1L, n.durationTicks)
                points.add(start to 1)
                points.add(end to -1)
            }
            // Note-off (-1) at tick T comes before note-on (+1) at tick T.
            points.sortWith(compareBy<Pair<Long, Int>> { it.first }.thenBy { it.second })
            var active = 0
            var peak = 0
            for ((_, delta) in points) {
                active += delta
                if (active > peak) peak = active
            }
            return peak
        }
}

/**
 * Pure Kotlin Standard MIDI File (SMF Type 0, Type 1, and Type 2 flattened) codec.
 * Zero Android dependencies so all parsing, encoding, and mapping tests run directly on the JVM.
 */
data class SmfFile(
    val format: Int,
    val ppqn: Int,
    val tracks: List<SmfTrack>,
    val tempoMap: List<SmfTempoEvent> = listOf(SmfTempoEvent(0L, DEFAULT_MICROS_PER_QUARTER, 120.0)),
    val timeSignatures: List<SmfTimeSig> = listOf(SmfTimeSig(0L, 4, 4)),
) {
    val initialBpm: Double
        get() = tempoMap.firstOrNull()?.bpm ?: 120.0

    val initialTimeSig: SmfTimeSig
        get() = timeSignatures.firstOrNull() ?: SmfTimeSig(0L, 4, 4)

    val durationTicks: Long
        get() = tracks.maxOfOrNull { trk ->
            trk.notes.maxOfOrNull { it.startTick + max(1L, it.durationTicks) } ?: 0L
        } ?: 0L

    val totalNotes: Int
        get() = tracks.sumOf { it.notes.size }

    fun encode(targetFormat: Int = format.coerceIn(0, 1), targetPpqn: Int = ppqn): ByteArray =
        encode(
            tracks = tracks,
            ppqn = targetPpqn,
            format = targetFormat,
            bpm = initialBpm,
            tsNum = initialTimeSig.numerator,
            tsDen = initialTimeSig.denominator,
            tempoMap = tempoMap,
            timeSignatures = timeSignatures,
        )

    companion object {
        const val DEFAULT_PPQN = 480
        const val DEFAULT_MICROS_PER_QUARTER = 500_000 // 120.0 BPM
        private const val MAX_TRACKS = 256
        private const val MAX_NOTES_PER_TRACK = 262_144

        /** Parses raw `.mid` bytes into an [SmfFile]. Clamps malformed/truncated tracks safely. */
        fun parse(bytes: ByteArray): SmfFile {
            if (bytes.size < 14) {
                throw IllegalArgumentException("SMF file too short (${bytes.size} bytes)")
            }
            if (bytes[0] != 'M'.code.toByte() ||
                bytes[1] != 'T'.code.toByte() ||
                bytes[2] != 'h'.code.toByte() ||
                bytes[3] != 'd'.code.toByte()
            ) {
                throw IllegalArgumentException("Missing MThd header")
            }
            val hdrLen = readU32(bytes, 4).coerceAtLeast(6L)
            val dataStart = (8L + hdrLen).coerceAtMost(bytes.size.toLong()).toInt()
            val rawFormat = readU16(bytes, 8)
            val declaredTracks = readU16(bytes, 10).coerceIn(0, MAX_TRACKS)
            val rawDivision = readU16(bytes, 12)
            val ppqn = decodeDivisionToPpqn(rawDivision)

            val parsedTracks = ArrayList<SmfTrack>(declaredTracks.coerceAtLeast(1))
            val globalTempoMap = ArrayList<SmfTempoEvent>()
            val globalTimeSigs = ArrayList<SmfTimeSig>()

            var pos = dataStart
            var trackOrdinal = 0
            while (pos + 8 <= bytes.size && parsedTracks.size < MAX_TRACKS) {
                val isMTrk = bytes[pos] == 'M'.code.toByte() &&
                    bytes[pos + 1] == 'T'.code.toByte() &&
                    bytes[pos + 2] == 'r'.code.toByte() &&
                    bytes[pos + 3] == 'k'.code.toByte()
                val rawChunkLen = readU32(bytes, pos + 4)
                val chunkStart = pos + 8
                val available = (bytes.size - chunkStart).coerceAtLeast(0).toLong()
                val chunkEnd = chunkStart + min(rawChunkLen, available).toInt()

                if (isMTrk) {
                    val track = parseTrack(trackOrdinal, bytes, chunkStart, chunkEnd)
                    parsedTracks.add(track)
                    globalTempoMap.addAll(track.tempoMap)
                    globalTimeSigs.addAll(track.timeSignatures)
                    trackOrdinal++
                }
                pos = chunkEnd
            }

            if (parsedTracks.isEmpty()) {
                throw IllegalArgumentException("SMF file contains no readable MTrk chunks")
            }

            val sortedTempo = if (globalTempoMap.isEmpty()) {
                listOf(SmfTempoEvent(0L, DEFAULT_MICROS_PER_QUARTER, 120.0))
            } else {
                globalTempoMap.sortedBy { it.tick }.distinctBy { it.tick to it.microsPerQuarter }
            }
            val sortedTimeSigs = if (globalTimeSigs.isEmpty()) {
                listOf(SmfTimeSig(0L, 4, 4))
            } else {
                globalTimeSigs.sortedBy { it.tick }.distinctBy { it.tick to (it.numerator to it.denominator) }
            }

            // Type 2 (sequential patterns) is normalized to Type 1 track list cleanly.
            val normalizedFormat = when (rawFormat) {
                0 -> 0
                1 -> 1
                else -> 1
            }

            return SmfFile(
                format = normalizedFormat,
                ppqn = ppqn,
                tracks = parsedTracks,
                tempoMap = sortedTempo,
                timeSignatures = sortedTimeSigs,
            )
        }

        /** Encodes [tracks] into a Standard MIDI File byte array (Type 0 or Type 1). */
        fun encode(
            tracks: List<SmfTrack>,
            ppqn: Int = DEFAULT_PPQN,
            format: Int = 1,
            bpm: Double = 120.0,
            tsNum: Int = 4,
            tsDen: Int = 4,
            tempoMap: List<SmfTempoEvent> = emptyList(),
            timeSignatures: List<SmfTimeSig> = emptyList(),
        ): ByteArray {
            val safePpqn = ppqn.coerceIn(24, 9600)
            val safeFormat = if (format == 0) 0 else 1
            val effectiveTempoMap = buildEffectiveTempoMap(tempoMap, bpm)
            val effectiveTimeSigs = buildEffectiveTimeSigs(timeSignatures, tsNum, tsDen)

            val trackChunks: List<ByteArray> = if (safeFormat == 0) {
                val mergedNotes = tracks.flatMap { it.notes }
                val mergedProgs = tracks.flatMap { it.programChanges }
                val mergedSustain = tracks.flatMap { it.sustainEvents }
                val mergedBends = tracks.flatMap { it.pitchBends }
                val mergedName = tracks.firstOrNull { it.name.isNotBlank() }?.name ?: "Felucca Mix"
                val mergedTrack = SmfTrack(
                    index = 0,
                    name = mergedName,
                    channelsUsed = mergedNotes.map { it.channel }.toSet(),
                    programChanges = mergedProgs,
                    notes = mergedNotes,
                    sustainEvents = mergedSustain,
                    pitchBends = mergedBends,
                    tempoMap = effectiveTempoMap,
                    timeSignatures = effectiveTimeSigs,
                )
                listOf(encodeTrackChunk(mergedTrack, includeMeta = true, tempoMap = effectiveTempoMap, timeSigs = effectiveTimeSigs))
            } else {
                val hasDedicatedMetaTrack = tracks.isNotEmpty() &&
                    tracks[0].notes.isEmpty() &&
                    (tracks[0].tempoMap.isNotEmpty() || tracks[0].timeSignatures.isNotEmpty() || tracks[0].programChanges.isEmpty())

                if (hasDedicatedMetaTrack) {
                    val out = ArrayList<ByteArray>(tracks.size)
                    val t0Tempo = if (tracks[0].tempoMap.isNotEmpty()) tracks[0].tempoMap else effectiveTempoMap
                    val t0Ts = if (tracks[0].timeSignatures.isNotEmpty()) tracks[0].timeSignatures else effectiveTimeSigs
                    out.add(encodeTrackChunk(tracks[0], includeMeta = true, tempoMap = t0Tempo, timeSigs = t0Ts))
                    for (i in 1 until tracks.size) {
                        out.add(encodeTrackChunk(tracks[i], includeMeta = false, tempoMap = tracks[i].tempoMap, timeSigs = tracks[i].timeSignatures))
                    }
                    out
                } else {
                    val out = ArrayList<ByteArray>(tracks.size + 1)
                    val metaTrack = SmfTrack(
                        index = 0,
                        name = "Felucca Unleashed",
                        tempoMap = effectiveTempoMap,
                        timeSignatures = effectiveTimeSigs,
                    )
                    out.add(encodeTrackChunk(metaTrack, includeMeta = true, tempoMap = effectiveTempoMap, timeSigs = effectiveTimeSigs))
                    for (trk in tracks) {
                        out.add(encodeTrackChunk(trk, includeMeta = false, tempoMap = trk.tempoMap, timeSigs = trk.timeSignatures))
                    }
                    out
                }
            }

            val out = ByteArrayOutputStream(256 + trackChunks.sumOf { it.size })
            // MThd header
            out.write('M'.code)
            out.write('T'.code)
            out.write('h'.code)
            out.write('d'.code)
            writeU32(out, 6)
            writeU16(out, safeFormat)
            writeU16(out, trackChunks.size)
            writeU16(out, safePpqn)
            for (chunk in trackChunks) {
                out.write(chunk)
            }
            return out.toByteArray()
        }

        private fun buildEffectiveTempoMap(tempoMap: List<SmfTempoEvent>, bpm: Double): List<SmfTempoEvent> {
            if (tempoMap.isNotEmpty()) return tempoMap.sortedBy { it.tick }
            val safeBpm = bpm.coerceIn(20.0, 400.0)
            val mpq = (60_000_000.0 / safeBpm).roundToInt().coerceIn(150_000, 3_000_000)
            return listOf(SmfTempoEvent(0L, mpq, safeBpm))
        }

        private fun buildEffectiveTimeSigs(timeSigs: List<SmfTimeSig>, tsNum: Int, tsDen: Int): List<SmfTimeSig> {
            if (timeSigs.isNotEmpty()) return timeSigs.sortedBy { it.tick }
            return listOf(SmfTimeSig(0L, tsNum.coerceIn(1, 32), normalizeDenominator(tsDen)))
        }

        private fun normalizeDenominator(den: Int): Int = when {
            den <= 1 -> 1
            den <= 2 -> 2
            den <= 4 -> 4
            den <= 8 -> 8
            den <= 16 -> 16
            else -> 32
        }

        private data class PendingNote(
            val channel: Int,
            val note: Int,
            val velocity: Int,
            val startTick: Long,
        )

        private fun parseTrack(index: Int, bytes: ByteArray, start: Int, end: Int): SmfTrack {
            var pos = start
            var tick = 0L
            var runningStatus = 0
            var trackName = ""
            var instrName = ""

            val channelsUsed = LinkedHashSet<Int>()
            val programs = ArrayList<SmfProgramChange>()
            val notes = ArrayList<SmfNote>()
            val sustains = ArrayList<SmfControlEvent>()
            val pitchBends = ArrayList<SmfPitchBendEvent>()
            val tempos = ArrayList<SmfTempoEvent>()
            val timeSigs = ArrayList<SmfTimeSig>()
            val activeNotes = ArrayList<PendingNote>()

            fun closeNote(ch: Int, pitch: Int, closeTick: Long) {
                val idx = activeNotes.indexOfFirst { it.channel == ch && it.note == pitch }
                if (idx >= 0 && notes.size < MAX_NOTES_PER_TRACK) {
                    val p = activeNotes.removeAt(idx)
                    notes.add(
                        SmfNote(
                            channel = p.channel,
                            note = p.note,
                            velocity = p.velocity,
                            startTick = p.startTick,
                            durationTicks = max(1L, closeTick - p.startTick),
                        )
                    )
                }
            }

            fun closeAllOnChannel(ch: Int, closeTick: Long) {
                val it = activeNotes.iterator()
                while (it.hasNext()) {
                    val p = it.next()
                    if (p.channel == ch) {
                        it.remove()
                        if (notes.size < MAX_NOTES_PER_TRACK) {
                            notes.add(
                                SmfNote(
                                    channel = p.channel,
                                    note = p.note,
                                    velocity = p.velocity,
                                    startTick = p.startTick,
                                    durationTicks = max(1L, closeTick - p.startTick),
                                )
                            )
                        }
                    }
                }
            }

            loop@ while (pos < end) {
                val (delta, nextPos) = readVlq(bytes, pos, end)
                pos = nextPos
                if (pos >= end) break
                tick += delta

                val rawStatus = bytes[pos].toInt() and 0xFF
                val status: Int
                if (rawStatus >= 0x80) {
                    pos++
                    if (rawStatus in 0x80..0xEF) {
                        runningStatus = rawStatus
                    } else if (rawStatus in 0xF0..0xF7) {
                        runningStatus = 0
                    }
                    status = rawStatus
                } else {
                    if (runningStatus == 0) {
                        // Malformed stream without running status: skip byte safely.
                        pos++
                        continue@loop
                    }
                    status = runningStatus
                }

                when {
                    status == 0xFF -> {
                        if (pos >= end) break@loop
                        val metaType = bytes[pos++].toInt() and 0xFF
                        val (metaLen, afterLen) = readVlq(bytes, pos, end)
                        pos = afterLen
                        val safeLen = min(metaLen, (end - pos).coerceAtLeast(0))
                        when (metaType) {
                            0x03 -> {
                                if (trackName.isEmpty() && safeLen > 0) {
                                    trackName = decodeText(bytes, pos, safeLen)
                                }
                            }
                            0x04 -> {
                                if (instrName.isEmpty() && safeLen > 0) {
                                    instrName = decodeText(bytes, pos, safeLen)
                                }
                            }
                            0x51 -> {
                                if (safeLen >= 3) {
                                    val mpq = ((bytes[pos].toInt() and 0xFF) shl 16) or
                                        ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
                                        (bytes[pos + 2].toInt() and 0xFF)
                                    val safeMpq = mpq.coerceIn(100_000, 10_000_000)
                                    val bpm = (60_000_000.0 / safeMpq).coerceIn(6.0, 600.0)
                                    tempos.add(SmfTempoEvent(tick = tick, microsPerQuarter = safeMpq, bpm = bpm))
                                }
                            }
                            0x58 -> {
                                if (safeLen >= 2) {
                                    val nn = (bytes[pos].toInt() and 0xFF).coerceIn(1, 32)
                                    val ddPow = (bytes[pos + 1].toInt() and 0xFF).coerceIn(0, 5)
                                    val den = 1 shl ddPow
                                    val cc = if (safeLen >= 3) (bytes[pos + 2].toInt() and 0xFF) else 24
                                    val bb = if (safeLen >= 4) (bytes[pos + 3].toInt() and 0xFF) else 8
                                    timeSigs.add(SmfTimeSig(tick = tick, numerator = nn, denominator = den, clocksPerClick = cc, thirtySecondsPerQuarter = bb))
                                }
                            }
                            0x2F -> {
                                pos += safeLen
                                break@loop
                            }
                        }
                        pos += safeLen
                    }
                    status == 0xF0 || status == 0xF7 -> {
                        val (syxLen, afterLen) = readVlq(bytes, pos, end)
                        val safeLen = min(syxLen, (end - afterLen).coerceAtLeast(0))
                        pos = afterLen + safeLen
                    }
                    status in 0xF1..0xF6 || status >= 0xF8 -> {
                        // System common / real-time bytes inside MTrk (rare): advance safely.
                        if (status == 0xF2) pos = min(end, pos + 2)
                        else if (status == 0xF1 || status == 0xF3) pos = min(end, pos + 1)
                    }
                    else -> {
                        val cmd = status and 0xF0
                        val ch = status and 0x0F
                        val dataCount = if (cmd == 0xC0 || cmd == 0xD0) 1 else 2
                        if (pos + dataCount > end) break@loop
                        val d1 = bytes[pos++].toInt() and 0x7F
                        val d2 = if (dataCount == 2) (bytes[pos++].toInt() and 0x7F) else 0

                        when (cmd) {
                            0x80 -> {
                                channelsUsed.add(ch)
                                closeNote(ch, d1, tick)
                            }
                            0x90 -> {
                                channelsUsed.add(ch)
                                if (d2 == 0) {
                                    closeNote(ch, d1, tick)
                                } else {
                                    // Close previous identical active note to avoid orphan overlaps.
                                    closeNote(ch, d1, tick)
                                    activeNotes.add(PendingNote(channel = ch, note = d1, velocity = d2, startTick = tick))
                                }
                            }
                            0xB0 -> {
                                channelsUsed.add(ch)
                                if (d1 == 64) {
                                    sustains.add(SmfControlEvent(tick = tick, channel = ch, cc = d1, value = d2))
                                } else if (d1 == 120 || d1 == 123) {
                                    closeAllOnChannel(ch, tick)
                                }
                            }
                            0xC0 -> {
                                channelsUsed.add(ch)
                                programs.add(SmfProgramChange(tick = tick, channel = ch, program = d1))
                            }
                            0xE0 -> {
                                channelsUsed.add(ch)
                                val val14 = (d1 and 0x7F) or ((d2 and 0x7F) shl 7)
                                pitchBends.add(SmfPitchBendEvent(tick = tick, channel = ch, value14 = val14))
                            }
                            0xA0, 0xD0 -> {
                                channelsUsed.add(ch)
                            }
                        }
                    }
                }
            }

            // Close any dangling open notes at end of track safely.
            for (p in activeNotes) {
                if (notes.size < MAX_NOTES_PER_TRACK) {
                    notes.add(
                        SmfNote(
                            channel = p.channel,
                            note = p.note,
                            velocity = p.velocity,
                            startTick = p.startTick,
                            durationTicks = max(1L, tick - p.startTick),
                        )
                    )
                }
            }

            notes.sortWith(compareBy<SmfNote> { it.startTick }.thenBy { it.channel }.thenBy { it.note })
            val finalName = trackName.ifBlank { instrName }

            return SmfTrack(
                index = index,
                name = finalName,
                channelsUsed = channelsUsed,
                programChanges = programs,
                notes = notes,
                sustainEvents = sustains,
                pitchBends = pitchBends,
                tempoMap = tempos,
                timeSignatures = timeSigs,
            )
        }

        private data class EncodedMidiEvent(
            val tick: Long,
            val priority: Int,
            val payload: ByteArray,
        )

        private fun encodeTrackChunk(
            track: SmfTrack,
            includeMeta: Boolean,
            tempoMap: List<SmfTempoEvent>,
            timeSigs: List<SmfTimeSig>,
        ): ByteArray {
            val events = ArrayList<EncodedMidiEvent>(
                4 + track.notes.size * 2 + track.programChanges.size + track.sustainEvents.size + track.pitchBends.size
            )

            if (track.name.isNotBlank()) {
                val nameBytes = track.name.toByteArray(StandardCharsets.UTF_8).let {
                    if (it.size > 120) it.copyOf(120) else it
                }
                val meta = ByteArrayOutputStream(3 + nameBytes.size)
                meta.write(0xFF)
                meta.write(0x03)
                writeVlq(meta, nameBytes.size)
                meta.write(nameBytes)
                events.add(EncodedMidiEvent(0L, 0, meta.toByteArray()))
            }

            if (includeMeta) {
                for (ts in timeSigs) {
                    val ddPow = when (ts.denominator) {
                        1 -> 0
                        2 -> 1
                        4 -> 2
                        8 -> 3
                        16 -> 4
                        32 -> 5
                        else -> 2
                    }
                    events.add(
                        EncodedMidiEvent(
                            ts.tick.coerceAtLeast(0L),
                            1,
                            byteArrayOf(
                                0xFF.toByte(), 0x58, 0x04,
                                ts.numerator.coerceIn(1, 32).toByte(),
                                ddPow.toByte(),
                                ts.clocksPerClick.coerceIn(1, 127).toByte(),
                                ts.thirtySecondsPerQuarter.coerceIn(1, 127).toByte(),
                            ),
                        )
                    )
                }
                for (t in tempoMap) {
                    val mpq = t.microsPerQuarter.coerceIn(100_000, 10_000_000)
                    events.add(
                        EncodedMidiEvent(
                            t.tick.coerceAtLeast(0L),
                            2,
                            byteArrayOf(
                                0xFF.toByte(), 0x51, 0x03,
                                ((mpq ushr 16) and 0xFF).toByte(),
                                ((mpq ushr 8) and 0xFF).toByte(),
                                (mpq and 0xFF).toByte(),
                            ),
                        )
                    )
                }
            }

            for (pc in track.programChanges) {
                val ch = pc.channel.coerceIn(0, 15)
                events.add(
                    EncodedMidiEvent(
                        pc.tick.coerceAtLeast(0L),
                        3,
                        byteArrayOf((0xC0 or ch).toByte(), pc.program.coerceIn(0, 127).toByte()),
                    )
                )
            }

            for (cc in track.sustainEvents) {
                val ch = cc.channel.coerceIn(0, 15)
                events.add(
                    EncodedMidiEvent(
                        cc.tick.coerceAtLeast(0L),
                        5,
                        byteArrayOf((0xB0 or ch).toByte(), cc.cc.coerceIn(0, 127).toByte(), cc.value.coerceIn(0, 127).toByte()),
                    )
                )
            }

            for (pb in track.pitchBends) {
                val ch = pb.channel.coerceIn(0, 15)
                val v = pb.value14.coerceIn(0, 16383)
                events.add(
                    EncodedMidiEvent(
                        pb.tick.coerceAtLeast(0L),
                        5,
                        byteArrayOf((0xE0 or ch).toByte(), (v and 0x7F).toByte(), ((v ushr 7) and 0x7F).toByte()),
                    )
                )
            }

            for (n in track.notes) {
                val ch = n.channel.coerceIn(0, 15)
                val pitch = n.note.coerceIn(0, 127)
                val vel = n.velocity.coerceIn(1, 127)
                val onTick = n.startTick.coerceAtLeast(0L)
                val offTick = onTick + max(1L, n.durationTicks)
                // Priority 4 = Note Off (before Note On priority 6 at identical tick)
                events.add(EncodedMidiEvent(offTick, 4, byteArrayOf((0x80 or ch).toByte(), pitch.toByte(), 0x00)))
                events.add(EncodedMidiEvent(onTick, 6, byteArrayOf((0x90 or ch).toByte(), pitch.toByte(), vel.toByte())))
            }

            events.sortWith(compareBy<EncodedMidiEvent> { it.tick }.thenBy { it.priority })

            val body = ByteArrayOutputStream(64 + events.size * 6)
            var lastTick = 0L
            for (ev in events) {
                val delta = (ev.tick - lastTick).coerceAtLeast(0L)
                writeVlq(body, delta.toInt())
                body.write(ev.payload)
                lastTick = ev.tick
            }
            // End of Track
            writeVlq(body, 0)
            body.write(0xFF)
            body.write(0x2F)
            body.write(0x00)

            val bodyBytes = body.toByteArray()
            val chunk = ByteArrayOutputStream(8 + bodyBytes.size)
            chunk.write('M'.code)
            chunk.write('T'.code)
            chunk.write('r'.code)
            chunk.write('k'.code)
            writeU32(chunk, bodyBytes.size)
            chunk.write(bodyBytes)
            return chunk.toByteArray()
        }

        private fun decodeDivisionToPpqn(rawDivision: Int): Int {
            return if ((rawDivision and 0x8000) == 0) {
                rawDivision.coerceIn(24, 9600)
            } else {
                // SMPTE timecode: convert ticks/sec at 120 BPM fallback into effective PPQN.
                val negFps = (rawDivision ushr 8) and 0xFF
                val fps = when (negFps) {
                    0xE8 -> 24.0
                    0xE7 -> 25.0
                    0xE3 -> 29.97
                    0xE2 -> 30.0
                    else -> 25.0
                }
                val subFrames = (rawDivision and 0xFF).coerceAtLeast(1)
                val ticksPerSec = fps * subFrames
                (ticksPerSec * 0.5).roundToInt().coerceIn(24, 9600)
            }
        }

        private fun decodeText(bytes: ByteArray, off: Int, len: Int): String =
            String(bytes, off, len, StandardCharsets.UTF_8).trim { it <= ' ' || it == '\u0000' }

        private fun readU16(bytes: ByteArray, off: Int): Int =
            ((bytes[off].toInt() and 0xFF) shl 8) or (bytes[off + 1].toInt() and 0xFF)

        private fun readU32(bytes: ByteArray, off: Int): Long =
            ((bytes[off].toLong() and 0xFF) shl 24) or
                ((bytes[off + 1].toLong() and 0xFF) shl 16) or
                ((bytes[off + 2].toLong() and 0xFF) shl 8) or
                (bytes[off + 3].toLong() and 0xFF)

        private fun writeU16(out: ByteArrayOutputStream, v: Int) {
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        private fun writeU32(out: ByteArrayOutputStream, v: Int) {
            out.write((v ushr 24) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        internal fun readVlq(bytes: ByteArray, start: Int, end: Int): Pair<Int, Int> {
            var value = 0
            var pos = start
            var count = 0
            while (pos < end && count < 4) {
                val b = bytes[pos++].toInt() and 0xFF
                value = (value shl 7) or (b and 0x7F)
                count++
                if ((b and 0x80) == 0) break
            }
            return value.coerceAtLeast(0) to pos
        }

        internal fun writeVlq(out: ByteArrayOutputStream, value: Int) {
            val v = value.coerceAtLeast(0)
            var buffer = v and 0x7F
            var rem = v ushr 7
            while (rem > 0) {
                buffer = (buffer shl 8) or ((rem and 0x7F) or 0x80)
                rem = rem ushr 7
            }
            while (true) {
                out.write(buffer and 0xFF)
                if ((buffer and 0x80) != 0) {
                    buffer = buffer ushr 8
                } else {
                    break
                }
            }
        }
    }
}
