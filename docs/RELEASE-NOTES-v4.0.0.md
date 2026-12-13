# FrankenLucca Studio `4.0.0` (`versionCode = 35`) Release Notes

**Release date:** 2026-12-13  
**Embedded Core:** **FrankenLucca Unleashed `v4.00`** (`NATIVE MC` `float32`, `32v / 8p` disableable per track, `69` curated engines across `8` families)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v4.00`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `4.0.0` — 69-Engine / 8-Family Parity, `#84 RAVE-AI` & `AI SEQ` LiteRT Models, Interactive `GEN LAB` & `XYZ 3D`

### 1. `69`-Engine / `8`-Family Parity & Global Master Loudness Calibration
- **Full `v4.00` Engine Roster (`FaceplateState.kt`, `PresetCatalog.kt`, `PresetBrowserOverlay.kt`):** Synchronized all **`69` selectable engines across `8` families** (adding **Family 8 — `Spectral & Experimental`** alongside Wave 6 **`#74 BRASS-LIP`**, **`#75 SUBHARM`**, **`#76 GENDYN`**, **`#77 CHEBYSHEV`**, **`#78 GLISSON`**, **`#79 LPC-BEND`**, **`#80 BYTEBEAT`** and Wave 7 **`#81 PHASE-VOC`**, **`#82 PLATE-2D`**, **`#83 WAVELET`**, **`#84 RAVE-AI`**). Updated `FACTORY (69)` browser filtering across **`2,341` built-in factory catalog presets + up to `3,563` Surge XT `.fxp` patches = `5,904` total presets**.
- **Master Calibration Inside `libfm1core_frankenlucca.so`:** Inherits `v4.00`'s `preset_trim_lut.h` loudness balancing and 2-pole stereo DC blocker directly inside Android's `float32` ARM64 Multi-Core engine.

### 2. `#84 RAVE-AI` Neural Timbre Space (`rave_tiny_int8.tflite` + SAF Picker)
- **Live 16-D Latent Bridge (`fl_rave_inject_latent`):** Lock-free JNI pipeline (`RfmEngine.injectRaveLatent` → `RFMEngine` → `libfm1core_frankenlucca.so`) driving engine `#84 RAVE-AI` in real time without audio dropouts.
- **Sound Lab › `DSP/AI` (`RaveNeuralBridge.kt` & `SoundLabV100Panels.kt`):** Ships with compact INT8 model **`rave_tiny_int8.tflite` (`46,016` bytes)** executed via Google AI Edge **`LiteRT CompiledModel`** (`NPU -> GPU -> CPU`) with deterministic `LOCAL Q8` fallback, `8` curated neural archetypes (`NEURAL WARM`, `GLASS CHOIR`, `ACID METALLIC`, `WOOD REED`, `SUB CELLO`, `CHORUS DRIFT`, `CHAOS GLINT`, `BELL HARMONIC`), `Timbre / Brightness / Morph / Warmth / Jitter` controls, a live 16-D meter, and **SAF `.tflite` model import**.

### 3. `Sound Lab › AI SEQ` — Symbolic Groove & Masked Inpainting (`SymbolicGrooveEngine`)
- **Two Dedicated Neural Sequence Tools (`SymbolicGrooveEngine.cpp` + `symbolic_groove_int8.tflite`, `294,048` bytes):**
  - **`GROOVE2G`:** Micro-timing (`-24..+24` ticks) & velocity (`1..127`) humanization across `5` styles (`MPC`, `NEO-SOUL`, `RUBATO`, `TECHNO`, `GINGA`) with adjustable `Strength` and seed control.
  - **`INPAINT`:** Scale-aware masked step filler (`16..64` steps) across `16` scales that preserves unmasked steps bit-for-bit while generating voice-led notes, rhythmic accents, and velocities inside `[maskStart..maskEnd]`.
- **On-Device Performance:** Validated live on physical test tablet `OPD2514` (`1b0f0788`) running **`LITERT CPU · 72µs`** with instant `PREVIEW` MIDI audition and `COMMIT TO STEP` (`ED_TRACK_STEP`).

### 4. Interactive `GEN LAB` Overlay & Extended `XYZ 3D` Surface
- **`GenLabInteractiveCard` (Accessible via `PADS` / `SKIFF` header pill `GEN LAB`):** Full tactile control over all **`18` `G3:GEN LAB` modes** (`GRIDS` through `GENET`), clickable **Neo-Riemannian `TONNETZ`** lattice + `P/L/R/N/S/H` buttons, interactive **$16\times16$ Conway `LIFE 2D`** grid + `Step Gen`, **`GENETIC`** 8-individual fitness bars + step-locks + `Evolve +1` + star Rating, and 1-tap `Preview` / `Print -> Step`.
- **`XYZ 3D` (`Xyz3dSurface.kt`):** Expanded from `6` to **`9` targets** adding **`TONNETZ`**, **`BOIDS`**, and **`PLATE-2D`** (`ED_CRV op 87 ns=2 sub=6` and `CC 85-87` / `P_E0..P_E2`).

---

## Verification (`4.0.0` / `versionCode = 35`)
- **Total New Bundled `.tflite` Models (`< 2.0 MB`):** `rave_tiny_int8.tflite` (`46,016 B`) + `symbolic_groove_int8.tflite` (`294,048 B`) = **`340,064` bytes** (`332.1 KB`).
- `:app:verifyVersions`: Verified (`versionName = 4.0.0`, `versionCode = 35`).
- `:app:testDebugUnitTest` & `:app:buildCMakeDebug[arm64-v8a]`: **`459+` JVM unit tests across `73` suites + native C++17 `SymbolicGrooveEngine` test suite (`0` failures, `0` errors, `0` skipped)**.
- **Signed Release APK (`FrankenLuccaStudio-4.0.0.apk`):** Installed and verified on physical tablet `OPD2514` (`1b0f0788`) with zero `DEBUGGABLE` and refreshed showcase captures.
