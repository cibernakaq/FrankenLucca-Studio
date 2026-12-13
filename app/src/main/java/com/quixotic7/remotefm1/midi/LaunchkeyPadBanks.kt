// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Launchkey 49 MK4 Deep Bridge (Batch 2A):
//   - 64-Pad Virtual Matrix (16 physical pads x 4 banks: FX+AT, Ch10 Drums+AT, Skiff 16-Step / 4x4 Scene Matrix,
//     and Quick Recall / Macro Latch / Scale+AT Vault).
//   - Bidirectional Ch 16 (0xBF) DAW button & fader-button LED feedback with per-slot delta cache.
//   - Pure Kotlin (zero Android runtime dependencies) for fast JVM unit testing.
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.ui.faceplate.WorkstationSysEx
import com.quixotic7.remotefm1.ui.theme.Rgb
import com.quixotic7.remotefm1.ui.theme.Theme

/** The 4 virtual 16-pad banks mapped onto the Launchkey MK4's 16 physical pads (64 virtual pads total). */
enum class LaunchkeyPadBank(
    val index: Int,
    val shortTitle: String,
    val bannerLine1: String,
    val bannerLine2: String,
) {
    FX_PUNCH(0, "FX", "PAD 1/4: FX +AT", "HOLD = PUNCH+DEPTH"),
    DRUM_AT(1, "DRUM", "PAD 2/4: DRUMS", "CH10 + POLY AT"),
    SKIFF_OR_SCENE(2, "SKIFF", "PAD 3/4: SKIFF", "16-STEP + SCENE"),
    RECALL_MACROS_SCALE(3, "Q/MAC", "PAD 4/4: VAULT", "Q1-4 M1-4 SCALE+AT");

    companion object {
        fun fromIndex(index: Int): LaunchkeyPadBank =
            entries[index.coerceIn(0, entries.lastIndex)]
    }
}

/** Semantic action produced by [LaunchkeyPadBankController] for routing by the MIDI host. */
sealed class LaunchkeyPadAction {
    data class FirmwareSysEx(val bytes: ByteArray) : LaunchkeyPadAction() {
        override fun equals(other: Any?): Boolean =
            other is FirmwareSysEx && bytes.contentEquals(other.bytes)

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    data class EngineMidi(val bytes: ByteArray) : LaunchkeyPadAction() {
        override fun equals(other: Any?): Boolean =
            other is EngineMidi && bytes.contentEquals(other.bytes)

        override fun hashCode(): Int = bytes.contentHashCode()
    }

    data class OledFlash(val line1: String, val line2: String) : LaunchkeyPadAction()

    data object RequestBankSync : LaunchkeyPadAction()

    data class MacroToggle(val macroIndex: Int, val value: Int) : LaunchkeyPadAction()
}

/**
 * Pure-Kotlin state machine for the Launchkey MK4 64-pad virtual matrix (4 pages x 16 pads),
 * pad RGB7 LED rendering, and Ch 16 (`0xBF`) DAW transport / track / mute / compare LED feedback.
 */
class LaunchkeyPadBankController {
    var activeBankIndex: Int = 0
    var page3SceneMode: Boolean = false
    var heldFxPadsMask: Int = 0
    var latchedMacros4Mask: Int = 0
    var activeChordPad: Int = -1

    private var lastScaleRootNote: Int = 60
    private var lastScaleIntervals: IntArray = DEFAULT_SCALE_INTERVALS

    val activeBank: LaunchkeyPadBank
        get() = LaunchkeyPadBank.fromIndex(activeBankIndex)

    /** Steps [activeBankIndex] by [delta] clamped within `0..3` and returns the active [LaunchkeyPadBank]. */
    fun stepBank(delta: Int): LaunchkeyPadBank {
        activeBankIndex = (activeBankIndex + delta).coerceIn(0, LaunchkeyPadBank.entries.lastIndex)
        return activeBank
    }

