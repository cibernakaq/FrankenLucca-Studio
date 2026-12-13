// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// (ain1) The Oboe input (RFMOboeInput.h): its callback splits the device's interleaved float into left and right
// (scratch sized at open: nothing allocated there) and hands them to rfme_ain_push_f32. No locks, no waits.
#include "RFMOboeInput.h"

#include <android/log.h>
#include <oboe/Oboe.h>
#include <oboe/OboeExtensions.h>

#include <atomic>
#include <cmath>
#include <cstdio>
#include <memory>
#include <mutex>
#include <vector>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "RFMAudioIn", __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, "RFMAudioIn", __VA_ARGS__)

namespace {

constexpr uint32_t kScratch = 2048;     // frames handed over at a time (a bigger callback: in pieces)
constexpr uint32_t kTapCapacity = 32768; // lock-free SPSC mono analysis ringbuffer capacity (frames)
constexpr uint32_t kTapMask = kTapCapacity - 1;

struct TapRing {
    float samples[kTapCapacity]{};
    std::atomic<uint64_t> writePos{0};
    std::atomic<uint64_t> readPos{0};
    std::atomic<int32_t> sampleRate{48000};
};

TapRing gTapRing;

class Input final : public oboe::AudioStreamDataCallback {
public:
    explicit Input(rfme_t *e, float initialGain = 2.5f) : e_(e), L_(kScratch), R_(kScratch) {
        setGain(initialGain);
    }

    void setGain(float g) {
        const float c = (g < 0.5f) ? 0.5f : (g > 8.0f ? 8.0f : g);
        gain_.store(c, std::memory_order_relaxed);
    }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream *s, void *data, int32_t numFrames) override
    {
        if (!on_.load(std::memory_order_acquire))
            return oboe::DataCallbackResult::Continue;
        const float *in = static_cast<const float *>(data);
        const int ch = s->getChannelCount();
        const double rate = (double)s->getSampleRate();
        const int32_t rateInt = (int32_t)rate;
        if (rateInt > 0 && gTapRing.sampleRate.load(std::memory_order_relaxed) != rateInt) {
            gTapRing.sampleRate.store(rateInt, std::memory_order_release);
        }
        const float g = gain_.load(std::memory_order_relaxed);
        float peak = 0;
        for (int32_t done = 0; done < numFrames;) {
            const uint32_t k = (uint32_t)(numFrames - done) < kScratch ? (uint32_t)(numFrames - done) : kScratch;
            for (uint32_t i = 0; i < k; i++) {
                float l = in[(done + i) * ch] * g;
                float r = (ch > 1 ? in[(done + i) * ch + 1] * g : l);
                if (l > 1.0f) l = 1.0f; else if (l < -1.0f) l = -1.0f;
                if (r > 1.0f) r = 1.0f; else if (r < -1.0f) r = -1.0f;
                L_[i] = l;
                R_[i] = r;
                const float a = std::fabs(l) > std::fabs(r) ? std::fabs(l) : std::fabs(r);
                if (a > peak)
                    peak = a;
            }
            if (e_)
                rfme_ain_push_f32(e_, L_.data(), R_.data(), k, rate);

            // Lock-free SPSC push of downmixed mono samples for Audio-to-MIDI (zero alloc, zero mutex).
            const uint64_t w = gTapRing.writePos.load(std::memory_order_relaxed);
            const uint64_t r = gTapRing.readPos.load(std::memory_order_acquire);
            const uint64_t used = (w >= r) ? (w - r) : 0;
            const uint64_t freeFrames = (used < kTapCapacity) ? (kTapCapacity - used) : 0;
            const uint32_t toWrite = (k < freeFrames) ? k : (uint32_t)freeFrames;
            for (uint32_t i = 0; i < toWrite; i++) {
                const float mono = (ch > 1) ? 0.5f * (L_[i] + R_[i]) : L_[i];
                gTapRing.samples[(w + i) & kTapMask] = mono;
            }
            if (toWrite > 0)
                gTapRing.writePos.store(w + toWrite, std::memory_order_release);

            done += (int32_t)k;
        }
        frames_.fetch_add((uint64_t)numFrames, std::memory_order_relaxed);
        callbacks_.fetch_add(1, std::memory_order_relaxed);
        if (peak > winPeak_)
            winPeak_ = peak;
        winFrames_ += (uint32_t)numFrames;
        if (winFrames_ >= (uint32_t)(rate / 10)) {
            peak_.store(winPeak_, std::memory_order_relaxed);
            winPeak_ = 0;
            winFrames_ = 0;
        } else if (peak > peak_.load(std::memory_order_relaxed)) {
            peak_.store(peak, std::memory_order_relaxed);
        }
        return oboe::DataCallbackResult::Continue;
    }

