// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Host Lote 4A: Multi-Controller Plug & Play Registry & Action Translator.
// Pure Kotlin (zero Android runtime dependencies) so JVM unit tests execute directly.
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.MidiDesc
import com.quixotic7.remotefm1.ui.faceplate.PanelLabel
import kotlin.math.abs

/** Global send / master parameter targets for multi-fader DAW controllers. */
enum class GlobalSendKind {
    REVERB,
    DELAY,
    SCENE_MIX,
    TEMPO_BPM,
    VOCODER_MIX,
}

/** Hardware control surface element kind for capacitive/touch-sensitive controls. */
enum class TouchControlKind {
    FADER,
    ENCODER,
}

/** Hardware DAW navigation, bank, and workflow buttons emitted by controllers. */
enum class NavCommand {
    TRACK_PREV,
    TRACK_NEXT,
    PAGE_UP,
    PAGE_DOWN,
    PAD_BANK_UP,
    PAD_BANK_DOWN,
    SHIFT,
    FUNCTION,
    SCENE_LAUNCH,
    CAPTURE_MIDI,
    QUANTISE,
    METRONOME,
    UNDO,
    LOOP,
}

/** Supported hardware transport & workstation quick-action commands emitted by controllers. */
enum class TransportCommand {
    PLAY,
    STOP,
    REC,
    TAP,
    ARP,
    PANIC,
}

/** How a hardware rotary encoder encodes turns. */
enum class EncoderMode {
    ABSOLUTE,
    REL64,
    REL2C,
    RELSIGN,
    MK4_DAW_AUTO,
}

/**
 * High-level semantic action translated from an incoming USB/BLE MIDI message by a [MidiControllerProfile].
 */
sealed class Action {
    /** Parameter knob K1..K8 (`knobIndex` 0..7) turned via absolute value or relative detent delta. */
    data class KnobTurn(
        val knobIndex: Int,
        val value: Int?,
        val delta: Int,
        val isRelative: Boolean,
        val channel: Int,
        val pickedUp: Boolean = true,
    ) : Action()

    /** Soft-pickup waiting notification when an absolute knob/fader has not yet caught [targetValue]. */
    data class PickupPending(
        val knobIndex: Int,
        val hardwareValue: Int,
        val targetValue: Int,
        val channel: Int,
    ) : Action()

    /** Felucca Unleashed real-time performance macro (`macroIndex` 0..7 -> MIDI CC 56..63). */
    data class Macro(
        val macroIndex: Int,
        val value: Int,
        val cc: Int = 56 + macroIndex,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray =
            byteArrayOf((0xB0 or ((channel - 1) and 0x0F)).toByte(), (56 + macroIndex).toByte(), value.coerceIn(0, 127).toByte())
    }

    /** Multi-track mixer volume for Track T1..T4 (`trackIndex` 0..3 -> Felucca CC 80..83). */
    data class TrackVolume(
        val trackIndex: Int,
        val value: Int,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray =
            byteArrayOf((0xB0 or ((channel - 1) and 0x0F)).toByte(), (80 + trackIndex.coerceIn(0, 3)).toByte(), value.coerceIn(0, 127).toByte())
    }

    /** Workstation Master Output Volume fader (`0..127`). */
    data class MasterVolume(
        val value: Int,
        val channel: Int,
    ) : Action()

    /** Global workstation FX send / scene mix / tempo fader (`0..127`). */
    data class GlobalSend(
        val kind: GlobalSendKind,
        val value: Int,
        val channel: Int,
    ) : Action()

    /** Per-fader mute / select button (`index` 0..8). */
    data class FaderButton(
        val index: Int,
        val down: Boolean,
        val channel: Int,
    ) : Action()

    /** Capacitive touch-on/off notification from hardware faders or encoders (e.g. MK4 Ch 15 `0xBE`). */
    data class ControlTouch(
        val kind: TouchControlKind,
        val index: Int,
        val touched: Boolean,
    ) : Action()

    /** Hardware navigation, bank step, or DAW workflow button event. */
    data class NavButton(
        val command: NavCommand,
        val down: Boolean,
        val value: Int = if (down) 127 else 0,
    ) : Action()

    /** Polyphonic key/pad aftertouch (`0xA0..0xAF`) preserving channel and note/pad identity. */
    data class PolyAftertouch(
        val note: Int,
        val pressure: Int,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray =
            byteArrayOf((0xA0 or ((channel - 1) and 0x0F)).toByte(), (note and 0x7F).toByte(), pressure.coerceIn(0, 127).toByte())
    }

    /** Channel-10 Finger Drumming pad (`padIndex` 0..15 for MIDI notes 36..51). */
    data class DrumPad(
        val padIndex: Int,
        val note: Int,
        val velocity: Int,
        val down: Boolean,
        val channel: Int = 10,
    ) : Action() {
        fun toMidiBytes(): ByteArray {
            val status = (if (down) 0x90 else 0x80) or ((channel - 1) and 0x0F)
            return byteArrayOf(status.toByte(), (note and 0x7F).toByte(), (if (down) velocity else 0).coerceIn(0, 127).toByte())
        }
    }

