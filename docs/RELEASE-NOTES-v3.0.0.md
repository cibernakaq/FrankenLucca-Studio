# FrankenLucca Studio `3.0.0` (`versionCode = 33`) Release Notes

**Release date:** 2026-12-12  
**Embedded Core:** **FrankenLucca Unleashed `v3.00`** (`NATIVE MC` `float32`, `32v/4p`, `55` Flagship-First engines across `7` families)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v3.00`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `3.0.0` — Native USB Audio, Universal MIDI Learn, 3-Tier Benchmark & Studio Overhaul

### 1. System-Native Android USB Headphones / Speakers Audio Routing (`RFMOboe.cpp` + `AudioOutput.kt`)
- **Resolved Missing USB Audio Output on Tablets:** Replaced brittle manual USB preference assumptions with proper Android system `AudioManager` communication/media routing + automatic **Oboe stream rebuild (`rebuildStream`)** on USB headphone, DAC, and external speaker attach/detach while keeping speakerphone/handset safeguards intact and zero-overhead default behavior (`usbAudio = true`).

### 2. Conservative Class-Compliant MIDI + Universal MIDI Learn Across Studio UI Controls
- **Reliable Out-of-the-Box Controller Behavior (`Launchkey MK4` & Generic USB/BLE MIDI):** Replaced fragile proprietary SysEx overrides with a rock-solid **Conservative Class-Compliant** mode (`Pitch`, `Mod`, `Sustain`, Ch1–4 routing, `CC 56..63` Macros, Transport, safe Octave & CC handling) that works predictably on **Novation Launchkey MK4**, Arturia, Akai, M-Audio, Nektar, and generic controllers.
- **Universal MIDI Learn (`MidiLearn.kt` + `MidiMap.kt` + `Faceplate.kt`):** Every standard knob, fader, console button, performance trigger, wheel, and transport control in **FrankenLucca Studio** can now be mapped to any external MIDI CC/Note via **Universal MIDI Learn**.
- **Bidirectional Hardware UI Sync:** External MIDI Pitch Bend, Modulation Wheel, Sustain, Notes, and **Octave shifts** reflect cleanly onto the on-screen wheels, ribbon, keybed, and unified **`OCT -/+`** controls.

### 3. Workstation Ergonomics, Visual Sharpness & Dedicated Screens
- **`VIVID_FULL` Default LCD Tone:** Embedded `480×360` display boots with vivid, crisp colors (`100%` saturation/brightness/contrast), while keeping `Soft Studio`, `Night Dim`, and manual calibration sliders available in **Settings › Display**.
- **`HIDE KB` Keeps Side Utility Rails:** Hiding the software keyboard when an external controller is connected now keeps left/right utility rails visible and accessible (`PAGE -/+`, `PRST -/+`, `VOC MIC`, `AUD FILE`, `HOLD`, `SNAP`).
- **Streamlined Console Strip & Prominent `PRST`:** Slimmed oversized `PLAY`, `REC`, and `PANIC` pads to give **`PRST`** (Universal Preset Browser trigger) fast, dedicated right-hand access; separated `MST %` and `RST` cleanly and removed redundant micro-buttons over `MASTER`/`SELECT`.
- **Upgraded `Diagnostics` Preview (`480×360`):** Diagnostics screen preview now scales crisply using the exact `480×360` geometry inside available card space.
- **Dedicated 3-Tier Tablet Stress Benchmark Page (`StressBenchmarkScreen.kt`):** Moved from inside Diagnostics to its own dedicated screen (**Quick**, **Detailed**, **Maximum** tiers) backed directly by Core C `ul_stress_bench` (`rfm1_stress_bench_run`), displaying live voice throughput, block p50/p99 latency charts, xrun counts, and safe headroom verdicts.
- **Settings Hygiene + `Reset Studio Settings`:** Unified all firmware toggles into a single **`Firmware Configuration`** group, placed USB routing cleanly inside **`Audio Output`**, renamed `Buffer bursts` to **`Audio Buffer (Latency vs Stability)`** with live milliseconds, removed legacy FM-1-only / `Background` / `MIDI In` clutter, and added a 1-tap **`Reset Studio Settings`** dialog.

### 4. Consolidated `55`-Engine Core Ecosystem (`v3.00`)
- Embeds **FrankenLucca Unleashed `v3.00`** (`55` Flagship-First engines across `7` families, `1,971` factory catalog entries + `3,563` bundled/mounted Surge XT patches, Tier-1 legal renames `REV-5`/`POLY-600`/`J-106`/`CS-POLY`/`SVF-ANALOG`/`BASS-DRIVE`/`TONEWHEEL`/`TAPE ECHO 3H`, `7` deep DSP rescues, `FAUNA` + `MYTHOS` `67` presets, World Instruments Pack, `OCT STACK`, and fixed persistent `FAV ★` synced via `ED_CRV op 86`).
- Fixed **`BundledDataPackInstaller`** so `factory_catalog.json` always updates cleanly over prior `v2.60` installs instead of reusing stale cached JSON.

---

## Verification (`3.0.0` / `versionCode = 33`)
- `:app:verifyVersions`: Verified (`versionName = 3.0.0`, `versionCode = 33`, `versions.lock.json` synchronized across both repositories).
- `:app:testDebugUnitTest`: Passed with `0` failures (incl. `EngineRosterParityTest`, `StressBenchmarkScreenTest`, updated `PresetCatalogTest` `1,971 + 641`, `MidiMapTest`, `WorkstationLayoutTest`, `DualKeybedTest`).
- **Signed Release APK (`FrankenLuccaStudio-3.0.0.apk`):** Built via `:app:releaseApk` and verified on physical tablet `OPD2514` (`1b0f0788`) without `DEBUGGABLE`, alongside updated Surge + SoundFont Data Packs and zero-stale showcase captures.
