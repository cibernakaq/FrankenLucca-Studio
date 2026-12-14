# FrankenLucca Studio `5.1.0` (`versionCode = 39`) Release Notes

**Release date:** 2026-12-14  
**Embedded Core:** **FrankenLucca Unleashed `v5.10`** (`NATIVE MC` `float32`, `800×600` HD UI, `32v / 8p` disableable per track w/ `T5..T8` tap auto-enable, `69` curated engines across `8` families, `2,460` calibrated presets w/ `32`-char names)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v5.10`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `5.1.0` — Geometry A Exact `4:3` Center-LCD Studio Deck & Floating Popup Deep Drawers

### 1. Geometry A Center-LCD Studio Deck (`1:1` Hardware / SBC Cockpit Symmetry)
- **Exact `4:3` Full-Bleed Center Screen (`edgeToEdge = true`):** Keeps the interactive `800×600` Unleashed LCD live at the center of **Studio Deck** with exact `4:3` bezel proportions (`aspectRatio(4f / 3f)` + edge-to-edge framebuffer scaling in `DisplayGeometry.layout` / `mapToLcd`) and **zero black sidebars**.
- **Externalized LCD Utility & Quick-Recall Strip:** Moves `LCD: <page>`, `MANUAL`, `Q1..Q4`, `SAVE`, and `RST` outside the LCD bezel into a slim anodized control bar directly below the Upper 3-Zone cockpit.
- **Invariant Left-Top `FIXED CORE NAV` + Symmetrical Wings:** Combines `MASTER`, `SELECT`, `PRESETS`, `ALGO`, `PG-/PG+/PR-/PR+`, Tab `Bank A`, symmetrical `Bank B1/B2` right modules, and the full-width **`E1..E8` Context / `PARAM 8` / `MACROS`** encoder strip, with automatic **`LCD SYNC`** page tracking (`1·OSC`..`6·SEQ` ↔ `EDIT`..`SEQ`).

### 2. Spacious Floating Popup Deep Studio Drawers (`90% × 86%`)
- Opening **`VOX PRO`**, **`HYPER8`**, **`SEEDS`**, **`VITALIS`**, **`SURGE XT`**, **`VA / JN-80`**, **`PARAM 8`**, **`LINEAR MIDI`**, **`SCENES`**, **`DSP/AI`**, **`AUDIO→MIDI`**, or **`AI SEQ`** now launches a full-height floating anodized popup drawer (`deck-floating-drawer`) with a dedicated **`✕ CLOSE`** header bar and generous vertical layout (`tablet_vitalis_wt.png`, `tablet_surge_tab.png`, `tablet_ai_seq.png`), leaving the underlying Studio Deck clean and un-cramped.

### 3. Preserved Stage vs. Studio Separation & Embedded `v5.10` Core
- Maintains the fast performance **`WS`** faceplate (`1.50×` default scale, keyboard/pads/XYZ) strictly distinct from deep sound-design/composition **`DECK`** (`WS` toggle), while shipping paired **FrankenLucca Unleashed `v5.10`** (`libfm1core_frankenlucca.so`).

---

## Verification (`5.1.0` / `versionCode = 39`)
- `:app:verifyVersions`: Synchronized (`versionName = 5.1.0`, `versionCode = 39`, paired core `v5.10`).
- **JVM Unit Tests (`:app:testDebugUnitTest`):** 100% passing including `WorkstationSysExTest` (`5.1.0` / `39`) & `UserDspSafScannerTest`.
- **UiControlsExhaustiveTest (`OPD2514` physical tablet):** **`4/4` instrumentation tests passing (`0` failures, `0` skipped)** verifying exact `4:3` `deck-lcd-live`, `deck-core-nav`, `deck-lcd-sync`, `deck-floating-drawer` open/close, all 6 Geometry A tabs, `PADS`, `MUTATE`, `PARAM 8`, `DSP/AI`, and non-return Mod Wheel behavior.
- **Audio QC v5 (`test_audio_quality_master_qc`):** **`69` engines**, **`2,460` audited presets**, `0` saturations, `0` clipping, `0` NaNs.
- **Signed Release APK (`FrankenLuccaStudio-5.1.0.apk`):** Deployed Release-only on physical tablet (`NO DEBUGGABLE`, `.test` uninstalled) with all showcase captures refreshed.