    /** Hardware transport / workstation trigger. */
    data class Transport(
        val command: TransportCommand,
        val down: Boolean,
        val value: Int = if (down) 127 else 0,
    ) : Action() {
        fun toPanelLabel(): PanelLabel? = when (command) {
            TransportCommand.PLAY, TransportCommand.STOP -> PanelLabel.PLAY
            TransportCommand.REC -> PanelLabel.REC
            TransportCommand.ARP -> PanelLabel.ARP
            TransportCommand.TAP, TransportCommand.PANIC -> null
        }
    }

    /** Felucca Arp 8-slot snapshot recall (`slot` 0..7 -> CC 90). */
    data class ArpSnapshot(
        val slot: Int,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray =
            byteArrayOf((0xB0 or ((channel - 1) and 0x0F)).toByte(), 90.toByte(), slot.coerceIn(0, 7).toByte())
    }

    /** 8x8 Launchpad grid / step-matrix pad press or release. */
    data class GridPad(
        val row: Int,
        val col: Int,
        val stepIndex: Int,
        val note: Int,
        val velocity: Int,
        val down: Boolean,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray {
            val status = (if (down) 0x90 else 0x80) or ((channel - 1) and 0x0F)
            return byteArrayOf(status.toByte(), (note and 0x7F).toByte(), (if (down) velocity else 0).coerceIn(0, 127).toByte())
        }
    }

    /** Standard playable MIDI note (with Follow-Active-Track Ch 1 remapping already applied). */
    data class Note(
        val note: Int,
        val velocity: Int,
        val down: Boolean,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray {
            val status = (if (down) 0x90 else 0x80) or ((channel - 1) and 0x0F)
            return byteArrayOf(status.toByte(), (note and 0x7F).toByte(), (if (down) velocity else 0).coerceIn(0, 127).toByte())
        }
    }

    /** 14-bit Pitch Bend strip/wheel (`0..16383`, center `8192`). */
    data class PitchBend(
        val lsb: Int,
        val msb: Int,
        val value14: Int,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray =
            byteArrayOf((0xE0 or ((channel - 1) and 0x0F)).toByte(), (lsb and 0x7F).toByte(), (msb and 0x7F).toByte())
    }

    /** Mod Wheel / touch strip (`CC 1`). */
    data class ModWheel(
        val value: Int,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray =
            byteArrayOf((0xB0 or ((channel - 1) and 0x0F)).toByte(), 1.toByte(), value.coerceIn(0, 127).toByte())
    }

    /** Sustain / Damper pedal (`CC 64`). */
    data class Sustain(
        val down: Boolean,
        val value: Int,
        val channel: Int,
    ) : Action() {
        fun toMidiBytes(): ByteArray =
            byteArrayOf((0xB0 or ((channel - 1) and 0x0F)).toByte(), 64.toByte(), value.coerceIn(0, 127).toByte())
    }

    /** Unmapped channel MIDI message passed through (with optional Ch 1 -> active track remap). */
    data class PassThrough(
        val bytes: ByteArray,
        val channel: Int,
    ) : Action() {
        override fun equals(other: Any?): Boolean =
            other is PassThrough && channel == other.channel && bytes.contentEquals(other.bytes)

        override fun hashCode(): Int = 31 * bytes.contentHashCode() + channel
    }
}

/**
 * Stateful soft-pickup and delta tracker for K1..K8 encoders when driving absolute/relative hardware pots.
 */
class ControllerTranslationState(
    var pickupEnabled: Boolean = false,
    var pickupTolerance: Int = 4,
) {
    val targetKnobValues: IntArray = IntArray(8) { 64 }
    val lastHardwareValues: IntArray = IntArray(8) { -1 }
    val pickedUp: BooleanArray = BooleanArray(8) { false }

    fun syncTargetKnob(knobIndex: Int, value: Int) {
        if (knobIndex !in 0..7) return
        val clamped = value.coerceIn(0, 127)
        if (targetKnobValues[knobIndex] != clamped) {
            targetKnobValues[knobIndex] = clamped
            if (pickupEnabled && lastHardwareValues[knobIndex] != -1) {
                pickedUp[knobIndex] = abs(lastHardwareValues[knobIndex] - clamped) <= pickupTolerance
            }
        }
    }

    fun resetPickup() {
        pickedUp.fill(false)
        lastHardwareValues.fill(-1)
    }
}

/** Suggested MIDI-Learn binding generated by [MidiControllerRegistry.suggestAutoLearn] for generic controllers. */
data class AutoLearnSuggestion(
    val src: String,
    val suggestedTarget: String,
    val suggestedMode: MidiMode?,
)

/**
 * Built-in Plug & Play hardware MIDI controller profiles.
 */
