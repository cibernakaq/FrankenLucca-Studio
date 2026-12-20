// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS edf2039 RFMKit/Sources/RFMKit/AUv3/Shared.swift (AUSettings, the app's part: CorePlayer's
// midiSettings). The app's MIDI settings: whose notes play the keys, transpose, key notes also to the firmware, the
// learned map on, and TOUCH (the FM-1's own velocity and pressure). Kept as iOS's dictionary (the same keys), in JSON.
package com.quixotic7.remotefm1.midi

import org.json.JSONObject
import kotlin.math.pow
import kotlin.math.roundToInt

/** Velocity response curves inspired by hardware/software workstation standards (Soft, Linear, Hard). */
enum class VelocityCurve(val code: Int, val raw: String, val label: String) {
    SOFT(1, "soft", "Soft"),
    LINEAR(0, "linear", "Linear"),
    HARD(2, "hard", "Hard");

    /** Maps a 1..127 MIDI/touch velocity through this curve (0 remains 0 = Note Off / engine default). */
    fun apply(velocity: Int): Int {
        if (velocity <= 0) return 0
        val v = velocity.coerceIn(1, 127)
        if (this == LINEAR) return v
        val norm = v / 127.0
        val curved = when (this) {
            SOFT -> norm.pow(0.62)
            LINEAR -> norm
            HARD -> norm.pow(1.65)
        }
        return (curved * 127.0).roundToInt().coerceIn(1, 127)
    }

    companion object {
        fun of(raw: String?): VelocityCurve = entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: LINEAR
    }
}

/** whose MIDI notes play the FM-1's keys: any channel, one, or none */
sealed class KeyChannel {
    data object Any : KeyChannel()
    data class Channel(val n: Int) : KeyChannel()
    data object Off : KeyChannel()

    /** short, for a row's value */
    val label: String get() = when (this) { Any -> "Any"; is Channel -> "Ch $n"; Off -> "Off" }

    /** in full, for the page's rows */
    val longLabel: String get() = when (this) { Any -> "Any"; is Channel -> "Channel $n"; Off -> "Off" }

    /** rfme_set_midi's key_channel: 0 any, 1..16, -1 off */
    val engineValue: Int get() = when (this) { Any -> 0; is Channel -> n; Off -> -1 }

    companion object {
        fun of(v: Int): KeyChannel = if (v == 0) Any else if (v in 1..16) Channel(v) else Off
        /** the page's groups: Any, Channel 1-16, Off */
        val groups: List<List<KeyChannel>> = listOf(listOf(Any), (1..16).map { Channel(it) }, listOf(Off))
    }
}

/** how touch gestures turn knobs on the faceplate */
enum class TouchMode(val raw: String, val label: String) {
    RELATIVE("relative", "Relative"),
    DIRECT("direct", "Direct");

    companion object {
        fun of(raw: String?): TouchMode = entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: RELATIVE
    }
}

