// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Standalone host unit test for UserDspWasm (#63 USER DSP):
//   1. Heavy ABI 0xF8 single-byte __hv_midiin fix (no spurious d1=0) + __hv_clock/__hv_start/__hv_stop/clock_bpm/transport_play
//   2. Live setPolyVoices(1 -> 4 -> 1) switching without module reload
//   3. True per-voice Faust MPE isolation: CC 74 (Slide), 0xD0 ChanPress, RPN 00 00 PB range, Master+Member bend summing
//   4. Faust [midi:clock] single-block pulse & auto-reset
//   5. Felucca ABI fl_dsp_transport(bpm, playing, beat_pos) & kChannelActive filtering

#include "UserDspWasm.h"

#include <cassert>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

namespace {

void appendU32Leb(std::vector<uint8_t> &out, uint32_t v)
{
    do {
        uint8_t b = (uint8_t)(v & 0x7Fu);
        v >>= 7;
        if (v) b |= 0x80u;
        out.push_back(b);
    } while (v);
}

void appendS32Leb(std::vector<uint8_t> &out, int32_t v)
{
    bool more = true;
    while (more) {
        uint8_t b = (uint8_t)(v & 0x7F);
        v >>= 7;
        if ((v == 0 && (b & 0x40) == 0) || (v == -1 && (b & 0x40) != 0)) {
            more = false;
        } else {
            b |= 0x80u;
        }
        out.push_back(b);
    }
}

void appendStr(std::vector<uint8_t> &out, const char *s)
{
    const uint32_t len = (uint32_t)std::strlen(s);
    appendU32Leb(out, len);
    out.insert(out.end(), (const uint8_t *)s, (const uint8_t *)s + len);
}

void appendSection(std::vector<uint8_t> &out, uint8_t secId, const std::vector<uint8_t> &payload)
{
    out.push_back(secId);
    appendU32Leb(out, (uint32_t)payload.size());
    out.insert(out.end(), payload.begin(), payload.end());
}

void appendF32(std::vector<uint8_t> &out, float f)
{
    uint32_t u = 0;
    std::memcpy(&u, &f, 4);
    out.push_back((uint8_t)(u & 0xFFu));
    out.push_back((uint8_t)((u >> 8) & 0xFFu));
    out.push_back((uint8_t)((u >> 16) & 0xFFu));
    out.push_back((uint8_t)((u >> 24) & 0xFFu));
}

// WASM opcodes
constexpr uint8_t kI32 = 0x7F;
constexpr uint8_t kF32 = 0x7D;
constexpr uint8_t kF64 = 0x7C;

std::vector<uint8_t> buildWasmHeader()
{
    return {0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00};
}

struct FuncSig {
    std::vector<uint8_t> params;
    std::vector<uint8_t> rets;
};

std::vector<uint8_t> encodeTypeSection(const std::vector<FuncSig> &sigs)
{
    std::vector<uint8_t> p;
    appendU32Leb(p, (uint32_t)sigs.size());
    for (const auto &s : sigs) {
        p.push_back(0x60);
        appendU32Leb(p, (uint32_t)s.params.size());
        p.insert(p.end(), s.params.begin(), s.params.end());
        appendU32Leb(p, (uint32_t)s.rets.size());
        p.insert(p.end(), s.rets.begin(), s.rets.end());
    }
    return p;
}

float measureNyquistAcAmp(const float *buf, uint32_t n)
{
    // Projects onto (-1)^i basis so a 5 Hz DC blocker has negligible effect
    double acc = 0.0;
    for (uint32_t i = 0; i < n; i++) {
        const double sign = (i & 1u) ? -1.0 : 1.0;
        acc += (double)buf[i] * sign;
    }
    return (float)(acc / (double)n);
}

// 1) Build Heavy (ABI_HVCC_HEAVY) test WASM binary:
// Memory layout at offset >= 16:
//   16: clock_count (i32)
//   20: start_count (i32)
//   24: stop_count (i32)
//   28: continue_count (i32)
//   32: last_bpm (f32)
//   36: last_play (f32)
//   40: midiin_count (i32)
//   64..: midiin bytes (i32 per entry)
std::vector<uint8_t> buildTestHeavyWasm()
{
    // Types:
    //  0: (f64) -> i32                       hv_new
    //  1: (i32, i32, i32, i32) -> ()         hv_process
    //  2: (i32) -> i32                       hv_stringToHash
    //  3: (i32, i32, f32) -> ()              hv_sendFloatToReceiver
    //  4: (i32, i32) -> ()                   hv_sendBangToReceiver
    //  5: (i32, i32, f64, f32, f32) -> ()    hv_sendMessageToReceiverFF
    const std::vector<FuncSig> sigs = {
        {{kF64}, {kI32}},
        {{kI32, kI32, kI32, kI32}, {}},
        {{kI32}, {kI32}},
        {{kI32, kI32, kF32}, {}},
        {{kI32, kI32}, {}},
        {{kI32, kI32, kF64, kF32, kF32}, {}},
    };
    std::vector<uint8_t> wasm = buildWasmHeader();
    appendSection(wasm, 1, encodeTypeSection(sigs));

    // Func section: 6 funcs -> types 0..5
    {
        std::vector<uint8_t> sec;
        appendU32Leb(sec, 6);
        for (uint32_t i = 0; i < 6; i++) appendU32Leb(sec, i);
        appendSection(wasm, 3, sec);
    }

    // Memory section: 2..2 pages
    appendSection(wasm, 5, {0x01, 0x01, 0x02, 0x02});

    // Export section
    {
        struct Exp { const char *name; uint8_t kind; uint32_t idx; };
        const Exp exps[] = {
            {"memory", 2, 0},
            {"hv_new", 0, 0},
            {"hv_process", 0, 1},
            {"hv_stringToHash", 0, 2},
            {"hv_sendFloatToReceiver", 0, 3},
            {"hv_sendBangToReceiver", 0, 4},
            {"hv_sendMessageToReceiverFF", 0, 5},
        };
        std::vector<uint8_t> sec;
        appendU32Leb(sec, 7);
        for (const auto &e : exps) {
            appendStr(sec, e.name);
            sec.push_back(e.kind);
            appendU32Leb(sec, e.idx);
        }
        appendSection(wasm, 7, sec);
    }

    // Code section (6 function bodies)
    std::vector<std::vector<uint8_t>> bodies;

    // 0: hv_new(sr) -> return 16 (ctx ptr) and zero counters [16..128)
    {
        std::vector<uint8_t> b = {0x00}; // 0 locals
        // i32.const 16; end
        b.push_back(0x41); appendS32Leb(b, 16);
        b.push_back(0x0B);
        bodies.push_back(b);
    }

    // 1: hv_process(ctx, inPtrs, outPtrs, nframes):
    // Write outL[0..n-1] = alternating Nyquist AC: midiin_count * 0.01 + clock_count * 0.02 + last_bpm * 0.0005 + last_play * 0.05
    // And outR[0..n-1] = alternating Nyquist AC: midiin_bytes[0] * 0.0001 + start_count * 0.01 + stop_count * 0.02 + midiin_count * 0.001
    {
        // Locals: 4: i32 outL, i32 outR, i32 i, f32 valL, f32 valR
        // 2 local groups: (3 x i32), (2 x f32)
        std::vector<uint8_t> b = {0x02, 0x03, kI32, 0x02, kF32};
        // outL = i32.load(local.get 2 + 0)
        b.insert(b.end(), {0x20, 0x02, 0x28, 0x02, 0x00, 0x21, 0x04});
        // outR = i32.load(local.get 2 + 4)
        b.insert(b.end(), {0x20, 0x02, 0x28, 0x02, 0x04, 0x21, 0x05});
        // valL = f32(midiin_count@40)*0.01 + f32(clock_count@16)*0.02 + last_bpm@32 * 0.0005 + last_play@36 * 0.05
        b.insert(b.end(), {0x41, 40, 0x28, 0x02, 0x00, 0xB2, 0x43}); appendF32(b, 0.01f); b.push_back(0x94);
        b.insert(b.end(), {0x41, 16, 0x28, 0x02, 0x00, 0xB2, 0x43}); appendF32(b, 0.02f); b.push_back(0x94); b.push_back(0x92);
        b.insert(b.end(), {0x41, 32, 0x2A, 0x02, 0x00, 0x43}); appendF32(b, 0.0005f); b.push_back(0x94); b.push_back(0x92);
        b.insert(b.end(), {0x41, 36, 0x2A, 0x02, 0x00, 0x43}); appendF32(b, 0.05f); b.push_back(0x94); b.push_back(0x92);
        b.insert(b.end(), {0x21, 0x07}); // local.set 7 (valL)

        // valR = f32(start_count@20)*0.02 + f32(stop_count@24)*0.04 + f32(midiin[0]@64)*0.0005 + f32(midiin[1]@68)*0.0001
        b.insert(b.end(), {0x41, 20, 0x28, 0x02, 0x00, 0xB2, 0x43}); appendF32(b, 0.02f); b.push_back(0x94);
        b.insert(b.end(), {0x41, 24, 0x28, 0x02, 0x00, 0xB2, 0x43}); appendF32(b, 0.04f); b.push_back(0x94); b.push_back(0x92);
        b.insert(b.end(), {0x41}); appendS32Leb(b, 64); b.insert(b.end(), {0x28, 0x02, 0x00, 0xB2, 0x43}); appendF32(b, 0.0005f); b.push_back(0x94); b.push_back(0x92);
        b.insert(b.end(), {0x41}); appendS32Leb(b, 68); b.insert(b.end(), {0x28, 0x02, 0x00, 0xB2, 0x43}); appendF32(b, 0.0001f); b.push_back(0x94); b.push_back(0x92);
        b.insert(b.end(), {0x21, 0x08}); // local.set 8 (valR)

        // i = 0; loop while i < nframes (local 3)
        b.insert(b.end(), {0x41, 0x00, 0x21, 0x06});
        b.insert(b.end(), {0x02, 0x40, 0x03, 0x40}); // block, loop
        // br_if 1 if i >= nframes
        b.insert(b.end(), {0x20, 0x06, 0x20, 0x03, 0x4E, 0x0D, 0x01});
        // sign = (i & 1) ? -1.0f : 1.0f
        // outL[i*4] = (i & 1) ? -valL : valL
        b.insert(b.end(), {0x20, 0x04, 0x20, 0x06, 0x41, 0x04, 0x6C, 0x6A}); // addrL = outL + i*4
        b.insert(b.end(), {0x20, 0x07, 0x8C}); // -valL (f32.neg)
        b.insert(b.end(), {0x20, 0x07});       // +valL
        b.insert(b.end(), {0x20, 0x06, 0x41, 0x01, 0x71, 0x1B}); // select(-valL, +valL, i&1)
        b.insert(b.end(), {0x38, 0x02, 0x00}); // f32.store
        // outR[i*4] = select(-valR, +valR, i&1)
        b.insert(b.end(), {0x20, 0x05, 0x20, 0x06, 0x41, 0x04, 0x6C, 0x6A});
        b.insert(b.end(), {0x20, 0x08, 0x8C, 0x20, 0x08, 0x20, 0x06, 0x41, 0x01, 0x71, 0x1B});
        b.insert(b.end(), {0x38, 0x02, 0x00});
        // i++
        b.insert(b.end(), {0x20, 0x06, 0x41, 0x01, 0x6A, 0x21, 0x06});
        b.insert(b.end(), {0x0C, 0x00, 0x0B, 0x0B, 0x0B}); // br 0, end loop, end block, end func
        bodies.push_back(b);
    }

    // 2: hv_stringToHash(ptr) -> FNV-1a 32-bit hash of C-string at ptr
    {
        // Locals: 1: i32 h, 2: i32 c
        std::vector<uint8_t> b = {0x01, 0x02, kI32};
        // h = 0x811c9dc5
        b.push_back(0x41); appendS32Leb(b, (int32_t)0x811c9dc5u); b.insert(b.end(), {0x21, 0x01});
        b.insert(b.end(), {0x02, 0x40, 0x03, 0x40});
        // c = i32.load8_u(ptr)
        b.insert(b.end(), {0x20, 0x00, 0x2D, 0x00, 0x00, 0x22, 0x02});
        // if c == 0 break
        b.insert(b.end(), {0x45, 0x0D, 0x01});
        // h = (h ^ c) * 0x01000193
        b.insert(b.end(), {0x20, 0x01, 0x20, 0x02, 0x73, 0x41});
        appendS32Leb(b, 0x01000193);
        b.insert(b.end(), {0x6C, 0x21, 0x01});
        // ptr++
        b.insert(b.end(), {0x20, 0x00, 0x41, 0x01, 0x6A, 0x21, 0x00});
        b.insert(b.end(), {0x0C, 0x00, 0x0B, 0x0B});
        b.insert(b.end(), {0x20, 0x01, 0x0B});
        bodies.push_back(b);
    }

    // Helper FNV-1a in C++ to match WASM #2
    auto fnv = [](const char *s) -> int32_t {
        uint32_t h = 0x811c9dc5u;
        for (; *s; s++) {
            h = (h ^ (uint8_t)*s) * 0x01000193u;
        }
        return (int32_t)h;
    };

    // 3: hv_sendFloatToReceiver(ctx, hash, val):
    // if hash == clock_bpm -> mem[32] = val
    // if hash == transport_play -> mem[36] = val
    {
        std::vector<uint8_t> b = {0x00};
        b.insert(b.end(), {0x20, 0x01, 0x41}); appendS32Leb(b, fnv("clock_bpm")); b.insert(b.end(), {0x46, 0x04, 0x40});
        b.insert(b.end(), {0x41, 32, 0x20, 0x02, 0x38, 0x02, 0x00, 0x0B});
        b.insert(b.end(), {0x20, 0x01, 0x41}); appendS32Leb(b, fnv("transport_play")); b.insert(b.end(), {0x46, 0x04, 0x40});
        b.insert(b.end(), {0x41, 36, 0x20, 0x02, 0x38, 0x02, 0x00, 0x0B});
        b.push_back(0x0B);
        bodies.push_back(b);
    }

    // 4: hv_sendBangToReceiver(ctx, hash): increment matching counter at 16, 20, 24, 28
    {
        std::vector<uint8_t> b = {0x00};
        auto incIf = [&](const char *nm, int addr) {
            b.insert(b.end(), {0x20, 0x01, 0x41}); appendS32Leb(b, fnv(nm)); b.insert(b.end(), {0x46, 0x04, 0x40});
            b.push_back(0x41); appendS32Leb(b, addr);
            b.push_back(0x41); appendS32Leb(b, addr);
            b.insert(b.end(), {0x28, 0x02, 0x00, 0x41, 0x01, 0x6A, 0x36, 0x02, 0x00, 0x0B});
        };
        incIf("__hv_clock", 16);
        incIf("__hv_start", 20);
        incIf("__hv_stop", 24);
        incIf("__hv_continue", 28);
        b.push_back(0x0B);
        bodies.push_back(b);
    }

    // 5: hv_sendMessageToReceiverFF(ctx, hash, ts, f0, f1)
    // if hash == "__hv_midiin": c = mem[40]; mem[64 + c*4] = i32_trunc_f32_s(f0); mem[40] = c + 1
    {
        // 1 local i32 c (local 5)
        std::vector<uint8_t> b = {0x01, 0x01, kI32};
        b.insert(b.end(), {0x20, 0x01, 0x41}); appendS32Leb(b, fnv("__hv_midiin")); b.insert(b.end(), {0x46, 0x04, 0x40});
        b.insert(b.end(), {0x41, 40, 0x28, 0x02, 0x00, 0x21, 0x05}); // c = mem[40]
        // addr = 64 + (c & 15) * 4
        b.push_back(0x41); appendS32Leb(b, 64);
        b.insert(b.end(), {0x20, 0x05, 0x41, 0x0F, 0x71, 0x41, 0x04, 0x6C, 0x6A});
        b.insert(b.end(), {0x20, 0x03, 0xA8, 0x36, 0x02, 0x00}); // store i32(f0)
        // mem[40] = c + 1
        b.insert(b.end(), {0x41, 40, 0x20, 0x05, 0x41, 0x01, 0x6A, 0x36, 0x02, 0x00});
        b.insert(b.end(), {0x0B, 0x0B});
        bodies.push_back(b);
    }

    {
        std::vector<uint8_t> sec;
        appendU32Leb(sec, (uint32_t)bodies.size());
        for (const auto &b : bodies) {
            appendU32Leb(sec, (uint32_t)b.size());
            sec.insert(sec.end(), b.begin(), b.end());
        }
        appendSection(wasm, 10, sec);
    }
    return wasm;
}

// 2) Build Faust (ABI_FAUST_WASM) Poly/MPE/Clock test WASM binary:
// DSP layout per voice (`getSize() == 64` bytes):
//   +0: freq (f32)
//   +4: gain (f32)
//   +8: gate (f32)
//  +12: slide (f32, CC 74)
//  +16: chanpress (f32, 0xD0)
//  +20: clock (f32, 0xF8)
//  +24: bpm (f32)
std::vector<uint8_t> buildTestFaustWasm()
{
    // Types:
    //  0: () -> i32                       getSize
    //  1: (i32) -> i32                    getNumInputs / getNumOutputs
    //  2: (i32, i32) -> ()                init
    //  3: (i32, i32, f32) -> ()           setParamValue
    //  4: (i32, i32, i32, i32) -> ()      compute
    const std::vector<FuncSig> sigs = {
        {{}, {kI32}},
        {{kI32}, {kI32}},
        {{kI32, kI32}, {}},
        {{kI32, kI32, kF32}, {}},
        {{kI32, kI32, kI32, kI32}, {}},
    };
    std::vector<uint8_t> wasm = buildWasmHeader();
    appendSection(wasm, 1, encodeTypeSection(sigs));

    // Funcs:
    // 0: getSize (type 0)
    // 1: getNumInputs (type 1)
    // 2: getNumOutputs (type 1)
    // 3: init (type 2)
    // 4: setParamValue (type 3)
    // 5: compute (type 4)
    appendSection(wasm, 3, {0x06, 0, 1, 1, 2, 3, 4});
    appendSection(wasm, 5, {0x01, 0x01, 0x04, 0x04});

    {
        struct Exp { const char *name; uint8_t kind; uint32_t idx; };
        const Exp exps[] = {
            {"memory", 2, 0},
            {"getSize", 0, 0},
            {"getNumInputs", 0, 1},
            {"getNumOutputs", 0, 2},
            {"init", 0, 3},
            {"setParamValue", 0, 4},
            {"compute", 0, 5},
        };
        std::vector<uint8_t> sec;
        appendU32Leb(sec, 7);
        for (const auto &e : exps) {
            appendStr(sec, e.name);
            sec.push_back(e.kind);
            appendU32Leb(sec, e.idx);
        }
        appendSection(wasm, 7, sec);
    }

    std::vector<std::vector<uint8_t>> bodies;
    // 0: getSize -> 64
    {
        std::vector<uint8_t> b = {0x00, 0x41}; appendS32Leb(b, 64); b.push_back(0x0B);
        bodies.push_back(b);
    }
    // 1: getNumInputs -> 0
    bodies.push_back({0x00, 0x41, 0x00, 0x0B});
    // 2: getNumOutputs -> 2
    bodies.push_back({0x00, 0x41, 0x02, 0x0B});
    // 3: init(dsp, sr): zero [dsp+0..dsp+28]
    {
        std::vector<uint8_t> b = {0x00};
        for (int off = 0; off < 32; off += 4) {
            b.insert(b.end(), {0x20, 0x00, 0x43}); appendF32(b, 0.0f);
            b.insert(b.end(), {0x38, 0x02, (uint8_t)off});
        }
        b.push_back(0x0B);
        bodies.push_back(b);
    }
    // 4: setParamValue(dsp, idx, val): mem[dsp + (idx & 7)*4] = val
    {
        std::vector<uint8_t> b = {0x00};
        b.insert(b.end(), {0x20, 0x00, 0x20, 0x01, 0x41, 0x07, 0x71, 0x41, 0x04, 0x6C, 0x6A});
        b.insert(b.end(), {0x20, 0x02, 0x38, 0x02, 0x00, 0x0B});
        bodies.push_back(b);
    }
    // 5: compute(dsp, count, ins, outs):
    //   outL[i] = (-1)^i * (gate * (0.04f + freq * 0.00001f) + clock * 0.1f + bpm * 0.0001f)
    //   outR[i] = (-1)^i * (gate * (slide * 0.1f + chanpress * 0.02f))
    {
        // Locals: 4: outL, 5: outR, 6: i, 7: valL, 8: valR
        std::vector<uint8_t> b = {0x02, 0x03, kI32, 0x02, kF32};
        b.insert(b.end(), {0x20, 0x03, 0x28, 0x02, 0x00, 0x21, 0x04});
        b.insert(b.end(), {0x20, 0x03, 0x28, 0x02, 0x04, 0x21, 0x05});

        // valL = gate*(0.04 + freq*0.00001) + clock*0.1 + bpm*0.0001
        b.insert(b.end(), {0x20, 0x00, 0x2A, 0x02, 8}); // gate
        b.push_back(0x43); appendF32(b, 0.04f);
        b.insert(b.end(), {0x20, 0x00, 0x2A, 0x02, 0, 0x43}); appendF32(b, 0.00001f); b.insert(b.end(), {0x94, 0x92});
        b.push_back(0x94); // gate*(...)
        b.insert(b.end(), {0x20, 0x00, 0x2A, 0x02, 20, 0x43}); appendF32(b, 0.1f); b.insert(b.end(), {0x94, 0x92});
        b.insert(b.end(), {0x20, 0x00, 0x2A, 0x02, 24, 0x43}); appendF32(b, 0.0001f); b.insert(b.end(), {0x94, 0x92});
        b.insert(b.end(), {0x21, 0x07});

        // valR = gate * (slide * 0.1 + chanpress * 0.02)
        b.insert(b.end(), {0x20, 0x00, 0x2A, 0x02, 8});
        b.insert(b.end(), {0x20, 0x00, 0x2A, 0x02, 12, 0x43}); appendF32(b, 0.1f); b.push_back(0x94);
        b.insert(b.end(), {0x20, 0x00, 0x2A, 0x02, 16, 0x43}); appendF32(b, 0.02f); b.insert(b.end(), {0x94, 0x92});
        b.push_back(0x94);
        b.insert(b.end(), {0x21, 0x08});

        // loop
        b.insert(b.end(), {0x41, 0x00, 0x21, 0x06, 0x02, 0x40, 0x03, 0x40});
        b.insert(b.end(), {0x20, 0x06, 0x20, 0x01, 0x4E, 0x0D, 0x01});
        b.insert(b.end(), {0x20, 0x04, 0x20, 0x06, 0x41, 0x04, 0x6C, 0x6A});
        b.insert(b.end(), {0x20, 0x07, 0x8C, 0x20, 0x07, 0x20, 0x06, 0x41, 0x01, 0x71, 0x1B, 0x38, 0x02, 0x00});
        b.insert(b.end(), {0x20, 0x05, 0x20, 0x06, 0x41, 0x04, 0x6C, 0x6A});
        b.insert(b.end(), {0x20, 0x08, 0x8C, 0x20, 0x08, 0x20, 0x06, 0x41, 0x01, 0x71, 0x1B, 0x38, 0x02, 0x00});
        b.insert(b.end(), {0x20, 0x06, 0x41, 0x01, 0x6A, 0x21, 0x06});
        b.insert(b.end(), {0x0C, 0x00, 0x0B, 0x0B, 0x0B});
        bodies.push_back(b);
    }

    {
        std::vector<uint8_t> sec;
        appendU32Leb(sec, (uint32_t)bodies.size());
        for (const auto &b : bodies) {
            appendU32Leb(sec, (uint32_t)b.size());
            sec.insert(sec.end(), b.begin(), b.end());
        }
        appendSection(wasm, 10, sec);
    }
    return wasm;
}

// 3) Build Felucca (ABI_FELUCCA) test WASM with fl_dsp_transport(f32 bpm, i32 playing, f32 beat_pos)
std::vector<uint8_t> buildTestFeluccaTransportWasm()
{
    // Types:
    //  0: (i32) -> ()                        fl_dsp_init
    //  1: (i32, f32) -> ()                   fl_dsp_set_param
    //  2: (i32, i32, i32, i32, i32) -> ()    fl_dsp_process
    //  3: (i32, i32, i32) -> ()              fl_dsp_midi
    //  4: (f32, i32, f32) -> ()              fl_dsp_transport
    const std::vector<FuncSig> sigs = {
        {{kI32}, {}},
        {{kI32, kF32}, {}},
        {{kI32, kI32, kI32, kI32, kI32}, {}},
        {{kI32, kI32, kI32}, {}},
        {{kF32, kI32, kF32}, {}},
    };
    std::vector<uint8_t> wasm = buildWasmHeader();
    appendSection(wasm, 1, encodeTypeSection(sigs));
    appendSection(wasm, 3, {0x05, 0, 1, 2, 3, 4});
    appendSection(wasm, 5, {0x01, 0x01, 0x02, 0x02});
    {
        struct Exp { const char *name; uint8_t kind; uint32_t idx; };
        const Exp exps[] = {
            {"memory", 2, 0},
            {"fl_dsp_init", 0, 0},
            {"fl_dsp_set_param", 0, 1},
            {"fl_dsp_process", 0, 2},
            {"fl_dsp_midi", 0, 3},
            {"fl_dsp_transport", 0, 4},
        };
        std::vector<uint8_t> sec;
        appendU32Leb(sec, 6);
        for (const auto &e : exps) {
            appendStr(sec, e.name);
            sec.push_back(e.kind);
            appendU32Leb(sec, e.idx);
        }
        appendSection(wasm, 7, sec);
    }

    std::vector<std::vector<uint8_t>> bodies;
    // 0: init(sr) -> store 120.0f at mem[16]
    {
        std::vector<uint8_t> b = {0x00, 0x41, 16, 0x43};
        appendF32(b, 120.0f);
        b.insert(b.end(), {0x38, 0x02, 0x00, 0x0B});
        bodies.push_back(b);
    }
    // 1: set_param -> nop
    bodies.push_back({0x00, 0x0B});
    // 2: process(inL, inR, outL, outR, nframes):
    //   outL[i] = (-1)^i * (playing@20 ? bpm@16 * 0.001f : 0.0f)
    //   outR[i] = (-1)^i * (beat_pos@24 * 0.01f + last_note@28 * 0.001f)
    {
        // locals: 5: i, 6: valL, 7: valR
        std::vector<uint8_t> b = {0x02, 0x01, kI32, 0x02, kF32};
        // valL = mem[20] ? mem[16]*0.001 : 0.0
        b.insert(b.end(), {0x41, 16, 0x2A, 0x02, 0x00, 0x43}); appendF32(b, 0.001f); b.push_back(0x94);
        b.push_back(0x43); appendF32(b, 0.0f);
        b.insert(b.end(), {0x41, 20, 0x28, 0x02, 0x00, 0x1B, 0x21, 0x06});
        // valR = mem[24]*0.01 + f32(mem[28])*0.001
        b.insert(b.end(), {0x41, 24, 0x2A, 0x02, 0x00, 0x43}); appendF32(b, 0.01f); b.push_back(0x94);
        b.insert(b.end(), {0x41, 28, 0x28, 0x02, 0x00, 0xB2, 0x43}); appendF32(b, 0.001f); b.insert(b.end(), {0x94, 0x92, 0x21, 0x07});
        // loop
        b.insert(b.end(), {0x41, 0x00, 0x21, 0x05, 0x02, 0x40, 0x03, 0x40});
        b.insert(b.end(), {0x20, 0x05, 0x20, 0x04, 0x4E, 0x0D, 0x01});
        b.insert(b.end(), {0x20, 0x02, 0x20, 0x05, 0x41, 0x04, 0x6C, 0x6A});
        b.insert(b.end(), {0x20, 0x06, 0x8C, 0x20, 0x06, 0x20, 0x05, 0x41, 0x01, 0x71, 0x1B, 0x38, 0x02, 0x00});
        b.insert(b.end(), {0x20, 0x03, 0x20, 0x05, 0x41, 0x04, 0x6C, 0x6A});
        b.insert(b.end(), {0x20, 0x07, 0x8C, 0x20, 0x07, 0x20, 0x05, 0x41, 0x01, 0x71, 0x1B, 0x38, 0x02, 0x00});
        b.insert(b.end(), {0x20, 0x05, 0x41, 0x01, 0x6A, 0x21, 0x05});
        b.insert(b.end(), {0x0C, 0x00, 0x0B, 0x0B, 0x0B});
        bodies.push_back(b);
    }
    // 3: fl_dsp_midi(st, d1, d2) -> if (st & 0xF0)==0x90 store d1 at mem[28]
    {
        std::vector<uint8_t> b;
        b.push_back(0x00);
        b.push_back(0x20); b.push_back(0x00);
        b.push_back(0x41); appendS32Leb(b, 0xF0);
        b.push_back(0x71);
        b.push_back(0x41); appendS32Leb(b, 0x90);
        b.insert(b.end(), {0x46, 0x04, 0x40});
        b.insert(b.end(), {0x41, 28, 0x20, 0x01, 0x36, 0x02, 0x00, 0x0B, 0x0B});
        bodies.push_back(b);
    }
    // 4: fl_dsp_transport(bpm, playing, beat_pos): mem[16]=bpm, mem[20]=playing, mem[24]=beat_pos
    {
        std::vector<uint8_t> b = {0x00};
        b.insert(b.end(), {0x41, 16, 0x20, 0x00, 0x38, 0x02, 0x00});
        b.insert(b.end(), {0x41, 20, 0x20, 0x01, 0x36, 0x02, 0x00});
        b.insert(b.end(), {0x41, 24, 0x20, 0x02, 0x38, 0x02, 0x00, 0x0B});
        bodies.push_back(b);
    }

    {
        std::vector<uint8_t> sec;
        appendU32Leb(sec, (uint32_t)bodies.size());
        for (const auto &b : bodies) {
            appendU32Leb(sec, (uint32_t)b.size());
            sec.insert(sec.end(), b.begin(), b.end());
        }
        appendSection(wasm, 10, sec);
    }
    return wasm;
}

void testHeavyClockAndSingleByte0xF8()
{
    const auto wasm = buildTestHeavyWasm();
    rfm::UserDspWasm dsp;
    char err[256] = {};
    if (!dsp.loadBytes(wasm.data(), (uint32_t)wasm.size(), "heavy_clk.wasm", err, sizeof(err))) {
        std::fprintf(stderr, "loadBytes heavy failed: %s\n", err);
        assert(false);
    }
    assert(dsp.abi() == rfm::UserDspWasm::kAbiHvccHeavy);
    dsp.setMode(rfm::UserDspWasm::kModeSynth);
    dsp.setDryWet(1.0f);

    // Send 0xF8 Clock (must pass ONLY 1 byte to __hv_midiin AND increment __hv_clock)
    assert(dsp.pushMidi(0xF8u, 0u, 0u));

    float L[256] = {}, R[256] = {};
    assert(dsp.process(L, R, 256));
    float ampL = measureNyquistAcAmp(L, 256);
    float ampR = measureNyquistAcAmp(R, 256);
    // Expected: midiin_count = 1 (0.01), clock_count = 1 (0.02), last_bpm = 120 (0.06), last_play = 0 -> L = 0.090
    // Expected R: midiin[0] = 0xF8 = 248 (0.124), midiin[1] = 0 -> R = 0.124
    assert(std::fabs(ampL - 0.090f) < 0.005f);
    assert(std::fabs(ampR - 0.124f) < 0.005f);

    // Send 0xFA Start + update BPM to 140.0
    dsp.setTransportState(140.0f, true, 0.25f);
    assert(dsp.pushMidi(0xFAu, 0u, 0u));
    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    ampL = measureNyquistAcAmp(L, 256);
    ampR = measureNyquistAcAmp(R, 256);
    // Expected: midiin_count = 2 (NOT 4!! proves 0xF8/0xFA did NOT emit spurious d1=0!), clock_count=1, bpm=140(0.07), play=1(0.05) -> L = 0.160
    // Expected R: start_count=1 (0.02), stop_count=0, midiin[0]=248 (0.124), midiin[1]=250=0xFA (0.025) -> R = 0.169
    assert(std::fabs(ampL - 0.160f) < 0.005f);
    assert(std::fabs(ampR - 0.169f) < 0.005f);

    // Send 0xFC Stop
    assert(dsp.pushMidi(0xFCu, 0u, 0u));
    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    ampL = measureNyquistAcAmp(L, 256);
    ampR = measureNyquistAcAmp(R, 256);
    // midiin_count = 3 (0.03), clock_count=1 (0.02), bpm=140 (0.07), play=0 (0) -> L = 0.120
    // start=1 (0.02), stop=1 (0.04), midiin[0]=248(0.124), midiin[1]=250(0.025) -> R = 0.209
    assert(std::fabs(ampL - 0.120f) < 0.005f);
    assert(std::fabs(ampR - 0.209f) < 0.005f);

    std::printf("[PASS] testHeavyClockAndSingleByte0xF8\n");
}

void testFaustLivePolyAndMpeIsolation()
{
    const auto wasm = buildTestFaustWasm();
    const char *metaJson = R"JSON({
        "name": "FaustMpePoly",
        "size": 64,
        "ui": [{
            "type": "vgroup",
            "label": "Synth",
            "items": [
                {"type": "hslider", "label": "freq", "index": 0, "init": 440, "min": 20, "max": 20000},
                {"type": "hslider", "label": "gain", "index": 1, "init": 0.5, "min": 0, "max": 1},
                {"type": "button",  "label": "gate", "index": 2, "init": 0, "min": 0, "max": 1},
                {"type": "hslider", "label": "Slide", "index": 3, "init": 0.0, "min": 0, "max": 1, "meta": [{"midi": "ctrl 74"}]},
                {"type": "hslider", "label": "Aftertouch", "index": 4, "init": 0.0, "min": 0, "max": 1, "meta": [{"midi": "chanpress"}]},
                {"type": "button",  "label": "ClockPulse", "index": 5, "init": 0, "min": 0, "max": 1, "meta": [{"midi": "clock"}]},
                {"type": "hslider", "label": "bpm", "index": 6, "init": 120, "min": 20, "max": 300}
            ]
        }]
    })JSON";

    rfm::UserDspWasm dsp;
    dsp.setPolyVoices(1); // Start in monophonic mode BEFORE loading
    dsp.setMode(rfm::UserDspWasm::kModeSynth);
    dsp.setDryWet(1.0f);

    char err[256] = {};
    if (!dsp.loadBytes(wasm.data(), (uint32_t)wasm.size(), "faust_mpe.wasm", metaJson, err, sizeof(err))) {
        std::fprintf(stderr, "loadBytes faust failed: %s\n", err);
        assert(false);
    }
    assert(dsp.abi() == rfm::UserDspWasm::kAbiFaustWasm);

    // 1) Verify monophonic stealing while polyVoices == 1
    assert(dsp.pushMidi(0x90u, 60u, 100u));
    assert(dsp.pushMidi(0x90u, 64u, 100u));
    float L[256] = {}, R[256] = {};
    assert(dsp.process(L, R, 256));
    float ampL = measureNyquistAcAmp(L, 256);
    // Single voice: 0.04 + 329.6*0.00001 + 120*0.0001 = 0.0553 (NOT 2 voices!)
    assert(ampL > 0.045f && ampL < 0.075f);

    // Release note 64, verify live switch 1V -> 4V without reloading!
    assert(dsp.pushMidi(0x80u, 64u, 0u));
    dsp.setPolyVoices(4);
    assert(dsp.pushMidi(0x90u, 60u, 100u));
    assert(dsp.pushMidi(0x90u, 64u, 100u));
    assert(dsp.pushMidi(0x90u, 67u, 100u));
    assert(dsp.pushMidi(0x90u, 72u, 100u));
    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    ampL = measureNyquistAcAmp(L, 256);
    // 4 active voices: 4 * (~0.043) + 4 * bpm*0.0001 (~0.048) ~= 0.22 (much greater than 1-voice ~0.055!)
    assert(ampL > 0.19f && ampL < 0.26f);
    assert(dsp.statusJson().find("\"poly_voices\":4") != std::string::npos);

    // All notes off, keep 4V and verify MPE per-voice isolation!
    assert(dsp.pushMidi(0xB0u, 123u, 0u));
    dsp.setChannelFilter(rfm::UserDspWasm::kChannelMpe);

    // Note A on MPE Member Ch 2 (0x91): note 60, CC74 = 127 (slide=1.0), 0xD1 = 127 (AT=1.0)
    // Note B on MPE Member Ch 3 (0x92): note 60, CC74 = 0 (slide=0.0), 0xD2 = 0 (AT=0.0)
    // Plus RPN 00 00 = 12 semitones on Ch 2; Master Ch 1 bend = +2 st; Member Ch 2 bend = +0.5 * 12 = +6 st -> Ch 2 total +8 st!
    assert(dsp.pushMidi(0xB1u, 101u, 0u));
    assert(dsp.pushMidi(0xB1u, 100u, 0u));
    assert(dsp.pushMidi(0xB1u, 6u, 12u));
    assert(dsp.pushMidi(0xE0u, 0x7Fu, 0x7Fu)); // Master Ch 1: ~+2 st
    assert(dsp.pushMidi(0xE1u, 0x00u, 0x60u)); // Ch 2: (12288-8192)/8192 = +0.5 * 12 = +6 st (total ~+8 st)

    assert(dsp.pushMidi(0x91u, 60u, 100u));
    assert(dsp.pushMidi(0xB1u, 74u, 127u));
    assert(dsp.pushMidi(0xD1u, 127u, 0u));

    assert(dsp.pushMidi(0x92u, 60u, 100u));
    assert(dsp.pushMidi(0xB2u, 74u, 0u));
    assert(dsp.pushMidi(0xD2u, 0u, 0u));

    // Silence Ch 2 temporarily to verify Ch 3 voice is untouched (Slide==0, AT==0, Freq==A4->C4+2st)!
    assert(dsp.pushMidi(0x81u, 60u, 0u));
    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    float ampR_ch3 = measureNyquistAcAmp(R, 256);
    float ampL_ch3 = measureNyquistAcAmp(L, 256);
    // Ch 3 has slide=0, AT=0 -> ampR should be 0.0!
    assert(std::fabs(ampR_ch3) < 0.002f);

    // Now turn Ch 3 off and re-trigger Ch 2 (note 60) - stored per-channel CC74/AT/PB must apply immediately!
    assert(dsp.pushMidi(0x82u, 60u, 0u));
    assert(dsp.pushMidi(0x91u, 60u, 100u));
    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    float ampR_ch2 = measureNyquistAcAmp(R, 256);
    float ampL_ch2 = measureNyquistAcAmp(L, 256);
    // Ch 2: slide=1.0 (0.10) + AT=1.0 (0.02) = 0.120!
    assert(std::fabs(ampR_ch2 - 0.120f) < 0.005f);
    // Ch 2 freq is +8 st higher than C4 (261.6 -> ~415.3 Hz) vs Ch 3 (+2 st = ~293.7 Hz) -> higher L!
    assert(ampL_ch2 > ampL_ch3 + 0.0005f);

    // 4) Faust [midi:clock] pulse + single-block auto-reset
    assert(dsp.pushMidi(0x81u, 60u, 0u));
    assert(dsp.pushMidi(0xF8u, 0u, 0u));
    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    float ampL_clk = measureNyquistAcAmp(L, 256);
    // 4 voices * (clock*0.1 + bpm(120)*0.0001) = 4*(0.1 + 0.012) = 0.448 (softClipTanh(0.448) ~= 0.42)
    assert(ampL_clk > 0.35f);

    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    float ampL_postClk = measureNyquistAcAmp(L, 256);
    // Clock auto-reset back to 0: 4 * (120*0.0001) = 0.048
    assert(ampL_postClk < 0.07f);

    std::printf("[PASS] testFaustLivePolyAndMpeIsolation\n");
}