enum class MidiControllerProfile(
    val displayName: String,
    val shortName: String,
    val keywords: List<String>,
    val encoderCcs: IntArray,
    val faderCcs: IntArray,
    val macroCcs: IntArray,
    val supportsRelativeEncoders: Boolean,
    val summary: String,
) {
    NOVATION_LK_MK4(
        displayName = "Novation Launchkey 37 / 49 / 61 / Mini MK4",
        shortName = "Launchkey MK4",
        keywords = listOf("launchkey"),
        encoderCcs = intArrayOf(21, 22, 23, 24, 25, 26, 27, 28),
        faderCcs = intArrayOf(5, 6, 7, 8, 9, 10, 11, 12, 13),
        macroCcs = intArrayOf(57, 58, 59, 60),
        supportsRelativeEncoders = true,
        summary = "Class-Compliant MIDI by default (notes, Pitch Bend, Mod Wheel, Sustain, AT, Ch 10 pads, free CCs mappable via Universal MIDI Learn)",
    ),
    NOVATION_LP_X(
        displayName = "Novation Launchpad X / Mini MK3",
        shortName = "Launchpad X / Mini MK3",
        keywords = listOf("launchpad"),
        encoderCcs = intArrayOf(),
        faderCcs = intArrayOf(),
        macroCcs = intArrayOf(21, 22, 23, 24, 25, 26, 27, 28),
        supportsRelativeEncoders = false,
        summary = "Note/Step & 8x8 Pad grid + Drum Ch10 (36..51), CC 21..28 Macro row, CC 19 Play/Transport",
    ),
    ARTURIA_MINILAB37(
        displayName = "Arturia MiniLab 37 / MiniLab 3",
        shortName = "Arturia MiniLab",
        keywords = listOf("minilab"),
        encoderCcs = intArrayOf(74, 71, 76, 77, 93, 18, 19, 16),
        faderCcs = intArrayOf(82, 83, 85, 17),
        macroCcs = intArrayOf(),
        supportsRelativeEncoders = true,
        summary = "Encoders CC 74,71,76,77,93,18,19,16 -> K1..K8, Faders CC 82,83,85,17 -> T1..T4 Vol, Pads Ch10, Pitch/Mod strips",
    ),
    ARTURIA_KEYLAB_ESSENTIAL(
        displayName = "Arturia KeyLab Essential 49/61 MK3 & KeyStep 37",
        shortName = "Arturia KeyLab / KeyStep",
        keywords = listOf("keylab", "keystep"),
        encoderCcs = intArrayOf(14, 15, 16, 17, 18, 19, 20, 21),
        faderCcs = intArrayOf(),
        macroCcs = intArrayOf(23, 24, 25, 26, 27, 28, 29, 30),
        supportsRelativeEncoders = true,
        summary = "KeyLab MK3 Encoders CC 14..21 -> K1..K8 & Faders CC 23..30 -> Macros 1..8; KeyStep 37 CC 74,71,76,77 -> K1..K4",
    ),
    AKAI_MPK(
        displayName = "Akai MPK Mini MK3 / Plus / MPK249",
        shortName = "Akai MPK",
        keywords = listOf("mpk"),
        encoderCcs = intArrayOf(70, 71, 72, 73, 74, 75, 76, 77),
        faderCcs = intArrayOf(),
        macroCcs = intArrayOf(),
        supportsRelativeEncoders = false,
        summary = "Encoders CC 70..77 -> K1..K8, Pads Ch10 (36..51), Pitch/Mod",
    ),
    MAUDIO_OXYGEN_PRO(
        displayName = "M-Audio Oxygen Pro 49 / Mini",
        shortName = "M-Audio Oxygen Pro",
        keywords = listOf("oxygen"),
        encoderCcs = intArrayOf(71, 72, 73, 74, 75, 76, 77, 78),
        faderCcs = intArrayOf(12, 13, 14, 15),
        macroCcs = intArrayOf(16, 17, 18, 19),
        supportsRelativeEncoders = false,
        summary = "Encoders CC 71..78 -> K1..K8, Faders CC 12..15 -> T1..T4 Vol, CC 16..19 -> Macros 1..4, Transport CC 114..118",
    ),
    NEKTAR_IMPACT(
        displayName = "Nektar Impact LX49+ / LX61+",
        shortName = "Nektar Impact",
        keywords = listOf("impact", "nektar"),
        encoderCcs = intArrayOf(71, 72, 73, 74, 75, 76, 77, 78),
        faderCcs = intArrayOf(12, 13, 14, 15),
        macroCcs = intArrayOf(16, 17, 18, 19),
        supportsRelativeEncoders = false,
        summary = "Encoders CC 71..78 -> K1..K8, Faders CC 12..19 / 41..48 -> T1..T4 Vol & Macros, Transport CC 114..118",
    ),
    GENERIC_CC(
        displayName = "Generic Class-Compliant MIDI Controller",
        shortName = "Generic CC",
        keywords = emptyList(),
        encoderCcs = intArrayOf(),
        faderCcs = intArrayOf(80, 81, 82, 83),
        macroCcs = intArrayOf(56, 57, 58, 59, 60, 61, 62, 63),
        supportsRelativeEncoders = false,
        summary = "GM Notes/Pitch/Mod/Sustain, CC 56..63 -> Macros 1..8, CC 80..83 -> T1..T4 Vol, Auto-Learn ready",
    );

    val isNamedHardwareProfile: Boolean get() = this != GENERIC_CC
}