    /** Alternates Page 3 (`SKIFF_OR_SCENE`) between 16-Step Skiff and 4x4 Scene Matrix, returning the new mode. */
    fun togglePage3SceneMode(): Boolean {
        page3SceneMode = !page3SceneMode
        return page3SceneMode
    }

    /** Computes the MIDI note (`0..127`) for Scale Vault pad [padIndex] (`8..15`). */
    fun noteForScalePad(
        padIndex: Int,
        scaleRootNote: Int = lastScaleRootNote,
        scaleIntervals: IntArray = lastScaleIntervals,
    ): Int {
        val intervals = if (scaleIntervals.isEmpty()) DEFAULT_SCALE_INTERVALS else scaleIntervals
        val offset = (padIndex - 8).coerceAtLeast(0)
        val degree = offset % intervals.size
        val octave = offset / intervals.size
        return (scaleRootNote + intervals[degree] + octave * 12).coerceIn(0, 127)
    }

    /**
     * Handles a DAW pad press/release (`padIndex` in `0..15`) in the currently selected [LaunchkeyPadBank].
     */
    fun onPadNote(
        padIndex: Int,
        down: Boolean,
        velocity: Int,
        shiftHeld: Boolean,
        activeTrack: Int,
        @Suppress("UNUSED_PARAMETER") activeClips: List<Int> = emptyList(),
        scaleRootNote: Int = 60,
        scaleIntervals: IntArray = DEFAULT_SCALE_INTERVALS,
    ): List<LaunchkeyPadAction> {
        if (padIndex !in 0 until LaunchkeyProfile.DAW_PAD_COUNT) return emptyList()
        val trk = activeTrack.coerceIn(0, 7)
        val vel = if (down) velocity.coerceIn(1, 127) else 0

        return when (activeBank) {
            LaunchkeyPadBank.FX_PUNCH -> {
                val bit = 1 shl padIndex
                heldFxPadsMask = if (down) heldFxPadsMask or bit else heldFxPadsMask and bit.inv()
                val sysEx = LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.fxPadHold(padIndex, down))
                if (down) {
                    val fxName = FX_PAD_NAMES[padIndex]
                    listOf(
                        sysEx,
                        LaunchkeyPadAction.OledFlash("FX ${padIndex + 1}: $fxName", "HOLD + AT DEPTH"),
                    )
                } else {
                    listOf(sysEx)
                }
            }

            LaunchkeyPadBank.DRUM_AT -> {
                val note = (36 + padIndex).coerceIn(0, 127)
                val status = (if (down) 0x99 else 0x89).toByte()
                listOf(
                    LaunchkeyPadAction.EngineMidi(
                        byteArrayOf(status, note.toByte(), vel.toByte())
                    )
                )
            }

            LaunchkeyPadBank.SKIFF_OR_SCENE -> {
                if (!down) return emptyList()
                if (!page3SceneMode) {
                    listOf(
                        LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.skiffStep(1, padIndex)),
                        LaunchkeyPadAction.OledFlash("SKIFF STEP", "STEP ${padIndex + 1} TOG"),
                    )
                } else {
                    val sceneTrk = padIndex / 4
                    val col = padIndex % 4
                    listOf(
                        LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.clipLaunch(sceneTrk, col)),
                        LaunchkeyPadAction.OledFlash("SCENE MATRIX", "T${sceneTrk + 1} CLIP ${col + 1}"),
                    )
                }
            }

            LaunchkeyPadBank.RECALL_MACROS_SCALE -> when (padIndex) {
                in 0..3 -> {
                    if (!down) return emptyList()
                    val act = if (shiftHeld) WorkstationSysEx.V090_QR_SAVE else WorkstationSysEx.V090_QR_LOAD
                    val verb = if (shiftHeld) "SAVED" else "LOADED"
                    listOf(
                        LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.quickRecall(act, padIndex)),
                        LaunchkeyPadAction.OledFlash("QUICK RECALL", "$verb Q${padIndex + 1}"),
                    )
                }

