# FrankenLucca Studio `5.4.9` — Release Notes

**Version Code:** `70` · **Paired Core:** FrankenLucca Unleashed **`v5.48`** · **Date:** December 28, 2026

FrankenLucca Studio **`5.4.9`** delivers complete **Core ↔ Android `DECK` parity** for all flagship engines, upgrades **`HOME` / `OSC CORE` to 8 synchronized controls**, embeds **8-slot `WaveScan`** directly inside `HYPER8` and `VITALIS`, adds **real 16D perceptual indexing for `#68 MOSAIC v2`**, and ships **`NPU Studio Forge v2`** with multi-tensor Rectified-Flow and EN/ES G2P neural singing support.

---

## Highlights

### 1. Flagship `OSC CORE` (4×2) & Universal `CORE PAGES` Mirror
- **`DeckSrcOscTab`:** Upgraded `OSC CORE` from 4 to **8 live knobs (`E1–E8`)** synchronized with Core `HOME` (`op 113` + `knobRow2`).
- **`DynamicCorePagesDeckCard` (`CORE PAGES ↗`):** Queries `ED_CRV op 112 sub 9/10/11` to mirror every visible Core `FAM_EDIT` page and live 4-knob bank directly in `DECK`.
- **Drawer alignment:** Aligned engine default drawer routing for `#7`, `#13`, `#17`, `#22`, `#52`, `#53`, `#55`, `#57`, `#61`, `#62`, `#63`, `#75`, `#88`, plus mount-time `op 96`/`op 98` sync for `MORPHO-RD` and `GuitarArticDeckCard`.

### 2. Dedicated Parity Deck Cards & Embedded `WaveScan`
- **`WaveScanDeckSection`:** Reusable 8-slot WaveScan chain editor (`SCAN`, `S1–S8`, `POS`, `MOD`, synced via `op 94 sub 46 mode 2`) embedded directly in **`Hyper8V2OscDeckCard`** and **`VitalisWavetablePanel`**.
- **New `EngineParityDeckCards.kt`:**
  - **`B3 BARS`** (`#7 TONEWHEEL`): 9 interactive Hammond drawbar sliders (`16'..1'`), C/V scanner, Leslie mic distance (`op 94 sub 67`).
  - **`SUBHARM`** (`#75 SUBHARM`): 4 independent dividers (`1..16`) + levels (`op 94 sub 68`).
  - **`WSEQ USR`** (`#17 WSEQ`): `USR1–USR4`, tempo `sync_div`, length & step editor (`op 94 sub 64`).
  - **`SLICE PRO`** (`#13 SLICE`): Per-slice pitch/gain/rev/choke, Time-Lock, Lazy Chop arm/tap (`op 37 sub 6/7`).
  - **`VEC ENV`** (`#22 VECTOR`): 4-stage XY envelope editor (`op 94 sub 66`).
  - **`SeedsDeepDeckCardV2`** (`#57 SEEDS`): Replaces stub with full 4-waypoint trajectory, loop, env mode, decay & stereo spread (`op 94 sub 65`).
- **`Ola4DspDeckCard`:** Added `HOA2` spatial mode + `AZIM`/`ELEV` sliders, and real `FEM 3D` `SIZE`/`DAMP`/`MIX` sliders.

### 3. Real `P4` MOSAIC Indexer & `P5`/`P6` `NPU Studio Forge v2`
- **`MosaicEmbeddingIndexer.kt` (`P4`):** Replaced placebo toggle with off-main-thread **`INDEX MOSAIC (64)`** computing L2-normalized 16-dim perceptual embeddings from the newest WAV in `data/samples/` (optional `.tflite` embedder under `data/ai_models/mosaic_embed/`, or built-in 64-atom perceptual corpus), uploaded via `op 94 sub 52 mode 2` with live Core status readout.
- **`ForgeModelManifest.kt` & `NpuForgeRunner.kt` (`P5`/`P6`):** Schema v1+v2 `inputContract`, honest LiteRT delegate probing (`Environment` + `disableAutoFallbackToCpu()`), Box-Muller Gaussian latent + Rectified-Flow ODE loop (`P5`), rule-based EN/ES G2P + MIDI F0 contour (`P6`, strict sequential close of `acoustic` before `vocoder`).
- **`NpuForgeDeckCard.kt`:** Removed dummy sine seed completely; added `Prompt`/`Seed` + dice (`P5`) and `Lyrics`/`Note`/`BPM` (`P6`) controls, plus SAF workspace mirroring on export.
- **`RST` After `MUTATE` Fix (via Core `v5.48`):** Tapping `RST` after `MUTATE` now restores the full preset baseline immediately without needing `PRST-` / `PRST+`.

### 4. Verification
- **Android JVM Unit Tests (`testDebugUnitTest`):** **`519/519` PASS** (including new `MosaicEmbeddingIndexerTest`, `V548ParitySysExTest`, and `ForgeManifestAndRunnerTest` v2 tests).
- **Signed Release APK:** **`FrankenLuccaStudio-5.4.9.apk`** (`versionCode = 70`), verified installed **Release-only** on `OPD2514` (`1b0f0788`) with zero `DEBUGGABLE` flag, zero `.test` package, and `States/` & `RemoteFM1/` preserved.
