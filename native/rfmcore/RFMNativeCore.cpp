// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Copied from RemoteFM1IOS 0d1a98b RFMKit/Sources/RFMCore/RFMNativeCore.cpp; changes: rfm::nowTicks instead of mach_absolute_time; the slot is the Android loader's (RFMSlots.h).
// NativeCore: the core backend (RFMCoreBackend.h) over a slot framework's fm1core_t, and the tests' stalling
// decorator.
#include "RFMCoreBackend.h"

#include "RFMFileApi.h"
#include "RFMRealtime.h"

#include <algorithm>
#include <cstdio>
#include <cstring>
#include <vector>

#include "RFMSlots.h"

namespace rfm {

int CoreBackend::param_find(const char *name) const
{
    if (!name)
        return -1;
    for (uint32_t i = 0; i < param_count(); i++)
        if (const CoreParam *p = param(i); p && p->name == name)
            return (int)i;
    return -1;
}

bool CoreBackend::cleanLabel(const char *s, size_t max, std::string *out)
{
    if (!s)
        return false;
    std::string o;
    for (size_t i = 0; i < max && s[i]; i++)
        if ((unsigned char)s[i] >= 0x20 && (unsigned char)s[i] < 0x7f)
            o += s[i];
    auto trim = [](std::string &t) {
        const size_t a = t.find_first_not_of(' ');
        t = a == std::string::npos ? std::string() : t.substr(a, t.find_last_not_of(' ') - a + 1);
    };
    trim(o);
    if (o.size() > 10)
        o.resize(10);
    trim(o);
    if (out)
        *out = o;
    return true;
}

namespace {

std::string str(const char *s) { return s ? s : ""; }

struct fm1core_fb_info_t {
    uint32_t magic;
    uint32_t version;
    uint16_t max_w, max_h, width, height, stride, pad;
    uint32_t writes, flags;
    const uint16_t *px;
};

using fm1_fs_req_fn = int32_t (*)(int32_t, const char *, int32_t, int64_t, void *, int32_t, void *);
using fm1_fs_poll_fn = int32_t (*)(int32_t, void *);
using fm1_fs_cancel_fn = void (*)(int32_t, void *);
using fm1_fs_changed_fn = int32_t (*)(void *);
using fm1_fs_apply_fn = void (*)(void *);

class NativeCore final : public CoreBackend {
public:
    explicit NativeCore(SlotLoader::Slot *s) : slot_(s), c_(s->core)
    {
        lblEpoch_ = reinterpret_cast<uint32_t (*)(void)>(s->symbol("fm1core_labels_epoch"));
        lblText_ = reinterpret_cast<const char *(*)(int32_t)>(s->symbol("fm1core_label"));
        fbFn_ = reinterpret_cast<const fm1core_fb_info_t *(*)(void)>(s->symbol("fm1core_fb"));
        fbResizeFn_ = reinterpret_cast<int32_t (*)(int32_t, int32_t)>(s->symbol("fm1core_fb_resize"));
        touchFn_ = reinterpret_cast<int32_t (*)(int32_t, int32_t, int32_t, int32_t)>(s->symbol("fm1core_touch"));
        audioF32Fn_ = reinterpret_cast<void (*)(float *, uint32_t)>(s->symbol("fm1core_audio_f32"));
        audioInFn_ = reinterpret_cast<void (*)(const int16_t *, uint32_t)>(s->symbol("fm1core_audio_in"));
        setFsHostFn_ = reinterpret_cast<void (*)(void *, fm1_fs_req_fn, fm1_fs_poll_fn, fm1_fs_cancel_fn,
                                                 fm1_fs_changed_fn, fm1_fs_apply_fn)>(s->symbol("fm1core_set_fs_host"));
        mcWorkersFn_ = reinterpret_cast<int32_t (*)(void)>(s->symbol("fm1core_mc_workers"));
        mcCoresFn_ = reinterpret_cast<int32_t (*)(void)>(s->symbol("fm1core_mc_cores"));
        mcBigCoresFn_ = reinterpret_cast<int32_t (*)(void)>(s->symbol("fm1core_mc_big_cores"));
        mcBigPinnedFn_ = reinterpret_cast<int32_t (*)(void)>(s->symbol("fm1core_mc_big_pinned"));
        mcAdpfFn_ = reinterpret_cast<int32_t (*)(void)>(s->symbol("fm1core_mc_adpf_active"));
        stressBenchFn_ = reinterpret_cast<int32_t (*)(int32_t, char *, int32_t)>(s->symbol("rfm1_stress_bench_run"));
        if (!stressBenchFn_)
            stressBenchFn_ = reinterpret_cast<int32_t (*)(int32_t, char *, int32_t)>(s->symbol("fl_stress_bench_run"));
        raveInjectLatentFn_ = reinterpret_cast<int32_t (*)(uint32_t, const float *, uint32_t)>(s->symbol("fl_rave_inject_latent"));
        raveInjectSpec64Fn_ = reinterpret_cast<int32_t (*)(uint32_t, const float *, const float *, float)>(s->symbol("fl_rave_inject_spectral64"));
        nwdfInjectProfileFn_ = reinterpret_cast<int32_t (*)(uint32_t, const float *, uint32_t)>(s->symbol("fl_nwdf_inject_profile"));
        genoCmdFn_ = reinterpret_cast<int32_t (*)(uint32_t, uint32_t, int32_t, int32_t)>(s->symbol("fl_geno_cmd"));
        genoStatusFn_ = reinterpret_cast<int32_t (*)(uint32_t, int32_t *)>(s->symbol("fl_geno_status"));
        genoMatchWavLoadFn_ = reinterpret_cast<int32_t (*)(uint32_t, const float *, uint32_t, uint32_t)>(s->symbol("fl_geno_match_wav_load"));
        genoMatchWavStepFn_ = reinterpret_cast<int32_t (*)(uint32_t, float)>(s->symbol("fl_geno_match_wav_step"));
        dslEvalPatchFn_ = reinterpret_cast<int32_t (*)(uint32_t, const char *, char *, uint32_t)>(s->symbol("fl_dsl_eval_patch"));
        dslCompileSynthFn_ = reinterpret_cast<int32_t (*)(uint32_t, const char *, char *, uint32_t)>(s->symbol("fl_dsl_compile_synth"));
        morphoRdSetFn_ = reinterpret_cast<int32_t (*)(uint32_t, uint32_t, uint32_t, uint32_t)>(s->symbol("fl_morpho_rd_set"));
        xmorphSetFn_ = reinterpret_cast<int32_t (*)(uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t)>(s->symbol("fl_xmorph_set"));
        xmorphStatusFn_ = reinterpret_cast<int32_t (*)(int32_t *)>(s->symbol("fl_xmorph_status"));
        sarticSetFn_ = reinterpret_cast<int32_t (*)(uint32_t, uint32_t, uint32_t, uint32_t, uint32_t)>(s->symbol("fl_sartic_set"));
        sarticTriggerFn_ = reinterpret_cast<int32_t (*)(uint32_t, uint32_t)>(s->symbol("fl_sartic_trigger"));
        rtTelemReadFn_ = reinterpret_cast<void (*)(float *)>(s->symbol("fl_rt_telem_read"));
        rtNotesReadFn_ = reinterpret_cast<void (*)(uint32_t *)>(s->symbol("fl_rt_notes_read"));
        d_.id = str(c_->id);
        d_.name = str(c_->name);
        d_.version = str(c_->version);
        d_.source_url = str(c_->source_url);
        d_.family = str(c_->family);
        d_.license = str(c_->license);
        d_.gated = str(c_->gated);
        d_.credits = str(fm1core_credits(c_));
        d_.abi = c_->abi_version;
        d_.flash_size = c_->flash ? c_->flash_size : 0;
        for (int i = 0; i < FM1P_NB; i++)
            d_.button_names[(size_t)i] = str(c_->button_names[i]);
        if (c_->keymap) {
            d_.has_keymap = true;
            std::memcpy(d_.keymap.data(), c_->keymap, d_.keymap.size());
        } else {
            d_.keymap.fill(-1);
        }
        for (uint32_t i = 0; c_->params && i < c_->nparams; i++) {
            const fm1param_t &p = c_->params[i];
            CoreParam q;
            q.name = str(p.name);
            q.unit = str(p.unit);
            q.min = p.min;
            q.max = p.max;
            q.def = p.def;
            q.flags = p.flags;
            q.readable = p.get != nullptr;
            q.writable = p.set != nullptr;
            params_.push_back(std::move(q));
        }
        if (fbFn_ && fbResizeFn_) {
            if (const fm1core_fb_info_t *fb = fbFn_()) {
                if (fb->magic == kFb1Magic && fb->version == kFb1Version &&
                    fb->max_w > 0 && fb->max_h > 0 && fb->max_w <= kFb1MaxW && fb->max_h <= kFb1MaxH) {
                    hasFb1_ = true;
                    fbMaxW_ = fb->max_w;
                    fbMaxH_ = fb->max_h;
                }
            }
        }
        if (setFsHostFn_ && d_.id == "frankenlucca") {
            fsMem_.resize(FS_MAX_PATH);
            fs_ = std::make_unique<FileApi>("felucca_unleashed",
                                            FsModes{FsModes::Read, FsModes::ReadWrite, FsModes::ReadWrite});
            setFsHostFn_(this, &NativeCore::cbFsReq, &NativeCore::cbFsPoll, &NativeCore::cbFsCancel,
                         &NativeCore::cbFsChanged, &NativeCore::cbFsApply);
        }
    }
    ~NativeCore() override
    {
        if (setFsHostFn_)
            setFsHostFn_(nullptr, nullptr, nullptr, nullptr, nullptr, nullptr);
        SlotLoader::shared().release(slot_);   // (shutdown(), dlclose)
        fs_.reset();
    }