/**
 * Pure-Kotlin USB/BLE MIDI controller auto-detector and event translator.
 */
object MidiControllerRegistry {
    const val DRUM_PAD_CHANNEL = 10
    const val DRUM_PAD_NOTE_MIN = 36
    const val DRUM_PAD_NOTE_MAX = 51

    private val LK_MK4_REGEX = Regex("(?:\\blk\\s*[-_]?\\s*mk\\s*4\\b|lkmk4)", RegexOption.IGNORE_CASE)
    private val LP_X_REGEX = Regex("(?:\\blpx\\b|\\blp\\s*mini\\s*mk\\s*3\\b|lpminimk3)", RegexOption.IGNORE_CASE)
    private val KEYSTEP_CCS = intArrayOf(74, 71, 76, 77)
    private val NEKTAR_ALT_FADER_CCS = intArrayOf(41, 42, 43, 44)
    private val NEKTAR_ALT_MACRO_CCS = intArrayOf(45, 46, 47, 48)

    /** Ordered list of all 7 named controller profiles followed by [MidiControllerProfile.GENERIC_CC]. */
    fun allProfiles(): List<MidiControllerProfile> = MidiControllerProfile.entries

    /** All 7 dedicated hardware profiles (excluding [MidiControllerProfile.GENERIC_CC]). */
    fun namedProfiles(): List<MidiControllerProfile> =
        MidiControllerProfile.entries.filter { it.isNamedHardwareProfile }

    /**
     * Auto-detects the controller profile from a USB/BLE device or port name (case-insensitive).
     * Falls back to [MidiControllerProfile.GENERIC_CC] when unknown or blank.
     */
    fun detect(deviceName: String?): MidiControllerProfile {
        val trimmed = deviceName?.trim().orEmpty()
        if (trimmed.isEmpty()) return MidiControllerProfile.GENERIC_CC
        val lower = trimmed.lowercase()

        if (lower.contains("launchkey") || LK_MK4_REGEX.containsMatchIn(trimmed)) {
            return MidiControllerProfile.NOVATION_LK_MK4
        }
        if (lower.contains("launchpad") || LP_X_REGEX.containsMatchIn(trimmed)) {
            return MidiControllerProfile.NOVATION_LP_X
        }
        if (lower.contains("minilab")) {
            return MidiControllerProfile.ARTURIA_MINILAB37
        }
        if (lower.contains("keylab") || lower.contains("keystep")) {
            return MidiControllerProfile.ARTURIA_KEYLAB_ESSENTIAL
        }
        if (lower.contains("mpk")) {
            return MidiControllerProfile.AKAI_MPK
        }
        if (lower.contains("oxygen")) {
            return MidiControllerProfile.MAUDIO_OXYGEN_PRO
        }
        if (lower.contains("impact") || lower.contains("nektar")) {
            return MidiControllerProfile.NEKTAR_IMPACT
        }
        return MidiControllerProfile.GENERIC_CC
    }

    /** Auto-detects the best matching profile across all [MidiDesc] advertised names. */
    fun detect(desc: MidiDesc?): MidiControllerProfile {
        if (desc == null) return MidiControllerProfile.GENERIC_CC
        val candidates = listOfNotNull(desc.name, desc.product, desc.usbName, desc.btName, desc.manufacturer)
        for (c in candidates) {
            val detected = detect(c)
            if (detected != MidiControllerProfile.GENERIC_CC) return detected
        }
        return MidiControllerProfile.GENERIC_CC
    }

    /**
     * Remaps incoming MIDI Channel 1 (`1`) to `activeTrack + 1` (`1..4`) when [followActiveTrackCh1] is enabled.
     * Channels 2..16 (including Ch 10 Finger Drumming) always keep their original channel.
     */
    fun remapChannel1ToActiveTrack(
        channel1Based: Int,
        activeTrack: Int,
        followActiveTrackCh1: Boolean = true,
    ): Int {
        if (!followActiveTrackCh1) return channel1Based
        return if (channel1Based == 1) activeTrack.coerceIn(0, 3) + 1 else channel1Based
    }

    /**
     * Resolves the effective [EncoderMode] for an incoming encoder CC. Preserves [EncoderMode.ABSOLUTE] on standard
     * Class-Compliant MIDI ports and only uses `REL2C` when explicitly requested or when [EncoderMode.MK4_DAW_AUTO]
     * is intentionally driven over a dedicated DAW port.
     */
    fun detectDawEncoderMode(
        profile: MidiControllerProfile,
        @Suppress("UNUSED_PARAMETER") rawCh: Int,
        isDawPort: Boolean = false,
        requestedMode: EncoderMode = EncoderMode.ABSOLUTE,
    ): EncoderMode = when {
        requestedMode == EncoderMode.REL64 || requestedMode == EncoderMode.REL2C || requestedMode == EncoderMode.RELSIGN -> requestedMode
        profile == MidiControllerProfile.NOVATION_LK_MK4 && isDawPort && requestedMode == EncoderMode.MK4_DAW_AUTO -> EncoderMode.REL2C
        else -> EncoderMode.ABSOLUTE
    }

