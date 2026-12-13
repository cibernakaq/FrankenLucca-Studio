// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Dedicated JNI bridge for Sound Lab > AI SEQ (SymbolicGrooveEngine).
// Intentionally isolated from rfm_v100_jni.cpp and rfm_audio_midi_jni.cpp.
#include <jni.h>

#include <algorithm>
#include <array>
#include <cstdint>
#include <vector>

#include "SymbolicGrooveEngine.h"

namespace {

const rfm::SymbolicGrooveEngine &sharedGrooveEngine()
{
    static const rfm::SymbolicGrooveEngine instance;
    return instance;
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_quixotic7_remotefm1_ai_SymbolicGrooveBridge_nativeHumanizeGroove(
    JNIEnv *env,
    jclass,
    jintArray notes,
    jintArray vels,
    jint style,
    jint strength,
    jint seed,
    jintArray outVels,
    jintArray outNudges)
{
    if (!env || !notes || !vels || !outVels || !outNudges) return -1;

    const jsize nNotes = env->GetArrayLength(notes);
    const jsize nVels = env->GetArrayLength(vels);
    const jsize nOutVels = env->GetArrayLength(outVels);
    const jsize nOutNudges = env->GetArrayLength(outNudges);
    const jsize minLen = std::min({nNotes, nVels, nOutVels, nOutNudges});
    const int count = static_cast<int>(std::min<jsize>(minLen, rfm::kSymbolicGrooveMaxSteps));
    if (count <= 0) return 0;

    std::vector<jint> inNotes(static_cast<size_t>(count));
    std::vector<jint> inVels(static_cast<size_t>(count));
    env->GetIntArrayRegion(notes, 0, count, inNotes.data());
    env->GetIntArrayRegion(vels, 0, count, inVels.data());

    std::vector<int32_t> cNotes(static_cast<size_t>(count));
    std::vector<int32_t> cVels(static_cast<size_t>(count));
    for (int i = 0; i < count; ++i) {
        cNotes[static_cast<size_t>(i)] = static_cast<int32_t>(inNotes[static_cast<size_t>(i)]);
        cVels[static_cast<size_t>(i)] = static_cast<int32_t>(inVels[static_cast<size_t>(i)]);
    }

    std::vector<int32_t> cOutVels(static_cast<size_t>(count), 0);
    std::vector<int32_t> cOutNudges(static_cast<size_t>(count), 0);

    const int activeCount = sharedGrooveEngine().humanizeGrooveArrays(
        cNotes.data(),
        cVels.data(),
        count,
        static_cast<int>(style),
        static_cast<int>(strength),
        static_cast<uint32_t>(seed),
        cOutVels.data(),
        cOutNudges.data());

    std::vector<jint> jOutVels(static_cast<size_t>(count));
    std::vector<jint> jOutNudges(static_cast<size_t>(count));
    for (int i = 0; i < count; ++i) {
        jOutVels[static_cast<size_t>(i)] = static_cast<jint>(cOutVels[static_cast<size_t>(i)]);
        jOutNudges[static_cast<size_t>(i)] = static_cast<jint>(cOutNudges[static_cast<size_t>(i)]);
    }

    env->SetIntArrayRegion(outVels, 0, count, jOutVels.data());
    env->SetIntArrayRegion(outNudges, 0, count, jOutNudges.data());
    return static_cast<jint>(activeCount);
}

JNIEXPORT jint JNICALL
Java_com_quixotic7_remotefm1_ai_SymbolicGrooveBridge_nativeInpaintSteps(
    JNIEnv *env,
    jclass,
    jintArray inNotes,
    jintArray inVels,
    jint maskStart,
    jint maskEnd,
    jint rootPc,
    jint scaleId,
    jint density,
    jint seed,
    jintArray outNotes,
    jintArray outVels,
    jintArray outFlags)
{
    if (!env || !inNotes || !inVels || !outNotes || !outVels || !outFlags) return -1;

    const jsize nInN = env->GetArrayLength(inNotes);
    const jsize nInV = env->GetArrayLength(inVels);
    const jsize nOutN = env->GetArrayLength(outNotes);
    const jsize nOutV = env->GetArrayLength(outVels);
    const jsize nOutF = env->GetArrayLength(outFlags);
    const jsize minLen = std::min({nInN, nInV, nOutN, nOutV, nOutF});
    const int count = static_cast<int>(std::min<jsize>(minLen, rfm::kSymbolicGrooveMaxSteps));
    if (count <= 0) return 0;

    std::vector<jint> jInNotes(static_cast<size_t>(count));
    std::vector<jint> jInVels(static_cast<size_t>(count));
    env->GetIntArrayRegion(inNotes, 0, count, jInNotes.data());
    env->GetIntArrayRegion(inVels, 0, count, jInVels.data());

    std::vector<int32_t> cInNotes(static_cast<size_t>(count));
    std::vector<int32_t> cInVels(static_cast<size_t>(count));
    for (int i = 0; i < count; ++i) {
        cInNotes[static_cast<size_t>(i)] = static_cast<int32_t>(jInNotes[static_cast<size_t>(i)]);
        cInVels[static_cast<size_t>(i)] = static_cast<int32_t>(jInVels[static_cast<size_t>(i)]);
    }

    std::vector<rfm::InpaintStepOutput> cOut(static_cast<size_t>(count));
    const int filledCount = sharedGrooveEngine().inpaintSteps(
        cInNotes.data(),
        cInVels.data(),
        count,
        static_cast<int>(maskStart),
        static_cast<int>(maskEnd),
        static_cast<int>(rootPc),
        static_cast<int>(scaleId),
        static_cast<int>(density),
        75, // default musical voice-leading strength
        static_cast<uint32_t>(seed),
        cOut.data());

    std::vector<jint> jOutNotes(static_cast<size_t>(count));
    std::vector<jint> jOutVels(static_cast<size_t>(count));
    std::vector<jint> jOutFlags(static_cast<size_t>(count));
    for (int i = 0; i < count; ++i) {
        jOutNotes[static_cast<size_t>(i)] = static_cast<jint>(cOut[static_cast<size_t>(i)].note);
        jOutVels[static_cast<size_t>(i)] = static_cast<jint>(cOut[static_cast<size_t>(i)].vel);
        jOutFlags[static_cast<size_t>(i)] = static_cast<jint>(cOut[static_cast<size_t>(i)].flags);
    }

    env->SetIntArrayRegion(outNotes, 0, count, jOutNotes.data());
    env->SetIntArrayRegion(outVels, 0, count, jOutVels.data());
    env->SetIntArrayRegion(outFlags, 0, count, jOutFlags.data());
    return static_cast<jint>(filledCount);
}

} // extern "C"
