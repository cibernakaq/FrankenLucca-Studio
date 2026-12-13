// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
#include "AudioToMidiPyin.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace rfm {

namespace {

inline float clampf(float v, float lo, float hi)
{
    return (v < lo) ? lo : (v > hi ? hi : v);
}

inline int32_t clampi(int32_t v, int32_t lo, int32_t hi)
{
    return (v < lo) ? lo : (v > hi ? hi : v);
}

inline float freqToMidi(float hz)
{
    if (hz <= 1.0f) return 0.0f;
    return 69.0f + 12.0f * std::log2(hz / 440.0f);
}

// Beta-like pYIN threshold weights across 16 thresholds in [0.02..0.35], favoring low CMNDF dips.
float pyinCandidateProbability(float cmndfVal)
{
    if (cmndfVal >= 0.40f) return 0.0f;
    constexpr int kThresholds = 16;
    float num = 0.0f;
    float den = 0.0f;
    for (int i = 0; i < kThresholds; i++) {
        const float t = 0.02f + (0.33f * i) / (kThresholds - 1);
        const float w = (1.0f - t) * (1.0f - t);
        den += w;
        if (cmndfVal <= t)
            num += w;
    }
    const float base = (den > 0.0f) ? (num / den) : 0.0f;
    const float sharpness = clampf(1.0f - cmndfVal * 2.0f, 0.05f, 1.0f);
    return base * (0.4f + 0.6f * sharpness);
}

} // namespace

AudioToMidiPyin::AudioToMidiPyin(const PyinConfig &cfg)
{
    configure(cfg);
}

void AudioToMidiPyin::configure(const PyinConfig &cfg)
{
    cfg_ = cfg;
    cfg_.sampleRate = clampi(cfg_.sampleRate, 16000, 96000);
    if (cfg_.frameSize < 512) cfg_.frameSize = 512;
    if (cfg_.frameSize > 4096) cfg_.frameSize = 4096;
    if (cfg_.hopSize < 64) cfg_.hopSize = 64;
    if (cfg_.hopSize > cfg_.frameSize / 2) cfg_.hopSize = cfg_.frameSize / 2;
    cfg_.midiChannel = static_cast<uint8_t>(cfg_.midiChannel & 0x0F);
    if (cfg_.minHz < 25.0f) cfg_.minHz = 25.0f;
    if (cfg_.maxHz > cfg_.sampleRate * 0.4f) cfg_.maxHz = cfg_.sampleRate * 0.4f;
    if (cfg_.minNoteMs < 10.0f) cfg_.minNoteMs = 10.0f;
    reset();
}

void AudioToMidiPyin::reset()
{
    frameBuf_.assign(static_cast<size_t>(cfg_.frameSize), 0.0f);
    frameFill_ = 0;
    totalSamples_ = 0;

    const int32_t maxTau = cfg_.frameSize / 2;
    diff_.assign(static_cast<size_t>(maxTau + 1), 0.0f);
    cmndf_.assign(static_cast<size_t>(maxTau + 1), 1.0f);

    hmmProb_.assign(static_cast<size_t>(kNumStates), 0.0f);
    hmmNext_.assign(static_cast<size_t>(kNumStates), 0.0f);
    hmmProb_[kNumStates - 1] = 1.0f; // start unvoiced

    candFreq_.assign(static_cast<size_t>(kNumNotes), 0.0f);
    candWeight_.assign(static_cast<size_t>(kNumNotes), 0.0f);

    prevRms_ = 0.0f;
    prevHfc_ = 0.0f;
    activeNote_ = -1;
    activeVel_ = 100;
    activeStartSec_ = 0.0;
    activeCentsSum_ = 0.0;
    activeCentsCount_ = 0;
    lastBend14_ = 8192;

    pendingNote_ = -1;
    pendingCount_ = 0;
    switchNote_ = -1;
    switchCount_ = 0;
    silenceCount_ = 0;

    telemetry_ = PyinTelemetry{};
    recorded_.clear();
}

int32_t AudioToMidiPyin::snapToScale(int32_t midiNote, uint16_t scaleMask)
{
    const int32_t clamped = clampi(midiNote, 0, 127);
    const uint16_t mask = scaleMask & 0x0FFF;
    if (mask == 0 || mask == 0x0FFF)
        return clamped;
    const int32_t pc = clamped % 12;
    if ((mask & (1u << pc)) != 0)
        return clamped;
    for (int32_t d = 1; d <= 6; d++) {
        if (clamped + d <= 127 && (mask & (1u << ((clamped + d) % 12))) != 0)
            return clamped + d;
        if (clamped - d >= 0 && (mask & (1u << ((clamped - d) % 12))) != 0)
            return clamped - d;
    }
    return clamped;
}