    const CoreDesc &info() const override { return d_; }
    int slot() const override { return slot_->n; }
    const char *kind() const override { return "native"; }

    fm1panel_t *panel() override { return c_->panel; }
    uint8_t *flash() override { return c_->flash ? c_->flash() : nullptr; }
    bool has_fb1() const override { return hasFb1_; }
    bool fb1_caps(uint16_t *max_w, uint16_t *max_h) const override
    {
        if (!hasFb1_) {
            if (max_w)
                *max_w = 0;
            if (max_h)
                *max_h = 0;
            return false;
        }
        if (max_w)
            *max_w = fbMaxW_;
        if (max_h)
            *max_h = fbMaxH_;
        return true;
    }
    bool fb1_read(uint32_t *w, uint32_t *h, uint32_t *writes, const uint16_t **px) override
    {
        if (!hasFb1_ || !fbFn_)
            return false;
        const fm1core_fb_info_t *fb = fbFn_();
        if (!fb || fb->magic != kFb1Magic || fb->version != kFb1Version || !(fb->flags & kFb1FlagActive))
            return false;
        if (!fb->width || !fb->height || fb->width > fb->max_w || fb->height > fb->max_h ||
            fb->width > kFb1MaxW || fb->height > kFb1MaxH || fb->stride != fb->width || !fb->px)
            return false;
        if (w)
            *w = fb->width;
        if (h)
            *h = fb->height;
        if (writes)
            *writes = fb->writes;
        if (px)
            *px = fb->px;
        return true;
    }
    bool fb1_resize(int32_t w, int32_t h) override
    {
        return hasFb1_ && fbResizeFn_ && fbResizeFn_(w, h) != 0;
    }
    bool has_touch1() const override { return touchFn_ != nullptr; }
    int touch(int32_t kind, int32_t x, int32_t y, int32_t pointer_id) override
    {
        return touchFn_ && touchFn_(kind, x, y, pointer_id) != 0 ? 1 : 0;
    }

