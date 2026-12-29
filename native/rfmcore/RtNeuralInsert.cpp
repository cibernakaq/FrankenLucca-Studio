// SPDX-License-Identifier: MIT
// Copyright (C) 2026 RemoteFM1 contributors
#include "RtNeuralInsert.h"

#include <algorithm>
#include <cmath>
#include <cstring>

#if defined(__aarch64__) || defined(__ARM_NEON)
#include <arm_neon.h>
#define RFM_USE_NEON 1
#else
#define RFM_USE_NEON 0
#endif

namespace rfm {
namespace {

struct NeuralWeights {
    alignas(16) float wIn[8];
    alignas(16) float bIn[8];
    alignas(16) float wz[8];
    alignas(16) float uz[8];
    alignas(16) float bz[8];
    alignas(16) float wr[8];
    alignas(16) float ur[8];
    alignas(16) float br[8];
    alignas(16) float wh[8];
    alignas(16) float uh[8];
    alignas(16) float bh[8];
    alignas(16) float wOut[8];
    float bOut;
    float dryMix;
    float outGain;
    float asym;
};

// Clean-room MIT baked 1 -> 8 -> 1 GRU+MLP weights tuned for triode saturation (NN-TUBE)
constexpr NeuralWeights kTubeWeights = {
    { 1.45f, -1.20f, 0.95f,  1.80f, -0.75f, 2.10f, -1.65f, 0.60f },
    { 0.14f, -0.08f, 0.05f,  0.22f, -0.16f, 0.10f, -0.06f, 0.04f },
    { 0.35f,  0.40f, 0.25f,  0.50f,  0.30f, 0.45f,  0.28f, 0.32f },
    { 0.55f,  0.48f, 0.62f,  0.42f,  0.58f, 0.50f,  0.65f, 0.52f },
    {-0.60f, -0.50f, -0.45f, -0.70f, -0.55f, -0.40f, -0.65f, -0.50f},
    { 0.40f, -0.35f, 0.50f,  0.30f, -0.45f, 0.55f, -0.30f, 0.38f },
    { 0.45f,  0.50f, 0.40f,  0.55f,  0.48f, 0.42f,  0.52f, 0.46f },
    { 0.10f,  0.05f, 0.12f,  0.08f,  0.06f, 0.14f,  0.04f, 0.09f },
    { 0.92f, -0.84f, 0.78f,  1.05f, -0.70f, 1.12f, -0.88f, 0.66f },
    { 0.32f,  0.28f, 0.36f,  0.24f,  0.30f, 0.26f,  0.34f, 0.29f },
    { 0.06f, -0.04f, 0.03f,  0.08f, -0.05f, 0.04f, -0.03f, 0.02f },
    { 0.32f, -0.26f, 0.22f,  0.38f, -0.18f, 0.34f, -0.28f, 0.16f },
    -0.02f,
    0.22f,
    0.88f,
    0.16f,
};

// Clean-room MIT baked 1 -> 8 -> 1 GRU+MLP weights tuned for magnetic tape hysteresis (NN-TAPE)
constexpr NeuralWeights kTapeWeights = {
    { 1.15f, -1.10f, 1.35f, -1.25f, 0.85f, -0.80f, 1.60f, -1.55f },
    { 0.02f, -0.02f, 0.03f, -0.03f, 0.01f, -0.01f, 0.04f, -0.04f },
    { 0.42f,  0.44f, 0.38f,  0.40f, 0.50f,  0.48f, 0.34f,  0.36f },
    { 0.72f,  0.70f, 0.68f,  0.66f, 0.78f,  0.76f, 0.62f,  0.64f },
    {-0.35f, -0.35f, -0.45f, -0.45f, -0.25f, -0.25f, -0.55f, -0.55f},
    { 0.30f, -0.30f, 0.40f, -0.40f, 0.25f, -0.25f, 0.45f, -0.45f },
    { 0.60f,  0.60f, 0.55f,  0.55f, 0.65f,  0.65f, 0.50f,  0.50f },
    { 0.18f,  0.18f, 0.14f,  0.14f, 0.20f,  0.20f, 0.12f,  0.12f },
    { 0.86f, -0.85f, 0.94f, -0.92f, 0.72f, -0.70f, 1.02f, -1.00f },
    { 0.44f,  0.44f, 0.38f,  0.38f, 0.52f,  0.52f, 0.32f,  0.32f },
    { 0.01f, -0.01f, 0.01f, -0.01f, 0.00f,  0.00f, 0.02f, -0.02f },
    { 0.28f, -0.27f, 0.31f, -0.30f, 0.22f, -0.21f, 0.26f, -0.25f },
    0.00f,
    0.18f,
    0.94f,
    0.05f,
};

inline float fastTanh(float x)
{
    if (x > 3.0f) return 1.0f;
    if (x < -3.0f) return -1.0f;
    const float x2 = x * x;
    return x * (27.0f + x2) / (27.0f + 9.0f * x2);
}

#if RFM_USE_NEON
inline float32x4_t neonFastTanh(float32x4_t x)
{
    const float32x4_t lo = vdupq_n_f32(-3.0f);
    const float32x4_t hi = vdupq_n_f32(3.0f);
    x = vmaxq_f32(lo, vminq_f32(hi, x));
    const float32x4_t x2 = vmulq_f32(x, x);
    const float32x4_t c27 = vdupq_n_f32(27.0f);
    const float32x4_t c9 = vdupq_n_f32(9.0f);
    const float32x4_t num = vmulq_f32(x, vaddq_f32(c27, x2));
    const float32x4_t den = vmlaq_f32(c27, c9, x2);
    return vdivq_f32(num, den);
}

inline float32x4_t neonFastSigmoid(float32x4_t x)
{
    const float32x4_t half = vdupq_n_f32(0.5f);
    return vmlaq_f32(half, half, neonFastTanh(vmulq_f32(x, half)));
}
#else
inline float fastSigmoid(float x)
{
    return 0.5f + 0.5f * fastTanh(0.5f * x);
}
#endif

} // namespace

RtNeuralInsert::RtNeuralInsert() { reset(); }

void RtNeuralInsert::init(double sampleRate)
{
    if (sampleRate >= 8000.0 && sampleRate <= 384000.0) {
        sr_ = sampleRate;
    }
}

void RtNeuralInsert::reset()
{
    std::memset(hL_, 0, sizeof(hL_));
    std::memset(hR_, 0, sizeof(hR_));
}

void RtNeuralInsert::setParams(int model, float drive01, float bias01)
{
    const int m = (model == MODEL_NN_TUBE || model == MODEL_NN_TAPE) ? model : MODEL_OFF;
    const float d = std::clamp(drive01, 0.0f, 1.0f);
    const float b = std::clamp(bias01, 0.0f, 1.0f);
    const int prev = model_.exchange(m, std::memory_order_relaxed);
    drive_.store(d, std::memory_order_relaxed);
    bias_.store(b, std::memory_order_relaxed);
    if (prev != m && m == MODEL_OFF) {
        resetPending_.store(true, std::memory_order_release);
    }
}

bool RtNeuralInsert::neonAvailable()
{
#if RFM_USE_NEON
    return true;
#else
    return false;
#endif
}

void RtNeuralInsert::process(float *L, float *R, uint32_t nframes)
{
    if (resetPending_.exchange(false, std::memory_order_acquire)) {
        reset();
    }
    const int m = model_.load(std::memory_order_relaxed);
    if (m == MODEL_OFF || nframes == 0) {
        return;
    }
    const float drv = drive_.load(std::memory_order_relaxed);
    const float bs = bias_.load(std::memory_order_relaxed);
    if (L) {
        processChannel(L, nframes, m, drv, bs, hL_);
    }
    if (R) {
        processChannel(R, nframes, m, drv, bs, hR_);
    }
}

void RtNeuralInsert::processChannel(float *buf, uint32_t nframes, int model, float drive, float bias, float *hState)
{
    const NeuralWeights &W = (model == MODEL_NN_TAPE) ? kTapeWeights : kTubeWeights;
    const float preGain = 0.75f + drive * 3.25f;
    const float biasOffset = (bias - 0.5f) * 0.55f + W.asym * drive;

#if RFM_USE_NEON
    const float32x4_t wIn0 = vld1q_f32(&W.wIn[0]), wIn1 = vld1q_f32(&W.wIn[4]);
    const float32x4_t bIn0 = vld1q_f32(&W.bIn[0]), bIn1 = vld1q_f32(&W.bIn[4]);
    const float32x4_t wz0 = vld1q_f32(&W.wz[0]), wz1 = vld1q_f32(&W.wz[4]);
    const float32x4_t uz0 = vld1q_f32(&W.uz[0]), uz1 = vld1q_f32(&W.uz[4]);
    const float32x4_t bz0 = vld1q_f32(&W.bz[0]), bz1 = vld1q_f32(&W.bz[4]);
    const float32x4_t wr0 = vld1q_f32(&W.wr[0]), wr1 = vld1q_f32(&W.wr[4]);
    const float32x4_t ur0 = vld1q_f32(&W.ur[0]), ur1 = vld1q_f32(&W.ur[4]);
    const float32x4_t br0 = vld1q_f32(&W.br[0]), br1 = vld1q_f32(&W.br[4]);
    const float32x4_t wh0 = vld1q_f32(&W.wh[0]), wh1 = vld1q_f32(&W.wh[4]);
    const float32x4_t uh0 = vld1q_f32(&W.uh[0]), uh1 = vld1q_f32(&W.uh[4]);
    const float32x4_t bh0 = vld1q_f32(&W.bh[0]), bh1 = vld1q_f32(&W.bh[4]);
    const float32x4_t wOut0 = vld1q_f32(&W.wOut[0]), wOut1 = vld1q_f32(&W.wOut[4]);
    const float32x4_t ones = vdupq_n_f32(1.0f);

    float32x4_t h0 = vld1q_f32(&hState[0]);
    float32x4_t h1 = vld1q_f32(&hState[4]);

    for (uint32_t n = 0; n < nframes; n++) {
        float raw = buf[n];
        if (!std::isfinite(raw)) raw = 0.0f;
        const float xScaled = std::clamp(raw * preGain + biasOffset, -6.0f, 6.0f);
        const float32x4_t vx = vdupq_n_f32(xScaled);

        // Layer 1: 1 -> 8 tanh MLP
        const float32x4_t u0 = neonFastTanh(vmlaq_f32(bIn0, wIn0, vx));
        const float32x4_t u1 = neonFastTanh(vmlaq_f32(bIn1, wIn1, vx));

        // Layer 2: 8-unit Gated GRU
        const float32x4_t z0 = neonFastSigmoid(vmlaq_f32(vmlaq_f32(bz0, wz0, u0), uz0, h0));
        const float32x4_t z1 = neonFastSigmoid(vmlaq_f32(vmlaq_f32(bz1, wz1, u1), uz1, h1));

        const float32x4_t r0 = neonFastSigmoid(vmlaq_f32(vmlaq_f32(br0, wr0, u0), ur0, h0));
        const float32x4_t r1 = neonFastSigmoid(vmlaq_f32(vmlaq_f32(br1, wr1, u1), ur1, h1));

        const float32x4_t cand0 = neonFastTanh(vmlaq_f32(vmlaq_f32(bh0, wh0, u0), uh0, vmulq_f32(r0, h0)));
        const float32x4_t cand1 = neonFastTanh(vmlaq_f32(vmlaq_f32(bh1, wh1, u1), uh1, vmulq_f32(r1, h1)));

        h0 = vmlaq_f32(vmulq_f32(vsubq_f32(ones, z0), h0), z0, cand0);
        h1 = vmlaq_f32(vmulq_f32(vsubq_f32(ones, z1), h1), z1, cand1);

        // Output projection 8 -> 1 + dry residual
        const float32x4_t acc = vmlaq_f32(vmulq_f32(wOut0, h0), wOut1, h1);
        const float sum = vaddvq_f32(acc) + W.bOut;
        const float wet = fastTanh(sum) * W.outGain;
        buf[n] = std::clamp(wet + raw * W.dryMix, -1.5f, 1.5f);
    }

    vst1q_f32(&hState[0], h0);
    vst1q_f32(&hState[4], h1);
#else
    for (uint32_t n = 0; n < nframes; n++) {
        float raw = buf[n];
        if (!std::isfinite(raw)) raw = 0.0f;
        const float xScaled = std::clamp(raw * preGain + biasOffset, -6.0f, 6.0f);
        float sum = W.bOut;
        for (int k = 0; k < kHidden; k++) {
            const float u = fastTanh(W.wIn[k] * xScaled + W.bIn[k]);
            const float z = fastSigmoid(W.wz[k] * u + W.uz[k] * hState[k] + W.bz[k]);
            const float r = fastSigmoid(W.wr[k] * u + W.ur[k] * hState[k] + W.br[k]);
            const float cand = fastTanh(W.wh[k] * u + W.uh[k] * (r * hState[k]) + W.bh[k]);
            const float hk = (1.0f - z) * hState[k] + z * cand;
            hState[k] = (std::fabs(hk) < 1e-18f) ? 0.0f : hk;
            sum += W.wOut[k] * hState[k];
        }
        const float wet = fastTanh(sum) * W.outGain;
        buf[n] = std::clamp(wet + raw * W.dryMix, -1.5f, 1.5f);
    }
#endif
}

} // namespace rfm