    /**
     * Translates a single channel MIDI message using [profile] into zero or more semantic [Action]s.
     */
    fun translateMidiEvent(
        profile: MidiControllerProfile,
        msg: ByteArray,
        activeTrack: Int = 0,
        followActiveTrackCh1: Boolean = true,
        encoderMode: EncoderMode = EncoderMode.ABSOLUTE,
        state: ControllerTranslationState? = null,
        enabled: Boolean = true,
        isDawPort: Boolean = false,
    ): List<Action> {
        if (msg.isEmpty()) return emptyList()
        val b0 = msg[0].toInt() and 0xFF
        val status = b0 and 0xF0
        if (status < 0x80 || status == 0xF0) return emptyList()

        val rawCh = (b0 and 0x0F) + 1
        val effectiveCh = remapChannel1ToActiveTrack(rawCh, activeTrack, followActiveTrackCh1)

        if (!enabled) {
            return listOf(passThroughWithChannel(msg, effectiveCh))
        }

        // Note On / Note Off
        if ((status == 0x90 || status == 0x80) && msg.size >= 3) {
            val note = msg[1].toInt() and 0x7F
            val rawVel = msg[2].toInt() and 0x7F
            val down = status == 0x90 && rawVel > 0
            val vel = if (down) rawVel else 0

            // Finger Drumming pads on Channel 10 (notes 36..51)
            if (rawCh == DRUM_PAD_CHANNEL && note in DRUM_PAD_NOTE_MIN..DRUM_PAD_NOTE_MAX) {
                return listOf(
                    Action.DrumPad(
                        padIndex = note - DRUM_PAD_NOTE_MIN,
                        note = note,
                        velocity = vel,
                        down = down,
                        channel = DRUM_PAD_CHANNEL,
                    )
                )
            }

            // Launchpad X / Mini MK3 Programmer 8x8 grid (notes 11..88 where row 1..8, col 1..8)
            if (profile == MidiControllerProfile.NOVATION_LP_X) {
                val row = (note / 10) - 1
                val col = (note % 10) - 1
                if (row in 0..7 && col in 0..7) {
                    val stepIndex = row * 8 + col
                    return listOf(
                        Action.GridPad(
                            row = row,
                            col = col,
                            stepIndex = stepIndex,
                            note = note,
                            velocity = vel,
                            down = down,
                            channel = effectiveCh,
                        )
                    )
                }
            }

            return listOf(Action.Note(note = note, velocity = vel, down = down, channel = effectiveCh))
        }

        // Polyphonic Aftertouch (0xA0..0xAF)
        if (status == 0xA0 && msg.size >= 3) {
            val note = msg[1].toInt() and 0x7F
            val pressure = msg[2].toInt() and 0x7F
            return listOf(Action.PolyAftertouch(note = note, pressure = pressure, channel = effectiveCh))
        }

        // Pitch Bend
        if (status == 0xE0 && msg.size >= 3) {
            val lsb = msg[1].toInt() and 0x7F
            val msb = msg[2].toInt() and 0x7F
            val value14 = (msb shl 7) or lsb
            return listOf(Action.PitchBend(lsb = lsb, msb = msb, value14 = value14, channel = effectiveCh))
        }

        // Control Change
        if (status == 0xB0 && msg.size >= 3) {
            val cc = msg[1].toInt() and 0x7F
            val value = msg[2].toInt() and 0x7F
            return translateControlChange(
                profile = profile,
                cc = cc,
                value = value,
                rawCh = rawCh,
                effectiveCh = effectiveCh,
                activeTrack = activeTrack,
                encoderMode = encoderMode,
                state = state,
                originalMsg = msg,
                isDawPort = isDawPort,
            )
        }

        return listOf(passThroughWithChannel(msg, effectiveCh))
    }

    /** Convenience overload that auto-detects the profile from [deviceName]. */
    fun translateMidiEvent(
        deviceName: String?,
        msg: ByteArray,
        activeTrack: Int = 0,
        followActiveTrackCh1: Boolean = true,
        encoderMode: EncoderMode = EncoderMode.ABSOLUTE,
        state: ControllerTranslationState? = null,
        enabled: Boolean = true,
        isDawPort: Boolean = false,
    ): List<Action> = translateMidiEvent(
        profile = detect(deviceName),
        msg = msg,
        activeTrack = activeTrack,
        followActiveTrackCh1 = followActiveTrackCh1,
        encoderMode = encoderMode,
        state = state,
        enabled = enabled,
        isDawPort = isDawPort,
    )

