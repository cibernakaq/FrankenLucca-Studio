// SPDX-License-Identifier: MIT
// Copyright (C) 2026 RemoteFM1 contributors
// Real-time ARM64 NEON-optimized 2-layer (1 -> 8 -> 1) gated GRU + tanh MLP neural analog preamp
// for NN-TUBE (triode asymmetric saturation) and NN-TAPE (reel-to-reel magnetic hysteresis).
// Zero heap allocations in process().
#pragma once

#include <atomic>
#include <cstdint>

namespace rfm {

class RtNeuralInsert {
public:
    enum Model : int {
        MODEL_OFF = 0,
        MODEL_NN_TUBE = 1,
        MODEL_NN_TAPE = 2,
    };

    RtNeuralInsert();

    void init(double sampleRate);
    void reset();
    void setParams(int model, float drive01, float bias01);

    int model() const { return model_.load(std::memory_order_relaxed); }
    float drive() const { return drive_.load(std::memory_order_relaxed); }
    float bias() const { return bias_.load(std::memory_order_relaxed); }

    void process(float *L, float *R, uint32_t nframes);

    static bool neonAvailable();

private:
    static constexpr int kHidden = 8;

    void processChannel(float *buf, uint32_t nframes, int model, float drive, float bias, float *hState);

    std::atomic<int> model_{MODEL_OFF};
    std::atomic<float> drive_{0.35f};
    std::atomic<float> bias_{0.50f};
    std::atomic<bool> resetPending_{false};
    double sr_ = 48000.0;
    alignas(16) float hL_[kHidden]{};
    alignas(16) float hR_[kHidden]{};
};

} // namespace rfm