                in 4..7 -> {
                    if (!down) return emptyList()
                    val macroIndex = padIndex - 4
                    val bit = 1 shl macroIndex
                    latchedMacros4Mask = latchedMacros4Mask xor bit
                    val on = (latchedMacros4Mask and bit) != 0
                    val value = if (on) 127 else 0
                    val ccBytes = byteArrayOf(
                        (0xB0 or trk).toByte(),
                        (LaunchkeyProfile.MACRO_CC_START + macroIndex).toByte(),
                        value.toByte(),
                    )
                    listOf(
                        LaunchkeyPadAction.EngineMidi(ccBytes),
                        LaunchkeyPadAction.MacroToggle(macroIndex = macroIndex, value = value),
                        LaunchkeyPadAction.OledFlash("MACRO M${macroIndex + 1}", if (on) "LATCH 127" else "OFF 0"),
                    )
                }

                in 8..15 -> {
                    lastScaleRootNote = scaleRootNote
                    lastScaleIntervals = if (scaleIntervals.isEmpty()) DEFAULT_SCALE_INTERVALS else scaleIntervals
                    val note = noteForScalePad(padIndex, scaleRootNote, lastScaleIntervals)
                    activeChordPad = when {
                        down -> padIndex
                        activeChordPad == padIndex -> -1
                        else -> activeChordPad
                    }
                    val status = ((if (down) 0x90 else 0x80) or trk).toByte()
                    listOf(
                        LaunchkeyPadAction.EngineMidi(
                            byteArrayOf(status, note.toByte(), vel.toByte())
                        )
                    )
                }