void testFeluccaTransportAndActiveChannelFilter()
{
    const auto wasm = buildTestFeluccaTransportWasm();
    rfm::UserDspWasm dsp;
    char err[256] = {};
    if (!dsp.loadBytes(wasm.data(), (uint32_t)wasm.size(), "felucca_tr.wasm", err, sizeof(err))) {
        std::fprintf(stderr, "loadBytes felucca failed: %s\n", err);
        assert(false);
    }
    assert(dsp.abi() == rfm::UserDspWasm::kAbiFelucca);
    dsp.setMode(rfm::UserDspWasm::kModeSynth);
    dsp.setDryWet(1.0f);

    // Transport stopped -> L = 0
    dsp.setTransportState(135.0f, false, 0.0f);
    float L[256] = {}, R[256] = {};
    assert(dsp.process(L, R, 256));
    assert(std::fabs(measureNyquistAcAmp(L, 256)) < 0.002f);

    // Transport playing at 150 BPM, beatPos = 2.0 -> L = 0.150, R = 0.020
    dsp.setTransportState(150.0f, true, 2.0f);
    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    assert(std::fabs(measureNyquistAcAmp(L, 256) - 0.150f) < 0.006f);
    assert(std::fabs(measureNyquistAcAmp(R, 256) - 0.020f) < 0.004f);

    // kChannelActive filtering
    dsp.setChannelFilter(rfm::UserDspWasm::kChannelActive);
    dsp.setActiveChannel(3);
    const uint32_t beforeRx = dsp.midiRxCount();
    assert(dsp.pushMidi(0x90u, 60u, 100u)); // Ch 1 -> filtered out
    assert(dsp.pushMidi(0x92u, 64u, 100u)); // Ch 3 -> passes!
    std::memset(L, 0, sizeof(L));
    std::memset(R, 0, sizeof(R));
    assert(dsp.process(L, R, 256));
    assert(dsp.midiRxCount() == beforeRx + 1);
    // R = 2.0*0.01 + 64*0.001 = 0.084
    assert(std::fabs(measureNyquistAcAmp(R, 256) - 0.084f) < 0.004f);

    std::printf("[PASS] testFeluccaTransportAndActiveChannelFilter\n");
}

} // namespace

int main()
{
    testHeavyClockAndSingleByte0xF8();
    testFaustLivePolyAndMpeIsolation();
    testFeluccaTransportAndActiveChannelFilter();
    std::printf("ALL UserDspWasm MIDI/MPE/Clock host tests PASSED.\n");
    return 0;
}