    void options(const char *path, int no_flash, int save, int headless) override
    {
        c_->options(path, no_flash, save, headless);
    }
    bool has_boot_options() const override { return c_->boot_options != nullptr; }
    int boot_options(int fail, const char *reason, int stage) override
    {
        return c_->boot_options ? c_->boot_options(fail, reason, stage) : 1;
    }
    void init(int demo) override { c_->init(demo); }
    void tick(uint32_t ms) override { c_->tick(ms); }
    void frame() override { c_->frame(); }
    void idle() override { c_->idle(); }
    int audio_in_mode() const override { return audioInFn_ ? 1 : 0; }
    void set_audio_in(AudioIn *in) override { audioIn_ = in; }
    void audio(int16_t *stereo, uint32_t frames) override
    {
        pullAudioIn(frames);
        c_->audio(stereo, frames);
    }
    void audio_f32(float *stereo, uint32_t frames) override
    {
        pullAudioIn(frames);
        if (audioF32Fn_) {
            audioF32Fn_(stereo, frames);
            return;
        }
        uint32_t done = 0;
        int16_t tmp[FM1P_BLOCK * 2];
        while (done < frames) {
            const uint32_t n = (frames - done < FM1P_BLOCK) ? (frames - done) : FM1P_BLOCK;
            c_->audio(tmp, n);
            for (uint32_t i = 0; i < n * 2; i++)
                stereo[done * 2 + i] = static_cast<float>(tmp[i]) * (1.0f / 32768.0f);
            done += n;
        }
    }
    int midi_in(uint32_t pkt) override { return c_->midi_in ? c_->midi_in(pkt) : 1; }
    int midi_out_take(uint32_t *pkt) override { return c_->midi_out_take ? c_->midi_out_take(pkt) : 0; }
    bool stats(uint32_t *shed, uint32_t *cpu) override
    {
        if (!c_->stats)
            return false;
        c_->stats(shed, cpu);
        return true;
    }
    void ui_info(char *buf, uint32_t n) override
    {
        if (c_->ui_info)
            c_->ui_info(buf, n);
        else if (buf && n)
            buf[0] = 0;
    }
    CoreMcInfo mc_info() const override
    {
        CoreMcInfo m;
        m.workers = mcWorkersFn_ ? mcWorkersFn_() : 0;
        m.cores = mcCoresFn_ ? mcCoresFn_() : (m.workers > 0 ? 1 + m.workers : 1);
        m.big_cores = mcBigCoresFn_ ? mcBigCoresFn_() : 0;
        m.big_pinned = mcBigPinnedFn_ ? mcBigPinnedFn_() : 0;
        m.adpf_active = mcAdpfFn_ ? mcAdpfFn_() : 0;
        return m;
    }
    void dump() override
    {
        if (c_->dump)
            c_->dump();
    }
    void shutdown() override
    {
        if (c_->shutdown)
            c_->shutdown();
    }
    int halted() override { return c_->halted ? c_->halted() : 0; }
    int flash_stage(const uint8_t *b, uint32_t n) override { return c_->flash_stage ? c_->flash_stage(b, n) : 0; }
    uint32_t flash_dirty() override { return c_->flash_dirty ? c_->flash_dirty() : 0; }
    int flash_sync() override { return c_->flash_sync ? c_->flash_sync() : 1; }
    // (Android) live labels: the core's optional symbols in its own copy (the slot's handle), as wasm_glue.c's weak ones
    uint32_t labels_epoch() override { return lblEpoch_ && lblText_ ? lblEpoch_() : 0u; }
    bool label(int which, std::string *out) override
    {
        if (!lblEpoch_ || !lblText_ || which < 0 || which >= kLabels)
            return false;
        return cleanLabel(lblText_((int32_t)which), 64, out);
    }
    uint32_t param_epoch() override { return c_->param_epoch ? c_->param_epoch() : 0; }
    int32_t knob_target(int role) override { return c_->knob_target ? c_->knob_target(role) : -1; }