void AudioToMidiPyin::process(const float *samples, uint32_t numSamples, std::vector<PyinMidiEvent> *outEvents)
{
    if (!samples || numSamples == 0)
        return;

    uint32_t idx = 0;
    while (idx < numSamples) {
        const uint32_t need = static_cast<uint32_t>(cfg_.frameSize) - frameFill_;
        const uint32_t take = (numSamples - idx < need) ? (numSamples - idx) : need;
        std::memcpy(frameBuf_.data() + frameFill_, samples + idx, take * sizeof(float));
        frameFill_ += take;
        totalSamples_ += take;
        idx += take;

        if (frameFill_ == static_cast<uint32_t>(cfg_.frameSize)) {
            processFrame(outEvents);
            const uint32_t hop = static_cast<uint32_t>(cfg_.hopSize);
            const uint32_t keep = static_cast<uint32_t>(cfg_.frameSize) - hop;
            std::memmove(frameBuf_.data(), frameBuf_.data() + hop, keep * sizeof(float));
            frameFill_ = keep;
        }
    }
}

void AudioToMidiPyin::flush(std::vector<PyinMidiEvent> *outEvents)
{
    const double nowSec = static_cast<double>(totalSamples_) / static_cast<double>(cfg_.sampleRate);
    if (activeNote_ >= 0) {
        releaseActiveNote(nowSec, outEvents);
    }
    pendingNote_ = -1;
    pendingCount_ = 0;
    switchNote_ = -1;
    switchCount_ = 0;
    silenceCount_ = 0;
    telemetry_.voiced = false;
    telemetry_.activeNote = -1;
}

std::vector<PyinRecordedNote> AudioToMidiPyin::takeRecordedNotes()
{
    std::vector<PyinRecordedNote> out;
    out.swap(recorded_);
    return out;
}

void AudioToMidiPyin::releaseActiveNote(double timeSec, std::vector<PyinMidiEvent> *outEvents)
{
    if (activeNote_ < 0)
        return;

    if (outEvents) {
        if (lastBend14_ != 8192) {
            emitBend(8192, timeSec, outEvents);
        }
        PyinMidiEvent off;
        off.status = static_cast<uint8_t>(0x80 | (cfg_.midiChannel & 0x0F));
        off.d1 = static_cast<uint8_t>(activeNote_ & 0x7F);
        off.d2 = 0;
        off.timestampSec = timeSec;
        outEvents->push_back(off);
    }

    const double durSec = std::max(0.0, timeSec - activeStartSec_);
    if (durSec * 1000.0 >= static_cast<double>(cfg_.minNoteMs)) {
        PyinRecordedNote rec;
        rec.note = activeNote_;
        rec.velocity = activeVel_;
        rec.startSec = activeStartSec_;
        rec.durationSec = durSec;
        rec.avgCents = (activeCentsCount_ > 0) ? static_cast<float>(activeCentsSum_ / activeCentsCount_) : 0.0f;
        recorded_.push_back(rec);
    }

    activeNote_ = -1;
    lastBend14_ = 8192;
}

void AudioToMidiPyin::triggerNote(int32_t note, int32_t vel, float cents, double timeSec, std::vector<PyinMidiEvent> *outEvents)
{
    if (activeNote_ >= 0) {
        releaseActiveNote(timeSec, outEvents);
    }
    activeNote_ = clampi(note, 0, 127);
    activeVel_ = clampi(vel, 1, 127);
    activeStartSec_ = timeSec;
    activeCentsSum_ = cents;
    activeCentsCount_ = 1;
    lastBend14_ = 8192;

    if (outEvents) {
        PyinMidiEvent on;
        on.status = static_cast<uint8_t>(0x90 | (cfg_.midiChannel & 0x0F));
        on.d1 = static_cast<uint8_t>(activeNote_ & 0x7F);
        on.d2 = static_cast<uint8_t>(activeVel_ & 0x7F);
        on.timestampSec = timeSec;
        outEvents->push_back(on);

        if (cfg_.pitchBendEnabled) {
            const int32_t bend = clampi(8192 + static_cast<int32_t>(std::lround((cents / 200.0f) * 8192.0f)), 0, 16383);
            if (std::abs(bend - 8192) >= 64) {
                emitBend(bend, timeSec, outEvents);
            }
        }
    }
}