data class MidiSettings(
    val keyChannel: KeyChannel = KeyChannel.Any,   // MIDI notes on it play the FM-1's keys; the rest go to the firmware
    val transpose: Int = 0,                        // octaves, -2..2
    val keyNotesToFirmware: Boolean = false,       // the notes that played a key also go to the firmware's MIDI in
    val useLearnedMap: Boolean = true,             // MIDI learn's knobs and buttons play (off: kept, their messages flow on)
    val keyTouch: Boolean = true,                  // TOUCH (RemoteFM1 0.3.1+): the FM-1's keys' velocity and pressure
    val touchMode: TouchMode = TouchMode.RELATIVE, // knob drag mode: Relative (detents from touch) or Direct (angular/sweep)
    val expressiveVelocity: Boolean = true,        // Y-position velocity on the on-screen touch keybed (36..127)
    val launchkeyAutoMap: Boolean = true,          // Plug & Play Novation Launchkey MK4 auto-mapping (CC 21..28 -> Macros CC 56..63)
    val launchkeyDawSync: Boolean = true,          // Novation Launchkey MK4 DAW Port RGB LEDs & OLED display sync
    val audioSharingExclusive: Boolean = true,     // Oboe Exclusive low-latency (recommended) vs Shared Android mixer
    val audioBufferBursts: Int = 2,                // Oboe output buffer target in bursts (2..6; higher = safer, lower = faster)
    val velocityCurve: VelocityCurve = VelocityCurve.LINEAR, // Soft / Linear (default) / Hard touch & MIDI curve
    val mpeEnabled: Boolean = false,               // Enable MPE lower-zone routing (ROUTE_MPE) + 48st default when toggled
    val pitchBendSemitones: Int = 2,               // Pitch Bend sensitivity in semitones (±2 default, ±7, ±12, ±24, ±48)
    val liveConcertMode: Boolean = false,          // WakeLock + keep screen on + SustainedPerformance + ADPF + AudioFocus
    val modWheelRangePct: Int = 100,               // Mod Wheel Range 0..200% (default 100%)
) {
    /** rfmc_set_key_touch's flags (RFMC_TOUCH_VEL | RFMC_TOUCH_PRESS) */
    val keyTouchFlags: Int get() = if (keyTouch) 3 else 0

    /** notes play keys at all (the old on/off) */
    val notesPlayKeys: Boolean get() = keyChannel != KeyChannel.Off

    /** iOS's dictionary (notesPlayKeys too, for an older build reading it) */
    fun toJson(): String = JSONObject()
        .put("keyChannel", keyChannel.engineValue).put("notesPlayKeys", notesPlayKeys).put("transpose", transpose)
        .put("keyNotesToFirmware", keyNotesToFirmware).put("useLearnedMap", useLearnedMap).put("keyTouch", keyTouch)
        .put("touchMode", touchMode.raw).put("expressiveVelocity", expressiveVelocity)
        .put("launchkeyAutoMap", launchkeyAutoMap)
        .put("launchkeyDawSync", launchkeyDawSync)
        .put("audioSharingExclusive", audioSharingExclusive)
        .put("audioBufferBursts", audioBufferBursts.coerceIn(2, 6))
        .put("velocityCurve", velocityCurve.raw)
        .put("mpeEnabled", mpeEnabled)
        .put("pitchBendSemitones", sanitizePitchBendSemitones(pitchBendSemitones))
        .put("liveConcertMode", liveConcertMode)
        .put("modWheelRangePct", modWheelRangePct.coerceIn(0, 200))
        .toString()

    companion object {
        const val PREFS_KEY = "rfm1.midiSettings"
        val PITCH_BEND_OPTIONS = listOf(2, 7, 12, 24, 48)
        val MOD_WHEEL_RANGE_OPTIONS = listOf(0, 50, 100, 150, 200)

        fun sanitizePitchBendSemitones(semi: Int): Int =
            if (semi in PITCH_BEND_OPTIONS) semi else semi.coerceIn(1, 48)

        fun fromJson(s: String?): MidiSettings {
            val d = runCatching { JSONObject(s ?: "") }.getOrNull() ?: return MidiSettings()
            val ch = when {
                d.has("keyChannel") -> KeyChannel.of(d.optInt("keyChannel", 0))
                d.has("notesPlayKeys") -> if (d.optBoolean("notesPlayKeys", true)) KeyChannel.Any else KeyChannel.Off
                else -> KeyChannel.Any
            }
            val tm = if (d.has("touchMode")) TouchMode.of(d.optString("touchMode", TouchMode.RELATIVE.raw)) else TouchMode.RELATIVE
            val vc = if (d.has("velocityCurve")) VelocityCurve.of(d.optString("velocityCurve", VelocityCurve.LINEAR.raw)) else VelocityCurve.LINEAR
            return MidiSettings(
                ch,
                d.optInt("transpose", 0).coerceIn(-2, 2),
                d.optBoolean("keyNotesToFirmware", false),
                d.optBoolean("useLearnedMap", true),
                d.optBoolean("keyTouch", true),
                tm,
                d.optBoolean("expressiveVelocity", true),
                d.optBoolean("launchkeyAutoMap", true),
                d.optBoolean("launchkeyDawSync", true),
                d.optBoolean("audioSharingExclusive", true),
                d.optInt("audioBufferBursts", 2).coerceIn(2, 6),
                vc,
                d.optBoolean("mpeEnabled", false),
                sanitizePitchBendSemitones(d.optInt("pitchBendSemitones", 2)),
                d.optBoolean("liveConcertMode", false),
                d.optInt("modWheelRangePct", 100).coerceIn(0, 200),
            )
        }
    }
}