    /** Auto-Learn suggestion helper for [MidiControllerProfile.GENERIC_CC] or manual CC binding. */
    fun suggestAutoLearn(msg: ByteArray, recentValues: List<Int> = emptyList()): AutoLearnSuggestion? {
        val parsed = MidiMessage.of(msg) ?: return null
        val mode = if (parsed.kind == MidiMessage.Kind.CC) {
            MidiMode.guess(recentValues.ifEmpty { listOf(parsed.value) })
        } else {
            null
        }
        val target = when {
            parsed.kind == MidiMessage.Kind.NOTE && parsed.number in DRUM_PAD_NOTE_MIN..DRUM_PAD_NOTE_MAX -> "PLAY"
            parsed.kind == MidiMessage.Kind.NOTE -> "HOME"
            parsed.number == 7 -> "MASTER"
            parsed.number in 21..24 -> "KN${parsed.number - 20}"
            parsed.number in 71..74 -> "KN${parsed.number - 70}"
            else -> "KN1"
        }
        return AutoLearnSuggestion(
            src = parsed.source,
            suggestedTarget = target,
            suggestedMode = mode,
        )
    }

    private fun translateControlChange(
        profile: MidiControllerProfile,
        cc: Int,
        value: Int,
        rawCh: Int,
        effectiveCh: Int,
        activeTrack: Int,
        encoderMode: EncoderMode,
        state: ControllerTranslationState?,
        originalMsg: ByteArray,
        isDawPort: Boolean = false,
    ): List<Action> {
        // Universal MIDI Panic (CC 120 All Sound Off / CC 123 All Notes Off)
        if (cc == 120 || cc == 123) {
            return listOf(Action.Transport(TransportCommand.PANIC, down = true, value = value))
        }

        // Mod Wheel & Sustain (universal expression)
        if (cc == 1) {
            return listOf(Action.ModWheel(value = value, channel = effectiveCh))
        }
        if (cc == 64) {
            return listOf(Action.Sustain(down = value >= 64, value = value, channel = effectiveCh))
        }

        when (profile) {
            MidiControllerProfile.NOVATION_LK_MK4 -> {
                LaunchkeyProfile.decodeDawTouch(cc, value, rawCh)?.let { return listOf(it) }

                val ccMap = LaunchkeyProfile.dawCcMap
                val encIdx = if (cc in ccMap.encoderStartCc until ccMap.encoderStartCc + 8) {
                    cc - ccMap.encoderStartCc
                } else {
                    profile.encoderCcs.indexOf(cc)
                }
                if (encIdx >= 0) {
                    val effectiveEncoderMode = detectDawEncoderMode(profile, rawCh, isDawPort, encoderMode)
                    return listOfNotNull(translateEncoder(encIdx, value, effectiveCh, effectiveEncoderMode, state))
                }
                LaunchkeyProfile.decodeFaderCc(cc, value, effectiveCh, ccMap)?.let { return listOf(it) }
                LaunchkeyProfile.decodeFaderButtonCc(cc, value, effectiveCh, ccMap)?.let { return listOf(it) }
                LaunchkeyProfile.decodeDawNavOrTransportCc(cc, value, rawCh, ccMap)?.let { return listOf(it) }

                val macroIdx = profile.macroCcs.indexOf(cc)
                if (macroIdx >= 0) {
                    return listOf(Action.Macro(macroIndex = macroIdx, value = value, channel = effectiveCh))
                }
                translateStandardTransportCc(cc, value)?.let { return listOf(it) }
            }

            MidiControllerProfile.NOVATION_LP_X -> {
                val macroIdx = profile.macroCcs.indexOf(cc)
                if (macroIdx >= 0) {
                    return listOf(Action.Macro(macroIndex = macroIdx, value = value, channel = effectiveCh))
                }
                when (cc) {
                    19 -> return listOf(Action.Transport(TransportCommand.PLAY, down = value >= 64, value = value))
                    29 -> return listOf(Action.Transport(TransportCommand.STOP, down = value >= 64, value = value))
                    39 -> return listOf(Action.Transport(TransportCommand.REC, down = value >= 64, value = value))
                    49 -> return listOf(Action.Transport(TransportCommand.TAP, down = value >= 64, value = value))
                    59 -> return listOf(Action.Transport(TransportCommand.ARP, down = value >= 64, value = value))
                    69 -> return listOf(Action.Transport(TransportCommand.PANIC, down = value >= 64, value = value))
                }
            }

            MidiControllerProfile.ARTURIA_MINILAB37 -> {
                val encIdx = profile.encoderCcs.indexOf(cc)
                if (encIdx >= 0) {
                    val effectiveEncoderMode = detectDawEncoderMode(profile, rawCh, isDawPort, encoderMode)
                    return listOfNotNull(translateEncoder(encIdx, value, effectiveCh, effectiveEncoderMode, state))
                }
                val faderIdx = profile.faderCcs.indexOf(cc)
                if (faderIdx >= 0) {
                    return listOf(Action.TrackVolume(trackIndex = faderIdx, value = value, channel = effectiveCh))
                }
                translateStandardTransportCc(cc, value)?.let { return listOf(it) }
            }

            MidiControllerProfile.ARTURIA_KEYLAB_ESSENTIAL -> {
                val keylabEnc = profile.encoderCcs.indexOf(cc)
                if (keylabEnc >= 0) {
                    return listOfNotNull(translateEncoder(keylabEnc, value, effectiveCh, encoderMode, state))
                }
                val keystepEnc = KEYSTEP_CCS.indexOf(cc)
                if (keystepEnc >= 0) {
                    return listOfNotNull(translateEncoder(keystepEnc, value, effectiveCh, encoderMode, state))
                }
                val macroIdx = profile.macroCcs.indexOf(cc)
                if (macroIdx >= 0) {
                    return listOf(Action.Macro(macroIndex = macroIdx, value = value, channel = effectiveCh))
                }
                translateStandardTransportCc(cc, value)?.let { return listOf(it) }
            }

            MidiControllerProfile.AKAI_MPK -> {
                val encIdx = profile.encoderCcs.indexOf(cc)
                if (encIdx >= 0) {
                    val effectiveEncoderMode = detectDawEncoderMode(profile, rawCh, isDawPort, encoderMode)
                    return listOfNotNull(translateEncoder(encIdx, value, effectiveCh, effectiveEncoderMode, state))
                }
                translateStandardTransportCc(cc, value)?.let { return listOf(it) }
            }

            MidiControllerProfile.MAUDIO_OXYGEN_PRO -> {
                val encIdx = profile.encoderCcs.indexOf(cc)
                if (encIdx >= 0) {
                    val effectiveEncoderMode = detectDawEncoderMode(profile, rawCh, isDawPort, encoderMode)
                    return listOfNotNull(translateEncoder(encIdx, value, effectiveCh, effectiveEncoderMode, state))
                }
                val faderIdx = profile.faderCcs.indexOf(cc)
                if (faderIdx >= 0) {
                    return listOf(Action.TrackVolume(trackIndex = faderIdx, value = value, channel = effectiveCh))
                }
                val macroIdx = profile.macroCcs.indexOf(cc)
                if (macroIdx >= 0) {
                    return listOf(Action.Macro(macroIndex = macroIdx, value = value, channel = effectiveCh))
                }
                translateStandardTransportCc(cc, value)?.let { return listOf(it) }
            }

            MidiControllerProfile.NEKTAR_IMPACT -> {
                val encIdx = profile.encoderCcs.indexOf(cc)
                if (encIdx >= 0) {
                    val effectiveEncoderMode = detectDawEncoderMode(profile, rawCh, isDawPort, encoderMode)
                    return listOfNotNull(translateEncoder(encIdx, value, effectiveCh, effectiveEncoderMode, state))
                }
                val faderIdx = profile.faderCcs.indexOf(cc).takeIf { it >= 0 } ?: NEKTAR_ALT_FADER_CCS.indexOf(cc)
                if (faderIdx >= 0) {
                    return listOf(Action.TrackVolume(trackIndex = faderIdx, value = value, channel = effectiveCh))
                }
                val macroIdx = profile.macroCcs.indexOf(cc).takeIf { it >= 0 } ?: NEKTAR_ALT_MACRO_CCS.indexOf(cc)
                if (macroIdx >= 0) {
                    return listOf(Action.Macro(macroIndex = macroIdx, value = value, channel = effectiveCh))
                }
                translateStandardTransportCc(cc, value)?.let { return listOf(it) }
            }

            MidiControllerProfile.GENERIC_CC -> {
                // Direct Felucca Unleashed Macros CC 56..63 & Track Volumes CC 80..83 / GM CC 7
                if (cc in 56..63) {
                    return listOf(Action.Macro(macroIndex = cc - 56, value = value, cc = cc, channel = effectiveCh))
                }
                if (cc in 80..83) {
                    return listOf(Action.TrackVolume(trackIndex = cc - 80, value = value, channel = effectiveCh))
                }
                if (cc == 7) {
                    val trk = if (rawCh in 1..4) effectiveCh - 1 else activeTrack.coerceIn(0, 3)
                    return listOf(Action.TrackVolume(trackIndex = trk, value = value, channel = effectiveCh))
                }
            }
        }

        // Direct Felucca Hardware Macros (CC 56..63) and Track Vols (CC 80..83) also work on profiles that don't override them
        if (cc in 56..63) {
            return listOf(Action.Macro(macroIndex = cc - 56, value = value, cc = cc, channel = effectiveCh))
        }
        if (cc in 80..83) {
            return listOf(Action.TrackVolume(trackIndex = cc - 80, value = value, channel = effectiveCh))
        }
        if (cc == 90 && value in 0..7) {
            return listOf(Action.ArpSnapshot(slot = value, channel = effectiveCh))
        }

        return listOf(passThroughWithChannel(originalMsg, effectiveCh))
    }