    void stop() { on_.store(false, std::memory_order_release); }

    rfme_t *e_;
    std::vector<float> L_, R_;
    std::atomic<bool> on_{true};
    std::atomic<float> gain_{2.5f};
    std::atomic<uint64_t> frames_{0};
    std::atomic<uint32_t> callbacks_{0};
    std::atomic<float> peak_{0};
    float winPeak_ = 0;                 // (the callback's)
    uint32_t winFrames_ = 0;
};

} // namespace

struct rfmi {
    std::shared_ptr<Input> cb;
    std::shared_ptr<oboe::AudioStream> s;
    std::mutex op;
    int32_t device = 0, rate = 0, channels = 0, burst = 0, sharing = 0, performance = 0, mmap = -1;
    std::atomic<int32_t> xruns{-1};
    std::atomic<double> latencyMs{-1};
};

static void putErr(char *err, uint32_t n, const char *s)
{
    if (err && n)
        std::snprintf(err, n, "%s", s);
}

extern "C" {

static oboe::InputPreset resolvePreset(int32_t code)
{
    switch (code) {
    case 1: return oboe::InputPreset::VoiceRecognition;
    case 2: return oboe::InputPreset::Unprocessed;
    default: return oboe::InputPreset::Generic;
    }
}

rfmi_t *rfmi_open(rfme_t *e, int32_t device_id, char *err, uint32_t n)
{
    return rfmi_open_ex(e, device_id, 0, 2.5f, err, n);
}

rfmi_t *rfmi_open_ex(rfme_t *e, int32_t device_id, int32_t input_preset, float gain, char *err, uint32_t n)
{
    auto *st = new rfmi;
    st->cb = std::make_shared<Input>(e, gain);
    const oboe::InputPreset preset = resolvePreset(input_preset);
    auto tryOpen = [&](oboe::ChannelCount ch, oboe::InputPreset pr, oboe::PerformanceMode pm) -> oboe::Result {
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Input)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(ch)
            ->setPerformanceMode(pm)
            ->setSharingMode(oboe::SharingMode::Shared)
            ->setInputPreset(pr)
            ->setChannelConversionAllowed(true)
            ->setDataCallback(st->cb);
        if (device_id > 0)
            b.setDeviceId(device_id);
        return b.openStream(st->s);
    };
    // Integrated MEMS tablet mics often reject Stereo or Unprocessed/LowLatency combinations: try exact first,
    // then gracefully fall back through Mono / Generic / Standard performance mode before giving up.
    oboe::Result r = tryOpen(oboe::ChannelCount::Mono, preset, oboe::PerformanceMode::LowLatency);
    if (r != oboe::Result::OK) {
        LOGW("input open (mono, preset=%d, low-lat) failed: %s; trying stereo", (int)input_preset, oboe::convertToText(r));
        r = tryOpen(oboe::ChannelCount::Stereo, preset, oboe::PerformanceMode::LowLatency);
    }
    if (r != oboe::Result::OK) {
        LOGW("input open (stereo, preset=%d) failed: %s; trying Generic mono", (int)input_preset, oboe::convertToText(r));
        r = tryOpen(oboe::ChannelCount::Mono, oboe::InputPreset::Generic, oboe::PerformanceMode::LowLatency);
    }
    if (r != oboe::Result::OK) {
        LOGW("input open (Generic low-lat) failed: %s; trying standard performance mono", oboe::convertToText(r));
        r = tryOpen(oboe::ChannelCount::Mono, oboe::InputPreset::Generic, oboe::PerformanceMode::None);
    }
    if (r != oboe::Result::OK) {
        char m[96];
        std::snprintf(m, sizeof m, "input openStream: %s", oboe::convertToText(r));
        putErr(err, n, m);
        LOGW("%s", m);
        delete st;
        return nullptr;
    }
    oboe::AudioStream *s = st->s.get();
    st->device = s->getDeviceId();
    st->rate = s->getSampleRate();
    if (st->rate > 0)
        gTapRing.sampleRate.store(st->rate, std::memory_order_release);
    st->channels = s->getChannelCount();
    st->burst = s->getFramesPerBurst();
    st->sharing = (int32_t)s->getSharingMode();
    st->performance = (int32_t)s->getPerformanceMode();
    st->mmap = oboe::OboeExtensions::isMMapUsed(s) ? 1 : 0;
    r = s->requestStart();
    if (r != oboe::Result::OK) {
        char m[96];
        std::snprintf(m, sizeof m, "input requestStart: %s", oboe::convertToText(r));
        putErr(err, n, m);
        LOGW("%s", m);
        s->close();
        delete st;
        return nullptr;
    }
    LOGI("input open: asked device %d, got %d, %d Hz, %d ch, burst %d, %s, performance %d, MMAP %d", (int)device_id,
         (int)st->device, (int)st->rate, (int)st->channels, (int)st->burst,
         st->sharing == 0 ? "exclusive" : "shared", (int)st->performance, st->mmap);
    return st;
}

