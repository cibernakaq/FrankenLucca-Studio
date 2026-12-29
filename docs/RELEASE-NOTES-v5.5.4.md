# FrankenLucca Studio `5.5.4` (`versionCode = 75`) — Release Notes

**Paired Core:** FrankenLucca Unleashed `v5.53`

## Highlights

- **Live Performance Quad (`MASTER · BPM · CUTOFF · RESO`):**
  - Replaces the three legacy FM-1 navigation knobs (`SELECT`, `PRESETS`, `ALGORITHM`) in the `WS` faceplate `navKnobs` deck with direct, live-synced **`BPM`**, **`CUTOFF`**, and **`RESO`** knobs alongside **`MASTER`**.
  - **`BPM`:** Displays live tempo (`BPM 120` or `BPM 🔒` when `PREF_BPM_LOCK` is active), synced via **`ED_CRV op 112 sub 15`**.
  - **`CUTOFF` & `RESO`:** Per-track live filter sweeps with outer cyan modulation arcs (`ed_crv_v090_mod_delta`), optimistic local drag feedback, `FINE`/`STEP-1`/two-finger precision, haptics, and MIDI Learn support (`knob-BPM`, `knob-CUTOFF`, `knob-RESO`).
  - Zero layout overlap across all 8 responsive profiles (tablet landscape/portrait `2×2` and compact `row4`).
  - All external physical MIDI controller mappings (`PanelKnob.SELECT/PRESETS/ALGORITHM`, `CC 22/74/71/27`) remain untouched.

## Verification

- Desktop-only verification (`OPD2514` untouched): Android `testDebugUnitTest` (incl. new `PerfQuadKnobTest` & `WorkstationLayoutTest`), signed Release APK (`FrankenLuccaStudio-5.5.4.apk`), and full Core `v5.53` QA suite.