                else -> emptyList()
            }
        }
    }

    /**
     * Handles Polyphonic Aftertouch pressure (`0..127`) for physical pad [padIndex] (`0..15`).
     */
    fun onPadPolyAftertouch(
        padIndex: Int,
        pressure: Int,
        activeTrack: Int,
        scaleRootNote: Int = lastScaleRootNote,
        scaleIntervals: IntArray = lastScaleIntervals,
    ): List<LaunchkeyPadAction> {
        if (padIndex !in 0 until LaunchkeyProfile.DAW_PAD_COUNT) return emptyList()
        val p7 = pressure.coerceIn(0, 127)
        val trk = activeTrack.coerceIn(0, 7)

        return when (activeBank) {
            LaunchkeyPadBank.FX_PUNCH -> listOf(
                LaunchkeyPadAction.FirmwareSysEx(WorkstationSysEx.fxPadPressure(padIndex, p7))
            )

            LaunchkeyPadBank.DRUM_AT -> listOf(
                LaunchkeyPadAction.EngineMidi(
                    byteArrayOf(0xA9.toByte(), (36 + padIndex).toByte(), p7.toByte())
                )
            )

            LaunchkeyPadBank.SKIFF_OR_SCENE -> emptyList()

            LaunchkeyPadBank.RECALL_MACROS_SCALE -> if (padIndex in 8..15) {
                val note = noteForScalePad(padIndex, scaleRootNote, scaleIntervals)
                listOf(
                    LaunchkeyPadAction.EngineMidi(
                        byteArrayOf((0xA0 or trk).toByte(), note.toByte(), p7.toByte())
                    )
                )
            } else {
                emptyList()
            }
        }
    }

    /**
     * Renders the 16 7-bit RGB pad colors for the active virtual bank.
     */
    fun renderPadColors(
        theme: Theme,
        activeTrack: Int,
        fxActiveMask: Int,
        skiffStepMask16: Int,
        playStep16: Int,
        activeClips: List<Int>,
        quickRecallMask: Int,
    ): List<LaunchkeyProfile.PadRgb7> {
        val track = activeTrack.coerceIn(0, 7)
        val trackAccent = TRACK_ACCENTS[track % TRACK_ACCENTS.size]
        val chassisTint = mixRgb(theme.key, theme.body, 0.45)
        val combinedFxMask = fxActiveMask or heldFxPadsMask

        val out = ArrayList<LaunchkeyProfile.PadRgb7>(LaunchkeyProfile.DAW_PAD_COUNT)
        for (i in 0 until LaunchkeyProfile.DAW_PAD_COUNT) {
            val (rgb, brightness) = when (activeBank) {
                LaunchkeyPadBank.FX_PUNCH -> {
                    val active = (combinedFxMask and (1 shl i)) != 0
                    if (active) {
                        val hot = if (i % 2 == 0) FX_ACTIVE_RED else FX_ACTIVE_AMBER
                        mixRgb(hot, theme.mark, 0.18) to 1.0
                    } else {
                        when (i) {
                            in 0..3 -> mixRgb(theme.led, trackAccent, 0.30) to 0.56
                            in 4..7 -> mixRgb(theme.mark, theme.led, 0.35) to 0.58
                            in 8..11 -> mixRgb(theme.led, chassisTint, 0.25) to 0.48
                            else -> mixRgb(theme.mark, chassisTint, 0.25) to 0.52
                        }
                    }
                }

                LaunchkeyPadBank.DRUM_AT -> when (i) {
                    0 -> mixRgb(DRUM_KICK, theme.mark, 0.18) to 0.98
                    in 1..4 -> mixRgb(DRUM_SNARE, theme.mark, 0.15) to 0.86
                    6, 8, 10 -> mixRgb(DRUM_HAT, theme.led, 0.20) to 0.84
                    13, 15 -> DRUM_CYMBAL to 0.78
                    else -> DRUM_TOM to 0.72
                }

                LaunchkeyPadBank.SKIFF_OR_SCENE -> if (!page3SceneMode) {
                    val isPlayhead = playStep16 in 0..15 && i == playStep16
                    val isStepOn = (skiffStepMask16 and (1 shl i)) != 0
                    when {
                        isPlayhead -> PURE_WHITE to 1.0
                        isStepOn -> trackAccent to 0.94
                        i % 4 == 0 -> mixRgb(trackAccent, chassisTint, 0.55) to 0.28
                        else -> mixRgb(theme.led, chassisTint, 0.65) to 0.14
                    }
                } else {
                    val rowTrk = i / 4
                    val col = i % 4
                    val rowColor = TRACK_ACCENTS[rowTrk]
                    val isClipActive = activeClips.getOrNull(rowTrk) == col
                    when {
                        isClipActive -> mixRgb(rowColor, PURE_WHITE, 0.78) to 1.0
                        rowTrk == track -> rowColor to 0.36
                        else -> rowColor to 0.20
                    }
                }

                LaunchkeyPadBank.RECALL_MACROS_SCALE -> when (i) {
                    in 0..3 -> {
                        val saved = (quickRecallMask and (1 shl i)) != 0
                        if (saved) VAULT_QR_GREEN to 0.96 else mixRgb(VAULT_QR_GREEN, chassisTint, 0.60) to 0.30
                    }

                    in 4..7 -> {
                        val latched = (latchedMacros4Mask and (1 shl (i - 4))) != 0
                        if (latched) VAULT_MACRO_GOLD to 1.0 else mixRgb(VAULT_MACRO_GOLD, chassisTint, 0.55) to 0.30
                    }

                    else -> {
                        val isRoot = i == 8 || i == 15
                        if (isRoot) {
                            mixRgb(VAULT_SCALE_CYAN, PURE_WHITE, 0.55) to 1.0
                        } else {
                            mixRgb(VAULT_SCALE_CYAN, theme.led, 0.30) to 0.68
                        }
                    }
                }
            }
            out.add(LaunchkeyProfile.PadRgb7.fromRgb(rgb, brightness))
        }
        return out
    }

    /**
     * Builds Channel 16 (`0xBF`) CC packets driving Launchkey MK4 transport, workflow, and 9 fader button LEDs.
     * When [cache] (`size >= 16`) is supplied, only packets whose target value changed are returned.
     */
    fun buildDawButtonLedPackets(
        ccMap: LaunchkeyProfile.LaunchkeyDawCcMap,
        playing: Boolean,
        recording: Boolean,
        songLoop: Boolean,
        clickOn: Boolean,
        activeTrack: Int,
        partsOffMask: Int,
        compareShowingA: Boolean,
        cache: IntArray? = null,
    ): List<ByteArray> {
        val out = ArrayList<ByteArray>(DAW_BUTTON_LED_COUNT)
        val trk = activeTrack.coerceIn(0, 7)

        fun emit(slot: Int, cc: Int, value: Int) {
            val v = value.coerceIn(0, 127)
            if (cache != null && slot < cache.size) {
                if (cache[slot] == v) return
                cache[slot] = v
            }
            out.add(byteArrayOf(0xBF.toByte(), (cc and 0x7F).toByte(), v.toByte()))
        }

        emit(0, ccMap.playCc, if (playing) 127 else 24)
        emit(1, ccMap.recordCc, if (recording) 127 else 24)
        emit(2, ccMap.loopCc, if (songLoop) 127 else 24)
        emit(3, ccMap.metronomeCc, if (clickOn) 127 else 24)
        emit(4, ccMap.captureMidiCc, 48)
        emit(5, ccMap.undoCc, 48)

        val bankBase = if (trk >= 4) 4 else 0
        for (i in 0 until LaunchkeyProfile.FADER_COUNT) {
            val cc = ccMap.faderButtonStartCc + i
            val value = when (i) {
                in 0..3 -> if (i == (trk % 4)) 127 else 24
                in 4..7 -> if ((partsOffMask and (1 shl (bankBase + i - 4))) != 0) 12 else 127
                else -> if (compareShowingA) 127 else 32
            }
            emit(6 + i, cc, value)
        }
        return out
    }

    companion object {
        const val DAW_BUTTON_LED_COUNT = 15

        val DEFAULT_SCALE_INTERVALS: IntArray = intArrayOf(0, 2, 4, 5, 7, 9, 11)

        /** Default 16 Punch-In FX short names matching firmware `PF_DEF[0..15]`. */
        val FX_PAD_NAMES: List<String> = listOf(
            "R8", "R16", "R32", "REV",
            "LPF", "HPF", "TAPE", "FRZ",
            "OCT+", "OCT-", "FLG", "PHS",
            "RTHR", "ETHR", "VIB", "DIVE",
        )

        private val PURE_WHITE = Rgb.hex("#FFFFFF")!!
        private val FX_ACTIVE_RED = Rgb.hex("#FF3B30")!!
        private val FX_ACTIVE_AMBER = Rgb.hex("#FF9500")!!

        private val DRUM_KICK = Rgb.hex("#FF5A24")!!
        private val DRUM_SNARE = Rgb.hex("#FBBF24")!!
        private val DRUM_HAT = Rgb.hex("#38BDF8")!!
        private val DRUM_TOM = Rgb.hex("#2DD4BF")!!
        private val DRUM_CYMBAL = Rgb.hex("#EC4899")!!

        private val VAULT_QR_GREEN = Rgb.hex("#22C55E")!!
        private val VAULT_MACRO_GOLD = Rgb.hex("#F59E0B")!!
        private val VAULT_SCALE_CYAN = Rgb.hex("#22D3EE")!!

        private val TRACK_ACCENTS = listOf(
            Rgb.hex("#38BDF8")!!, // T1: Sky Cyan
            Rgb.hex("#FF7A2F")!!, // T2: Warm Orange
            Rgb.hex("#34D399")!!, // T3: Emerald Mint
            Rgb.hex("#C084FC")!!, // T4: Electric Violet
            Rgb.hex("#F472B6")!!, // T5: Rose Pink
            Rgb.hex("#FBBF24")!!, // T6: Amber Gold
            Rgb.hex("#60A5FA")!!, // T7: Cobalt Blue
            Rgb.hex("#A3E635")!!, // T8: Lime Acid
        )

        private fun mixRgb(a: Rgb, b: Rgb, t: Double): Rgb {
            val w = t.coerceIn(0.0, 1.0)
            return Rgb.of(
                a.r + (b.r - a.r) * w,
                a.g + (b.g - a.g) * w,
                a.b + (b.b - a.b) * w,
            )
        }
    }
}