void rfmi_close(rfmi_t *st)
{
    if (!st)
        return;
    {
        std::lock_guard<std::mutex> l(st->op);
        st->cb->stop();                                         // (nothing reaches the engine from here)
        if (st->s) {
            st->s->stop();
            st->s->close();                                     // (waits for a callback in flight)
        }
    }
    delete st;
}

void rfmi_info(rfmi_t *st, int refresh, rfmi_info_t *o)
{
    *o = rfmi_info_t{};
    if (!st)
        return;
    if (refresh) {
        std::lock_guard<std::mutex> l(st->op);
        if (st->s) {
            auto lat = st->s->calculateLatencyMillis();
            st->latencyMs.store(lat ? lat.value() : -1.0);
            auto x = st->s->getXRunCount();
            st->xruns.store(x ? x.value() : -1);
        }
    }
    o->device_id = st->device;
    o->rate = st->rate;
    o->channels = st->channels;
    o->frames_per_burst = st->burst;
    o->sharing = st->sharing;
    o->performance = st->performance;
    o->mmap = st->mmap;
    o->latency_ms = st->latencyMs.load();
    o->xruns = st->xruns.load();
    o->frames = st->cb->frames_.load();
    o->callbacks = st->cb->callbacks_.load();
    o->peak = st->cb->peak_.load();
}

void rfmi_set_gain(rfmi_t *s, float gain)
{
    if (s && s->cb)
        s->cb->setGain(gain);
}

float rfmi_peak(rfmi_t *s)
{
    return (s && s->cb) ? s->cb->peak_.load(std::memory_order_relaxed) : 0.0f;
}

uint32_t rfmi_tap_available(void)
{
    const uint64_t w = gTapRing.writePos.load(std::memory_order_acquire);
    const uint64_t r = gTapRing.readPos.load(std::memory_order_acquire);
    if (w <= r)
        return 0;
    const uint64_t avail = w - r;
    return (avail > kTapCapacity) ? kTapCapacity : (uint32_t)avail;
}

uint32_t rfmi_tap_read(float *dst, uint32_t max_frames)
{
    if (!dst || max_frames == 0)
        return 0;
    const uint64_t w = gTapRing.writePos.load(std::memory_order_acquire);
    const uint64_t r = gTapRing.readPos.load(std::memory_order_relaxed);
    if (w <= r)
        return 0;
    const uint64_t avail = w - r;
    const uint32_t toRead = (max_frames < avail) ? max_frames : (uint32_t)avail;
    for (uint32_t i = 0; i < toRead; i++) {
        dst[i] = gTapRing.samples[(r + i) & kTapMask];
    }
    gTapRing.readPos.store(r + toRead, std::memory_order_release);
    return toRead;
}

int32_t rfmi_tap_sample_rate(void)
{
    return gTapRing.sampleRate.load(std::memory_order_acquire);
}

void rfmi_tap_clear(void)
{
    const uint64_t w = gTapRing.writePos.load(std::memory_order_acquire);
    gTapRing.readPos.store(w, std::memory_order_release);
}

} // extern "C"
