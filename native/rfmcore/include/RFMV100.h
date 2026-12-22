// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Wave 2B engine C hooks for User DSP (.wasm) and Neural Insert (NN-TUBE / NN-TAPE).
#pragma once

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct rfme rfme_t;

int rfme_user_dsp_load(rfme_t *e, const char *path, char *err, uint32_t err_cap);
int rfme_user_dsp_load_bytes(rfme_t *e, const uint8_t *bytes, uint32_t len, const char *label, char *err, uint32_t err_cap);
int rfme_user_dsp_load_bytes_meta(rfme_t *e, const uint8_t *bytes, uint32_t len, const char *label, const char *meta_json, char *err, uint32_t err_cap);
void rfme_user_dsp_unload(rfme_t *e);
void rfme_user_dsp_set_param(rfme_t *e, int idx, float v01);
void rfme_user_dsp_set_bypass(rfme_t *e, int bypass);
void rfme_user_dsp_set_mode(rfme_t *e, int mode);
void rfme_user_dsp_set_midi_config(rfme_t *e, int channel_mode, int poly_voices, float dry_wet);
void rfme_user_dsp_set_mpe_bend_range(rfme_t *e, int semis);
void rfme_user_dsp_set_param_cc(rfme_t *e, int idx, int cc);
void rfme_user_dsp_push_midi(rfme_t *e, int status, int d1, int d2);
int rfme_user_dsp_status(rfme_t *e, char *json_out, uint32_t cap);

void rfme_neural_set(rfme_t *e, int model, float drive01, float bias01);

int rfme_rave_inject_spectral64(rfme_t *e, int track, const float *h64, const float *n16, float disp);
int rfme_nwdf_inject_profile(rfme_t *e, int track, const float *p6, int dim);
int rfme_geno_cmd(rfme_t *e, int track, int cmd, int a, int b);
int rfme_geno_status(rfme_t *e, int track, int *out12);
int rfme_geno_match_wav_load(rfme_t *e, int track, const float *pcm, int n_smp, int sr);
int rfme_geno_match_wav_step(rfme_t *e, int track, float mut01);
int rfme_dsl_eval_patch(rfme_t *e, int track, const char *src, char *err_buf, int err_cap);
int rfme_dsl_compile_synth(rfme_t *e, int track, const char *src, char *err_buf, int err_cap);
int rfme_morpho_rd_set(rfme_t *e, int track, int impact, int traj, int manual_pos);
int rfme_xmorph_set(rfme_t *e, int en, int ta, int tb, int mode, int traj, int mirror, int pos, int rate, int depth);
int rfme_xmorph_status(rfme_t *e, int *out10);
int rfme_sartic_set(rfme_t *e, int track, int tech, int pick_pos, int depth, int flags);
int rfme_sartic_trigger(rfme_t *e, int track, int tech);

#ifdef __cplusplus
}
#endif