    uint32_t param_count() const override { return (uint32_t)params_.size(); }
    const CoreParam *param(uint32_t i) const override { return i < params_.size() ? &params_[i] : nullptr; }
    bool param_get(uint32_t i, int32_t *v) override
    {
        if (i >= params_.size() || !c_->params[i].get)
            return false;
        if (v)
            *v = c_->params[i].get();
        return true;
    }
    bool param_set(uint32_t i, int32_t v) override
    {
        if (i >= params_.size() || !c_->params[i].set)
            return false;
        c_->params[i].set(v);
        return true;
    }
    bool param_desc(uint32_t i, ParamDesc *o) override
    {
        if (i >= params_.size() || !o)
            return false;
        const fm1param_t &p = c_->params[i];
        std::snprintf(o->name, sizeof o->name, "%s", p.name ? p.name : "");
        o->min = p.min;
        o->max = p.max;
        o->def = p.def;
        o->flags = p.flags;
        return true;
    }
    int32_t param_target(uint32_t i) override
    {
        return i < params_.size() && c_->params[i].target ? c_->params[i].target() : -1;
    }
    bool param_text(uint32_t i, int32_t v, char *b, uint32_t n) override
    {
        if (i >= params_.size() || !b || !n)
            return false;
        const fm1param_t &p = c_->params[i];
        b[0] = 0;
        if (p.text)
            p.text(v, b, n);
        else if (p.names && v >= p.min && v <= p.max && p.names[v - p.min])
            std::snprintf(b, n, "%s", p.names[v - p.min]);
        else
            std::snprintf(b, n, "%d", (int)v);
        b[n - 1] = 0;
        return true;
    }
    bool stress_bench_run(int tier, char *json_out, int max_len) override
    {
        return stressBenchFn_ && json_out && max_len > 0 && stressBenchFn_((int32_t)tier, json_out, (int32_t)max_len) != 0;
    }
    bool rave_inject_latent(int track, const float *latent, int dim) override
    {
        return raveInjectLatentFn_ && track >= 0 && dim >= 0 &&
               raveInjectLatentFn_(static_cast<uint32_t>(track), latent, static_cast<uint32_t>(dim)) == 0;
    }
    bool rave_inject_spectral64(int track, const float *h64, const float *n16, float disp) override
    {
        return raveInjectSpec64Fn_ && track >= 0 &&
               raveInjectSpec64Fn_(static_cast<uint32_t>(track), h64, n16, disp) == 0;
    }
    bool nwdf_inject_profile(int track, const float *p6, int dim) override
    {
        return nwdfInjectProfileFn_ && track >= 0 && dim >= 0 &&
               nwdfInjectProfileFn_(static_cast<uint32_t>(track), p6, static_cast<uint32_t>(dim)) == 0;
    }
    int geno_cmd(int track, int cmd, int a, int b) override
    {
        return (genoCmdFn_ && track >= 0 && cmd >= 0)
            ? (int)genoCmdFn_(static_cast<uint32_t>(track), static_cast<uint32_t>(cmd), (int32_t)a, (int32_t)b)
            : -1;
    }
    int geno_status(int track, int *out12) override
    {
        return (genoStatusFn_ && track >= 0 && out12)
            ? (int)genoStatusFn_(static_cast<uint32_t>(track), reinterpret_cast<int32_t *>(out12))
            : 0;
    }
    int geno_match_wav_load(int track, const float *pcm, int n_smp, int sr) override
    {
        return (genoMatchWavLoadFn_ && track >= 0 && pcm && n_smp > 0)
            ? (int)genoMatchWavLoadFn_(static_cast<uint32_t>(track), pcm, static_cast<uint32_t>(n_smp), static_cast<uint32_t>(sr))
            : 0;
    }
    int geno_match_wav_step(int track, float mut01) override
    {
        return (genoMatchWavStepFn_ && track >= 0)
            ? (int)genoMatchWavStepFn_(static_cast<uint32_t>(track), mut01)
            : 0;
    }
    int dsl_eval_patch(int track, const char *src, char *err_buf, int err_cap) override
    {
        return (dslEvalPatchFn_ && track >= 0 && src)
            ? (int)dslEvalPatchFn_(static_cast<uint32_t>(track), src, err_buf, static_cast<uint32_t>(err_cap > 0 ? err_cap : 0))
            : -1;
    }
    int dsl_compile_synth(int track, const char *src, char *err_buf, int err_cap) override
    {
        return (dslCompileSynthFn_ && track >= 0 && src)
            ? (int)dslCompileSynthFn_(static_cast<uint32_t>(track), src, err_buf, static_cast<uint32_t>(err_cap > 0 ? err_cap : 0))
            : -1;
    }
    int morpho_rd_set(int track, int impact, int traj, int manual_pos) override
    {
        return (morphoRdSetFn_ && track >= 0)
            ? (int)morphoRdSetFn_(static_cast<uint32_t>(track), static_cast<uint32_t>(impact),
                                  static_cast<uint32_t>(traj), static_cast<uint32_t>(manual_pos))
            : -1;
    }
    int xmorph_set(int en, int ta, int tb, int mode, int traj, int mirror, int pos, int rate, int depth) override
    {
        return xmorphSetFn_
            ? (int)xmorphSetFn_(static_cast<uint32_t>(en), static_cast<uint32_t>(ta), static_cast<uint32_t>(tb),
                                static_cast<uint32_t>(mode), static_cast<uint32_t>(traj), static_cast<uint32_t>(mirror),
                                static_cast<uint32_t>(pos), static_cast<uint32_t>(rate), static_cast<uint32_t>(depth))
            : -1;
    }
    int xmorph_status(int *out10) override
    {
        return (xmorphStatusFn_ && out10) ? (int)xmorphStatusFn_(out10) : 0;
    }
    int sartic_set(int track, int tech, int pick_pos, int depth, int flags) override
    {
        return (sarticSetFn_ && track >= 0)
            ? (int)sarticSetFn_(static_cast<uint32_t>(track), static_cast<uint32_t>(tech),
                                static_cast<uint32_t>(pick_pos), static_cast<uint32_t>(depth),
                                static_cast<uint32_t>(flags))
            : -1;
    }
    int sartic_trigger(int track, int tech) override
    {
        return (sarticTriggerFn_ && track >= 0)
            ? (int)sarticTriggerFn_(static_cast<uint32_t>(track), static_cast<uint32_t>(tech))
            : -1;
    }
    bool read_rt_telem(float *out48) override
    {
        if (!rtTelemReadFn_ || !out48) return false;
        rtTelemReadFn_(out48);
        return true;
    }
    bool read_rt_notes(uint32_t *out9) override
    {
        if (!rtNotesReadFn_ || !out9) return false;
        rtNotesReadFn_(out9);
        return true;
    }

private:
    struct FsSlot {
        int32_t id = 0;
        int32_t op = 0;
        void *dst = nullptr;
        uint32_t cap = 0;
        uint32_t off = 0;
    };

