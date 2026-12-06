// SPDX-License-Identifier: MIT
// Copyright (C) 2026 RemoteFM1 contributors
#include "UserDspWasm.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>

#include "wasm3.h"

namespace rfm {
namespace {

constexpr uint32_t kRuntimeStackBytes = 64u * 1024u;
constexpr uint32_t kMaxFileBytes = 8u * 1024u * 1024u;
constexpr uint64_t kMaxBlockBudgetUs = 8000ull; // 8 ms timeout trap guard per chunk

void writeErr(char *err, uint32_t cap, const char *msg)
{
    if (err && cap) {
        std::snprintf(err, cap, "%s", msg ? msg : "");
    }
}

uint32_t fnv1a32(const uint8_t *data, size_t n)
{
    uint32_t h = 2166136261u;
    for (size_t i = 0; i < n; i++) {
        h ^= data[i];
        h *= 16777619u;
    }
    return h;
}

bool checkSignature(M3Function *fn, uint32_t wantArgs, const M3ValueType *argTypes, uint32_t wantRets)
{
    if (!fn) return false;
    if (m3_GetArgCount(fn) != wantArgs || m3_GetRetCount(fn) != wantRets) return false;
    for (uint32_t i = 0; i < wantArgs; i++) {
        if (m3_GetArgType(fn, i) != argTypes[i]) return false;
    }
    return true;
}

std::string jsonEscape(const std::string &s)
{
    std::string out;
    out.reserve(s.size() + 8);
    for (unsigned char c : s) {
        if (c == '"' || c == '\\') {
            out.push_back('\\');
            out.push_back((char)c);
        } else if (c >= 0x20) {
            out.push_back((char)c);
        }
    }
    return out;
}

} // namespace

UserDspWasm::Instance::~Instance()
{
    if (rt) {
        m3_FreeRuntime(rt);
        rt = nullptr;
    }
    if (env) {
        m3_FreeEnvironment(env);
        env = nullptr;
    }
}

UserDspWasm::UserDspWasm()
{
    for (int i = 0; i < kNumParams; i++) {
        params_[i].store(i == 2 ? 1.0f : 0.5f, std::memory_order_relaxed);
        paramDirty_[i].store(false, std::memory_order_relaxed);
    }
}

UserDspWasm::~UserDspWasm()
{
    unload();
}

bool UserDspWasm::loadFile(const char *path, char *err, uint32_t errCap)
{
    if (!path || !path[0]) {
        writeErr(err, errCap, "empty wasm path");
        return false;
    }
    FILE *fp = std::fopen(path, "rb");
    if (!fp) {
        writeErr(err, errCap, "cannot open wasm file");
        return false;
    }
    std::fseek(fp, 0, SEEK_END);
    const long sz = std::ftell(fp);
    std::fseek(fp, 0, SEEK_SET);
    if (sz <= 0 || (uint64_t)sz > kMaxFileBytes) {
        std::fclose(fp);
        writeErr(err, errCap, "wasm file empty or exceeds 8 MiB");
        return false;
    }
    std::vector<uint8_t> buf((size_t)sz);
    const size_t rd = std::fread(buf.data(), 1, buf.size(), fp);
    std::fclose(fp);
    if (rd != buf.size()) {
        writeErr(err, errCap, "short read on wasm file");
        return false;
    }
    const char *slash = std::strrchr(path, '/');
    const char *lbl = slash ? slash + 1 : path;
    return instantiate(std::move(buf), lbl, err, errCap);
}

bool UserDspWasm::loadBytes(const uint8_t *bytes, uint32_t len, const char *label, char *err, uint32_t errCap)
{
    if (!bytes || len < 8 || len > kMaxFileBytes) {
        writeErr(err, errCap, "invalid wasm buffer size");
        return false;
    }
    std::vector<uint8_t> buf(bytes, bytes + len);
    return instantiate(std::move(buf), label ? label : "memory.wasm", err, errCap);
}

bool UserDspWasm::instantiate(std::vector<uint8_t> &&bytes, const char *label, char *err, uint32_t errCap)
{
    auto *next = new Instance();
    next->wasmBytes = std::move(bytes);
    next->hash = fnv1a32(next->wasmBytes.data(), next->wasmBytes.size());
    next->label = label ? label : "user.wasm";

    next->env = m3_NewEnvironment();
    if (!next->env) {
        delete next;
        writeErr(err, errCap, "m3_NewEnvironment failed");
        return false;
    }
    next->rt = m3_NewRuntime(next->env, kRuntimeStackBytes, nullptr);
    if (!next->rt) {
        delete next;
        writeErr(err, errCap, "m3_NewRuntime failed");
        return false;
    }

    M3Module *mod = nullptr;
    M3Result res = m3_ParseModule(next->env, &mod, next->wasmBytes.data(), (uint32_t)next->wasmBytes.size());
    if (res) {
        writeErr(err, errCap, res);
        delete next;
        return false;
    }
    res = m3_LoadModule(next->rt, mod);
    if (res) {
        m3_FreeModule(mod);
        writeErr(err, errCap, res);
        delete next;
        return false;
    }
    next->mod = mod;

    res = m3_CompileModule(mod);
    if (res) {
        writeErr(err, errCap, res);
        delete next;
        return false;
    }

    // Validate exported ABI functions
    if (m3_FindFunction(&next->fnInit, next->rt, "fl_dsp_init") != nullptr ||
        m3_FindFunction(&next->fnSetParam, next->rt, "fl_dsp_set_param") != nullptr ||
        m3_FindFunction(&next->fnProcess, next->rt, "fl_dsp_process") != nullptr) {
        writeErr(err, errCap, "missing required ABI exports (fl_dsp_init/fl_dsp_set_param/fl_dsp_process)");
        delete next;
        return false;
    }

    const M3ValueType initArgs[1] = {c_m3Type_i32};
    const M3ValueType paramArgs[2] = {c_m3Type_i32, c_m3Type_f32};
    const M3ValueType procArgs[5] = {c_m3Type_i32, c_m3Type_i32, c_m3Type_i32, c_m3Type_i32, c_m3Type_i32};
    if (!checkSignature(next->fnInit, 1, initArgs, 0) ||
        !checkSignature(next->fnSetParam, 2, paramArgs, 0) ||
        !checkSignature(next->fnProcess, 5, procArgs, 0)) {
        writeErr(err, errCap, "ABI signature mismatch on fl_dsp_* exports");
        delete next;
        return false;
    }

    uint32_t memBytes = 0;
    uint8_t *mem = m3_GetMemory(next->rt, &memBytes, 0);
    const uint32_t scratchBytes = 4u * kMaxBlockFrames * (uint32_t)sizeof(float); // 8192 B
    if (!mem || memBytes < scratchBytes + 4096u) {
        writeErr(err, errCap, "exported linear memory missing or smaller than 12 KiB");
        delete next;
        return false;
    }

    // Place audio scratch buffers safely in linear memory:
    // 1) Optional fl_dsp_alloc(i32)->i32
    // 2) __heap_base global if within bounds
    // 3) Top of linear memory (memBytes - 8192)
    uint32_t scratchBase = memBytes - scratchBytes;
    M3Function *fnAlloc = nullptr;
    if (m3_FindFunction(&fnAlloc, next->rt, "fl_dsp_alloc") == nullptr && fnAlloc != nullptr) {
        const M3ValueType allocArg[1] = {c_m3Type_i32};
        if (checkSignature(fnAlloc, 1, allocArg, 1) && m3_GetRetType(fnAlloc, 0) == c_m3Type_i32) {
            uint32_t req = scratchBytes;
            const void *args[1] = {&req};
            if (m3_Call(fnAlloc, 1, args) == nullptr) {
                uint32_t ptr = 0;
                const void *rets[1] = {&ptr};
                if (m3_GetResults(fnAlloc, 1, rets) == nullptr && ptr >= 64 && ptr + scratchBytes <= memBytes) {
                    scratchBase = ptr;
                }
            }
        }
    } else if (M3Global *hb = m3_FindGlobal(mod, "__heap_base")) {
        M3TaggedValue tv{};
        if (m3_GetGlobal(hb, &tv) == nullptr && tv.type == c_m3Type_i32) {
            const uint32_t aligned = (tv.value.i32 + 15u) & ~15u;
            if (aligned >= 64 && aligned + scratchBytes <= memBytes) {
                scratchBase = aligned;
            }
        }
    }

    const uint32_t stride = kMaxBlockFrames * (uint32_t)sizeof(float);
    next->inLOff = scratchBase;
    next->inROff = scratchBase + stride;
    next->outLOff = scratchBase + stride * 2u;
    next->outROff = scratchBase + stride * 3u;

    const int sr = sr_.load(std::memory_order_relaxed);
    applyInitAndParamsLocked(*next, sr);

    Instance *old = nullptr;
    {
        std::lock_guard<std::mutex> lk(mu_);
        old = inst_;
        inst_ = next;
        moduleHash_.store(next->hash, std::memory_order_relaxed);
        trapped_.store(false, std::memory_order_relaxed);
        lastError_.clear();
        loaded_.store(true, std::memory_order_release);
    }
    delete old;
    writeErr(err, errCap, "");
    return true;
}

void UserDspWasm::applyInitAndParamsLocked(Instance &inst, int sr)
{
    uint32_t srArg = (uint32_t)(sr > 0 ? sr : 48000);
    const void *initArgs[1] = {&srArg};
    M3Result res = m3_Call(inst.fnInit, 1, initArgs);
    if (res) {
        trapped_.store(true, std::memory_order_relaxed);
        trapCount_.fetch_add(1, std::memory_order_relaxed);
        lastError_ = res;
        return;
    }
    for (int i = 0; i < kNumParams; i++) {
        uint32_t idxArg = (uint32_t)i;
        float valArg = params_[i].load(std::memory_order_relaxed);
        const void *pArgs[2] = {&idxArg, &valArg};
        res = m3_Call(inst.fnSetParam, 2, pArgs);
        if (res) {
            trapped_.store(true, std::memory_order_relaxed);
            trapCount_.fetch_add(1, std::memory_order_relaxed);
            lastError_ = res;
            return;
        }
        paramDirty_[i].store(false, std::memory_order_relaxed);
    }
}

void UserDspWasm::unload()
{
    Instance *old = nullptr;
    {
        std::lock_guard<std::mutex> lk(mu_);
        loaded_.store(false, std::memory_order_release);
        old = inst_;
        inst_ = nullptr;
        moduleHash_.store(0, std::memory_order_relaxed);
        trapped_.store(false, std::memory_order_relaxed);
        lastError_.clear();
    }
    delete old;
}

void UserDspWasm::setSampleRate(int sr)
{
    if (sr >= 8000 && sr <= 384000) {
        if (sr_.exchange(sr, std::memory_order_relaxed) != sr) {
            srDirty_.store(true, std::memory_order_relaxed);
        }
    }
}

void UserDspWasm::setParam(int idx, float v01)
{
    if (idx < 0 || idx >= kNumParams) return;
    const float clamped = std::clamp(v01, 0.0f, 1.0f);
    params_[idx].store(clamped, std::memory_order_relaxed);
    paramDirty_[idx].store(true, std::memory_order_release);
}

float UserDspWasm::param(int idx) const
{
    if (idx < 0 || idx >= kNumParams) return 0.0f;
    return params_[idx].load(std::memory_order_relaxed);
}

bool UserDspWasm::process(float *L, float *R, uint32_t nframes)
{
    if (!loaded_.load(std::memory_order_acquire) ||
        bypassed_.load(std::memory_order_relaxed) ||
        trapped_.load(std::memory_order_relaxed) ||
        nframes == 0) {
        return false;
    }

    std::unique_lock<std::mutex> lk(mu_, std::try_to_lock);
    if (!lk.owns_lock() || !inst_) {
        return false;
    }
    Instance &inst = *inst_;

    if (srDirty_.exchange(false, std::memory_order_relaxed)) {
        applyInitAndParamsLocked(inst, sr_.load(std::memory_order_relaxed));
        if (trapped_.load(std::memory_order_relaxed)) return false;
    }

    for (int i = 0; i < kNumParams; i++) {
        if (paramDirty_[i].exchange(false, std::memory_order_acquire)) {
            uint32_t idxArg = (uint32_t)i;
            float valArg = params_[i].load(std::memory_order_relaxed);
            const void *pArgs[2] = {&idxArg, &valArg};
            M3Result r = m3_Call(inst.fnSetParam, 2, pArgs);
            if (r) {
                trapped_.store(true, std::memory_order_relaxed);
                trapCount_.fetch_add(1, std::memory_order_relaxed);
                lastError_ = r;
                return false;
            }
        }
    }

    const int curMode = mode_.load(std::memory_order_relaxed);
    uint32_t done = 0;
    while (done < nframes) {
        const uint32_t k = std::min(nframes - done, kMaxBlockFrames);
        uint32_t memBytes = 0;
        uint8_t *mem = m3_GetMemory(inst.rt, &memBytes, 0);
        const uint32_t byteLen = k * (uint32_t)sizeof(float);
        if (!mem || inst.outROff + byteLen > memBytes) {
            trapped_.store(true, std::memory_order_relaxed);
            trapCount_.fetch_add(1, std::memory_order_relaxed);
            lastError_ = "wasm memory bounds exceeded";
            return false;
        }

        auto *inL = reinterpret_cast<float *>(mem + inst.inLOff);
        auto *inR = reinterpret_cast<float *>(mem + inst.inROff);
        auto *outL = reinterpret_cast<float *>(mem + inst.outLOff);
        auto *outR = reinterpret_cast<float *>(mem + inst.outROff);

        if (curMode == kModeInsert) {
            if (L) std::memcpy(inL, L + done, byteLen); else std::memset(inL, 0, byteLen);
            if (R) std::memcpy(inR, R + done, byteLen); else std::memset(inR, 0, byteLen);
        } else {
            std::memset(inL, 0, byteLen);
            std::memset(inR, 0, byteLen);
        }
        std::memset(outL, 0, byteLen);
        std::memset(outR, 0, byteLen);

        uint32_t nf = k;
        const void *procArgs[5] = {&inst.inLOff, &inst.inROff, &inst.outLOff, &inst.outROff, &nf};
        const auto t0 = std::chrono::steady_clock::now();
        M3Result res = m3_Call(inst.fnProcess, 5, procArgs);
        const auto us = (uint64_t)std::chrono::duration_cast<std::chrono::microseconds>(
                            std::chrono::steady_clock::now() - t0).count();

        if (res || us > kMaxBlockBudgetUs) {
            trapped_.store(true, std::memory_order_relaxed);
            trapCount_.fetch_add(1, std::memory_order_relaxed);
            lastError_ = res ? res : "user dsp block timeout (>8ms)";
            return false;
        }

        // Re-fetch memory pointer after call in case wasm executed memory.grow
        mem = m3_GetMemory(inst.rt, &memBytes, 0);
        if (!mem || inst.outROff + byteLen > memBytes) {
            trapped_.store(true, std::memory_order_relaxed);
            trapCount_.fetch_add(1, std::memory_order_relaxed);
            lastError_ = "wasm memory invalid post-call";
            return false;
        }
        outL = reinterpret_cast<const float *>(mem + inst.outLOff) ? reinterpret_cast<float *>(mem + inst.outLOff) : outL;
        outR = reinterpret_cast<float *>(mem + inst.outROff);

        for (uint32_t i = 0; i < k; i++) {
            float ol = outL[i];
            float orr = outR[i];
            if (!std::isfinite(ol)) ol = 0.0f;
            if (!std::isfinite(orr)) orr = 0.0f;
            ol = std::clamp(ol, -2.0f, 2.0f);
            orr = std::clamp(orr, -2.0f, 2.0f);
            if (curMode == kModeInsert) {
                if (L) L[done + i] = ol;
                if (R) R[done + i] = orr;
            } else {
                if (L) L[done + i] = std::clamp(L[done + i] + ol, -2.0f, 2.0f);
                if (R) R[done + i] = std::clamp(R[done + i] + orr, -2.0f, 2.0f);
            }
        }
        done += k;
    }
    return true;
}

std::string UserDspWasm::statusJson() const
{
    std::lock_guard<std::mutex> lk(mu_);
    char buf[512];
    const char *lbl = inst_ ? inst_->label.c_str() : "";
    std::snprintf(
        buf, sizeof(buf),
        "{\"loaded\":%s,\"bypassed\":%s,\"mode\":%d,\"trapped\":%s,\"trap_count\":%u,"
        "\"hash\":%u,\"label\":\"%s\",\"error\":\"%s\"}",
        inst_ ? "true" : "false",
        bypassed_.load(std::memory_order_relaxed) ? "true" : "false",
        mode_.load(std::memory_order_relaxed),
        trapped_.load(std::memory_order_relaxed) ? "true" : "false",
        trapCount_.load(std::memory_order_relaxed),
        moduleHash_.load(std::memory_order_relaxed),
        jsonEscape(lbl).c_str(),
        jsonEscape(lastError_).c_str()
    );
    return std::string(buf);
}

} // namespace rfm
