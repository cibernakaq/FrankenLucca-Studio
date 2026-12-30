# FrankenLucca Studio `5.5.20` — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.65`  
**Version:** `5.5.20` (`versionCode = 91`, `applicationId = org.frankenlucca.studio`)  
**Scope:** Bug Fixes (`#32 P5`, `#71 TZFM-LPG`, `#86 COLLIDE-NL`), Tier 2B Pure C11 Kernel Isolation (`59` modules under `firmware/src/fl_orig/`), and `Ola R5` Thin-Host & Provenance Hardening — remaining under `GPL-3.0-only`.

## What's New

### Embedded Core (`FrankenLucca Unleashed v5.65`)
- **`#32 P5` `HOME` Parameter Sync:** Fixed `HOME` displaying `0` for `P5` presets via bidirectional absolute sync between `p5s_patch[tr].raw[]` and `edit[0..7]` (`57/57` presets `0` fails).
- **`#71 TZFM-LPG` Screech/Click Fix:** Centered `double`-precision ADAA2 fold with 3-diff guard, note-on reset, `2.0 ms` onset ramp, `96`-sample post-scaling crossfade, and tighter `aa_fm` rolloff (**`+10.97 dB` SFDR**, **`232×` lower IMD**).
- **`#86 COLLIDE-NL` Volume & Click Fix:** Fixed `vel^3` attenuation, shortened Hann pulse, lifted excitation & pickups, moved `128`-sample fade post-`tanh`, added per-sample smoothing, and lowered mean trim **`+6.99 → +3.36 dB`** (restoring FX send headroom).
- **`#37 RINGS` Balance:** 4-entry surgical trim adjustment keeps stochastic peaks inside `-1.0 dBTP` headroom while preserving overall RMS.
- **Tier 2B Pure C11 Zero-GPL Isolation:** Expands `firmware/src/fl_orig/` from `35` to **`59` standalone zero-GPL modules** (`66` Core files / `30,003` LOC, `7.6%` of Core — **+24 files / +16,629 LOC**), covering `4` spatial/FX kernels, `3` generative sequencer modules, and `16` additional flagship engines (`17` headers).

### `Ola R5` — Thin-Host Protocol Boundary & Provenance Hardening
- Moved `V548ParitySysEx.kt` from `ui/faceplate/deck/` to `ui/faceplate/protocol/` (`MPL-2.0 OR GPL-3.0-only`), tightening the UI/protocol boundary across 7 `deck/*.kt` callers.
- Wired `SymbolicGrooveEngine.cpp` to `fl_orig/seq/symbolic_groove_kernel.h` (`fl_sg_snap_mask()`, `FL_HAS_ORIG_SYMGROOVE=1`).
- Extended `PROVENANCE_MANIFEST.json` and `tools/audit_provenance.py` to scan `native/rfmcore/**/*.{c,cc,cpp,h,hpp}` (`254` files, `0` missing SPDX).
- Paired with Core `editor_crv.c` dispatch table (`ed_crv_op94_v5.c`, `ed_crv_fx_perf.c`, **`-763` LOC**).

### Provenance LOC Summary (`audit_provenance.py --strict --report`)
- **Studio (`254` files incl. `native/rfmcore/`, `116,940` LOC):** Bucket A Permissive `6` (`4,650` LOC, `4.0%`) · Bucket B Adapter `55` (`28,616` LOC, `24.5%`) · Bucket B Isolated Zero-GPL **`19` (`10,950` LOC, `9.4%`)** · Bucket C GPL `174` (`72,724` LOC, `62.2%`).
