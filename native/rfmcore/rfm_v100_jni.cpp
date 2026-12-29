// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// JNI bridge for Wave 2B User DSP (.wasm) and Neural Analog Insert (NN-TUBE / NN-TAPE).
#include <jni.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <string>
#include <vector>

#include "RFMEngine.h"
#include "RFMV100.h"
#include "RtNeuralInsert.h"
#include "UserDspWasm.h"

namespace {

rfme_t *engineFromHandle(jlong hostHandle)
{
    if (!hostHandle) return nullptr;
    // Host struct in rfm_jni.cpp always has rfme_t *e as its first member.
    return *reinterpret_cast<rfme_t *const *>(hostHandle);
}

std::string jstr(JNIEnv *env, jstring s)
{
    if (!s) return "";
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string out = c ? c : "";
    if (c) env->ReleaseStringUTFChars(s, c);
    return out;
}

jstring utf(JNIEnv *env, const std::string &s)
{
    return env->NewStringUTF(s.c_str());
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspLoad(
    JNIEnv *env, jclass, jlong p, jstring path)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return utf(env, "null engine");
    char err[512] = {};
    const int ok = rfme_user_dsp_load(e, jstr(env, path).c_str(), err, sizeof(err));
    return utf(env, ok ? "" : (err[0] ? err : "failed to load user dsp"));
}

JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspLoadBytes(
    JNIEnv *env, jclass, jlong p, jbyteArray bytes, jstring label)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return utf(env, "null engine");
    if (!bytes) return utf(env, "null wasm bytes");
    const jsize n = env->GetArrayLength(bytes);
    std::vector<uint8_t> buf((size_t)n);
    env->GetByteArrayRegion(bytes, 0, n, reinterpret_cast<jbyte *>(buf.data()));
    char err[512] = {};
    const int ok = rfme_user_dsp_load_bytes(e, buf.data(), (uint32_t)buf.size(), jstr(env, label).c_str(), err, sizeof(err));
    return utf(env, ok ? "" : (err[0] ? err : "failed to load user dsp bytes"));
}

JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspLoadBytesWithMeta(
    JNIEnv *env, jclass, jlong p, jbyteArray bytes, jstring label, jstring metaJson)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return utf(env, "null engine");
    if (!bytes) return utf(env, "null wasm bytes");
    const jsize n = env->GetArrayLength(bytes);
    std::vector<uint8_t> buf((size_t)n);
    env->GetByteArrayRegion(bytes, 0, n, reinterpret_cast<jbyte *>(buf.data()));
    const std::string lbl = jstr(env, label);
    const std::string meta = jstr(env, metaJson);
    char err[512] = {};
    const int ok = rfme_user_dsp_load_bytes_meta(
        e, buf.data(), (uint32_t)buf.size(),
        lbl.c_str(), meta.empty() ? nullptr : meta.c_str(),
        err, sizeof(err));
    return utf(env, ok ? "" : (err[0] ? err : "failed to load user dsp bytes"));
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspUnload(JNIEnv *, jclass, jlong p)
{
    if (rfme_t *e = engineFromHandle(p)) rfme_user_dsp_unload(e);
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspSetParam(
    JNIEnv *, jclass, jlong p, jint idx, jfloat v01)
{
    if (rfme_t *e = engineFromHandle(p)) rfme_user_dsp_set_param(e, idx, v01);
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspSetBypass(
    JNIEnv *, jclass, jlong p, jboolean bypass)
{
    if (rfme_t *e = engineFromHandle(p)) rfme_user_dsp_set_bypass(e, bypass ? 1 : 0);
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspSetMode(
    JNIEnv *, jclass, jlong p, jint mode)
{
    if (rfme_t *e = engineFromHandle(p)) rfme_user_dsp_set_mode(e, mode);
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspSetMidiConfig(
    JNIEnv *, jclass, jlong p, jint channelMode, jint polyVoices, jfloat dryWet)
{
    if (rfme_t *e = engineFromHandle(p)) {
        rfme_user_dsp_set_midi_config(e, channelMode, polyVoices, dryWet);
    }
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspSetMpeBendRange(
    JNIEnv *, jclass, jlong p, jint semis)
{
    if (rfme_t *e = engineFromHandle(p)) {
        rfme_user_dsp_set_mpe_bend_range(e, semis);
    }
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspSetParamCc(
    JNIEnv *, jclass, jlong p, jint idx, jint cc)
{
    if (rfme_t *e = engineFromHandle(p)) {
        rfme_user_dsp_set_param_cc(e, idx, cc);
    }
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspPushMidi(
    JNIEnv *, jclass, jlong p, jint status, jint d1, jint d2)
{
    if (rfme_t *e = engineFromHandle(p)) {
        rfme_user_dsp_push_midi(e, status, d1, d2);
    }
}

JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeUserDspStatus(JNIEnv *env, jclass, jlong p)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return utf(env, "{\"loaded\":false}");
    char buf[2048] = {};
    rfme_user_dsp_status(e, buf, sizeof(buf));
    return utf(env, buf[0] ? buf : "{\"loaded\":false}");
}

JNIEXPORT void JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeNeuralSet(
    JNIEnv *, jclass, jlong p, jint model, jfloat drive01, jfloat bias01)
{
    if (rfme_t *e = engineFromHandle(p)) rfme_neural_set(e, model, drive01, bias01);
}

// Standalone JNI test helper for UserDspWasm ABI validation + 64-frame execution
JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_dsp_UserDspNative_nativeValidateAndTestWasm(
    JNIEnv *env, jclass, jbyteArray bytes, jfloat param0, jfloat param1)
{
    if (!bytes) return utf(env, "{\"ok\":false,\"error\":\"null bytes\"}");
    const jsize n = env->GetArrayLength(bytes);
    std::vector<uint8_t> buf((size_t)n);
    env->GetByteArrayRegion(bytes, 0, n, reinterpret_cast<jbyte *>(buf.data()));

    rfm::UserDspWasm dsp;
    char err[512] = {};
    if (!dsp.loadBytes(buf.data(), (uint32_t)buf.size(), "test.wasm", err, sizeof(err))) {
        std::string esc;
        for (const char *p = err; *p; ++p) {
            if (*p == '"' || *p == '\\') { esc.push_back('\\'); esc.push_back(*p); }
            else if (*p == '\n') esc += "\\n";
            else if (*p == '\r') esc += "\\r";
            else if ((unsigned char)*p >= 0x20u) esc.push_back(*p);
        }
        return utf(env, std::string("{\"ok\":false,\"error\":\"") + esc + "\"}");
    }
    dsp.setSampleRate(48000);
    dsp.setMode(rfm::UserDspWasm::kModeSynth);
    dsp.setParam(0, param0);
    dsp.setParam(1, param1);
    float L[64] = {};
    float R[64] = {};
    const bool ran = dsp.process(L, R, 64);
    double sumSq = 0.0;
    for (int i = 0; i < 64; i++) {
        sumSq += (double)L[i] * L[i] + (double)R[i] * R[i];
    }
    const double rms = std::sqrt(sumSq / 128.0);
    char out[384];
    std::snprintf(out, sizeof(out),
                  "{\"ok\":%s,\"trapped\":%s,\"hash\":%u,\"rms\":%.6f}",
                  (ran && !dsp.isTrapped()) ? "true" : "false",
                  dsp.isTrapped() ? "true" : "false",
                  dsp.moduleHash(),
                  rms);
    return utf(env, out);
}

// Standalone JNI test helper for Triple-ABI UserDspWasm + MIDI queue + 3-stage output safety
JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_dsp_UserDspNative_nativeTestWasmMidi(
    JNIEnv *env, jclass, jbyteArray bytes, jstring metaJson, jint note, jint velocity, jint pitchBend14, jint cc1, jint frames)
{
    if (!bytes) {
        return utf(env, "{\"ok\":false,\"abi\":-1,\"trapped\":false,\"rms\":0.0,\"peak\":0.0,\"midi_rx\":0,\"last_us\":0,\"error\":\"null bytes\"}");
    }
    const jsize n = env->GetArrayLength(bytes);
    std::vector<uint8_t> buf((size_t)n);
    env->GetByteArrayRegion(bytes, 0, n, reinterpret_cast<jbyte *>(buf.data()));
    const std::string meta = jstr(env, metaJson);

    rfm::UserDspWasm dsp;
    char err[512] = {};
    if (!dsp.loadBytes(buf.data(), (uint32_t)buf.size(), "test_midi.wasm",
                       meta.empty() ? nullptr : meta.c_str(), err, sizeof(err))) {
        std::string esc;
        for (const char *q = err; *q; q++) {
            if (*q == '"' || *q == '\\') esc.push_back('\\');
            if ((unsigned char)*q >= 0x20) esc.push_back(*q);
        }
        std::string out = "{\"ok\":false,\"abi\":-1,\"trapped\":false,\"rms\":0.0,\"peak\":0.0,\"midi_rx\":0,\"last_us\":0,\"error\":\"";
        out += esc;
        out += "\"}";
        return utf(env, out);
    }
    dsp.setSampleRate(48000);
    dsp.setMode(rfm::UserDspWasm::kModeSynth);
    dsp.setPolyVoices(4);
    dsp.setDryWet(1.0f);

    if (note >= 0 && velocity > 0) {
        dsp.pushMidi(0x90, (uint8_t)(note & 0x7F), (uint8_t)(velocity & 0x7F));
    }
    if (pitchBend14 >= 0) {
        dsp.pushMidi(0xE0, (uint8_t)(pitchBend14 & 0x7F), (uint8_t)((pitchBend14 >> 7) & 0x7F));
    }
    if (cc1 >= 0) {
        dsp.pushMidi(0xB0, 1, (uint8_t)(cc1 & 0x7F));
    }

    const int nframes = std::clamp((int)frames, 1, 8192);
    std::vector<float> L((size_t)nframes, 0.0f), R((size_t)nframes, 0.0f);
    const bool ran = dsp.process(L.data(), R.data(), (uint32_t)nframes);
    double sumSq = 0.0;
    float peak = 0.0f;
    for (int i = 0; i < nframes; i++) {
        sumSq += (double)L[i] * L[i] + (double)R[i] * R[i];
        peak = std::max(peak, std::max(std::fabs(L[i]), std::fabs(R[i])));
    }
    const double rms = std::sqrt(sumSq / (2.0 * (double)nframes));
    char out[512];
    std::snprintf(out, sizeof(out),
                  "{\"ok\":%s,\"abi\":%d,\"trapped\":%s,\"rms\":%.6f,\"peak\":%.6f,\"midi_rx\":%u,\"last_us\":%u}",
                  (ran && !dsp.isTrapped()) ? "true" : "false",
                  dsp.abi(),
                  dsp.isTrapped() ? "true" : "false",
                  rms,
                  peak,
                  dsp.midiRxCount(),
                  dsp.lastBlockUs());
    return utf(env, out);
}

// Standalone JNI test helper for RtNeuralInsert ARM64 NEON execution
JNIEXPORT jboolean JNICALL Java_com_quixotic7_remotefm1_dsp_UserDspNative_nativeNeuralProcessBlock(
    JNIEnv *env, jclass, jint model, jfloat drive01, jfloat bias01, jfloatArray left, jfloatArray right)
{
    if (!left) return JNI_FALSE;
    const jsize n = env->GetArrayLength(left);
    if (n <= 0 || (right && env->GetArrayLength(right) < n)) return JNI_FALSE;
    std::vector<float> L((size_t)n), R(right ? (size_t)n : 0);
    env->GetFloatArrayRegion(left, 0, n, L.data());
    if (right) env->GetFloatArrayRegion(right, 0, n, R.data());

    rfm::RtNeuralInsert nn;
    nn.init(48000.0);
    nn.setParams(model, drive01, bias01);
    nn.process(L.data(), right ? R.data() : nullptr, (uint32_t)n);

    env->SetFloatArrayRegion(left, 0, n, L.data());
    if (right) env->SetFloatArrayRegion(right, 0, n, R.data());
    return rfm::RtNeuralInsert::neonAvailable() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeStressBenchRun(
    JNIEnv *env, jclass, jlong p, jint tier)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) {
        return utf(env, "{\"unsupported\":true,\"error\":\"Engine handle is null\"}");
    }
    std::vector<char> out(32768, 0);
    if (rfme_stress_bench_run(e, (int)tier, out.data(), (int)out.size()) && out[0] != '\0') {
        return utf(env, out.data());
    }
    return utf(env, "{\"unsupported\":true,\"error\":\"Core C stress benchmark symbol (rfm1_stress_bench_run) not available on active core.\"}");
}

JNIEXPORT jboolean JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeRaveInjectLatent(
    JNIEnv *env, jclass, jlong p, jint track, jfloatArray latent)
{
    rfme_t *e = engineFromHandle(p);
    if (!e || !latent) return JNI_FALSE;
    const jsize n = env->GetArrayLength(latent);
    if (n <= 0) {
        return rfme_rave_inject_latent(e, (int)track, nullptr, 0) ? JNI_TRUE : JNI_FALSE;
    }
    const jsize count = std::min<jsize>(n, 16);
    std::vector<float> buf((size_t)count);
    env->GetFloatArrayRegion(latent, 0, count, buf.data());
    return rfme_rave_inject_latent(e, (int)track, buf.data(), (int)count) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeRaveInjectSpectral64(
    JNIEnv *env, jclass, jlong p, jint track, jfloatArray h64, jfloatArray n16, jfloat disp)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return JNI_FALSE;
    if (!h64) return rfme_rave_inject_spectral64(e, (int)track, nullptr, nullptr, 0.0f) ? JNI_TRUE : JNI_FALSE;
    float hb[64] = {0}, nb[16] = {0};
    jsize hn = std::min<jsize>(env->GetArrayLength(h64), 64);
    env->GetFloatArrayRegion(h64, 0, hn, hb);
    if (n16) {
        jsize nn = std::min<jsize>(env->GetArrayLength(n16), 16);
        env->GetFloatArrayRegion(n16, 0, nn, nb);
    }
    return rfme_rave_inject_spectral64(e, (int)track, hb, n16 ? nb : nullptr, (float)disp) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeNwdfInjectProfile(
    JNIEnv *env, jclass, jlong p, jint track, jfloatArray prof)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return JNI_FALSE;
    if (!prof) return rfme_nwdf_inject_profile(e, (int)track, nullptr, 0) ? JNI_TRUE : JNI_FALSE;
    jsize n = std::min<jsize>(env->GetArrayLength(prof), 6);
    float buf[6] = {0};
    env->GetFloatArrayRegion(prof, 0, n, buf);
    return rfme_nwdf_inject_profile(e, (int)track, buf, (int)n) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeGenoCmd(
    JNIEnv *, jclass, jlong p, jint track, jint cmd, jint argA, jint argB)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return -1;
    return (jint)rfme_geno_cmd(e, (int)track, (int)cmd, (int)argA, (int)argB);
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeGenoStatus(
    JNIEnv *env, jclass, jlong p, jint track, jintArray out12)
{
    rfme_t *e = engineFromHandle(p);
    if (!e || !out12 || env->GetArrayLength(out12) < 12) return 0;
    int buf[12] = {0};
    int rc = rfme_geno_status(e, (int)track, buf);
    jint jb[12];
    for (int i = 0; i < 12; i++) jb[i] = (jint)buf[i];
    env->SetIntArrayRegion(out12, 0, 12, jb);
    return (jint)rc;
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeGenoMatchWavLoad(
    JNIEnv *env, jclass, jlong p, jint track, jfloatArray pcm, jint sr)
{
    rfme_t *e = engineFromHandle(p);
    if (!e || !pcm) return 0;
    jsize n = env->GetArrayLength(pcm);
    if (n <= 0) return 0;
    jsize cap = std::min<jsize>(n, 8192);
    std::vector<float> buf((size_t)cap);
    env->GetFloatArrayRegion(pcm, 0, cap, buf.data());
    return (jint)rfme_geno_match_wav_load(e, (int)track, buf.data(), (int)cap, (int)sr);
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeGenoMatchWavStep(
    JNIEnv *, jclass, jlong p, jint track, jfloat mut01)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return 0;
    return (jint)rfme_geno_match_wav_step(e, (int)track, (float)mut01);
}

JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeDslEvalPatch(
    JNIEnv *env, jclass, jlong p, jint track, jstring src)
{
    rfme_t *e = engineFromHandle(p);
    if (!e || !src) return env->NewStringUTF("ERR:Engine not ready");
    const char *csrc = env->GetStringUTFChars(src, nullptr);
    char err[128] = {0};
    int rc = rfme_dsl_eval_patch(e, (int)track, csrc, err, (int)sizeof(err));
    env->ReleaseStringUTFChars(src, csrc);
    char out[192];
    if (rc >= 0) std::snprintf(out, sizeof(out), "OK:%d", rc);
    else std::snprintf(out, sizeof(out), "ERR:%d:%s", -rc, err[0] ? err : "Parse error");
    return env->NewStringUTF(out);
}

JNIEXPORT jstring JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeDslCompileSynth(
    JNIEnv *env, jclass, jlong p, jint track, jstring src)
{
    rfme_t *e = engineFromHandle(p);
    if (!e || !src) return env->NewStringUTF("ERR:Engine not ready");
    const char *csrc = env->GetStringUTFChars(src, nullptr);
    char err[128] = {0};
    int rc = rfme_dsl_compile_synth(e, (int)track, csrc, err, (int)sizeof(err));
    env->ReleaseStringUTFChars(src, csrc);
    char out[192];
    if (rc >= 0) std::snprintf(out, sizeof(out), "OK:%d", rc);
    else std::snprintf(out, sizeof(out), "ERR:%d:%s", -rc, err[0] ? err : "Compile error");
    return env->NewStringUTF(out);
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeMorphoRdSet(
    JNIEnv *, jclass, jlong p, jint track, jint impact, jint traj, jint manualPos)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return -1;
    return (jint)rfme_morpho_rd_set(e, (int)track, (int)impact, (int)traj, (int)manualPos);
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeXmorphSet(
    JNIEnv *, jclass, jlong p, jint en, jint ta, jint tb, jint mode, jint traj, jint mirror, jint pos, jint rate, jint depth)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return -1;
    return (jint)rfme_xmorph_set(e, (int)en, (int)ta, (int)tb, (int)mode, (int)traj, (int)mirror, (int)pos, (int)rate, (int)depth);
}

JNIEXPORT jintArray JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeXmorphStatus(
    JNIEnv *env, jclass, jlong p)
{
    rfme_t *e = engineFromHandle(p);
    jint out[10] = {0};
    if (e) rfme_xmorph_status(e, out);
    jintArray arr = env->NewIntArray(10);
    if (arr) env->SetIntArrayRegion(arr, 0, 10, out);
    return arr;
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeSarticSet(
    JNIEnv *, jclass, jlong p, jint track, jint tech, jint pickPos, jint depth, jint flags)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return -1;
    return (jint)rfme_sartic_set(e, (int)track, (int)tech, (int)pickPos, (int)depth, (int)flags);
}

JNIEXPORT jint JNICALL Java_com_quixotic7_remotefm1_RfmEngine_nativeSarticTrigger(
    JNIEnv *, jclass, jlong p, jint track, jint tech)
{
    rfme_t *e = engineFromHandle(p);
    if (!e) return -1;
    return (jint)rfme_sartic_trigger(e, (int)track, (int)tech);
}

} // extern "C"
