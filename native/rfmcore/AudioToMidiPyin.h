// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Real-time monophonic pYIN (CMNDF + probabilistic multi-threshold + HMM pitch/voicing tracker)
// with RMS/HFC onset gating for ~10 ms Live MIDI Thru and Record-to-Notes transcription.
#pragma once

#include <cstdint>
#include <vector>

namespace rfm {

struct PyinConfig {
    int32_t sampleRate = 48000;
    int32_t frameSize = 2048;
    int32_t hopSize = 256;          // 256 (~5.3 ms @ 48 kHz) or 512
    uint8_t midiChannel = 0;        // 0..15
    bool pitchBendEnabled = true;   // true: +/-2 st 0xE0 pitch bend; false: semitone snap
    uint16_t scaleMask = 0x0FFF;    // 12-bit chromatic mask (bit pc = allow MIDI % 12 == pc)
    float gateDb = -46.0f;          // RMS noise gate in dBFS
    float minNoteMs = 40.0f;        // minimum recorded note duration in ms
    float minHz = 50.0f;
    float maxHz = 1800.0f;
};

struct PyinMidiEvent {
    uint8_t status = 0;
    uint8_t d1 = 0;
    uint8_t d2 = 0;
    double timestampSec = 0.0;
};

struct PyinRecordedNote {
    int32_t note = 60;
    int32_t velocity = 100;
    double startSec = 0.0;
    double durationSec = 0.0;
    float avgCents = 0.0f;
};

struct PyinTelemetry {
    float freqHz = 0.0f;
    float midiFloat = 0.0f;
    float cents = 0.0f;
    float confidence = 0.0f;
    float rms = 0.0f;
    int32_t activeNote = -1;
    bool voiced = false;
};

class AudioToMidiPyin {
public:
    explicit AudioToMidiPyin(const PyinConfig &cfg = PyinConfig{});

    void configure(const PyinConfig &cfg);
    const PyinConfig &config() const { return cfg_; }

    void reset();

    // Feed mono float samples in [-1, 1]; appends any newly triggered MIDI events into `outEvents` (optional).
    void process(const float *samples, uint32_t numSamples, std::vector<PyinMidiEvent> *outEvents = nullptr);

    // Flushes any currently held note (emitting Note Off into `outEvents` if non-null) at end of capture.
    void flush(std::vector<PyinMidiEvent> *outEvents = nullptr);

    const PyinTelemetry &telemetry() const { return telemetry_; }

    // Drains completed recorded notes so far.
    std::vector<PyinRecordedNote> takeRecordedNotes();

    // Non-destructive snapshot of completed recorded notes.
    const std::vector<PyinRecordedNote> &recordedNotes() const { return recorded_; }

    static int32_t snapToScale(int32_t midiNote, uint16_t scaleMask);

private:
    static constexpr int32_t kMinMidi = 21;   // A0
    static constexpr int32_t kMaxMidi = 108;  // C8
    static constexpr int32_t kNumNotes = kMaxMidi - kMinMidi + 1; // 88
    static constexpr int32_t kNumStates = kNumNotes + 1;          // 88 voiced + 1 unvoiced

    void processFrame(std::vector<PyinMidiEvent> *outEvents);
    void releaseActiveNote(double timeSec, std::vector<PyinMidiEvent> *outEvents);
    void triggerNote(int32_t note, int32_t vel, float cents, double timeSec, std::vector<PyinMidiEvent> *outEvents);
    void emitBend(int32_t bend14, double timeSec, std::vector<PyinMidiEvent> *outEvents);

    PyinConfig cfg_;
    std::vector<float> frameBuf_;
    uint32_t frameFill_ = 0;
    uint64_t totalSamples_ = 0;

    std::vector<float> diff_;
    std::vector<float> cmndf_;
    std::vector<float> hmmProb_;
    std::vector<float> hmmNext_;
    std::vector<float> candFreq_;
    std::vector<float> candWeight_;

    float prevRms_ = 0.0f;
    float prevHfc_ = 0.0f;

    int32_t activeNote_ = -1;
    int32_t activeVel_ = 100;
    double activeStartSec_ = 0.0;
    double activeCentsSum_ = 0.0;
    int32_t activeCentsCount_ = 0;
    int32_t lastBend14_ = 8192;

    int32_t pendingNote_ = -1;
    int32_t pendingCount_ = 0;
    int32_t switchNote_ = -1;
    int32_t switchCount_ = 0;
    int32_t silenceCount_ = 0;

    PyinTelemetry telemetry_{};
    std::vector<PyinRecordedNote> recorded_;
};

} // namespace rfm
