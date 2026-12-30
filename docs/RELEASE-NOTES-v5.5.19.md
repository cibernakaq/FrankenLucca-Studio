# FrankenLucca Studio `5.5.19` — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.64`  
**Version:** `5.5.19` (`versionCode = 90`, `applicationId = org.frankenlucca.studio`)  
**Scope:** Tier 2A Provenance & Kernel Isolation paired core upgrade (`35` standalone pure C11 modules under `firmware/src/fl_orig/`), deep documentation refresh & Tutorial 41 — remaining under `GPL-3.0-only`.

## What's New

### Embedded Core (`FrankenLucca Unleashed v5.64`)
- Expands isolated zero-GPL pure C11 DSP/FX/Sequencer modules from `10` engines (`v5.63`) to **`35` functional modules** (`42` isolated files / `13,374` LOC, `3.4%` of Core — **+26 files / +7,655 LOC**):
  - **`fl_orig_wdf.h`** (4 NR2 ZDF filter topologies, Vicanek biquads, TPT smoother)
  - **`5` FX kernels:** `#60 DISPR`, `#61 DYNEQ`, `EBU R128 + 4× FIR True-Peak`, `TUBE RACK`, `FEM 3D`
  - **`6` sequencer primitives:** `Aksak` (+ Friberg–Sundström 2002), `FL-PAT v2`, `Symbolic Groove`, `Canon`, `Chord Conductor`, `Polyrhythm`
  - **`23` engines + `ADD512` NEON core:** `10` Tier 1 engines + `ADDITIVE-64`, `PIANO-PM`, `COLLIDE-NL`, `CHEBYSHEV`, `SUBHARM`, `LPC-BEND`, `GENDYN`, `GLISSON`, `BRASS-LIP`, `BYTEBEAT` (pure compiler + dual VM), `GRIMM`, `FRODHES`, `NOISE PRO`.
- Zero audio regression (`0/73` flagged in `diff_engine_audio_qa.py`) and `0` warnings / `0` failures in standalone `-std=c11 -O2 -Wall -Wextra -Werror` test.

### Documentation & Architecture Refresh
- Eliminated stale `v5.59` / `v5.62` / `5.5.13` references across `README.md` and `docs/WORKSTATION-MANUAL.md`, syncing cleanly to **`5.5.19` (`code = 90`)** + **`v5.64`**.
- Linked new **[Tutorial 41 — Provenance Manifests, Pure C11 `fl_orig/` Kernels & Studio `protocol/` Boundary](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/41_provenance_fl_orig_kernels_and_protocol_architecture.md)**.

### Provenance LOC Summary (`audit_provenance.py --strict --report`)
- **Studio (`209` files, `98,977` LOC):** Bucket A Permissive `2` (`1,497` LOC, `1.5%`) · Bucket B Adapter `54` (`28,176` LOC, `28.5%`) · Bucket B Isolated Zero-GPL **`18` (`10,677` LOC, `10.8%`)** · Bucket C GPL `135` (`58,627` LOC, `59.2%`).
