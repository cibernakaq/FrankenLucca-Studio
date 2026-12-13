// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Launchkey MK4 3-Bank Encoder Bridge (PARAM 8 / MACROS 1-8 / BROWSE),
// Capacitive Touch-to-Peek, Browser/Engine/Cat2 Stepper & Context-Aware OLED.
// Pure Kotlin (zero Android runtime dependencies) for direct JVM testing.
package com.quixotic7.remotefm1.midi

import com.quixotic7.remotefm1.preset.Cat2
import com.quixotic7.remotefm1.preset.CatalogPreset
import com.quixotic7.remotefm1.ui.faceplate.FRANKENLUCCA_ENGINES
import kotlin.math.abs

/** Active 8-encoder bank on the Novation Launchkey MK4. */
enum class LaunchkeyEncoderBank(val index: Int, val label: String) {
    PARAM_8(0, "PARAM 8"),
    MACROS(1, "MACROS 1-8"),
    BROWSE(2, "BROWSE"),
}

/** Semantic action emitted by [LaunchkeyEncoderBridge] for encoders, touch-to-peek, and DAW nav buttons. */
sealed class LaunchkeyEncoderAction {
    data class TurnKnob(
        val knobIndex: Int,
        val delta: Int,
        val oledLabel: String,
        val oledValue: String,
    ) : LaunchkeyEncoderAction()

    data class SendMacro(
        val macroIndex: Int,
        val value: Int,
        val oledLabel: String,
        val oledValue: String,
    ) : LaunchkeyEncoderAction()

    data class SelectTrack(val track: Int) : LaunchkeyEncoderAction()

    data class StepCategory(val delta: Int) : LaunchkeyEncoderAction()

    data class StepEngine(val delta: Int) : LaunchkeyEncoderAction()

    data class StepPreset(val delta: Int) : LaunchkeyEncoderAction()

    data class CommitBrowse(val presetId: String?) : LaunchkeyEncoderAction()

    data class ShowOledTemp(val line1: String, val line2: String) : LaunchkeyEncoderAction()

    data class SwitchEncoderBank(val bank: LaunchkeyEncoderBank) : LaunchkeyEncoderAction()
}

/**
 * Stateful 3-bank encoder router (`PARAM 8` <-> `MACROS 1-8` <-> `BROWSE`), capacitive touch-to-peek
 * OLED formatter, and context-aware browser/track/engine navigator for Novation Launchkey MK4.
 */
