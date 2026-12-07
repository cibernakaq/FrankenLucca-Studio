# FrankenLucca Studio `2.3.1`

Point update (`versionCode = 28`) on top of `2.3.0`, pairing with **FrankenLucca Unleashed `v2.30`** (`libfm1core_frankenlucca.so` pure native `arm64-v8a` `float32` engine + **Google AI Edge LiteRT `2.4.1` + Qualcomm QNN Hexagon HTP NPU**).

---

## What's New in `2.3.1`

### External MIDI `HIDE KB` / `SHOW KB` Mode + Taller Full-Width Ribbon & Expanded Upper Screen
- **Always-Visible, MIDI-Gated `HIDE KB` Toggle (`KeybedHideTogglePill`):** Rendered beside `WS | CTRL` across all 4 form factors (`PAD_LANDSCAPE`, `PAD_PORTRAIT`, `PHONE_LANDSCAPE`, `PHONE_PORTRAIT`), staying dimmed and disabled (`assertIsNotEnabled`) until Android `MidiManager` detects a connected, open, error-free external MIDI keyboard (`ControllerInput.hasFunctionalMidiInput`).
- **Hides Touch Keys + Pitch/Mod Wheels — Keeps & Expands Ribbon Strip:** Tapping `HIDE KB` (`-> SHOW KB`) hides `WorkstationBottomSurface` and `WorkstationWheelBay` so you aren't duplicating keys/wheels already on your physical MIDI controller, while **keeping `WorkstationRibbonStrip` visible and growing it taller & full-width** (`76–86 dp` on tablets, `52–58 dp` on phones) for multi-mode `PITCH` / `MOD` / `XYZ` / `SPICE-DICE` gestures.
- **Reclaims Freed Space for Upper LCD & Controls:** Expands the centered `4:3` `480×360` display bay (`displayBoost = 1.25f`) plus parameter knobs, nav knobs, utility deck, and transport buttons into the freed vertical space with zero overlaps across all `DisplayScalePrefs` zoom presets (`1.00×..2.00×`).
- **Disconnect Fail-Safe Auto-Restore:** If the external MIDI keyboard unplugs or its port closes/errors, `FaceplateView` and `MainScreen` automatically restore the on-screen touch keyboard and Pitch/Mod wheels with a non-blocking status toast.

---

## Paired Core & Companion Packages

- **FrankenLucca Unleashed `v2.30`** (`FrankenLucca-Unleashed-v2.30-native-daw-bundle.zip`, `demo_sine.wasm`, `felucca_unleashed-surge_data_pack.zip`, and `felucca_unleashed-soundfont_pack.zip`): https://github.com/cibernakaq/FrankenLucca/releases/tag/v2.30

---

## Recommended Tablet Specs & Install

- **Minimum:** Android 10+ (`API 29+`, `arm64-v8a`), `4 GB` RAM, octa-core SoC.
- **Recommended:** Android 13+ (ADPF `PerformanceHintManager`), `8 GB+` RAM, octa-core `2.4 GHz+` (Snapdragon w/ Hexagon NPU / Tensor / Dimensity).

1. Download **`FrankenLuccaStudio-2.3.1.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily turn off **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-2.3.1.apk`** and tap **Install** — the `v2.30` native ARM64 engine & `LiteRT 2.4.1` runtime are built in.
5. Verify against `FrankenLuccaStudio-2.3.1.apk.sha256` from the GitHub Release page.
