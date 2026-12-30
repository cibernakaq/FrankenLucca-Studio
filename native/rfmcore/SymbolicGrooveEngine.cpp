// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
#include "SymbolicGrooveEngine.h"

#ifdef FL_HAS_ORIG_SYMGROOVE
#include "fl_orig/seq/symbolic_groove_kernel.h"
#endif

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdlib>

namespace rfm {

namespace {

constexpr int32_t clampI32(int32_t v, int32_t lo, int32_t hi) noexcept
{
    return (v < lo) ? lo : ((v > hi) ? hi : v);
}

constexpr uint32_t mixHash32(uint32_t x) noexcept
{
    x ^= x >> 16;
    x *= 0x7FEB352Du;
    x ^= x >> 15;
    x *= 0x846CA68Bu;
    x ^= x >> 16;
    return x;
}

inline int8_t hashToQ8(uint32_t seed, int32_t a, int32_t b, int32_t c) noexcept
{
    const uint32_t h = mixHash32(
        seed ^ (static_cast<uint32_t>(a) * 0x9E3779B9u) ^
        (static_cast<uint32_t>(b) * 0x85EBCA6Bu) ^
        (static_cast<uint32_t>(c) * 0xC2B2AE35u));
    const int32_t signedByte = static_cast<int32_t>(h & 0xFFu) - 128;
    return static_cast<int8_t>(clampI32(signedByte, -127, 127));
}

// 16 scale masks relative to C (root = 0):
// 0..7 match PadScale in PerformanceSurfaces.kt 1:1.
constexpr std::array<uint16_t, kSymbolicGrooveNumScales> kScaleBitmasks = {{
    0b101010110101u, // 0: MAJOR       [0,2,4,5,7,9,11]
    0b010110101101u, // 1: MINOR       [0,2,3,5,7,8,10]
    0b011010101101u, // 2: DORIAN      [0,2,3,5,7,9,10]
    0b010110101011u, // 3: PHRYGIAN    [0,1,3,5,7,8,10]
    0b101011010101u, // 4: LYDIAN      [0,2,4,6,7,9,11]
    0b011010110101u, // 5: MIXOLYDIAN  [0,2,4,5,7,9,10]
    0b100110101101u, // 6: HARM_MINOR  [0,2,3,5,7,8,11]
    0b010010101001u, // 7: PENT_MINOR  [0,3,5,7,10]
    0b001010010101u, // 8: PENT_MAJOR  [0,2,4,7,9]
    0b101010101101u, // 9: MEL_MINOR   [0,2,3,5,7,9,11]
    0b010011101001u, // 10: BLUES      [0,3,5,6,7,10]
    0b000110001101u, // 11: HIRAJOSHI  [0,2,3,7,8]
    0b010110110011u, // 12: PHRYG_DOM  [0,1,4,5,7,8,10]
    0b010101010101u, // 13: WHOLE_TONE [0,2,4,6,8,10]
    0b011011011011u, // 14: OCTATONIC  [0,1,3,4,6,7,9,10]
    0b111111111111u, // 15: CHROMATIC  [0..11]
}};

// Built-in deterministic INT8 quantized MLP weights [16 x 12] + [16] -> [4 x 16] + [4]
constexpr int kInDim = GrooveMlpWeightsView::kInputDim;
constexpr int kHidDim = GrooveMlpWeightsView::kHiddenDim;
constexpr int kOutDim = GrooveMlpWeightsView::kOutputDim;

constexpr std::array<int8_t, kHidDim * kInDim> makeDefaultW1() noexcept
{
    std::array<int8_t, kHidDim * kInDim> w{};
    for (int j = 0; j < kHidDim; ++j) {
        for (int i = 0; i < kInDim; ++i) {
            const uint32_t s = mixHash32(0xA511E9B3u ^ static_cast<uint32_t>(j * 31 + i * 17));
            int32_t val = static_cast<int32_t>((s % 161u)) - 80; // [-80, +80]
            if ((j % 4) == (i % 4)) {
                val = (val >= 0) ? (val + 28) : (val - 28);
            }
            w[static_cast<size_t>(j * kInDim + i)] = static_cast<int8_t>(clampI32(val, -127, 127));
        }
    }
    return w;
}

constexpr std::array<int8_t, kHidDim> makeDefaultB1() noexcept
{
    std::array<int8_t, kHidDim> b{};
    for (int j = 0; j < kHidDim; ++j) {
        b[static_cast<size_t>(j)] = static_cast<int8_t>((j % 3 == 0) ? 18 : ((j % 2 == 0) ? 6 : -8));
    }
    return b;
}

constexpr std::array<int8_t, kOutDim * kHidDim> makeDefaultW2() noexcept
{
    std::array<int8_t, kOutDim * kHidDim> w{};
    for (int k = 0; k < kOutDim; ++k) {
        for (int j = 0; j < kHidDim; ++j) {
            const uint32_t s = mixHash32(0x3C6EF372u ^ static_cast<uint32_t>(k * 43 + j * 13));
            const int32_t sign = (((j + k) & 1) == 0) ? 1 : -1;
            const int32_t mag = 24 + static_cast<int32_t>(s % 72u);
            w[static_cast<size_t>(k * kHidDim + j)] = static_cast<int8_t>(clampI32(sign * mag, -127, 127));
        }
    }
    return w;
}

constexpr std::array<int8_t, kOutDim> makeDefaultB2() noexcept
{
    return {{0, 0, 8, 12}};
}

constexpr auto kDefaultW1 = makeDefaultW1();
constexpr auto kDefaultB1 = makeDefaultB1();
constexpr auto kDefaultW2 = makeDefaultW2();
constexpr auto kDefaultB2 = makeDefaultB2();

// Style-specific 16-step swing micro-tick templates (in ticks, scaled at strength=100, clamped -24..24)
constexpr std::array<std::array<int8_t, 16>, kSymbolicGrooveNumStyles> kStyleSwingTicks = {{
    // 0: MPC_SWING (classic 58-62% 16th swing: odd 16ths pushed late)
    {{0, 14, 2, 16, 0, 14, 2, 15, 0, 14, 2, 16, 0, 14, 2, 15}},
    // 1: NEO_SOUL (Dilla behind-the-beat pocket on backbeats & 16th subdivisions)
    {{0, 18, 6, 15, 10, 17, 5, 19, 0, 16, 7, 14, 11, 18, 6, 20}},
    // 2: JAZZ_RUBATO (breathing phrase rubato push/pull across the bar)
    {{-4, 10, -2, 12, 4, 14, 6, 8, -3, 9, -5, 11, 5, 13, 3, -6}},
    // 3: TIGHT_TECHNO (micro-precision grid, subtle offbeat lock within +/-4 ticks)
    {{0, 2, -1, 3, 0, 2, -1, 3, 0, 2, -1, 3, 0, 2, -1, 4}},
    // 4: BRAZILIAN_GINGA (syncopated anticipation before beat 2 & 4, lively 16th lilt)
    {{0, 9, -4, -12, 3, 11, -3, -10, 0, 8, -5, -13, 4, 10, -4, -11}},
}};

// Style-specific 16-step velocity accent delta curves (scaled at strength=100)
constexpr std::array<std::array<int8_t, 16>, kSymbolicGrooveNumStyles> kStyleAccentCurve = {{
    // 0: MPC_SWING
    {{14, -14, 4, -10, 10, -12, 6, -8, 12, -14, 4, -10, 11, -12, 7, -6}},
    // 1: NEO_SOUL
    {{12, -22, -4, -16, 16, -20, -2, -18, 10, -22, -4, -14, 18, -19, 2, -16}},
    // 2: JAZZ_RUBATO
    {{10, -10, 8, -6, 6, -8, 12, -4, 9, -11, 7, -5, 8, -7, 14, -3}},
    // 3: TIGHT_TECHNO
    {{16, -6, 12, -4, 14, -6, 12, -2, 16, -6, 12, -4, 14, -5, 13, 4}},
    // 4: BRAZILIAN_GINGA
    {{14, -12, 6, 15, -4, -14, 10, -8, 12, -12, 8, 16, -4, -10, 12, 8}},
}};

// Metric salience prior (0..100) per 16th step for INPAINT rhythm filling
constexpr std::array<uint8_t, 16> kMetricSalience = {{
    100, 32, 68, 44, 86, 34, 72, 48, 92, 30, 66, 46, 84, 36, 74, 54,
}};

constexpr int8_t kStyleEmbedSin[kSymbolicGrooveNumStyles] = {0, 74, 120, -74, -120};
constexpr int8_t kStyleEmbedCos[kSymbolicGrooveNumStyles] = {127, 103, -40, 103, -40};

} // namespace

void SymbolicGrooveEngine::setExternalWeights(const GrooveMlpWeightsView &weights) noexcept
{
    externalWeights_ = weights;
}

uint16_t SymbolicGrooveEngine::buildScaleMask(int rootPc, int scaleId) noexcept
{
    const int r = ((rootPc % 12) + 12) % 12;
    const int sid = clampI32(scaleId, 0, kSymbolicGrooveNumScales - 1);
    const uint16_t base = kScaleBitmasks[static_cast<size_t>(sid)];
    uint16_t rotated = 0;
    for (int pc = 0; pc < 12; ++pc) {
        if ((base & (1u << pc)) != 0u) {
            rotated |= static_cast<uint16_t>(1u << ((pc + r) % 12));
        }
    }
    return rotated;
}

bool SymbolicGrooveEngine::isTonalScale(int scaleId) noexcept
{
    const int sid = clampI32(scaleId, 0, kSymbolicGrooveNumScales - 1);
    return kScaleBitmasks[static_cast<size_t>(sid)] != 0b111111111111u;
}

int32_t SymbolicGrooveEngine::snapNoteToScale(int32_t rawMidi, int rootPc, int scaleId) noexcept
{
    const int32_t clamped = clampI32(rawMidi, kSymbolicGrooveMinMidi, kSymbolicGrooveMaxMidi);
#ifdef FL_HAS_ORIG_SYMGROOVE
    const int sid = clampI32(scaleId, 0, kSymbolicGrooveNumScales - 1);
    const uint16_t rawMask = kScaleBitmasks[static_cast<size_t>(sid)];
    const int root = ((rootPc % 12) + 12) % 12;
    const uint8_t snapped = fl_sg_snap_mask(clamped, static_cast<uint8_t>(root), rawMask);
    return clampI32(static_cast<int32_t>(snapped), kSymbolicGrooveMinMidi, kSymbolicGrooveMaxMidi);
#else
    const uint16_t mask = buildScaleMask(rootPc, scaleId);
    if ((mask & (1u << (clamped % 12))) != 0u) {
        return clamped;
    }

    int32_t bestNote = clamped;
    int32_t bestDist = 999;
    for (int32_t d = 1; d <= 12; ++d) {
        const int32_t down = clamped - d;
        const int32_t up = clamped + d;
        const bool downValid = (down >= kSymbolicGrooveMinMidi) && ((mask & (1u << (down % 12))) != 0u);
        const bool upValid = (up <= kSymbolicGrooveMaxMidi) && ((mask & (1u << (up % 12))) != 0u);
        if (downValid && upValid) {
            // Tie-break gently toward middle register (MIDI 60)
            bestNote = (std::abs(down - 60) <= std::abs(up - 60)) ? down : up;
            bestDist = d;
            break;
        }
        if (downValid) {
            bestNote = down;
            bestDist = d;
            break;
        }
        if (upValid) {
            bestNote = up;
            bestDist = d;
            break;
        }
    }
    (void)bestDist;
    return clampI32(bestNote, kSymbolicGrooveMinMidi, kSymbolicGrooveMaxMidi);
#endif
}

void SymbolicGrooveEngine::runInt8Mlp(
    const int8_t features[GrooveMlpWeightsView::kInputDim],
    int8_t outScores[GrooveMlpWeightsView::kOutputDim]) const noexcept
{
    const bool useExt = externalWeights_.isValid();
    const int8_t *w1 = useExt ? externalWeights_.w1 : kDefaultW1.data();
    const int8_t *b1 = useExt ? externalWeights_.b1 : kDefaultB1.data();
    const int8_t *w2 = useExt ? externalWeights_.w2 : kDefaultW2.data();
    const int8_t *b2 = useExt ? externalWeights_.b2 : kDefaultB2.data();

    int8_t hidden[kHidDim]{};
    for (int j = 0; j < kHidDim; ++j) {
        int32_t acc = static_cast<int32_t>(b1[j]) << 6;
        const int8_t *row = w1 + j * kInDim;
        for (int i = 0; i < kInDim; ++i) {
            acc += static_cast<int32_t>(row[i]) * static_cast<int32_t>(features[i]);
        }
        // ReLU + INT8 requantization
        const int32_t q = acc >> 7;
        hidden[j] = static_cast<int8_t>(clampI32(q, 0, 127));
    }

    for (int k = 0; k < kOutDim; ++k) {
        int32_t acc = static_cast<int32_t>(b2[k]) << 6;
        const int8_t *row = w2 + k * kHidDim;
        for (int j = 0; j < kHidDim; ++j) {
            acc += static_cast<int32_t>(row[j]) * static_cast<int32_t>(hidden[j]);
        }
        const int32_t q = acc >> 7;
        outScores[k] = static_cast<int8_t>(clampI32(q, -127, 127));
    }
}

int SymbolicGrooveEngine::humanizeGroove(
    const GrooveStepEvent *steps,
    int count,
    int style,
    int strength,
    uint32_t seed,
    GrooveHumanizedStep *outSteps) const
{
    if (!steps || !outSteps || count <= 0) return 0;
    const int n = clampI32(count, 0, kSymbolicGrooveMaxSteps);
    const int st = clampI32(style, 0, kSymbolicGrooveNumStyles - 1);
    const int str = clampI32(strength, 0, 100);

    int activeCount = 0;
    int32_t prevActiveNote = 60;

    for (int i = 0; i < n; ++i) {
        const GrooveStepEvent &ev = steps[i];
        GrooveHumanizedStep &out = outSteps[i];
        if (!ev.active || ev.note < 0 || ev.vel <= 0) {
            out = GrooveHumanizedStep{};
            continue;
        }

        activeCount++;
        const int step16 = i & 15;
        const int32_t baseVel = clampI32(ev.vel, 1, 127);
        const int32_t baseTick = clampI32(ev.microTick, -24, 24);
        const int32_t note = clampI32(ev.note, 0, 127);

        int8_t feat[kInDim]{};
        feat[0] = static_cast<int8_t>(step16 * 16 - 120);
        feat[1] = static_cast<int8_t>((step16 & 1) ? 127 : -127);
        feat[2] = static_cast<int8_t>(((step16 & 3) == 0) ? 127 : (((step16 & 3) == 2) ? 48 : -96));
        feat[3] = static_cast<int8_t>(((step16 & 7) == 0) ? 127 : -64);
        feat[4] = kStyleEmbedSin[st];
        feat[5] = kStyleEmbedCos[st];
        feat[6] = static_cast<int8_t>(clampI32((baseVel - 64) * 2, -127, 127));
        feat[7] = static_cast<int8_t>(clampI32((note % 12) * 21 - 115, -127, 127));
        feat[8] = static_cast<int8_t>(ev.accent ? 96 : (ev.slide ? 32 : -40));
        feat[9] = static_cast<int8_t>(clampI32((note - prevActiveNote) * 6, -127, 127));
        feat[10] = hashToQ8(seed, i, st, 1);
        feat[11] = hashToQ8(seed, i, note, 2);

        int8_t scores[kOutDim]{};
        runInt8Mlp(feat, scores);

        const int32_t swingBase = static_cast<int32_t>(kStyleSwingTicks[static_cast<size_t>(st)][static_cast<size_t>(step16)]);
        const int32_t accentBase = static_cast<int32_t>(kStyleAccentCurve[static_cast<size_t>(st)][static_cast<size_t>(step16)]);

        // Scale micro-timing jitter and velocity deltas by style character
        const int32_t jitterTicks = (st == static_cast<int>(GrooveStyle::TIGHT_TECHNO))
            ? (scores[1] / 64) // +/-1 tick max extra jitter
            : ((st == static_cast<int>(GrooveStyle::JAZZ_RUBATO)) ? (scores[1] / 14) : (scores[1] / 22));

        const int32_t velJitter = (st == static_cast<int>(GrooveStyle::NEO_SOUL))
            ? (scores[0] / 9)
            : (scores[0] / 12);

        const int32_t fullSwing = clampI32(swingBase + jitterTicks, -24, 24);
        const int32_t fullAccent = clampI32(accentBase + velJitter + (ev.accent ? 10 : 0), -32, 32);

        const int32_t scaledNudge = baseTick + ((fullSwing * str + (fullSwing >= 0 ? 50 : -50)) / 100);
        const int32_t scaledVelDelta = (fullAccent * str + (fullAccent >= 0 ? 50 : -50)) / 100;

        out.swingOffset = clampI32((swingBase * str) / 100, -24, 24);
        out.accentCurve = clampI32(scaledVelDelta, -32, 32);
        out.nudge = (str == 0) ? baseTick : clampI32(scaledNudge, -24, 24);
        out.vel = (str == 0) ? baseVel : clampI32(baseVel + scaledVelDelta, 1, 127);
        out.mlpScoreQ8 = scores[2];

        prevActiveNote = note;
    }

    return activeCount;
}

int SymbolicGrooveEngine::humanizeGrooveArrays(
    const int32_t *notes,
    const int32_t *vels,
    int count,
    int style,
    int strength,
    uint32_t seed,
    int32_t *outVels,
    int32_t *outNudges) const
{
    if (!notes || !vels || !outVels || !outNudges || count <= 0) return 0;
    const int n = clampI32(count, 0, kSymbolicGrooveMaxSteps);
    std::array<GrooveStepEvent, kSymbolicGrooveMaxSteps> events{};
    std::array<GrooveHumanizedStep, kSymbolicGrooveMaxSteps> results{};

    for (int i = 0; i < n; ++i) {
        const int32_t note = notes[i];
        const int32_t vel = vels[i];
        if (note >= 0 && note <= 127 && vel > 0) {
            events[static_cast<size_t>(i)].active = true;
            events[static_cast<size_t>(i)].note = note;
            events[static_cast<size_t>(i)].vel = clampI32(vel, 1, 127);
            events[static_cast<size_t>(i)].accent = (vel >= 110);
        }
    }

    const int activeCount = humanizeGroove(events.data(), n, style, strength, seed, results.data());
    for (int i = 0; i < n; ++i) {
        outVels[i] = results[static_cast<size_t>(i)].vel;
        outNudges[i] = results[static_cast<size_t>(i)].nudge;
    }
    return activeCount;
}

int SymbolicGrooveEngine::inpaintSteps(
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
    InpaintStepOutput *outSteps) const
{
    if (!inNotes || !inVels || !outSteps || count <= 0) return 0;
    const int n = clampI32(count, 0, kSymbolicGrooveMaxSteps);
    const int mStart = clampI32(maskStart, 0, n - 1);
    const int mEnd = clampI32(maskEnd, 0, n - 1);
    const int rPc = ((rootPc % 12) + 12) % 12;
    const int sId = clampI32(scaleId, 0, kSymbolicGrooveNumScales - 1);
    const int dens = clampI32(density, 10, 100);
    const int str = clampI32(strength, 0, 100);

    // 1. Preserve ALL steps verbatim first; unmasked steps will NEVER be touched again.
    for (int i = 0; i < n; ++i) {
        outSteps[i].note = inNotes[i];
        outSteps[i].vel = inVels[i];
        const bool isActive = (inNotes[i] >= 0 && inNotes[i] <= 127 && inVels[i] > 0);
        outSteps[i].flags = isActive ? kStepFlagActive : 0u;
    }

    if (mStart > mEnd) {
        return 0;
    }

    // Build ordered scale pitch table across [24, 108]
    const uint16_t scaleMask = buildScaleMask(rPc, sId);
    std::vector<int32_t> scaleNotes;
    scaleNotes.reserve(64);
    for (int32_t midi = kSymbolicGrooveMinMidi; midi <= kSymbolicGrooveMaxMidi; ++midi) {
        if ((scaleMask & (1u << (midi % 12))) != 0u) {
            scaleNotes.push_back(midi);
        }
    }
    if (scaleNotes.empty()) {
        scaleNotes.push_back(60 + rPc);
    }

    auto findScaleIdx = [&](int32_t midi) -> int {
        const int32_t snapped = snapNoteToScale(midi, rPc, sId);
        int bestIdx = 0;
        int bestDiff = 999;
        for (int idx = 0; idx < static_cast<int>(scaleNotes.size()); ++idx) {
            const int diff = std::abs(scaleNotes[static_cast<size_t>(idx)] - snapped);
            if (diff < bestDiff) {
                bestDiff = diff;
                bestIdx = idx;
            }
        }
        return bestIdx;
    };

    // 2. Locate voice-leading anchors around the masked region
    int32_t prevAnchor = -1;
    for (int i = mStart - 1; i >= 0; --i) {
        if (inNotes[i] >= 0 && inNotes[i] <= 127 && inVels[i] > 0) {
            prevAnchor = inNotes[i];
            break;
        }
    }
    int32_t nextAnchor = -1;
    for (int i = mEnd + 1; i < n; ++i) {
        if (inNotes[i] >= 0 && inNotes[i] <= 127 && inVels[i] > 0) {
            nextAnchor = inNotes[i];
            break;
        }
    }

    const int32_t defaultHome = snapNoteToScale(60 + rPc, rPc, sId);
    const int32_t startRef = (prevAnchor >= 0) ? snapNoteToScale(prevAnchor, rPc, sId) :
                             ((nextAnchor >= 0) ? snapNoteToScale(nextAnchor, rPc, sId) : defaultHome);
    const int32_t endRef = (nextAnchor >= 0) ? snapNoteToScale(nextAnchor, rPc, sId) : startRef;

    int cursorScaleIdx = findScaleIdx(startRef);
    const int endScaleIdx = findScaleIdx(endRef);
    const int minAnchorScaleIdx = findScaleIdx(clampI32(startRef - 12, kSymbolicGrooveMinMidi, kSymbolicGrooveMaxMidi));
    const int maxAnchorScaleIdx = findScaleIdx(clampI32(startRef + 12, kSymbolicGrooveMinMidi, kSymbolicGrooveMaxMidi));

    // Find best metric step inside [mStart, mEnd] in case density keeps almost all steps off
    int strongestMaskedStep = mStart;
    int strongestSalience = -1;
    for (int i = mStart; i <= mEnd; ++i) {
        const int sal = static_cast<int>(kMetricSalience[static_cast<size_t>(i & 15)]);
        if (sal > strongestSalience) {
            strongestSalience = sal;
            strongestMaskedStep = i;
        }
    }

    int filledCount = 0;
    const int maskLen = (mEnd - mStart) + 1;

    for (int i = mStart; i <= mEnd; ++i) {
        const int step16 = i & 15;
        const int32_t salience = static_cast<int32_t>(kMetricSalience[static_cast<size_t>(step16)]);

        int8_t feat[kInDim]{};
        feat[0] = static_cast<int8_t>(step16 * 16 - 120);
        feat[1] = static_cast<int8_t>((step16 & 1) ? 127 : -127);
        feat[2] = static_cast<int8_t>(((step16 & 3) == 0) ? 127 : -64);
        feat[3] = static_cast<int8_t>(clampI32((dens - 50) * 2, -127, 127));
        feat[4] = static_cast<int8_t>(clampI32(rPc * 20 - 110, -127, 127));
        feat[5] = static_cast<int8_t>(clampI32(sId * 16 - 120, -127, 127));
        feat[6] = static_cast<int8_t>(clampI32((str - 50) * 2, -127, 127));
        feat[7] = static_cast<int8_t>(clampI32((scaleNotes[static_cast<size_t>(cursorScaleIdx)] - 60) * 4, -127, 127));
        feat[8] = static_cast<int8_t>(clampI32((endScaleIdx - cursorScaleIdx) * 16, -127, 127));
        feat[9] = static_cast<int8_t>(clampI32((salience - 50) * 2, -127, 127));
        feat[10] = hashToQ8(seed, i, sId, rPc + 11);
        feat[11] = hashToQ8(seed ^ 0x517CC1B7u, i, dens, str + 7);

        int8_t scores[kOutDim]{};
        runInt8Mlp(feat, scores);

        // Activation threshold from density (10..100) + metric salience + MLP score[3]
        const int32_t jitter01 = (static_cast<int32_t>(hashToQ8(seed, i, 77, dens)) + 128) * 100 / 256; // 0..99
        const int32_t mlpBoost = static_cast<int32_t>(scores[3]) / 8;                                   // -15..+15
        const int32_t prob = clampI32((dens * 75 + salience * 25) / 100 + mlpBoost, 5, 100);
        bool active = (dens >= 95) || (jitter01 < prob);

        if (!active && i == strongestMaskedStep && filledCount == 0) {
            active = true;
        }
        if (!active && i == mEnd && filledCount == 0) {
            active = true;
        }

        if (!active) {
            outSteps[i].note = -1;
            outSteps[i].vel = 0;
            outSteps[i].flags = kStepFlagInpainted;
            continue;
        }

        // Voice-led scale-degree step (-3..+3 degrees), pulled smoothly toward endRef near maskEnd
        const int32_t rawStepScore = static_cast<int32_t>(scores[1]) + static_cast<int32_t>(feat[10]) / 2;
        int degreeDelta = 0;
        if (rawStepScore > 88) degreeDelta = 3;
        else if (rawStepScore > 46) degreeDelta = 2;
        else if (rawStepScore > 10) degreeDelta = 1;
        else if (rawStepScore < -88) degreeDelta = -3;
        else if (rawStepScore < -46) degreeDelta = -2;
        else if (rawStepScore < -10) degreeDelta = -1;

        // Pull toward endAnchor in second half of masked region
        const int posInMask = i - mStart;
        if (maskLen >= 2 && posInMask * 2 >= maskLen) {
            const int diffToEnd = endScaleIdx - cursorScaleIdx;
            if (diffToEnd > 2 && degreeDelta < 1) degreeDelta = 1;
            else if (diffToEnd < -2 && degreeDelta > -1) degreeDelta = -1;
            else if (i == mEnd && std::abs(diffToEnd) <= 3 && str >= 40) {
                degreeDelta = (diffToEnd > 0) ? 1 : ((diffToEnd < 0) ? -1 : 0);
            }
        }

        // Scale excursion magnitude with strength (0..100)
        if (str < 25) {
            degreeDelta = clampI32(degreeDelta, -1, 1);
        } else if (str < 60) {
            degreeDelta = clampI32(degreeDelta, -2, 2);
        }

        // Anchor beat 1 / downbeats toward chord tones (degrees 0, 2, 4 -> root, 3rd, 5th)
        int nextScaleIdx = clampI32(cursorScaleIdx + degreeDelta, minAnchorScaleIdx, maxAnchorScaleIdx);
        nextScaleIdx = clampI32(nextScaleIdx, 0, static_cast<int>(scaleNotes.size()) - 1);

        const int32_t chosenMidi = clampI32(
            scaleNotes[static_cast<size_t>(nextScaleIdx)],
            kSymbolicGrooveMinMidi,
            kSymbolicGrooveMaxMidi);

        // Coherent rhythmic velocity & accent
        const int32_t velBase = 68 + (salience * 34) / 100 + (static_cast<int32_t>(scores[0]) / 8);
        const int32_t chosenVel = clampI32(velBase, 42, 124);
        const bool isAccent = (salience >= 84 && chosenVel >= 92) || (scores[2] > 60 && chosenVel >= 88);
        const bool isSlide = (filledCount > 0) && (std::abs(nextScaleIdx - cursorScaleIdx) == 1) && (scores[2] > 24) && (str >= 50);

        uint32_t flags = kStepFlagActive | kStepFlagInpainted;
        if (isAccent) flags |= kStepFlagAccent;
        if (isSlide) flags |= kStepFlagSlide;

        outSteps[i].note = chosenMidi;
        outSteps[i].vel = chosenVel;
        outSteps[i].flags = flags;

        cursorScaleIdx = nextScaleIdx;
        filledCount++;
    }

    return filledCount;
}

} // namespace rfm
