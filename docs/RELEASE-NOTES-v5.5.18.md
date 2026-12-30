# FrankenLucca Studio `5.5.18` — Release Notes

**Paired Core Release:** `FrankenLucca Unleashed v5.63`  
**Version:** `5.5.18` (`versionCode = 89`, `applicationId = org.frankenlucca.studio`)  
**Scope:** Tier 1 Modularity, License Provenance & Protocol Boundary Refactoring (`Ola R1 + Ola R2 + Ola R3`), remaining under `GPL-3.0-only`.

## What's New

### Ola R1 — Provenance Manifest & SPDX Hygiene
- Added [`PROVENANCE_MANIFEST.json`](../PROVENANCE_MANIFEST.json) classifying 100% of Android Kotlin/C++ source files into Bucket A (Permissive), Bucket B (Adapter on GPL vs Isolated Zero-GPL), and Bucket C (Third-Party GPL).
- **Studio (`209` files, `98,977` LOC):** Bucket A `2` (`1,497` LOC, `1.5%`) · Bucket B Adapter `54` (`28,176` LOC, `28.5%`) · Bucket B Isolated Zero-GPL **`18` (`10,677` LOC, `10.8%`)** *(up from 5.6%)* · Bucket C GPL `135` (`58,627` LOC, `59.2%`).

### Ola R2 — `FaceplateState.kt` Split & Typed `protocol/` Boundary
- Split monolithic `FaceplateState.kt` (`6,782 → 1,783` LOC, **`-73.7%`**) into four clean, focused modules preserving package compatibility:
  - `ui/faceplate/protocol/WorkstationSysEx.kt` (typed SysEx encoders, `crvFrame`/`crvAsciiFrame`)
  - `ui/faceplate/protocol/WorkstationSysExReplies.kt` (reply parser)
  - `ui/faceplate/state/WorkstationDeckModels.kt` (immutable deck/macro/matrix models)
  - `ui/faceplate/state/WorkstationEngineCatalog.kt` (wavetable & engine catalog metadata)
- Replaced raw `0xF0`/`0x7D` SysEx framing across 9 UI files (`CrossMorphDeckCard`, `DeckSrcOscTab`, `EngineParityDeckCards`, `FlAutoDeckCard`, `GuitarArticDeckCard`, `MicrotonalDeckCard`, `MidiLibraryDeckCard`, `Ola4DspDeckCard`, `RibbonStrip`) with typed `WorkstationSysEx.*` helpers.
- Added `ProtocolBoundaryTest` verifying typed frame bytes and zero raw SysEx framing inside `ui/faceplate/deck/`.

### Embedded Core (`FrankenLucca Unleashed v5.63`)
- Embeds all **10 newly extracted standalone pure C11 kernels** (`WASSERSTEIN`, `PHISEM`, `ITER-MOD`, `QUANTUM`, `PORT-HAM`, `MORPHO-RD`, `TZFM-LPG`, `WIND-BOW`, `TEXTURA`, `RAVE-AI`) behind zero-drift thin Felucca adapters, including the `eng_wasserstein.c` multi-instance global fix and hardened `flm_fold_F2`/`flm_tanh_adaa1` math.