void AudioToMidiPyin::emitBend(int32_t bend14, double timeSec, std::vector<PyinMidiEvent> *outEvents)
{
    const int32_t b = clampi(bend14, 0, 16383);
    lastBend14_ = b;
    if (outEvents) {
        PyinMidiEvent ev;
        ev.status = static_cast<uint8_t>(0xE0 | (cfg_.midiChannel & 0x0F));
        ev.d1 = static_cast<uint8_t>(b & 0x7F);
        ev.d2 = static_cast<uint8_t>((b >> 7) & 0x7F);
        ev.timestampSec = timeSec;
        outEvents->push_back(ev);
    }
}

void AudioToMidiPyin::processFrame(std::vector<PyinMidiEvent> *outEvents)
{
    const int32_t N = cfg_.frameSize;
    const double sr = static_cast<double>(cfg_.sampleRate);
    const double frameEndSec = static_cast<double>(totalSamples_) / sr;

    // 1. RMS & High-Frequency Content (first-difference energy) for noise gate + onset detection
    double sumSq = 0.0;
    double sumHfc = 0.0;
    float prevX = frameBuf_[0];
    for (int32_t i = 0; i < N; i++) {
        const float x = frameBuf_[i];
        sumSq += static_cast<double>(x) * static_cast<double>(x);
        if (i > 0) {
            sumHfc += std::fabs(x - prevX);
        }
        prevX = x;
    }
    const float rms = static_cast<float>(std::sqrt(sumSq / static_cast<double>(N)));
    const float hfc = static_cast<float>(sumHfc / static_cast<double>(N));
    const float gateLin = std::pow(10.0f, cfg_.gateDb / 20.0f);

    const bool strongOnset = (rms > gateLin * 2.0f) &&
        ((prevRms_ > 1e-6f && rms > prevRms_ * 1.65f) ||
         (prevHfc_ > 1e-6f && hfc > prevHfc_ * 1.75f && rms > prevRms_ * 1.2f));

    std::fill(candFreq_.begin(), candFreq_.end(), 0.0f);
    std::fill(candWeight_.begin(), candWeight_.end(), 0.0f);

    float minCmndf = 1.0f;
    float totalCandWeight = 0.0f;

    if (rms >= gateLin) {
        const int32_t tauMin = clampi(static_cast<int32_t>(std::floor(sr / cfg_.maxHz)), 2, N / 4);
        const int32_t tauMax = clampi(static_cast<int32_t>(std::ceil(sr / cfg_.minHz)), tauMin + 4, N / 2);
        const int32_t W = N - tauMax;

        // 2. YIN squared difference + CMNDF
        diff_[0] = 0.0f;
        cmndf_[0] = 1.0f;
        double runningSum = 0.0;
        for (int32_t tau = 1; tau <= tauMax; tau++) {
            double acc = 0.0;
            const float *x0 = frameBuf_.data();
            const float *x1 = frameBuf_.data() + tau;
            for (int32_t j = 0; j < W; j++) {
                const float d = x0[j] - x1[j];
                acc += static_cast<double>(d) * static_cast<double>(d);
            }
            diff_[tau] = static_cast<float>(acc);
            runningSum += acc;
            if (runningSum > 1e-12) {
                cmndf_[tau] = static_cast<float>((acc * static_cast<double>(tau)) / runningSum);
            } else {
                cmndf_[tau] = 1.0f;
            }
            if (tau >= tauMin && cmndf_[tau] < minCmndf) {
                minCmndf = cmndf_[tau];
            }
        }

        // 3. pYIN local minima candidate extraction + parabolic interpolation + octave disambiguation
        struct RawCand {
            int32_t tau;
            float tauInterp;
            float val;
            float weight;
        };
        std::vector<RawCand> raws;
        raws.reserve(16);

        for (int32_t tau = tauMin; tau < tauMax; tau++) {
            const float s1 = cmndf_[tau];
            if (s1 >= 0.40f) continue;
            const float s0 = (tau > 1) ? cmndf_[tau - 1] : 1.0f;
            const float s2 = cmndf_[tau + 1];
            const bool isMin = (tau == tauMin) ? (s1 < s2) : (s1 <= s0 && s1 < s2);
            if (!isMin) continue;

            float delta = 0.0f;
            if (tau > 1) {
                const float denom = 2.0f * (s0 - 2.0f * s1 + s2);
                if (std::fabs(denom) > 1e-9f) {
                    delta = clampf((s0 - s2) / denom, -0.5f, 0.5f);
                }
            }
            const float tauInterp = static_cast<float>(tau) + delta;
            float w = pyinCandidateProbability(s1);

            // Suppress ALL subharmonics (k * tau, k >= 2) when an earlier fundamental dip is strong.
            // Without this, high notes (e.g. E5) create dense clusters of 8*tau..13*tau dips 1-2 semitones apart.
            for (const auto &prev : raws) {
                const float ratio = tauInterp / prev.tauInterp;
                const float kNearest = std::round(ratio);
                if (kNearest >= 2.0f &&
                    std::fabs(ratio - kNearest) < 0.08f * kNearest * 0.5f + 0.05f &&
                    std::fabs(ratio - kNearest) / kNearest < 0.06f &&
                    prev.val < 0.20f) {
                    w *= (prev.val < 0.10f) ? 0.01f : 0.08f;
                    break;
                }
            }

            if (w > 0.005f) {
                raws.push_back({tau, tauInterp, s1, w});
            }
        }

        for (const auto &rc : raws) {
            const float hz = static_cast<float>(sr / static_cast<double>(rc.tauInterp));
            const float mf = freqToMidi(hz);
            const int32_t note = static_cast<int32_t>(std::lround(mf));
            if (note >= kMinMidi && note <= kMaxMidi) {
                const int32_t bin = note - kMinMidi;
                if (rc.weight > candWeight_[bin]) {
                    candWeight_[bin] = rc.weight;
                    candFreq_[bin] = hz;
                } else {
                    candWeight_[bin] += rc.weight * 0.25f;
                }
                totalCandWeight += rc.weight;
            }
        }
    }

    // 4. HMM Forward Update across 88 voiced semitone states + 1 unvoiced state
    std::fill(hmmNext_.begin(), hmmNext_.end(), 0.0f);
    const int32_t unvoicedIdx = kNumStates - 1;

    float unvoicedIncoming = hmmProb_[unvoicedIdx] * 0.80f;
    float voicedFromUnvoiced = (hmmProb_[unvoicedIdx] * 0.20f) / static_cast<float>(kNumNotes);

    for (int32_t s = 0; s < kNumNotes; s++) {
        const float p = hmmProb_[s];
        if (p < 1e-7f) continue;
        hmmNext_[s] += p * 0.78f;
        if (s > 0) hmmNext_[s - 1] += p * 0.075f;
        if (s + 1 < kNumNotes) hmmNext_[s + 1] += p * 0.075f;
        if (s > 1) hmmNext_[s - 2] += p * 0.015f;
        if (s + 2 < kNumNotes) hmmNext_[s + 2] += p * 0.015f;
        unvoicedIncoming += p * 0.04f;
    }
    for (int32_t s = 0; s < kNumNotes; s++) {
        hmmNext_[s] += voicedFromUnvoiced;
    }
    hmmNext_[unvoicedIdx] = unvoicedIncoming;

    const bool havePitchEvidence = (rms >= gateLin) && (totalCandWeight > 0.02f);
    const float unvoicedObs = havePitchEvidence ? clampf(minCmndf * 1.8f, 0.02f, 0.90f) : 0.99f;

    float probSum = 0.0f;
    for (int32_t s = 0; s < kNumNotes; s++) {
        const float obs = havePitchEvidence ? (0.002f + candWeight_[s]) : 0.0005f;
        hmmNext_[s] *= obs;
        probSum += hmmNext_[s];
    }
    hmmNext_[unvoicedIdx] *= unvoicedObs;
    probSum += hmmNext_[unvoicedIdx];

    int32_t bestState = unvoicedIdx;
    float bestProb = -1.0f;
    if (probSum > 1e-12f) {
        const float inv = 1.0f / probSum;
        for (int32_t s = 0; s < kNumStates; s++) {
            hmmProb_[s] = hmmNext_[s] * inv;
            if (hmmProb_[s] > bestProb) {
                bestProb = hmmProb_[s];
                bestState = s;
            }
        }
    } else {
        std::fill(hmmProb_.begin(), hmmProb_.end(), 0.0f);
        hmmProb_[unvoicedIdx] = 1.0f;
        bestState = unvoicedIdx;
    }

    // Fallback to direct strongest candidate on sharp onsets so attack latency stays <= 2 hops
    int32_t directBestBin = -1;
    float directBestW = 0.0f;
    for (int32_t s = 0; s < kNumNotes; s++) {
        if (candWeight_[s] > directBestW) {
            directBestW = candWeight_[s];
            directBestBin = s;
        }
    }
    if (bestState == unvoicedIdx && havePitchEvidence && directBestBin >= 0 && directBestW > 0.35f && minCmndf < 0.14f) {
        bestState = directBestBin;
    }

    // 5. Update note state machine & telemetry
    const bool voiced = (bestState < kNumNotes) && havePitchEvidence && (candFreq_[bestState] > 1.0f || directBestBin >= 0);
    if (voiced) {
        const int32_t bin = (candFreq_[bestState] > 1.0f) ? bestState : directBestBin;
        const float hz = candFreq_[bin];
        const float exactMidi = freqToMidi(hz);
        const int32_t rawNote = static_cast<int32_t>(std::lround(exactMidi));
        const int32_t snappedNote = snapToScale(rawNote, cfg_.scaleMask);
        const float cents = (exactMidi - static_cast<float>(snappedNote)) * 100.0f;
        const float conf = clampf(1.0f - minCmndf, 0.0f, 1.0f);
        const float db = 20.0f * std::log10(std::max(rms, 1e-5f));
        const int32_t vel = clampi(static_cast<int32_t>(std::lround(48.0f + (db + 46.0f) * 1.9f)), 32, 127);

        silenceCount_ = 0;

        if (activeNote_ < 0) {
            if (pendingNote_ == snappedNote) {
                pendingCount_++;
            } else {
                pendingNote_ = snappedNote;
                pendingCount_ = 1;
            }
            const int32_t needed = (strongOnset && minCmndf < 0.10f) ? 1 : 2;
            if (pendingCount_ >= needed) {
                triggerNote(snappedNote, vel, cents, frameEndSec, outEvents);
                pendingNote_ = -1;
                pendingCount_ = 0;
                switchNote_ = -1;
                switchCount_ = 0;
            }
        } else {
            const float diffFromActive = exactMidi - static_cast<float>(activeNote_);
            const bool wantRetrigger = cfg_.pitchBendEnabled
                ? (std::fabs(diffFromActive) > 1.85f || (strongOnset && snappedNote != activeNote_))
                : (snappedNote != activeNote_);

            if (wantRetrigger) {
                if (switchNote_ == snappedNote) {
                    switchCount_++;
                } else {
                    switchNote_ = snappedNote;
                    switchCount_ = 1;
                }
                const int32_t needed = strongOnset ? 1 : 2;
                if (switchCount_ >= needed) {
                    triggerNote(snappedNote, vel, cents, frameEndSec, outEvents);
                    switchNote_ = -1;
                    switchCount_ = 0;
                }
            } else {
                switchNote_ = -1;
                switchCount_ = 0;
                activeCentsSum_ += cents;
                activeCentsCount_++;

                if (cfg_.pitchBendEnabled) {
                    const float bendNorm = clampf(diffFromActive / 2.0f, -1.0f, 1.0f);
                    const int32_t bend14 = clampi(8192 + static_cast<int32_t>(std::lround(bendNorm * 8192.0f)), 0, 16383);
                    if (std::abs(bend14 - lastBend14_) >= 64) {
                        emitBend(bend14, frameEndSec, outEvents);
                    }
                }
            }
        }

        telemetry_.freqHz = hz;
        telemetry_.midiFloat = exactMidi;
        telemetry_.cents = cents;
        telemetry_.confidence = conf;
        telemetry_.rms = rms;
        telemetry_.activeNote = (activeNote_ >= 0) ? activeNote_ : snappedNote;
        telemetry_.voiced = true;
    } else {
        pendingNote_ = -1;
        pendingCount_ = 0;
        switchNote_ = -1;
        switchCount_ = 0;

        if (activeNote_ >= 0) {
            silenceCount_++;
            const int32_t releaseHops = (cfg_.hopSize <= 256) ? 3 : 2;
            if (silenceCount_ >= releaseHops) {
                releaseActiveNote(frameEndSec, outEvents);
                silenceCount_ = 0;
            }
        }

        telemetry_.freqHz = 0.0f;
        telemetry_.midiFloat = 0.0f;
        telemetry_.cents = 0.0f;
        telemetry_.confidence = 0.0f;
        telemetry_.rms = rms;
        telemetry_.activeNote = activeNote_;
        telemetry_.voiced = false;
    }

    prevRms_ = rms;
    prevHfc_ = hfc;
}

} // namespace rfm
