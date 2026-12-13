// SPDX-License-Identifier: GPL-3.0-only
// Standalone host C++17 unit test for AudioToMidiPyin.
// Compile: clang++ -std=c++17 -O2 -I.. ../AudioToMidiPyin.cpp test_pyin.cpp -o test_pyin
#include "AudioToMidiPyin.h"

#include <cassert>
#include <cmath>
#include <cstdio>
#include <vector>

namespace {

constexpr double kPi = 3.14159265358979323846;

std::vector<float> makeSine(double hz, int sampleRate, double sec, float amp = 0.5f)
{
    const int n = static_cast<int>(sampleRate * sec);
    std::vector<float> out(static_cast<size_t>(n));
    for (int i = 0; i < n; i++) {
        out[static_cast<size_t>(i)] = amp * static_cast<float>(std::sin(2.0 * kPi * hz * i / sampleRate));
    }
    return out;
}

std::vector<float> makeBandLimitedSaw(double hz, int sampleRate, double sec, float amp = 0.45f)
{
    const int n = static_cast<int>(sampleRate * sec);
    std::vector<float> out(static_cast<size_t>(n), 0.0f);
    const int maxHarm = static_cast<int>(std::floor((sampleRate * 0.4) / hz));
    const int harms = (maxHarm < 12) ? maxHarm : 12;
    for (int i = 0; i < n; i++) {
        double v = 0.0;
        for (int h = 1; h <= harms; h++) {
            v += std::sin(2.0 * kPi * hz * h * i / sampleRate) / static_cast<double>(h);
        }
        out[static_cast<size_t>(i)] = static_cast<float>(amp * (2.0 / kPi) * v);
    }
    return out;
}

double centsError(double detectedHz, double expectedHz)
{
    return 1200.0 * std::log2(detectedHz / expectedHz);
}

void testSinglePitchAccuracy(double hz, int expectedMidi, int sampleRate, bool sawtooth, const char *label)
{
    rfm::PyinConfig cfg;
    cfg.sampleRate = sampleRate;
    cfg.frameSize = 2048;
    cfg.hopSize = 256;
    cfg.pitchBendEnabled = true;

    rfm::AudioToMidiPyin pyin(cfg);
    std::vector<float> audio = sawtooth ? makeBandLimitedSaw(hz, sampleRate, 0.35) : makeSine(hz, sampleRate, 0.35);
    std::vector<rfm::PyinMidiEvent> events;

    // Feed in realistic 256-sample blocks
    for (size_t off = 0; off < audio.size(); off += 256) {
        const uint32_t k = static_cast<uint32_t>((audio.size() - off < 256) ? (audio.size() - off) : 256);
        pyin.process(audio.data() + off, k, &events);
    }

    const auto &t = pyin.telemetry();
    const double errCents = std::fabs(centsError(t.freqHz, hz));
    std::printf("  [%s @ %d Hz] detected=%.3f Hz (midi=%d, expected=%d), err=%.2f cents, conf=%.3f\n",
                label, sampleRate, t.freqHz, t.activeNote, expectedMidi, errCents, t.confidence);

    assert(t.voiced);
    assert(t.activeNote == expectedMidi);
    assert(errCents < 15.0);
    assert(t.confidence > 0.80f);

    bool sawNoteOn = false;
    for (const auto &ev : events) {
        if ((ev.status & 0xF0) == 0x90 && ev.d1 == expectedMidi && ev.d2 > 0) {
            sawNoteOn = true;
        }
    }
    assert(sawNoteOn);

    pyin.flush(&events);
    bool sawNoteOff = false;
    for (const auto &ev : events) {
        if ((ev.status & 0xF0) == 0x80 && ev.d1 == expectedMidi) {
            sawNoteOff = true;
        }
    }
    assert(sawNoteOff);
}

void testMelodyOnsetRelease()
{
    rfm::PyinConfig cfg;
    cfg.sampleRate = 48000;
    cfg.frameSize = 2048;
    cfg.hopSize = 256;
    cfg.pitchBendEnabled = false;
    cfg.minNoteMs = 40.0f;

    rfm::AudioToMidiPyin pyin(cfg);
    std::vector<float> buf;
    auto append = [&](const std::vector<float> &seg) {
        buf.insert(buf.end(), seg.begin(), seg.end());
    };
    auto appendSilence = [&](double sec) {
        buf.insert(buf.end(), static_cast<size_t>(cfg.sampleRate * sec), 0.0f);
    };

    append(makeBandLimitedSaw(130.8128, cfg.sampleRate, 0.30)); // C3 = 48
    appendSilence(0.10);
    append(makeSine(440.0, cfg.sampleRate, 0.30));              // A4 = 69
    appendSilence(0.10);
    append(makeSine(659.2551, cfg.sampleRate, 0.30));           // E5 = 76
    appendSilence(0.12);

    std::vector<rfm::PyinMidiEvent> events;
    pyin.process(buf.data(), static_cast<uint32_t>(buf.size()), &events);
    pyin.flush(&events);

    const auto notes = pyin.takeRecordedNotes();
    std::printf("  [Melody C3->A4->E5] recorded %zu notes:\n", notes.size());
    for (size_t i = 0; i < notes.size(); i++) {
        std::printf("    note[%zu]: midi=%d vel=%d start=%.3fs dur=%.3fs\n",
                    i, notes[i].note, notes[i].velocity, notes[i].startSec, notes[i].durationSec);
    }

    assert(notes.size() == 3);
    assert(notes[0].note == 48);
    assert(notes[1].note == 69);
    assert(notes[2].note == 76);
    for (const auto &n : notes) {
        assert(n.durationSec >= 0.22 && n.durationSec <= 0.36);
        assert(n.velocity >= 40 && n.velocity <= 127);
    }

    int noteOns = 0, noteOffs = 0;
    for (const auto &ev : events) {
        if ((ev.status & 0xF0) == 0x90) noteOns++;
        if ((ev.status & 0xF0) == 0x80) noteOffs++;
    }
    assert(noteOns == 3 && noteOffs == 3);
}

void testNoiseGateAndScaleQuantize()
{
    rfm::PyinConfig cfg;
    cfg.sampleRate = 44100;
    cfg.pitchBendEnabled = false;
    // C Major mask: C(0), D(2), E(4), F(5), G(7), A(9), B(11)
    cfg.scaleMask = (1u << 0) | (1u << 2) | (1u << 4) | (1u << 5) | (1u << 7) | (1u << 9) | (1u << 11);

    rfm::AudioToMidiPyin pyin(cfg);
    // Low-amplitude -70 dBFS signal must remain gated/unvoiced
    auto quiet = makeSine(440.0, 44100, 0.25, 0.0003f);
    std::vector<rfm::PyinMidiEvent> ev;
    pyin.process(quiet.data(), static_cast<uint32_t>(quiet.size()), &ev);
    assert(!pyin.telemetry().voiced);
    assert(ev.empty());

    // C#4 (277.18 Hz, MIDI 61) must snap to C4 (60) or D4 (62) in C Major
    pyin.reset();
    auto cSharp4 = makeSine(277.1826, 44100, 0.30, 0.5f);
    pyin.process(cSharp4.data(), static_cast<uint32_t>(cSharp4.size()), &ev);
    pyin.flush(&ev);
    const auto notes = pyin.takeRecordedNotes();
    assert(notes.size() == 1);
    assert(notes[0].note == 60 || notes[0].note == 62);
    std::printf("  [NoiseGate + CMaj Snap] C#4 snapped to MIDI %d\n", notes[0].note);
}

void testPitchBendTracking()
{
    rfm::PyinConfig cfg;
    cfg.sampleRate = 48000;
    cfg.pitchBendEnabled = true;

    rfm::AudioToMidiPyin pyin(cfg);
    std::vector<rfm::PyinMidiEvent> ev;
    // Start at A4 (440 Hz), then bend +75 cents (459.48 Hz)
    auto part1 = makeSine(440.0, 48000, 0.20, 0.5f);
    auto part2 = makeSine(440.0 * std::pow(2.0, 75.0 / 1200.0), 48000, 0.20, 0.5f);
    pyin.process(part1.data(), static_cast<uint32_t>(part1.size()), &ev);
    pyin.process(part2.data(), static_cast<uint32_t>(part2.size()), &ev);
    pyin.flush(&ev);

    bool sawUpwardBend = false;
    for (const auto &m : ev) {
        if ((m.status & 0xF0) == 0xE0) {
            const int bend14 = (m.d1 & 0x7F) | ((m.d2 & 0x7F) << 7);
            if (bend14 > 9500) sawUpwardBend = true;
        }
    }
    assert(sawUpwardBend);
    std::printf("  [PitchBend +/-2st] upward 0xE0 pitch bend verified\n");
}

} // namespace

int main()
{
    std::setvbuf(stdout, nullptr, _IONBF, 0);
    std::printf("Running AudioToMidiPyin C++ unit tests...\n");
    testSinglePitchAccuracy(440.0, 69, 48000, false, "A4 sine");
    testSinglePitchAccuracy(130.8128, 48, 44100, true, "C3 saw");
    testSinglePitchAccuracy(659.2551, 76, 48000, false, "E5 sine");
    testMelodyOnsetRelease();
    testNoiseGateAndScaleQuantize();
    testPitchBendTracking();
    std::printf("ALL AudioToMidiPyin TESTS PASSED.\n");
    return 0;
}
