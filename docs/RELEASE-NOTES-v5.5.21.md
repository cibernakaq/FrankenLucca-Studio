# FrankenLucca Studio `5.5.21` — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.66`  
**Version:** `5.5.21` (`versionCode = 92`, `applicationId = org.frankenlucca.studio`)  
**Scope:** Eliminates `#86 COLLIDE-NL` (`MAGNETIC SPRING` & all 37 presets) and `#71 TZFM-LPG` double-fade voice-steal clicks/chirps, deep manual refresh (`WORKSTATION-MANUAL.md`), and new **`Tutorial 42`** — remaining under `GPL-3.0-only`.

## What's New

### Embedded Core (`FrankenLucca Unleashed v5.66`)
- **`#86 COLLIDE-NL` (`MAGNETIC SPRING` click fix):** Gated kernel crossfade (`do_fade`) on live `(v->env != 0 || v->env_out != 0)` so it never double-fades on top of `voice_steal_fade()` (**`maxD2` `0.1513 → 0.0083`, `18.2×` cleaner**, `hi_ratio = 0.0000`).
- **Signed SAV Passivity & Softer Strike Pulse:** Kept Bilbao/Ducceschi auxiliary variables signed in `[-32, 32]`, lengthened the Hann strike pulse (`18..88` samples), and balanced velocity-derivative pickups (`0.11` / `0.10`).
- **`#71 TZFM-LPG` Poly-Steal Fix:** Applied the same `do_fade` voice-steal boundary guard across `tzfm_lpg_kernel.h` and `eng_tzfm_lpg.c`.

### Deep Documentation Refresh & New `Tutorial 42`
- Updated [`docs/WORKSTATION-MANUAL.md`](WORKSTATION-MANUAL.md) to `5.5.21` (`code = 92`) / `v5.66`, `59` isolated zero-GPL `fl_orig/` modules, fixed stale counts (`SMAT 40` **`117`** destinations, **`73`** synthesis engines), and linked **[Tutorial 42 — Core Protocol Dispatch Table, Thin-Host Boundary & Native Provenance](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/42_core_protocol_dispatch_thin_host_and_native_provenance.md)**.