    static int32_t cbFsReq(int32_t op, const char *path, int32_t pathLen, int64_t offset, void *buf, int32_t len,
                           void *ctx)
    {
        auto *self = static_cast<NativeCore *>(ctx);
        return self ? self->fsReq(op, path, pathLen, offset, buf, len) : FS_ENOFOLDER;
    }
    static int32_t cbFsPoll(int32_t id, void *ctx)
    {
        auto *self = static_cast<NativeCore *>(ctx);
        return self ? self->fsPoll(id) : FS_ENOFOLDER;
    }
    static void cbFsCancel(int32_t id, void *ctx)
    {
        if (auto *self = static_cast<NativeCore *>(ctx))
            self->fsCancel(id);
    }
    static int32_t cbFsChanged(void *ctx)
    {
        auto *self = static_cast<NativeCore *>(ctx);
        return self && self->fs_ ? self->fs_->changed() : 0;
    }
    static void cbFsApply(void *ctx)
    {
        if (auto *self = static_cast<NativeCore *>(ctx))
            self->fsApply();
    }

    int32_t fsReq(int32_t op, const char *path, int32_t pathLen, int64_t offset, void *buf, int32_t len)
    {
        if (!fs_)
            return FS_ENOFOLDER;
        if (pathLen < 0 || len < 0)
            return FS_EIO;
        const uint32_t pLen = path && (uint32_t)pathLen <= FS_MAX_PATH ? (uint32_t)pathLen : 0u;
        if (fsMem_.size() < FS_MAX_PATH)
            fsMem_.resize(FS_MAX_PATH);
        if (pLen)
            std::memcpy(fsMem_.data(), path, pLen);

        uint32_t need = 0;
        if (op == FS_STAT)
            need = len >= 16 ? 16u : 0u;
        else if (op == FS_LIST || op == FS_READ || op == FS_WRITE)
            need = std::min<uint32_t>((uint32_t)len, FS_MAX_LEN);
        if (need && !buf)
            return FS_EIO;

        if (op == FS_WRITE) {
            const uint32_t off = FS_MAX_PATH;
            if (fsMem_.size() < off + need)
                fsMem_.resize(off + need);
            if (need)
                std::memcpy(fsMem_.data() + off, buf, need);
            return fs_->request(op, fsMem_.data(), (uint32_t)fsMem_.size(), 0,
                                path ? (uint32_t)pathLen : 0u, offset, off, len);
        }
        if (op == FS_STAT || op == FS_LIST || op == FS_READ) {
            if (fsSlots_.empty())
                fsNextOff_ = FS_MAX_PATH;
            const uint32_t off = fsNextOff_;
            if (fsMem_.size() < off + need)
                fsMem_.resize(off + need);
            const int32_t id = fs_->request(op, fsMem_.data(), (uint32_t)fsMem_.size(), 0,
                                            path ? (uint32_t)pathLen : 0u, offset, off, len);
            if (id > 0) {
                fsNextOff_ = off + need;
                fsSlots_.push_back(FsSlot{id, op, buf, need, off});
            }
            return id;
        }
        return fs_->request(op, fsMem_.data(), (uint32_t)fsMem_.size(), 0,
                            path ? (uint32_t)pathLen : 0u, offset, FS_MAX_PATH, len);
    }

