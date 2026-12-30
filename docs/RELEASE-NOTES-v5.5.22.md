# FrankenLucca Studio `5.5.22` — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.67`  
**Version:** `5.5.22` (`versionCode = 93`, `applicationId = org.frankenlucca.studio`)  
**Scope:** Embeds `FrankenLucca Unleashed v5.67` with **100% original synthesis engines isolated in `fl_orig/`** (**`71` zero-GPL Core files / `36,498` LOC, `9.2%`**), **`Ola R6` God-file splits (`−4,163` LOC)**, **`#82 PLATE-2D` `do_fade` voice-steal guard**, and **`test_v539_targeted_fixes_qa` `5/5 PASS`**.

## What's New

### Embedded Core (`FrankenLucca Unleashed v5.67`)
- **Tier 2C — 100% Original Engine Isolation (`fl_orig/kernels/`):** Extracted the final 5 remaining solo-authored engines into pure C11 headers (`fauna_kernel.h`, `vapro_kernel.h`, `vitalis_spectral_kernel.h`, `grnsm_kernel.h`, `hyper8_kernel.h`) with **zero acoustic drift (`0 / 73` engines flagged, `+0.00 dLUFS`)** and `0` GPL/SPDX leaks (`PROVENANCE_MANIFEST.json`).
- **`Ola R6` Modular Splits (`−4,163` LOC):** Clean unity-build splits for `ui_graph.c → ui_graph_panels_hd.c` (`−1,855`), `project.c → project_f12.c` (`−1,728`), and `fx.c → fx_buses.c` (`−580`).
- **`#82 PLATE-2D` `do_fade` Guard:** Eliminates double-fade voice-steal transitions by gating `fl_plate_2d_note_on()` fade on live `(v->env != 0 || v->env_out != 0)` (`pi=15` `maxD2=0.0606 < 0.0650`).
- **`#94 QUANTUM` `T5_DIVERSITY` Closed (`5/5 PASS`):** Differentiated `20 TUNNEL BEATS` and `11 PACKET SCATTER` (`mean=1.389`, `min=0.604 >= 0.550`), bringing `test_v539_targeted_fixes_qa` to **`5/5 PASS`**.

## Verification (100% Desktop-Only)
- Core: `audit` + `sbc` (`6/6`) + `quick` (`14/14`) + `dsp` (`28/28`) + `clarity` (`73/73`) + `diversity` (`73/73`) + `v539` (`5/5`) + `DAW CTest 4/4` + `Wasm emu: all ok`.
- Android Host: JVM unit tests (`testDebugUnitTest`), `lintDebug` (`0` errors), and R8 signed Release APK (`FrankenLuccaStudio-5.5.22.apk`) verified on desktop.

### Documentation Refresh & New `Tutorial 43`
- Updated [`docs/WORKSTATION-MANUAL.md`](WORKSTATION-MANUAL.md) to `5.5.22` (`versionCode = 93`) / `v5.67` (`71` isolated zero-GPL Core files, `Ola R6` splits) and linked **[Tutorial 43 — Complete Engine Kernel Isolation (`fl_orig/`), Callback Injection & Modular Core Splits](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/43_tier2c_full_engine_isolation_and_god_file_modularity.md)**.