    private fun translateStandardTransportCc(cc: Int, value: Int): Action.Transport? {
        val down = value >= 64
        return when (cc) {
            114 -> Action.Transport(TransportCommand.TAP, down = down, value = value)
            115 -> Action.Transport(TransportCommand.PLAY, down = down, value = value)
            116 -> Action.Transport(TransportCommand.STOP, down = down, value = value)
            117 -> Action.Transport(TransportCommand.REC, down = down, value = value)
            118 -> Action.Transport(TransportCommand.ARP, down = down, value = value)
            else -> null
        }
    }

    private fun translateEncoder(
        knobIndex: Int,
        value: Int,
        channel: Int,
        encoderMode: EncoderMode,
        state: ControllerTranslationState?,
    ): Action? {
        val clamped = value.coerceIn(0, 127)
        return when (encoderMode) {
            EncoderMode.REL64 -> {
                val delta = clamped - 64
                if (delta == 0) return null
                Action.KnobTurn(knobIndex = knobIndex, value = null, delta = delta, isRelative = true, channel = channel)
            }
            EncoderMode.REL2C -> {
                val delta = when {
                    clamped == 0 || clamped == 64 -> 0
                    clamped <= 63 -> clamped
                    else -> clamped - 128
                }
                if (delta == 0) return null
                Action.KnobTurn(knobIndex = knobIndex, value = null, delta = delta, isRelative = true, channel = channel)
            }
            EncoderMode.MK4_DAW_AUTO -> {
                if (channel == 16) {
                    translateEncoder(knobIndex, clamped, channel, EncoderMode.REL2C, state)
                } else {
                    translateEncoder(knobIndex, clamped, channel, EncoderMode.ABSOLUTE, state)
                }
            }
            EncoderMode.RELSIGN -> {
                val mag = clamped and 0x3F
                if (mag == 0) return null
                val delta = if ((clamped and 0x40) != 0) -mag else mag
                Action.KnobTurn(knobIndex = knobIndex, value = null, delta = delta, isRelative = true, channel = channel)
            }
            EncoderMode.ABSOLUTE -> {
                if (state == null || !state.pickupEnabled) {
                    val prev = state?.lastHardwareValues?.getOrNull(knobIndex) ?: -1
                    val delta = if (prev >= 0) clamped - prev else 0
                    if (state != null) {
                        state.lastHardwareValues[knobIndex] = clamped
                        state.targetKnobValues[knobIndex] = clamped
                        state.pickedUp[knobIndex] = true
                    }
                    Action.KnobTurn(knobIndex = knobIndex, value = clamped, delta = delta, isRelative = false, channel = channel, pickedUp = true)
                } else {
                    val target = state.targetKnobValues[knobIndex]
                    val prev = state.lastHardwareValues[knobIndex]
                    if (!state.pickedUp[knobIndex]) {
                        val close = abs(clamped - target) <= state.pickupTolerance
                        val crossed = prev >= 0 && ((prev < target && clamped >= target) || (prev > target && clamped <= target))
                        state.lastHardwareValues[knobIndex] = clamped
                        if (!close && !crossed) {
                            return Action.PickupPending(knobIndex = knobIndex, hardwareValue = clamped, targetValue = target, channel = channel)
                        }
                        state.pickedUp[knobIndex] = true
                    }
                    val delta = if (prev >= 0) clamped - prev else clamped - target
                    state.lastHardwareValues[knobIndex] = clamped
                    state.targetKnobValues[knobIndex] = clamped
                    Action.KnobTurn(knobIndex = knobIndex, value = clamped, delta = delta, isRelative = false, channel = channel, pickedUp = true)
                }
            }
        }
    }