    int32_t fsPoll(int32_t id)
    {
        if (!fs_)
            return FS_ENOFOLDER;
        const int32_t r = fs_->poll(id);
        if (r == FS_PENDING)
            return r;
        for (auto it = fsSlots_.begin(); it != fsSlots_.end(); ++it) {
            if (it->id != id)
                continue;
            if (r >= 0 && it->dst && it->cap > 0) {
                if (it->op == FS_READ) {
                    const uint32_t n = std::min<uint32_t>((uint32_t)r, it->cap);
                    if (n)
                        std::memcpy(it->dst, fsMem_.data() + it->off, n);
                } else if (it->op == FS_STAT) {
                    const uint32_t n = std::min<uint32_t>(16u, it->cap);
                    std::memcpy(it->dst, fsMem_.data() + it->off, n);
                } else if (it->op == FS_LIST) {
                    uint32_t used = 0;
                    const uint8_t *src = fsMem_.data() + it->off;
                    for (int32_t i = 0; i < r && used + 2u <= it->cap; i++) {
                        const uint32_t nameLen = src[used + 1u];
                        if (used + 2u + nameLen > it->cap)
                            break;
                        used += 2u + nameLen;
                    }
                    if (used)
                        std::memcpy(it->dst, src, used);
                }
            }
            fsSlots_.erase(it);
            break;
        }
        if (fsSlots_.empty())
            fsNextOff_ = FS_MAX_PATH;
        return r;
    }

    void fsCancel(int32_t id)
    {
        if (fs_)
            fs_->cancel(id);
        for (auto it = fsSlots_.begin(); it != fsSlots_.end(); ++it) {
            if (it->id == id) {
                fsSlots_.erase(it);
                break;
            }
        }
        if (fsSlots_.empty())
            fsNextOff_ = FS_MAX_PATH;
    }

    void fsApply()
    {
        if (fs_)
            fs_->apply(fsMem_.data(), (uint32_t)fsMem_.size());
    }

    void pullAudioIn(uint32_t frames)
    {
        if (!audioIn_ || !audioInFn_)
            return;
        const uint32_t ep = audioIn_->epoch.load(std::memory_order_acquire);
        if (ep != ainEpoch_) {
            ainEpoch_ = ep;
            const int st = audioIn_->state.load(std::memory_order_relaxed) == 1 ? 1 : 0;
            if (st && !ainLive_)
                audioIn_->restart();
            ainLive_ = st;
        }
        if (ainLive_) {
            uint32_t rem = frames;
            while (rem) {
                int16_t buf[2048 * 2];
                const uint32_t n = rem < 2048u ? rem : 2048u;
                audioIn_->pull(buf, n);
                audioInFn_(buf, n);
                rem -= n;
            }
        }
    }

