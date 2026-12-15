# FrankenLucca Studio `5.2.0` (`versionCode = 41`) — Release Notes

**Paired Core:** `FrankenLucca Unleashed v5.20` (`cibernakaq/FrankenLucca`) · **APK:** `FrankenLuccaStudio-5.2.0.apk`

## Highlights

- **Paired `v5.20` Native ARM64 Multi-Core (`libfm1core_frankenlucca.so` `float32`) — `72` Engines & `3,063` Factory Presets:**
  - Adds **`#85 TAPE-TRON`**, **`#86 COLLIDE-NL`** (nonlinear multi-body physical modeling + live sidechain bus), **`#87 SWARM-3D`** (binaural HRTF spatial swarm), upgraded **`RAVE-AI v2`**, **`MOSAIC v2`**, **`PHASE-VOC v2`**, **`#62 FAUNA v2`** (`47` bioacoustic species + cosmic entities), clean `#12 FM6`, and expanded **`SEEDS`** / **`HYPER8 v2`** / Mutable / vintage / cosmic presets synced across `FaceplateState`, `PresetCatalog`, and `factory_catalog.json`.
- **Enlarged Engine Picker & Preset Browser Typography:**
  - Boosted font sizes, contrast, and scannable hierarchy (+30–40%) across `WorkstationEnginePickerOverlay` and `PresetBrowserOverlay` for comfortable stage and studio tablet legibility.
- **Channel Aftertouch Support on On-Screen Keybed:**
  - `DualKeybed` (`KEYS` & `2ROW`) now translates vertical finger pressure / Y-glide into real-time **MIDI Channel Aftertouch (`0..127`)** alongside Poly/Channel expression routing.
- **Core-Backed Genopatch Evolver inside Smart `MUTATE` (`MutateConfigPopover`):**
  - Added one-tap **Genopatch (`GENOPATCH`)** evolutionary patch breeding & mutation UI wired to Core `ED_CRV op 91 sub 6`.
- **Expanded Bundled Faust Procedural `.wasm` Library (`UserDspWasm`):**
  - Bundled `8` pre-compiled Faust (`.dsp` → `.wasm`) instruments & procedural foley patches alongside existing Plugdata/`hvcc` examples inside **`DECK` › `DSP/AI`** (`rooster_crow`, `creaking_door`, `thunder_storm`, `bubbling_brook`, `bamboo_wind`, `glass_chimes`, `rain_tin_roof`, `wood_knock`).

## Verification (`5.2.0`)

- **JVM Unit Suite:** `./gradlew testDebugUnitTest` — **100% pass** (including `41` / `"5.2.0"` `WorkstationSysExTest`, `UpdateNoticeTest`, `EngineRosterParityTest`, `PresetCatalogTest`).
- **Signed Release APK (`FrankenLuccaStudio-5.2.0.apk`):** Installed Release-only on physical `OPD2514` tablet (`versionCode = 41`, `versionName = 5.2.0`, NO `DEBUGGABLE`, `.test` absent, Data Packs verified intact) with live `5.2.0` screenshots captured and verified.
