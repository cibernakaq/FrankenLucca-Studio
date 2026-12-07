# FrankenLucca Studio `2.1.0`

Android Tablet + Budget 3+ Octave MIDI Controller Workstation release (`versionCode = 24`) embedding **FrankenLucca Unleashed `v2.10`** (`libfm1core_frankenlucca.so` pure native `arm64-v8a` `float32` multi-core Wave 3 engine), alongside the **[Turbo Browser Wasm Demo (`/demo/`)](https://cibernakaq.github.io/FrankenLucca/demo/)** and native **VST3 / CLAP / LV2** + **2027+ ARM64 SBC** bundles.

---

## What's New in `2.1.0`

### 1. Embedded `v2.10` Wave 3 Frontier DSP (`NATIVE MC` ARM64 `float32`)
- **Signalsmith & Wave Digital FX:** `Signalsmith DSP` `8×8` FDN Reverb @ `44.1 kHz`, `Signalsmith RealFFT` partitioned uniform convolution (`IT_CONVL`), `chowdsp::wdft` `4×` 12AX7 Triode (`IT_NNTUBE`), Jiles-Atherton magnetic hysteresis (`TAPE+`), `NE570` BBD chorus (`IT_JUNO`), complementary `LR4` `OTT` & Bass-Mono/Imaging, and unquantized `float32` Mutable Instruments FX (`CLOUDS`/`BEADS`/`WARPS`/Vocoder).
- **BS.1770-4 LUFS Metering & `-1.0 dBTP` Lookahead True-Peak Limiter:** End-to-end `float32` master bus with `4×` oversampled True-Peak ceiling and live `M`/`S`/`I LUFS` telemetry.
- **Smoother ZDF Filters, Slew & Envelopes:** `NR2` nonlinear ZDF filters (`Ladder`/`Diode`/`K35`/`SEM`), Vicanek matched-magnitude `DRAW FLT`, per-sample `TPT` smoothing (`14-bit` float32 `p_f[]`), Analog RC attack curves, `Signalsmith` STFT spectral time/pitch (`STRETCH`/`GRNSM`), `DWAVE` 7-level mipmaps, `2×` HIIR + `ADAA2` on FM/Wave/Drone, and 2nd-order Thiran dispersion (`PHYS`/`PHYS 2`/`FRODHES`).

### 2. `480×360` Touchscreen UI Overhaul & `CMMT` Unlock
- **Unlocked `CMMT` (`COMMIT`) Control (`SEQ > LIVE GEN` & `SEQ MIX`):** Fixed Row 2 `CMMT` lockup when `LIVE GEN` is active so encoder turns and touch drags adjust `1b..32b` cleanly, plus added tactile `[COMMIT Nb]`/`[UNDO CMMT]` and `[ADD>SQ]`/`[UNDO]` touch buttons, Row 2 card tap, and `[OCT+]`/`[OCT-]` commit/undo.
- **Unified Palette & Functional Visuals:** Eliminated hardcoded RGB literals (`T_*` / `gfx_tone_rgb565` cohesive across themes), fixed 3D mode dropping the right pane on `HOME`, restricted 3D strictly to `HOME`/3D spectrum views, scaled legacy `100 px` panels to `240 px`, added `HOLD=EDIT` touch support, live ADSR/LFO playheads, real `MSEG` durations/curves, `LUFS`/`dBTP`/`GR` meters, Scala cents (`GR_TS_SCL`), functional landscape topology (`GR_TS_LAND`), bespoke `P5`/`ZDF`/`DUAL` schematics, and engine-adaptive right panes.

### 3. Clean Repository Identity (`cibernakaq/FrankenLucca-Studio`)
- Updated host and companion release/update links (`UpdateNotice.kt`, `SupportCommunity.kt`, `release/android.json`, manuals) to **`cibernakaq/FrankenLucca-Studio`**, **`cibernakaq/FrankenLucca`**, and **`https://cibernakaq.github.io/FrankenLucca/`**.

---

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v2.10`** (`FrankenLucca-Unleashed-v2.10-native-daw-bundle.zip`, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/FrankenLucca/releases/tag/v2.10
- `FrankenLucca-Unleashed-v2.10-native-daw-bundle.zip` (`10,044,229` bytes) SHA-256: `34735f1d97648cfd1abed4713f62bff97fd4fd7b416c025a90dc5a435943fabb`
- `felucca_unleashed-surge_data_pack.zip` (`2,945,489` bytes) SHA-256: `ad39ea0e780a4870950c0a45890e3dc246c98bbc63412d2ad46440bd7acc47bd`
- `felucca_unleashed-soundfont_pack.zip` (`6,296,075` bytes) SHA-256: `8fe176e855cd961d6de24ff2689d306a8bd59365bfd3a1e7a26db48431bd5841`

---

## Install

1. Download **`FrankenLuccaStudio-2.1.0.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone (see **[Tutorial 11 — Ordered Installation Guide](https://github.com/cibernakaq/FrankenLucca/blob/main/docs/tutorials/11_installation_setup_order_guide.md)** for the complete setup sequence with Data Packs 1 & 2).
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-2.1.0.apk`** and tap **Install** — the `v2.10` native ARM64 engine is built in and boots immediately.
5. Integrity verification:
   - `shasum -a 256 FrankenLuccaStudio-2.1.0.apk` (or `certutil -hashfile FrankenLuccaStudio-2.1.0.apk SHA256` on Windows)
   - `FrankenLuccaStudio-2.1.0.apk` (`32,572,118` bytes) SHA-256: `c0c28fffbc6f47e36474ad1abac3e9611544c6b18f4bf7bcf4c727655492ad1f`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Version Lock (`2.1.0`)

- **`verifyVersions`:** OK (`versionName = "2.1.0"`, `versionCode = 24`, paired core `felucca_unleashed = "2.10"`).
- **`testDebugUnitTest`:** `432` tests / `0` failures / `0` skipped.
- **`connectedDebugAndroidTest` (`OPD2514`):** `114` tests / `0` failures / `10` skipped (`AssumptionViolatedException` for offline/unplugged physical MIDI hardware tests).
