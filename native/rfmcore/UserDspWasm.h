// SPDX-License-Identifier: MIT
// Copyright (C) 2026 FrankenLucca / RemoteFM1 Contributors
// Single-source UserDspWasm bridge:
//   - When built with FrankenLucca Core (FL_HAS_CORE_USERDSP == 1), aliases fl::UserDspWasm
//     compiled ONCE inside libfl_wasm3.so (zero duplication across rfmcore / fm1core_frankenlucca).
//   - When built standalone without Core, provides a minimal safe no-op stub.
#pragma once

#if defined(FL_HAS_CORE_USERDSP) && FL_HAS_CORE_USERDSP

#ifndef FL_USERDSP_WASM
#define FL_USERDSP_WASM 1
#endif
#include "unleashed/userdsp_wasm.h"

namespace rfm {
using UserDspWasm = ::fl::UserDspWasm;
} // namespace rfm

#else // Standalone fallback stub (no Core repo present)

#include <cstdint>
#include <cstdio>
#include <string>

namespace rfm {

class UserDspWasm {
public:
    static constexpr uint32_t kMaxBlockFrames = 512;
    static constexpr int kNumParams = 8;
    static constexpr int kMaxPolyVoices = 32;
    static constexpr uint32_t kMidiQueueSize = 512;

    static constexpr int kModeSynth = 0;
    static constexpr int kModeInsert = 1;
    static constexpr int kAbiFelucca = 0;
    static constexpr int kAbiHvccHeavy = 1;
    static constexpr int kAbiFaustWasm = 2;
    static constexpr int kChannelAll = 0;
    static constexpr int kChannelMpe = 17;
    static constexpr int kChannelActive = 18;

    bool loadFile(const char *, char *err, uint32_t cap) {
        if (err && cap) std::snprintf(err, cap, "Core repo unavailable");
        return false;
    }
    bool loadBytes(const uint8_t *, uint32_t, const char *, char *err, uint32_t cap) {
        if (err && cap) std::snprintf(err, cap, "Core repo unavailable");
        return false;
    }
    bool loadBytes(const uint8_t *, uint32_t, const char *, const char *, char *err, uint32_t cap) {
        if (err && cap) std::snprintf(err, cap, "Core repo unavailable");
        return false;
    }
    void unload() {}
    bool isLoaded() const { return false; }
    bool isBypassed() const { return bypassed_; }
    void setBypass(bool b) { bypassed_ = b; }
    int mode() const { return mode_; }
    void setMode(int m) { mode_ = m; }
    void setSampleRate(int) {}
    void setParam(int idx, float v) { if (idx >= 0 && idx < kNumParams) params_[idx] = v; }
    float param(int idx) const { return (idx >= 0 && idx < kNumParams) ? params_[idx] : 0.0f; }
    bool pushMidi(uint8_t, uint8_t, uint8_t) { return false; }
    void setChannelFilter(int ch) { ch_ = ch; }
    int channelFilter() const { return ch_; }
    void setActiveChannel(int) {}
    void setPolyVoices(int) {}
    int polyVoices() const { return 1; }
    void setMpeBendRange(int) {}
    void setParamCc(int, int) {}
    void setDryWet(float) {}
    void setTransportState(float, bool, float) {}
    int abi() const { return -1; }
    bool isTrapped() const { return false; }
    uint32_t trapCount() const { return 0; }
    uint32_t moduleHash() const { return 0; }
    uint32_t midiRxCount() const { return 0; }
    uint32_t lastBlockUs() const { return 0; }
    uint32_t maxBlockUs() const { return 0; }
    std::string statusJson() const { return "{\"loaded\":false,\"error\":\"Core repo unavailable\"}"; }
    bool process(float *, float *, uint32_t) { return false; }

private:
    bool bypassed_ = false;
    int mode_ = kModeInsert;
    int ch_ = kChannelAll;
    float params_[kNumParams] = {};
};

} // namespace rfm

#endif // FL_HAS_CORE_USERDSP