    private fun passThroughWithChannel(msg: ByteArray, effectiveChannel: Int): Action.PassThrough {
        val copy = msg.copyOf()
        if (copy.isNotEmpty()) {
            val status = copy[0].toInt() and 0xF0
            if (status in 0x80..0xE0) {
                copy[0] = (status or ((effectiveChannel - 1) and 0x0F)).toByte()
            }
        }
        return Action.PassThrough(bytes = copy, channel = effectiveChannel)
    }
}

/** Package-level convenience alias for [MidiControllerRegistry.translateMidiEvent]. */
fun translateMidiEvent(
    profile: MidiControllerProfile,
    msg: ByteArray,
    activeTrack: Int = 0,
    followActiveTrackCh1: Boolean = true,
    encoderMode: EncoderMode = EncoderMode.ABSOLUTE,
    state: ControllerTranslationState? = null,
    enabled: Boolean = true,
    isDawPort: Boolean = false,
): List<Action> = MidiControllerRegistry.translateMidiEvent(
    profile = profile,
    msg = msg,
    activeTrack = activeTrack,
    followActiveTrackCh1 = followActiveTrackCh1,
    encoderMode = encoderMode,
    state = state,
    enabled = enabled,
    isDawPort = isDawPort,
)

/** Package-level convenience alias for [MidiControllerRegistry.translateMidiEvent] by device name. */
fun translateMidiEvent(
    deviceName: String?,
    msg: ByteArray,
    activeTrack: Int = 0,
    followActiveTrackCh1: Boolean = true,
    encoderMode: EncoderMode = EncoderMode.ABSOLUTE,
    state: ControllerTranslationState? = null,
    enabled: Boolean = true,
    isDawPort: Boolean = false,
): List<Action> = MidiControllerRegistry.translateMidiEvent(
    deviceName = deviceName,
    msg = msg,
    activeTrack = activeTrack,
    followActiveTrackCh1 = followActiveTrackCh1,
    encoderMode = encoderMode,
    state = state,
    enabled = enabled,
    isDawPort = isDawPort,
)
