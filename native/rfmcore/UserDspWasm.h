// SPDX-License-Identifier: MIT
// Copyright (C) 2026 RemoteFM1 contributors
// User DSP .wasm sandbox runner (Felucca User DSP ABI) over wasm3 (MIT).
// ABI exports required from each user module:
//   void fl_dsp_init(int sr);
//   void fl_dsp_set_param(int idx, float v01);
//   void fl_dsp_process(float *inL, float *inR, float *outL, float *outR, int nframes);
#pragma once

#include <atomic>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

struct M3Environment;
struct M3Runtime;
struct M3Module;
struct M3Function;

namespace rfm {

class UserDspWasm {
public:
    static constexpr uint32_t kMaxBlockFrames = 512;
    static constexpr int kNumParams = 8;
    static constexpr int kModeSynth = 0;
    static constexpr int kModeInsert = 1;

    UserDspWasm();
    ~UserDspWasm();

    UserDspWasm(const UserDspWasm &) = delete;
    UserDspWasm &operator=(const UserDspWasm &) = delete;

    bool loadFile(const char *path, char *err, uint32_t errCap);
    bool loadBytes(const uint8_t *bytes, uint32_t len, const char *label, char *err, uint32_t errCap);
    void unload();

    bool isLoaded() const { return loaded_.load(std::memory_order_acquire); }
    bool isBypassed() const { return bypassed_.load(std::memory_order_relaxed); }
    void setBypass(bool bypass) { bypassed_.store(bypass, std::memory_order_relaxed); }
    int mode() const { return mode_.load(std::memory_order_relaxed); }
    void setMode(int mode) { mode_.store(mode == kModeSynth ? kModeSynth : kModeInsert, std::memory_order_relaxed); }
    void setSampleRate(int sr);
    void setParam(int idx, float v01);
    float param(int idx) const;
    bool isTrapped() const { return trapped_.load(std::memory_order_relaxed); }
    uint32_t trapCount() const { return trapCount_.load(std::memory_order_relaxed); }
    uint32_t moduleHash() const { return moduleHash_.load(std::memory_order_relaxed); }
    std::string statusJson() const;

    // Real-time safe block processing: never blocks on load/unload, catches traps & timeouts cleanly.
    bool process(float *L, float *R, uint32_t nframes);

private:
    struct Instance {
        M3Environment *env = nullptr;
        M3Runtime *rt = nullptr;
        M3Module *mod = nullptr;
        M3Function *fnInit = nullptr;
        M3Function *fnSetParam = nullptr;
        M3Function *fnProcess = nullptr;
        std::vector<uint8_t> wasmBytes;
        uint32_t inLOff = 0;
        uint32_t inROff = 0;
        uint32_t outLOff = 0;
        uint32_t outROff = 0;
        uint32_t hash = 0;
        std::string label;
        ~Instance();
    };

    bool instantiate(std::vector<uint8_t> &&bytes, const char *label, char *err, uint32_t errCap);
    void applyInitAndParamsLocked(Instance &inst, int sr);

    mutable std::mutex mu_;
    Instance *inst_ = nullptr;
    std::atomic<bool> loaded_{false};
    std::atomic<bool> bypassed_{false};
    std::atomic<int> mode_{kModeInsert};
    std::atomic<int> sr_{48000};
    std::atomic<bool> srDirty_{false};
    std::atomic<float> params_[kNumParams];
    std::atomic<bool> paramDirty_[kNumParams];
    std::atomic<bool> trapped_{false};
    std::atomic<uint32_t> trapCount_{0};
    std::atomic<uint32_t> moduleHash_{0};
    std::string lastError_;
};

} // namespace rfm
