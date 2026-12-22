# FrankenLucca Studio `5.3.9` (`versionCode = 60`) — Flagship Release Notes

**Paired Core:** [`FrankenLucca-Unleashed v5.39`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.39) (`cibernakaq/FrankenLucca`)

This cumulative flagship update (`5.2.9` → `5.3.9`, `versionCode = 60`) brings the complete **`v5.39` 73-engine / 3,473-preset core** to Android tablets alongside unified onboarding, sub-tabbed Studio Deck ergonomics, an isomorphic microtonal grid, CS-80 ribbon control, inline Faust/PlugData WASM selection, and refreshed launcher icons.

## Highlights (`5.2.9` → `5.3.9`)

### New Workstation Surfaces, Onboarding & Ergonomics
- **Unified First-Run Workspace Onboarding (`WorkspaceStorage`):** Guides new users to select (or accept the default) persistent folder for configs, patterns, projects, backups, and Data Packs right on first launch.
- **Viewport-Fitted Sub-Tabbed `STUDIO DECK` (`Tabs 1..6`):** Groups lower-deck controls cleanly into sub-tabs so all 6 tabs fit comfortably on tablet screens without excessive vertical scrolling, with readable medium typography and aligned live **`MODULAR-X`** patchbay cables.
- **`IsomorphicGridSurface` (`ISO`):** Complete 5-layout isomorphic microtonal playing surface paired with **`77` built-in scales**, 72-deg Scala `.scl`/`.kbm`, and Sethares timbre-scale coupling (`MicrotonalDeckCard`).
- **CS-80 Relative-Zero Ribbon (`REL`/`ABS`) & Keybed Clarity:** Adds a switchable CS-80 `REL`/`ABS` ribbon mode on `RibbonStrip`, accurate dynamic octave labels on single-row keyboards after `OCT-`/`OCT+`, and configurable non-overlapping/overlapping 2-row keybeds.
- **Dedicated Creative Deck Cards & Workspaces:**
  - **`CrossMorphDeckCard`** (`CROSS-MORPH` `Track A ↔ Track B` + `PING-PONG A↔B`)
  - **`GuitarArticDeckCard`** (`10` physical Guitar & String Articulations + Electro-Charango)
  - **`MidiLibraryDeckCard`** (portable `.mid` library browser, track/engine assignment, `SEQ` export)
  - **`GenoDnaDeckCard`** (`GENO-DNA` genetic preset evolution + `MATCH WAV`)
  - **`DslScriptDeckCard`** (`FL-SCRIPT` / `SYNTH-DSL` live-coding drawer)
  - **`SeqStudioWorkspace`** (polyrhythm/canon, `FL-PAT`, `SEQ > UTIL` via `OCT+`, `72` pattern phrases)
- **Inline Faust & PlugData WASM Presets (`DeckSrcOscTab`):** Directly browses and triggers all **`12` embedded Faust & PlugData `hvcc` instruments** (`#63 USER DSP` presets `22..33`) inside `DECK` with `FL_USERDSP_WASM=1` + `wasm3` compiled into `libfm1core_frankenlucca.so`.
- **Refreshed Identity Icons:** Updated vector launcher/about icons (`docs/assets/frankenlucca-studio-icon.svg`).

### Paired `v5.39` Core & Catalog Mirror
- Bundles **`libfm1core_frankenlucca.so` (`v5.39`, `arm64-v8a`, `FELUCCA_CPU2=1`, `FL_USERDSP_WASM=1`)** with `73` consolidated Flagship-First engines (`97` total), `59` active insert FX (`60` slots incl. `IT_OFF`), `3,473` ALL-CAPS EN factory presets (`+ 641` embedded Surge XT Base = `4,114` in-app), `420` Showcase rigs, `30` Flagship ARP Pro modes, `72` phrases, and `v5.39` DSP polish across `COLLIDE-NL`, `ELEM`, `SLICE`, `TEXTURA`, `QUANTUM`, and `MORPHO-RD`.
- Updated `app/src/main/assets/packs/factory_catalog.json` mirror (`3,473` presets, zero stray root `assets/factory_catalog.json`).

## Verification (`5.3.9` / `code = 60`)
- **Android JVM Suite (`.\gradlew.bat testDebugUnitTest --no-daemon`):** **PASS** (`5.3.9`, `versionCode = 60`).
- **Signed Release APK (`.\gradlew.bat releaseApk`):** `FrankenLuccaStudio-5.3.9.apk` (`48,726,265` bytes) built and deployed Release-only on physical tablet **`OPD2514` (`1b0f0788`)** with `DEBUGGABLE` absent, zero `.test` packages, Data Packs synced, and `States/` / `RemoteFM1/` preserved.
- **Cross-Repo Checks:** `check_versions.py --target all` **PASS**, `audit_static_invariants.py` **10/10 PASS**.
