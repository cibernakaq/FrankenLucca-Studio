// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Separate JNI translation unit for Audio-to-MIDI (shared Oboe tap + pYIN tracker + Live MIDI Thru).
// Intentionally isolated from rfm_v100_jni.cpp to avoid merge/ownership conflicts.
#include <jni.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <vector>

#include "AudioToMidiPyin.h"
#include "RFMEngine.h"
#include "RFMOboeInput.h"

namespace {

rfme_t *engineFromHandle(jlong hostHandle)
{
    if (!hostHandle) return nullptr;
    // Host struct in rfm_jni.cpp always has rfme_t *e as its first member.
    return *reinterpret_cast<rfme_t *const *>(hostHandle);
}

rfme_t *engineFromRfmEngineObj(JNIEnv *env, jobject engineObj)
{
    if (!env || !engineObj) return nullptr;
    jclass cls = env->GetObjectClass(engineObj);
    if (!cls) return nullptr;
    jfieldID fid = env->GetFieldID(cls, "handle", "J");
    env->DeleteLocalRef(cls);
    if (!fid) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    const jlong h = env->GetLongField(engineObj, fid);
    return engineFromHandle(h);
}

rfm::AudioToMidiPyin *pyinFromHandle(jlong ptr)
{
    return reinterpret_cast<rfm::AudioToMidiPyin *>(ptr);
}

void writeTelemetry(JNIEnv *env, jfloatArray telemetryOut, const rfm::PyinTelemetry &t)
{
    if (!telemetryOut || env->GetArrayLength(telemetryOut) < 6) return;
    const jfloat vals[6] = {
        t.freqHz,
        t.midiFloat,
        t.cents,
        t.voiced ? 1.0f : 0.0f,
        t.confidence,
        static_cast<jfloat>(t.activeNote),
    };
    env->SetFloatArrayRegion(telemetryOut, 0, 6, vals);
}

jint writeMidiEvents(
    JNIEnv *env,
    rfme_t *engine,
    jboolean sendToEngine,
    const std::vector<rfm::PyinMidiEvent> &events,
    jintArray midiEventsOut)
{
    const jint total = static_cast<jint>(events.size());
    if (sendToEngine && engine) {
        for (const auto &ev : events) {
            const uint8_t msg[3] = {ev.status, ev.d1, ev.d2};
            rfme_midi_in(engine, msg, 3, 1);
        }
    }
    if (midiEventsOut) {
        const jsize cap = env->GetArrayLength(midiEventsOut);
        const jint count = (total < cap) ? total : cap;
        if (count > 0) {
            std::vector<jint> packed(static_cast<size_t>(count));
            for (jint i = 0; i < count; i++) {
                const auto &ev = events[static_cast<size_t>(i)];
                packed[static_cast<size_t>(i)] =
                    static_cast<jint>(ev.status) |
                    (static_cast<jint>(ev.d1) << 8) |
                    (static_cast<jint>(ev.d2) << 16);
            }
            env->SetIntArrayRegion(midiEventsOut, 0, count, packed.data());
        }
        return count;
    }
    return total;
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinCreate(JNIEnv *, jclass)
{
    return reinterpret_cast<jlong>(new rfm::AudioToMidiPyin());
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinDestroy(JNIEnv *, jclass, jlong ptr)
{
    delete pyinFromHandle(ptr);
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinReset(JNIEnv *, jclass, jlong ptr)
{
    if (auto *p = pyinFromHandle(ptr)) p->reset();
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinConfigure(
    JNIEnv *,
    jclass,
    jlong ptr,
    jint sampleRate,
    jint hopSize,
    jint channel,
    jboolean pitchBendEnabled,
    jint scaleMask,
    jfloat gateDb,
    jfloat minNoteMs)
{
    auto *p = pyinFromHandle(ptr);
    if (!p) return;
    rfm::PyinConfig cfg = p->config();
    if (sampleRate > 0) cfg.sampleRate = sampleRate;
    if (hopSize > 0) cfg.hopSize = hopSize;
    cfg.midiChannel = static_cast<uint8_t>(channel & 0x0F);
    cfg.pitchBendEnabled = (pitchBendEnabled == JNI_TRUE);
    cfg.scaleMask = static_cast<uint16_t>(scaleMask & 0x0FFF);
    cfg.gateDb = gateDb;
    cfg.minNoteMs = minNoteMs;
    p->configure(cfg);
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinTapClear(JNIEnv *, jclass)
{
    rfmi_tap_clear();
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinTapAvailable(JNIEnv *, jclass)
{
    return static_cast<jint>(rfmi_tap_available());
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinTapSampleRate(JNIEnv *, jclass)
{
    return static_cast<jint>(rfmi_tap_sample_rate());
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinReadTap(
    JNIEnv *env, jclass, jfloatArray dst, jint maxFrames)
{
    if (!dst || maxFrames <= 0) return 0;
    const jsize len = env->GetArrayLength(dst);
    const uint32_t cap = static_cast<uint32_t>(std::min<jint>(maxFrames, len));
    if (cap == 0) return 0;
    std::vector<float> tmp(cap);
    const uint32_t readN = rfmi_tap_read(tmp.data(), cap);
    if (readN > 0) {
        env->SetFloatArrayRegion(dst, 0, static_cast<jsize>(readN), tmp.data());
    }
    return static_cast<jint>(readN);
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinProcessTap(
    JNIEnv *env,
    jclass,
    jlong ptr,
    jobject rfmEngineObj,
    jboolean sendToEngine,
    jfloatArray telemetryOut,
    jintArray midiEventsOut)
{
    auto *p = pyinFromHandle(ptr);
    if (!p) return 0;

    const int32_t sr = rfmi_tap_sample_rate();
    if (sr > 0 && sr != p->config().sampleRate) {
        rfm::PyinConfig cfg = p->config();
        cfg.sampleRate = sr;
        p->configure(cfg);
    }

    const uint32_t avail = rfmi_tap_available();
    std::vector<rfm::PyinMidiEvent> events;
    if (avail > 0) {
        const uint32_t toRead = std::min<uint32_t>(avail, 4096);
        std::vector<float> buf(toRead);
        const uint32_t got = rfmi_tap_read(buf.data(), toRead);
        if (got > 0) {
            p->process(buf.data(), got, &events);
        }
    }

    writeTelemetry(env, telemetryOut, p->telemetry());
    rfme_t *engine = sendToEngine ? engineFromRfmEngineObj(env, rfmEngineObj) : nullptr;
    return writeMidiEvents(env, engine, sendToEngine, events, midiEventsOut);
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinFlush(
    JNIEnv *env,
    jclass,
    jlong ptr,
    jobject rfmEngineObj,
    jboolean sendToEngine,
    jintArray midiEventsOut)
{
    auto *p = pyinFromHandle(ptr);
    if (!p) return 0;
    std::vector<rfm::PyinMidiEvent> events;
    p->flush(&events);
    rfme_t *engine = sendToEngine ? engineFromRfmEngineObj(env, rfmEngineObj) : nullptr;
    return writeMidiEvents(env, engine, sendToEngine, events, midiEventsOut);
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinProcessPcm(
    JNIEnv *env,
    jclass,
    jlong ptr,
    jfloatArray pcm,
    jint sampleRate)
{
    auto *p = pyinFromHandle(ptr);
    if (!p || !pcm) return;
    const jsize n = env->GetArrayLength(pcm);
    if (n <= 0) return;
    rfm::PyinConfig cfg = p->config();
    if (sampleRate > 0) cfg.sampleRate = sampleRate;
    p->configure(cfg);

    std::vector<float> buf(static_cast<size_t>(n));
    env->GetFloatArrayRegion(pcm, 0, n, buf.data());
    p->process(buf.data(), static_cast<uint32_t>(n), nullptr);
    p->flush(nullptr);
}

// Returns 4 ints/floats packed per recorded note in flat doubleArray: [note, vel, startSec, durSec] * count.
JNIEXPORT jdoubleArray JNICALL Java_com_quixotic7_remotefm1_ai_AudioToMidiNative_nativePyinTakeRecordedNotes(
    JNIEnv *env, jclass, jlong ptr)
{
    auto *p = pyinFromHandle(ptr);
    if (!p) return env->NewDoubleArray(0);
    const auto notes = p->takeRecordedNotes();
    const jsize outLen = static_cast<jsize>(notes.size() * 4);
    jdoubleArray arr = env->NewDoubleArray(outLen);
    if (!arr || outLen == 0) return arr;
    std::vector<jdouble> flat(static_cast<size_t>(outLen));
    for (size_t i = 0; i < notes.size(); i++) {
        flat[i * 4 + 0] = static_cast<jdouble>(notes[i].note);
        flat[i * 4 + 1] = static_cast<jdouble>(notes[i].velocity);
        flat[i * 4 + 2] = static_cast<jdouble>(notes[i].startSec);
        flat[i * 4 + 3] = static_cast<jdouble>(notes[i].durationSec);
    }
    env->SetDoubleArrayRegion(arr, 0, outLen, flat.data());
    return arr;
}

} // extern "C"