    SlotLoader::Slot *slot_;
    const fm1core_t *c_;
    uint32_t (*lblEpoch_)(void) = nullptr;
    const char *(*lblText_)(int32_t) = nullptr;
    const fm1core_fb_info_t *(*fbFn_)(void) = nullptr;
    int32_t (*fbResizeFn_)(int32_t, int32_t) = nullptr;
    int32_t (*touchFn_)(int32_t, int32_t, int32_t, int32_t) = nullptr;
    void (*audioF32Fn_)(float *, uint32_t) = nullptr;
    void (*audioInFn_)(const int16_t *, uint32_t) = nullptr;
    void (*setFsHostFn_)(void *, fm1_fs_req_fn, fm1_fs_poll_fn, fm1_fs_cancel_fn,
                         fm1_fs_changed_fn, fm1_fs_apply_fn) = nullptr;
    int32_t (*mcWorkersFn_)(void) = nullptr;
    int32_t (*mcCoresFn_)(void) = nullptr;
    int32_t (*mcBigCoresFn_)(void) = nullptr;
    int32_t (*mcBigPinnedFn_)(void) = nullptr;
    int32_t (*mcAdpfFn_)(void) = nullptr;
    int32_t (*stressBenchFn_)(int32_t, char *, int32_t) = nullptr;
    int32_t (*raveInjectLatentFn_)(uint32_t, const float *, uint32_t) = nullptr;
    int32_t (*raveInjectSpec64Fn_)(uint32_t, const float *, const float *, float) = nullptr;
    int32_t (*nwdfInjectProfileFn_)(uint32_t, const float *, uint32_t) = nullptr;
    int32_t (*genoCmdFn_)(uint32_t, uint32_t, int32_t, int32_t) = nullptr;
    int32_t (*genoStatusFn_)(uint32_t, int32_t *) = nullptr;
    int32_t (*genoMatchWavLoadFn_)(uint32_t, const float *, uint32_t, uint32_t) = nullptr;
    int32_t (*genoMatchWavStepFn_)(uint32_t, float) = nullptr;
    int32_t (*dslEvalPatchFn_)(uint32_t, const char *, char *, uint32_t) = nullptr;
    int32_t (*dslCompileSynthFn_)(uint32_t, const char *, char *, uint32_t) = nullptr;
    int32_t (*morphoRdSetFn_)(uint32_t, uint32_t, uint32_t, uint32_t) = nullptr;
    int32_t (*xmorphSetFn_)(uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t, uint32_t) = nullptr;
    int32_t (*xmorphStatusFn_)(int32_t *) = nullptr;
    int32_t (*sarticSetFn_)(uint32_t, uint32_t, uint32_t, uint32_t, uint32_t) = nullptr;
    int32_t (*sarticTriggerFn_)(uint32_t, uint32_t) = nullptr;
    void (*rtTelemReadFn_)(float *) = nullptr;
    void (*rtNotesReadFn_)(uint32_t *) = nullptr;
    bool hasFb1_ = false;
    uint16_t fbMaxW_ = 0, fbMaxH_ = 0;
    AudioIn *audioIn_ = nullptr;
    uint32_t ainEpoch_ = 0;
    int ainLive_ = 0;
    std::unique_ptr<FileApi> fs_;
    std::vector<uint8_t> fsMem_;
    std::vector<FsSlot> fsSlots_;
    uint32_t fsNextOff_ = FS_MAX_PATH;
    CoreDesc d_;
    std::vector<CoreParam> params_;
};

// forwards everything; frame() spins `us` longer
class StallingCore final : public CoreBackend {
public:
    StallingCore(std::unique_ptr<CoreBackend> in, uint32_t us) : in_(std::move(in))
    {
        ticks_ = (uint64_t)us * 1000u;
    }
    const CoreDesc &info() const override { return in_->info(); }
    int slot() const override { return in_->slot(); }
    const char *kind() const override { return in_->kind(); }
    fm1panel_t *panel() override { return in_->panel(); }
    uint8_t *flash() override { return in_->flash(); }
    bool has_fb1() const override { return in_->has_fb1(); }
    bool fb1_caps(uint16_t *mw, uint16_t *mh) const override { return in_->fb1_caps(mw, mh); }
    bool fb1_read(uint32_t *w, uint32_t *h, uint32_t *wr, const uint16_t **px) override { return in_->fb1_read(w, h, wr, px); }
    bool fb1_resize(int32_t w, int32_t h) override { return in_->fb1_resize(w, h); }
    bool has_touch1() const override { return in_->has_touch1(); }
    int touch(int32_t k, int32_t x, int32_t y, int32_t p) override { return in_->touch(k, x, y, p); }
    void options(const char *p, int a, int b, int c) override { in_->options(p, a, b, c); }
    bool has_boot_options() const override { return in_->has_boot_options(); }
    int boot_options(int f, const char *r, int s) override { return in_->boot_options(f, r, s); }
    void init(int demo) override { in_->init(demo); }
    void tick(uint32_t ms) override { in_->tick(ms); }
    void frame() override
    {
        in_->frame();
        const uint64_t end = nowTicks() + ticks_;
        while (nowTicks() < end) {
        }
    }
    void idle() override { in_->idle(); }
    void audio(int16_t *s, uint32_t n) override { in_->audio(s, n); }
    void audio_f32(float *s, uint32_t n) override { in_->audio_f32(s, n); }
    int audio_in_mode() const override { return in_->audio_in_mode(); }
    void set_audio_in(AudioIn *in) override { in_->set_audio_in(in); }
    int midi_in(uint32_t p) override { return in_->midi_in(p); }
    int midi_out_take(uint32_t *p) override { return in_->midi_out_take(p); }
    bool stats(uint32_t *s, uint32_t *c) override { return in_->stats(s, c); }
    void ui_info(char *b, uint32_t n) override { in_->ui_info(b, n); }
    CoreMcInfo mc_info() const override { return in_->mc_info(); }
    void dump() override { in_->dump(); }
    void shutdown() override { in_->shutdown(); }
    int halted() override { return in_->halted(); }
    int flash_stage(const uint8_t *b, uint32_t n) override { return in_->flash_stage(b, n); }
    uint32_t flash_dirty() override { return in_->flash_dirty(); }
    int flash_sync() override { return in_->flash_sync(); }
    uint32_t param_epoch() override { return in_->param_epoch(); }
    int32_t knob_target(int r) override { return in_->knob_target(r); }
    uint32_t labels_epoch() override { return in_->labels_epoch(); }
    bool label(int w, std::string *out) override { return in_->label(w, out); }
    uint32_t param_count() const override { return in_->param_count(); }
    const CoreParam *param(uint32_t i) const override { return in_->param(i); }
    bool param_get(uint32_t i, int32_t *v) override { return in_->param_get(i, v); }
    bool param_set(uint32_t i, int32_t v) override { return in_->param_set(i, v); }
    bool param_desc(uint32_t i, ParamDesc *o) override { return in_->param_desc(i, o); }
    int32_t param_target(uint32_t i) override { return in_->param_target(i); }
    bool param_text(uint32_t i, int32_t v, char *b, uint32_t n) override { return in_->param_text(i, v, b, n); }
    bool stress_bench_run(int tier, char *json_out, int max_len) override
    {
        return in_->stress_bench_run(tier, json_out, max_len);
    }
    bool rave_inject_latent(int track, const float *latent, int dim) override
    {
        return in_->rave_inject_latent(track, latent, dim);
    }
    bool rave_inject_spectral64(int track, const float *h64, const float *n16, float disp) override
    {
        return in_->rave_inject_spectral64(track, h64, n16, disp);
    }
    bool nwdf_inject_profile(int track, const float *p6, int dim) override
    {
        return in_->nwdf_inject_profile(track, p6, dim);
    }
    int geno_cmd(int track, int cmd, int a, int b) override
    {
        return in_->geno_cmd(track, cmd, a, b);
    }
    int geno_status(int track, int *out12) override
    {
        return in_->geno_status(track, out12);
    }
    int geno_match_wav_load(int track, const float *pcm, int n_smp, int sr) override
    {
        return in_->geno_match_wav_load(track, pcm, n_smp, sr);
    }
    int geno_match_wav_step(int track, float mut01) override
    {
        return in_->geno_match_wav_step(track, mut01);
    }
    int dsl_eval_patch(int track, const char *src, char *err_buf, int err_cap) override
    {
        return in_->dsl_eval_patch(track, src, err_buf, err_cap);
    }
    int dsl_compile_synth(int track, const char *src, char *err_buf, int err_cap) override
    {
        return in_->dsl_compile_synth(track, src, err_buf, err_cap);
    }
    int morpho_rd_set(int track, int impact, int traj, int manual_pos) override
    {
        return in_->morpho_rd_set(track, impact, traj, manual_pos);
    }
    int xmorph_set(int en, int ta, int tb, int mode, int traj, int mirror, int pos, int rate, int depth) override
    {
        return in_->xmorph_set(en, ta, tb, mode, traj, mirror, pos, rate, depth);
    }
    int xmorph_status(int *out10) override
    {
        return in_->xmorph_status(out10);
    }
    int sartic_set(int track, int tech, int pick_pos, int depth, int flags) override
    {
        return in_->sartic_set(track, tech, pick_pos, depth, flags);
    }
    int sartic_trigger(int track, int tech) override
    {
        return in_->sartic_trigger(track, tech);
    }
    bool read_rt_telem(float *out40) override
    {
        return in_->read_rt_telem(out40);
    }

private:
    std::unique_ptr<CoreBackend> in_;
    uint64_t ticks_ = 0;
};

} // namespace

CoreFactory nativeCoreFactory(const std::string &id)
{
    return [id](std::string *err) -> std::unique_ptr<CoreBackend> {
        SlotLoader::Slot *s = SlotLoader::shared().acquire(id, err);
        if (!s)
            return nullptr;
        return std::make_unique<NativeCore>(s);
    };
}

std::unique_ptr<CoreBackend> stallingCore(std::unique_ptr<CoreBackend> inner, uint32_t stall_us)
{
    if (!inner)
        return nullptr;
    return std::make_unique<StallingCore>(std::move(inner), stall_us);
}

} // namespace rfm
