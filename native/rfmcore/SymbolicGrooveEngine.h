// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// SymbolicGrooveEngine: Self-contained C++17 quantized INT8 neural groove humanizer (GROOVE2G)
// and scale-aware masked melody/rhythm inpainter (INPAINT) for Sound Lab > AI SEQ.
#pragma once

#include <cstdint>
#include <vector>

namespace rfm {

constexpr int kSymbolicGrooveMaxSteps = 64;
constexpr int kSymbolicGrooveNumStyles = 5;
constexpr int kSymbolicGrooveNumScales = 16;
constexpr int kSymbolicGrooveMinMidi = 24;
constexpr int kSymbolicGrooveMaxMidi = 108;

enum class GrooveStyle : int32_t {
    MPC_SWING = 0,
    NEO_SOUL = 1,
    JAZZ_RUBATO = 2,
    TIGHT_TECHNO = 3,
    BRAZILIAN_GINGA = 4,
};

enum SymbolicStepFlags : uint32_t {
    kStepFlagActive = 1u << 0,
    kStepFlagAccent = 1u << 1,
    kStepFlagSlide = 1u << 2,
    kStepFlagInpainted = 1u << 3,
};

struct GrooveStepEvent {
    bool active = false;
    int32_t note = -1;       // 0..127 when active, < 0 when rest
    int32_t vel = 0;         // 1..127 when active
    bool accent = false;
    bool slide = false;
    int32_t gate = 1;        // 1..4 steps
    int32_t microTick = 0;   // -24..+24 ticks
};

struct GrooveHumanizedStep {
    int32_t vel = 0;         // 1..127 when active, 0 when rest
    int32_t nudge = 0;       // -24..+24 ticks
    int32_t swingOffset = 0; // -24..+24 ticks
    int32_t accentCurve = 0; // -32..+32 velocity delta
    int32_t mlpScoreQ8 = 0;  // -127..+127 INT8 MLP response
};

struct InpaintStepOutput {
    int32_t note = -1;
    int32_t vel = 0;
    uint32_t flags = 0;
};

/** Optional view over INT8 quantized MLP weights (e.g., extracted from a LiteRT tensor buffer). */
struct GrooveMlpWeightsView {
    static constexpr int kInputDim = 12;
    static constexpr int kHiddenDim = 16;
    static constexpr int kOutputDim = 4;

    const int8_t *w1 = nullptr; // [kHiddenDim * kInputDim] = 192 bytes
    const int8_t *b1 = nullptr; // [kHiddenDim] = 16 bytes
    const int8_t *w2 = nullptr; // [kOutputDim * kHiddenDim] = 64 bytes
    const int8_t *b2 = nullptr; // [kOutputDim] = 4 bytes

    bool isValid() const noexcept
    {
        return w1 != nullptr && b1 != nullptr && w2 != nullptr && b2 != nullptr;
    }
};

class SymbolicGrooveEngine {
public:
    SymbolicGrooveEngine() = default;

    /** Installs optional external INT8 MLP weights (pass invalid/empty view to restore built-in weights). */
    void setExternalWeights(const GrooveMlpWeightsView &weights) noexcept;

    /**
     * GROOVE2G: Computes micro-timing nudges (-24..+24 ticks), humanized velocities (1..127),
     * swing offsets, and accent curves for up to 64 steps.
     */
    int humanizeGroove(
        const GrooveStepEvent *steps,
        int count,
        int style,
        int strength,
        uint32_t seed,
        GrooveHumanizedStep *outSteps) const;

    /** Convenience array wrapper matching the JNI signature. */
    int humanizeGrooveArrays(
        const int32_t *notes,
        const int32_t *vels,
        int count,
        int style,
        int strength,
        uint32_t seed,
        int32_t *outVels,
        int32_t *outNudges) const;

    /**
     * INPAINT: Preserves all unmasked steps bit-for-bit and fills ONLY [maskStart, maskEnd]
     * with voice-led, scale-quantized notes (24..108) and rhythmic accents/velocities.
     */
    int inpaintSteps(
        const int32_t *inNotes,
        const int32_t *inVels,
        int count,
        int maskStart,
        int maskEnd,
        int rootPc,
        int scaleId,
        int density,
        int strength,
        uint32_t seed,
        InpaintStepOutput *outSteps) const;

    /** Returns the 12-bit pitch-class mask (bit 0 = rootPc=0 C .. bit 11 = B) for (rootPc, scaleId). */
    static uint16_t buildScaleMask(int rootPc, int scaleId) noexcept;

    /** Returns true when scaleId (0..14) is a strict tonal scale (<12 pitch classes). */
    static bool isTonalScale(int scaleId) noexcept;

    /** Snaps any MIDI note into [24, 108] and the closest pitch matching (rootPc, scaleId). */
    static int32_t snapNoteToScale(int32_t rawMidi, int rootPc, int scaleId) noexcept;

private:
    GrooveMlpWeightsView externalWeights_{};

    void runInt8Mlp(
        const int8_t features[GrooveMlpWeightsView::kInputDim],
        int8_t outScores[GrooveMlpWeightsView::kOutputDim]) const noexcept;
};

} // namespace rfm