class LaunchkeyEncoderBridge(
    var browseStepThreshold: Int = DEFAULT_BROWSE_THRESHOLD,
) {
    var bank: LaunchkeyEncoderBank = LaunchkeyEncoderBank.PARAM_8
    val macroValues: IntArray = IntArray(8) { 64 }
    val macroAcc: IntArray = IntArray(8)
    val browseAccumulators: IntArray = IntArray(4)
    var shiftHeld: Boolean = false
    var selectedCat2Index: Int = 0
    val cat2Order: List<Cat2?> = listOf(null) + Cat2.entries.filter { it != Cat2.NONE }
    var activeTrack: Int = 0
    var trackCount: Int = 8

    fun currentCat2(): Cat2? = cat2Order.getOrElse(selectedCat2Index) { null }

    fun currentCat2Label(): String = currentCat2()?.label ?: "ALL"

    fun syncTrack(track: Int) {
        activeTrack = track.coerceIn(0, 7)
    }

    fun syncMacro(macroIndex: Int, value: Int) {
        if (macroIndex in 0..7) {
            macroValues[macroIndex] = value.coerceIn(0, 127)
        }
    }

    /** Cycles `PARAM_8 <-> MACROS <-> BROWSE` cleanly by [delta] steps. */
    fun cycleBank(delta: Int): LaunchkeyEncoderBank {
        if (delta == 0) return bank
        val banks = LaunchkeyEncoderBank.entries
        val next = ((bank.ordinal + delta) % banks.size + banks.size) % banks.size
        bank = banks[next]
        browseAccumulators.fill(0)
        return bank
    }

    /**
     * Routes a turn of Launchkey encoder [knobIndex] (`0..7`) according to the active [bank] and [shiftHeld] state.
     * - When `shiftHeld` or `bank == BROWSE` and `knobIndex in 4..7`, encoders 5..8 act as debounced
     *   Track / Cat2 / Engine / Preset steppers while encoders 1..4 remain free for Cutoff/Res/Env tweaks.
     */
    fun onKnobTurn(
        knobIndex: Int,
        delta: Int,
        value: Int?,
        paramLabel: (Int) -> String? = { null },
    ): List<LaunchkeyEncoderAction> {
        if (knobIndex !in 0..7) return emptyList()
        if (delta == 0 && value == null) return emptyList()

        val inBrowseZone = (shiftHeld || bank == LaunchkeyEncoderBank.BROWSE) && knobIndex in 4..7
        if (inBrowseZone) {
            if (delta == 0) return emptyList()
            val slot = knobIndex - 4
            val threshold = browseStepThreshold.coerceAtLeast(1)
            browseAccumulators[slot] += delta
            if (abs(browseAccumulators[slot]) < threshold) {
                return emptyList()
            }
            val step = if (browseAccumulators[slot] > 0) 1 else -1
            browseAccumulators[slot] = 0
            return when (knobIndex) {
                4 -> {
                    val tc = trackCount.coerceIn(1, 8)
                    activeTrack = ((activeTrack + step) % tc + tc) % tc
                    listOf(LaunchkeyEncoderAction.SelectTrack(activeTrack))
                }
                5 -> {
                    selectedCat2Index = ((selectedCat2Index + step) % cat2Order.size + cat2Order.size) % cat2Order.size
                    listOf(LaunchkeyEncoderAction.StepCategory(step))
                }
                6 -> listOf(LaunchkeyEncoderAction.StepEngine(step))
                7 -> listOf(LaunchkeyEncoderAction.StepPreset(step))
                else -> emptyList()
            }
        }

        if (bank == LaunchkeyEncoderBank.MACROS) {
            val newVal = if (value != null) {
                macroAcc[knobIndex] = 0
                value.coerceIn(0, 127)
            } else {
                val next = (macroValues[knobIndex] + delta * 2).coerceIn(0, 127)
                macroAcc[knobIndex] += delta
                next
            }
            macroValues[knobIndex] = newVal
            val label = LaunchkeyProfile.MACRO_NAMES.getOrElse(knobIndex) { "M${knobIndex + 1}" }
            return listOf(
                LaunchkeyEncoderAction.SendMacro(
                    macroIndex = knobIndex,
                    value = newVal,
                    oledLabel = label,
                    oledValue = "$newVal",
                )
            )
        }

        val label = paramLabel(knobIndex)?.takeIf { it.isNotBlank() } ?: "K${knobIndex + 1}"
        val valText = value?.toString() ?: formattedSigned(delta)
        return listOf(
            LaunchkeyEncoderAction.TurnKnob(
                knobIndex = knobIndex,
                delta = delta,
                oledLabel = label,
                oledValue = valText,
            )
        )
    }

    /**
     * Produces a zero-DSP-mutation OLED temporary peek banner when touching a capacitive Launchkey MK4 fader or encoder.
     */
    fun onTouch(
        kind: TouchControlKind,
        index: Int,
        touched: Boolean,
        paramLabel: (Int) -> String? = { null },
        paramValueText: (Int) -> String? = { null },
        faderLabel: (Int) -> String? = { null },
        faderValueText: (Int) -> String? = { null },
        engineLabel: String = "",
        categoryLabel: String = currentCat2Label(),
        presetLabel: String = "",
    ): LaunchkeyEncoderAction.ShowOledTemp? {
        if (!touched) return null
        return when (kind) {
            TouchControlKind.ENCODER -> {
                if (index !in 0..7) return null
                if ((shiftHeld || bank == LaunchkeyEncoderBank.BROWSE) && index in 4..7) {
                    when (index) {
                        4 -> LaunchkeyEncoderAction.ShowOledTemp("TRACK", "T${activeTrack.coerceIn(0, 7) + 1}")
                        5 -> LaunchkeyEncoderAction.ShowOledTemp("CATEGORY", categoryLabel.ifBlank { currentCat2Label() })
                        6 -> LaunchkeyEncoderAction.ShowOledTemp("ENGINE", engineLabel.ifBlank { "ALL" })
                        7 -> LaunchkeyEncoderAction.ShowOledTemp("PRESET", presetLabel.ifBlank { "BROWSE" })
                        else -> null
                    }
                } else if (bank == LaunchkeyEncoderBank.MACROS) {
                    val label = LaunchkeyProfile.MACRO_NAMES.getOrElse(index) { "M${index + 1}" }
                    LaunchkeyEncoderAction.ShowOledTemp(label, "${macroValues[index]}")
                } else {
                    val label = paramLabel(index)?.takeIf { it.isNotBlank() } ?: "K${index + 1}"
                    val valText = paramValueText(index)?.takeIf { it.isNotBlank() } ?: "TOUCH"
                    LaunchkeyEncoderAction.ShowOledTemp(label, valText)
                }
            }
            TouchControlKind.FADER -> {
                if (index !in 0 until LaunchkeyProfile.FADER_COUNT) return null
                val label = faderLabel(index)?.takeIf { it.isNotBlank() } ?: defaultFaderLabel(index)
                val valText = faderValueText(index)?.takeIf { it.isNotBlank() } ?: "TOUCH"
                LaunchkeyEncoderAction.ShowOledTemp(label, valText)
            }
        }
    }

    /**
     * Context-aware handler for `TRACK_PREV`/`TRACK_NEXT` and `PAGE_UP`/`PAGE_DOWN` across the browser & surface.
     * - `TRACK_PREV`/`TRACK_NEXT`: `StepPreset` when [browserOpen], `StepEngine` when [shiftHeld], else `SelectTrack`.
     * - `PAGE_UP`/`PAGE_DOWN`: `StepCategory` when [browserOpen], `SwitchEncoderBank` when [shiftHeld],
     *   or empty list when the caller should step normal firmware parameter pages.
     */
    fun handleNavForBrowserOrSurface(
        cmd: NavCommand,
        browserOpen: Boolean,
        shiftHeld: Boolean,
    ): List<LaunchkeyEncoderAction> {
        return when (cmd) {
            NavCommand.TRACK_PREV, NavCommand.TRACK_NEXT -> {
                val dir = if (cmd == NavCommand.TRACK_NEXT) 1 else -1
                when {
                    browserOpen -> listOf(LaunchkeyEncoderAction.StepPreset(dir))
                    shiftHeld -> listOf(LaunchkeyEncoderAction.StepEngine(dir))
                    else -> {
                        val tc = trackCount.coerceIn(1, 8)
                        activeTrack = ((activeTrack + dir) % tc + tc) % tc
                        listOf(LaunchkeyEncoderAction.SelectTrack(activeTrack))
                    }
                }
            }
            NavCommand.PAGE_UP, NavCommand.PAGE_DOWN -> {
                val dir = if (cmd == NavCommand.PAGE_DOWN) 1 else -1
                when {
                    browserOpen -> {
                        selectedCat2Index = ((selectedCat2Index + dir) % cat2Order.size + cat2Order.size) % cat2Order.size
                        listOf(LaunchkeyEncoderAction.StepCategory(dir))
                    }
                    shiftHeld -> {
                        val nextBank = cycleBank(dir)
                        listOf(LaunchkeyEncoderAction.SwitchEncoderBank(nextBank))
                    }
                    else -> emptyList()
                }
            }
            else -> emptyList()
        }
    }

    /** Steps across the 70 FrankenLucca engine IDs (`0..69` roster positions) wrapping cleanly. */
    fun stepEngineId(currentEngineId: Int?, delta: Int): Int {
        if (FRANKENLUCCA_ENGINES.isEmpty()) return currentEngineId ?: 0
        val idx = if (currentEngineId == null) 0 else FRANKENLUCCA_ENGINES.indexOfFirst { it.id == currentEngineId }.coerceAtLeast(0)
        val step = if (delta < 0) -1 else 1
        val next = (idx + step + FRANKENLUCCA_ENGINES.size) % FRANKENLUCCA_ENGINES.size
        return FRANKENLUCCA_ENGINES[next].id
    }

    /** Formats a human-friendly 2-line OLED preview pair for a [CatalogPreset]. */
    fun formatBrowseOled(preset: CatalogPreset): Pair<String, String> {
        val line1 = LaunchkeyProfile.sanitizeOledAscii("T${activeTrack.coerceIn(0, 7) + 1} #${preset.engineId} ${preset.engineName}")
        val line2 = LaunchkeyProfile.sanitizeOledAscii(preset.name)
        return line1 to line2
    }

    private fun defaultFaderLabel(index: Int): String = when (index) {
        0 -> "MASTER"
        in 1..4 -> "T$index VOL"
        5 -> "REVERB"
        6 -> "DELAY"
        7 -> "SCENE MIX"
        8 -> "BPM"
        else -> "FADER ${index + 1}"
    }

    private fun formattedSigned(delta: Int): String =
        if (delta > 0) "+$delta" else "$delta"

    companion object {
        const val DEFAULT_BROWSE_THRESHOLD = 2
    }
}
