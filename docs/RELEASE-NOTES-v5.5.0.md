# FrankenLucca Studio `5.5.0` (`versionCode = 71`) — Release Notes

**Paired Core:** FrankenLucca Unleashed **`v5.49`** · **Date:** December 28, 2026

Companion Android tablet release delivering **1-tap GitHub downloads for official `P4`/`P5`/`P6` `.tflite` AI packs**, **live Modulation Rings + `Tap-to-Map` + Touch `MSEG`**, **User `.wav` IR loading for `UPOLS` `IT_CONVL`**, **Global Voice `FLAVOUR` + `Per-Note Parameter Locks` + `SSS`**, and **fresh `OPD2514` tablet screenshots**.

---

## Highlights
- **1-Tap Official AI Pack Downloader (`ForgeOfficialPackDownloader.kt`):**
  - Reuses `HttpPackDownloadTransport` (HTTPS-only, redirect handling, streaming progress, cancel, Zip Slip defense, `TFL3` header validation).
  - **`DL P4`** (`#68 MOSAIC v2`), **`DL P5 (GITHUB)`** (Micro-Rectified-Flow one-shots), and **`DL P6 (GITHUB)`** (sequential EN/ES Micro-Singing) directly inside `DECK > DSP/AI`.
  - Added **`VERIFY PACK`** (`TFL3` integrity + active delegate badge) and hardened `NpuForgeRunner.kt` / `MosaicEmbeddingIndexer.kt` buffer fitting and audible PCM expansion.
- **Live Modulation Rings + `Tap-to-Map` + Touch `MSEG`:**
  - Polls `ED_CRV op 112 sub 12` (`GET_MOD_RINGS`) every ~120 ms and animates real-time glowing arcs inside `DeckHardwareKnob` (`OSC CORE` 4×2 & `PARAM 8`).
  - **`TapToMapQuickBar`** in `DECK > MOD`: 2 taps bind any source (`LFO1/2`, `ENV2`, `MSEG`, `VEL`, `AT`, `MOD`) to the next free `SMAT 40` slot.
  - **`MsegTouchCanvasCard`** in `DECK > MOD`: interactive 8-node touch drawing + per-segment curve slider (`ED_CRV op 94 sub 41`).
- **`SSS`, User `.wav` IRs & `FLAVOUR` / `Per-Note Locks`:**
  - **`FlavourAndNoteLocksCard`** (`DECK > MOD`): `SSS: ON/OFF` toggle, `FLAVOUR` slider (`0..100%`), and 12-key chromatic `C..B` lock matrix (`CUT`/`SHP`/`PAN`/`DEC`) wired to `ED_CRV op 94 sub 70`.
  - **`CONVL IR` Row** (`DECK > FX` › `FxRoutingV536Card`): quick buttons for `HALL`, `PLT`, `SPR`, `CHAR`, `U1..U4`, and SAF **`LOAD .WAV`** copying into `Documents/FrankenLuccaWorkspace/data/irs/` (`ED_CRV op 94 sub 69`).
- **Fresh `OPD2514` (`1b0f0788`) Release Verification & Captures:**
  - Installed signed Release APK **`FrankenLuccaStudio-5.5.0.apk`** (`49,666,310 B`, `versionCode = 71`, zero `DEBUGGABLE`, zero `.test`, `States/` & `RemoteFM1/` preserved).
  - Verified live LiteRT 2.4.1 execution on `OPD2514` (XNNPACK CPU delegate after honest NPU/GPU probing): **`P5`** `6/6` nodes (`forge_78592.wav -> #4 SAMPLE slot 1`), **`P6`** sequential `5/5` acoustic + `1/1` vocoder nodes (`forge_243100.wav -> #4 SAMPLE slot 1`), and **`P4`** `TFL3` + `schema.fbs` verified (`OPT_ADD=11`, `OPT_MUL=21`).
  - Refreshed `tablet_ws_home.png`, `tablet_studio_deck.png`, `tablet_vitalis_wt.png`, and `tablet_xyz_3d.png`.
