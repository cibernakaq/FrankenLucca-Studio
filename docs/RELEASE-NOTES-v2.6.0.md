# FrankenLucca Studio `2.6.0` (`versionCode = 32`) Release Notes

**Release date:** 2026-12-08  
**Embedded Core:** **FrankenLucca Unleashed `v2.60`** (`NATIVE MC` `float32`, `32v/4p`, `70` selectable engines)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v2.60`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `2.6.0`

### 1. Novation Launchkey 49 MK4 Deep Bidirectional Hardware Workstation Bridge
Transforms the **Novation Launchkey MK4** (`25/37/49/61` & `Mini MK4`) from a basic USB keyboard into a tactile hardware cockpit for FrankenLucca Studio:
- **Dual-Port Architecture + Feature Controls (`ControllerInput` + `LaunchkeyDawFeedback`):** Separates playable MIDI (`Keys`, `Pitch`, `Mod`, `Sustain`) from the dedicated **DAW Port**, sending `9F 0C 7F`, External Feedback (`B6 73 7F`), Capacitive Touch Events (`B6 47 7F`), and Relative Encoder Mode (`B6 45 7F`) on connect and clean restore on disconnect.
- **9 Faders (`CC 5..13`) + 9 Fader Buttons (`CC 37..45`) w/ Bi-Directional LEDs:**
  - **Slider 1 (`CC 5`):** Hardware **Master Volume** (`ED_CRV op 85 sub 0`).
  - **Sliders 2–5 (`CC 6..9`):** Live **`T1..T4` Track Volumes**.
  - **Sliders 6–9 (`CC 10..13`):** **Reverb Send**, **Delay Mix**, **Scene A/B Mix**, and **Global Tempo (`40..240 BPM`)**.
  - **Fader Buttons `1..9`:** Select **`T1..T4`** (`1..4`), Mute/Unmute **`PARTS 2`** (`5..8`), and toggle **Compare A/B** (`9`), with live illuminated LED feedback over Canal 16 (`0xBF`).
- **64 Virtual RGB Pads (4 Pages × 16 FSR Pads via `Pad ˄ / ˅` — `LaunchkeyPadBanks`):**
  1. **`PAD 1/4: FX +AT`:** Hold Punch-In FX (`ED_CRV op 117`) with live **Polyphonic Aftertouch (`0xA0`)** depth modulation (`op 117 action == 4`).
  2. **`PAD 2/4: DRUMS`:** Expressive **Channel 10 Finger Drumming (`36..51`)** with Poly-AT and instrument-coded RGB colors.
  3. **`PAD 3/4: SKIFF / SCENES`:** **16-Step Skiff** sequencer (toggle steps + white moving playhead LED) toggling via **`Function`** into the **`4×4 Scene Matrix`** (`S1..S4` / `T1..T4`).
  4. **`PAD 4/4: VAULT`:** **`Q1..Q4` Quick Recall** (`Shift+Pad` saves), **`M1..M4` Macro Latch**, and 1-octave **Scale Vault** routing Poly-AT directly to `SM_SRC_POLY_AT`.
- **3 Relative Encoder Banks (`PARAM 8` ↔ `MACROS 1–8` ↔ `BROWSE`), Touch-to-Peek & Hardware Preset Browsing (`LaunchkeyEncoderBridge`):**
  - Smooth `REL2C` relative encoder decoding (`0x01..0x3F` CW, `0x41..0x7F` CCW) with debounced detents.
  - Use **`Shift + Encoders 5..8`** or the **`BROWSE`** encoder bank (**`Shift + Page ˄/˅`**) to select **`Track (T1..T4)`**, **`Category (Cat2)`**, **`70` Engines (`#0..#69`)**, and **`Preset`** — working seamlessly both with `PresetBrowserOverlay` open (`< Track >` / `Page ˄/˅` / `Scene Launch`) and closed!
  - **Touch-to-Peek (`Ch 15 0xBE`):** Touching any capacitive fader or encoder previews its real `op 113` DSP label and live value on the MK4 OLED (`0x21`) without altering sound.
- **Mixed-Case Context-Aware OLED (`0x20` / `0x21`) & Diagnostics Live Trace:** Shows `"T1 #53 SURGE v2"` + active preset/bank on the 16×2 monochrome screen, alongside the new **Launchkey Live Trace & Calibrator** (`32`-event ring buffer + `Re-Send DAW Init`) in **Diagnostics**.

### 2. Complete Universal Preset & `#53 SURGE v2` Ecosystem (`2.5.0`+)
- Carries forward the full 4-column **Universal Preset Browser** (`2,081` factory + `641` embedded Surge Factory presets, expandable to `3,563` patches + `1,097` `.wt` + `200` tunings), native `.fxp`/`.wt` transcoder, Dual-Scene `#53 SURGE v2`, LiteRT `2.4.1` Hexagon NPU, and Multi-ABI Plugdata/Faust `.wasm` MIDI/MPE host.

---

## Verification (`2.6.0` / `versionCode = 32`)
- `:app:verifyVersions`: Verified (`versionName = 2.6.0`, `versionCode = 32`, matching `versions.lock.json` across both repositories).
- `:app:testDebugUnitTest`: **`432` tests across `65` suites, `0` failures, `0` skipped** (incl. `LaunchkeyPadBanksTest`, `LaunchkeyEncoderBridgeTest`, `LaunchkeyDeepBridgeTest`, `LaunchkeyDawFeedbackTest`, `MidiControllerProfilesTest`).
- `:app:connectedDebugAndroidTest`: **`106` tests, `0` failures (`9` skipped non-bundled legacy cores)** directly on physical Android 17 flagship tablet (`OPD2514` / `1b0f0788`).
- **Signed Release APK:** `FrankenLuccaStudio-2.6.0.apk` deployed cleanly onto `1b0f0788` without `DEBUGGABLE`.
