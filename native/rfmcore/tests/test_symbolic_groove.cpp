// SPDX-License-Identifier: GPL-3.0-only
// Standalone host C++17 unit test for SymbolicGrooveEngine.
// Compile: clang++ -std=c++17 -O2 -Wall -Wextra -I.. ../SymbolicGrooveEngine.cpp test_symbolic_groove.cpp -o test_symbolic_groove.exe
#include "SymbolicGrooveEngine.h"

#include <array>
#include <cassert>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <vector>

namespace {

void testGroove2gAllStylesAndBounds()
{
    rfm::SymbolicGrooveEngine eng;
    constexpr int N = 16;
    std::array<rfm::GrooveStepEvent, N> steps{};
    for (int i = 0; i < N; ++i) {
        if (i % 2 == 0 || i == 3 || i == 7 || i == 11 || i == 15) {
            steps[i].active = true;
            steps[i].note = 60 + (i % 7);
            steps[i].vel = (i % 4 == 0) ? 112 : 90;
            steps[i].accent = (i % 4 == 0);
            steps[i].gate = 1;
        }
    }

    // Strength == 0 must preserve velocities and nudges identically
    std::array<rfm::GrooveHumanizedStep, N> zeroOut{};
    const int zeroAct = eng.humanizeGroove(steps.data(), N, 0, 0, 42u, zeroOut.data());
    assert(zeroAct == 12);
    for (int i = 0; i < N; ++i) {
        if (steps[i].active) {
            assert(zeroOut[i].vel == steps[i].vel);
            assert(zeroOut[i].nudge == steps[i].microTick);
        } else {
            assert(zeroOut[i].vel == 0);
            assert(zeroOut[i].nudge == 0);
        }
    }

    // All 5 styles at strength=85 must stay strictly bounded and deterministic
    std::array<std::array<rfm::GrooveHumanizedStep, N>, rfm::kSymbolicGrooveNumStyles> styleOuts{};
    for (int style = 0; style < rfm::kSymbolicGrooveNumStyles; ++style) {
        std::array<rfm::GrooveHumanizedStep, N> outA{};
        std::array<rfm::GrooveHumanizedStep, N> outB{};
        const int a = eng.humanizeGroove(steps.data(), N, style, 85, 1337u, outA.data());
        const int b = eng.humanizeGroove(steps.data(), N, style, 85, 1337u, outB.data());
        assert(a == 12 && b == 12);

        for (int i = 0; i < N; ++i) {
            assert(outA[i].vel == outB[i].vel);
            assert(outA[i].nudge == outB[i].nudge);
            if (steps[i].active) {
                assert(outA[i].vel >= 1 && outA[i].vel <= 127);
                assert(outA[i].nudge >= -24 && outA[i].nudge <= 24);
                if (style == static_cast<int>(rfm::GrooveStyle::TIGHT_TECHNO)) {
                    assert(std::abs(outA[i].nudge) <= 6);
                }
            } else {
                assert(outA[i].vel == 0);
                assert(outA[i].nudge == 0);
            }
        }
        styleOuts[static_cast<size_t>(style)] = outA;
    }

    // MPC_SWING odd 16th steps must push positively (swing delay)
    assert(styleOuts[0][3].nudge > 0);
    assert(styleOuts[0][7].nudge > 0);
    assert(styleOuts[0][11].nudge > 0);

    // Distinct styles must yield measurably different groove curves
    for (int s1 = 0; s1 < rfm::kSymbolicGrooveNumStyles; ++s1) {
        for (int s2 = s1 + 1; s2 < rfm::kSymbolicGrooveNumStyles; ++s2) {
            int diff = 0;
            for (int i = 0; i < N; ++i) {
                diff += std::abs(styleOuts[s1][i].nudge - styleOuts[s2][i].nudge);
                diff += std::abs(styleOuts[s1][i].vel - styleOuts[s2][i].vel);
            }
            assert(diff > 15);
        }
    }
    std::printf("  [GROOVE2G] 5 styles, bounds [1..127]/[-24..+24], determinism verified\n");
}

void testGrooveArrayWrapperAndExternalWeights()
{
    rfm::SymbolicGrooveEngine eng;
    std::array<int32_t, 64> notes{};
    std::array<int32_t, 64> vels{};
    for (int i = 0; i < 64; ++i) {
        if (i % 3 == 0) {
            notes[i] = 48 + (i % 12);
            vels[i] = 100;
        } else {
            notes[i] = -1;
            vels[i] = 0;
        }
    }
    std::array<int32_t, 64> outVels{};
    std::array<int32_t, 64> outNudges{};
    const int cnt = eng.humanizeGrooveArrays(notes.data(), vels.data(), 64, 1, 90, 99u, outVels.data(), outNudges.data());
    assert(cnt == 22);
    for (int i = 0; i < 64; ++i) {
        if (notes[i] >= 0) {
            assert(outVels[i] >= 1 && outVels[i] <= 127);
            assert(outNudges[i] >= -24 && outNudges[i] <= 24);
        } else {
            assert(outVels[i] == 0 && outNudges[i] == 0);
        }
    }

    // Verify optional external INT8 MLP weights alter MLP output deterministically while respecting bounds
    std::array<int8_t, 16 * 12> extW1{};
    std::array<int8_t, 16> extB1{};
    std::array<int8_t, 4 * 16> extW2{};
    std::array<int8_t, 4> extB2{{32, -32, 24, 16}};
    extW1.fill(40);
    extB1.fill(10);
    extW2.fill(-50);
    rfm::GrooveMlpWeightsView view{extW1.data(), extB1.data(), extW2.data(), extB2.data()};
    eng.setExternalWeights(view);

    std::array<int32_t, 64> extVels{};
    std::array<int32_t, 64> extNudges{};
    const int cnt2 = eng.humanizeGrooveArrays(notes.data(), vels.data(), 64, 1, 90, 99u, extVels.data(), extNudges.data());
    assert(cnt2 == 22);
    int deltaSum = 0;
    for (int i = 0; i < 64; ++i) {
        if (notes[i] >= 0) {
            assert(extVels[i] >= 1 && extVels[i] <= 127);
            assert(extNudges[i] >= -24 && extNudges[i] <= 24);
            deltaSum += std::abs(extVels[i] - outVels[i]) + std::abs(extNudges[i] - outNudges[i]);
        }
    }
    assert(deltaSum > 0);
    std::printf("  [GROOVE2G 64-step + External INT8 MLP] verified (deltaSum=%d)\n", deltaSum);
}

void testInpaintUnmaskedPreservationAndScaleLock()
{
    rfm::SymbolicGrooveEngine eng;
    constexpr int N = 32;
    std::array<int32_t, N> inNotes{};
    std::array<int32_t, N> inVels{};
    for (int i = 0; i < N; ++i) {
        inNotes[i] = -1;
        inVels[i] = 0;
    }
    // Deliberate out-of-scale unmasked steps (e.g. C#4=61, F#4=66) and distinct velocities
    inNotes[0] = 60; inVels[0] = 111;
    inNotes[3] = 61; inVels[3] = 77;
    inNotes[7] = 67; inVels[7] = 93;
    inNotes[24] = 66; inVels[24] = 84;
    inNotes[28] = 64; inVels[28] = 105;

    const int maskStart = 8;
    const int maskEnd = 23;

    // Test every tonal scale (0..14) and multiple root pitch classes
    for (int scaleId = 0; scaleId < rfm::kSymbolicGrooveNumScales; ++scaleId) {
        const int rootPc = (scaleId * 5) % 12;
        const uint16_t mask = rfm::SymbolicGrooveEngine::buildScaleMask(rootPc, scaleId);
        std::array<rfm::InpaintStepOutput, N> outA{};
        std::array<rfm::InpaintStepOutput, N> outB{};

        const int filledA = eng.inpaintSteps(
            inNotes.data(), inVels.data(), N,
            maskStart, maskEnd, rootPc, scaleId, 75, 80, 2026u, outA.data());
        const int filledB = eng.inpaintSteps(
            inNotes.data(), inVels.data(), N,
            maskStart, maskEnd, rootPc, scaleId, 75, 80, 2026u, outB.data());

        assert(filledA == filledB);
        assert(filledA >= 4);

        for (int i = 0; i < N; ++i) {
            assert(outA[i].note == outB[i].note);
            assert(outA[i].vel == outB[i].vel);
            assert(outA[i].flags == outB[i].flags);

            if (i < maskStart || i > maskEnd) {
                // Bit-for-bit unmasked preservation
                assert(outA[i].note == inNotes[i]);
                assert(outA[i].vel == inVels[i]);
                assert((outA[i].flags & rfm::kStepFlagInpainted) == 0u);
            } else {
                assert((outA[i].flags & rfm::kStepFlagInpainted) != 0u);
                if ((outA[i].flags & rfm::kStepFlagActive) != 0u) {
                    assert(outA[i].note >= rfm::kSymbolicGrooveMinMidi && outA[i].note <= rfm::kSymbolicGrooveMaxMidi);
                    assert(outA[i].vel >= 1 && outA[i].vel <= 127);
                    if (rfm::SymbolicGrooveEngine::isTonalScale(scaleId)) {
                        const int pc = outA[i].note % 12;
                        assert((mask & (1u << pc)) != 0u);
                    }
                } else {
                    assert(outA[i].note == -1);
                    assert(outA[i].vel == 0);
                }
            }
        }
    }

    // Verify density scaling (low vs high)
    std::array<rfm::InpaintStepOutput, N> lowOut{};
    std::array<rfm::InpaintStepOutput, N> highOut{};
    const int lowFilled = eng.inpaintSteps(inNotes.data(), inVels.data(), N, 0, 15, 0, 0, 15, 75, 77u, lowOut.data());
    const int highFilled = eng.inpaintSteps(inNotes.data(), inVels.data(), N, 0, 15, 0, 0, 95, 75, 77u, highOut.data());
    assert(lowFilled >= 1 && highFilled > lowFilled);
    std::printf("  [INPAINT] 16 scales, bit-for-bit unmasked preservation, density (%d -> %d notes) verified\n",
                lowFilled, highFilled);
}

} // namespace

int main()
{
    std::setvbuf(stdout, nullptr, _IONBF, 0);
    std::printf("Running SymbolicGrooveEngine C++ unit tests...\n");
    testGroove2gAllStylesAndBounds();
    testGrooveArrayWrapperAndExternalWeights();
    testInpaintUnmaskedPreservationAndScaleLock();
    std::printf("ALL SymbolicGrooveEngine TESTS PASSED.\n");
    return 0;
}
