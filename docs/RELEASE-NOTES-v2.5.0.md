# FrankenLucca Studio `2.5.0` (`versionCode = 31`) Release Notes

**Release date:** 2026-12-08  
**Embedded Core:** **FrankenLucca Unleashed `v2.50`** (`NATIVE MC` `float32`, `32v/4p`, `70` selectable engines)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v2.50`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `2.5.0`

### 1. Surge-Style Multi-Column Universal Preset Browser (`PresetBrowserOverlay`)
- **Responsive Multi-Column Library Cockpit:** Replaces truncated single-line preset scrolling with a full multi-column browser covering **all `70` engines (`2,081` factory presets) + `641` Surge Factory patches (up to `3,563` with Full Expansion / mounted Surge folders)**:
  - **Column 1 — Source / Engine Filter (`ALL`, `FAV`, `USER`, `SURGE`, plus all `70` synthesis engines).**
  - **Column 2 — Rich `21` Categories (`Cat2`):** `Bass`, `Lead`, `Pad`, `Brass`, `Keys`, `Pluck`, `Poly`, `Seq`, `Arp`, `FX`, `Perc`, `Bell`, `String`, `Choir`, `Wind`, `Drone`, `Chiptune`, `Texture`, `Vocal`, `Organ`, cleanly translated from both Surge `.fxp` subfolders and firmware metadata.
  - **Column 3 — Mixed-Case Preset List + Quick Prev/Next:** Displays full names (`>12` chars), authors, tags, and bound `.wt` badges with 1-tap `ED_CRV op 83` commit.
  - **Column 4 — Live Inspector & Pack Actions:** Author, category, engine, tags, wavetable status, **`Import .fxp / .wt / .u2p` (SAF)**, **`Download Full Pack (29 MiB)`**, **`Install .zip`**, and **`Mount Original Surge Folder`**.
- **Search Query DSL:** Instant live filtering by text plus structured qualifiers (`AUTH=`, `CAT=`, `ENG=`, `TAG=`, `WT=`).
- **Quick-Access Workstation Pill:** Launch the Preset Browser anywhere from the faceplate (`quick-preset-browser`) without interrupting playback.

### 2. Native `.fxp` & `.wt` Transcoder + `ED_CRV ops 83 & 84` Live Surge Bridge
- **`FxpImporter` (`com.quixotic7.remotefm1.preset`):** Parses standard Surge XT `.fxp` patches natively on Android (XML patch tree, dual Scene A/B oscillators, filters, waveshapers, envelopes, LFOs, `<modrouting>`, insert FX, and embedded `"vawt"` or raw Surge wavetable chunks) and streams `ULP2` + `.wt` binaries to the native core over `ED_CRV op 83`.
- **`WavetableResolver`:** Indexes internal data packs, mounted SAF Surge `wavetables/` & `wavetables_3rdparty/` folders, and `.wav` -> `"vawt"` tables with SHA/FNV hash caching.
- **`Sound Lab › SURGE` Tab (`ED_CRV op 84`):** Dedicated live inspector and editor for `#53 SURGE v2` **Scene A / Scene B** mode (`Single`, `Dual`, `KeySplit`, `ChSplit`, `split_key`), oscillator modes (`CLAS`..`AUDIOIN`), filters, waveshapers, and wavetable assignment.

### 3. Zero-Config Bundled Surge Base Pack + Optional Full Expansion Installer
- **Included Inside APK (`assets/packs/felucca_unleashed-surge_data_pack.zip`, `3.27 MiB`):** Automatically unpacks `641` Surge Factory patches, `221` normalized `.wt` wavetables, `factory_catalog.json` (`2,081` presets across `70` engines), `surge_catalog.json`, `6` Scala tunings, and `14` lyric packs on first launch without blocking the audio thread.
- **1-Tap Optional Full Expansion Pack (`29.04 MiB`) & Direct Surge Folder Mount:** Download or import `felucca_unleashed-surge_full_expansion_pack.zip` directly inside the browser (unlocking all **`3,563`** patches + **`1,097`** `.wt` wavetables + **`200`** tunings), or mount an existing desktop Surge XT `resources/data` directory via Android SAF.

---

## Verification (`2.5.0` / `versionCode = 31`)
- `:app:verifyVersions`: Verified (`versionName = 2.5.0`, `versionCode = 31`, matching `versions.lock.json` across both repositories).
- `:app:testDebugUnitTest`: **`412` tests, `0` failures** across `FxpImporterTest`, `PresetCatalogTest`, `PresetBrowserAndSurgeTabTest`, `WorkstationSysExTest`, and all unit suites.
- `:app:connectedDebugAndroidTest`: **`106` tests, `0` failures (`9` skipped legacy `.rfm1` checks)** directly on physical Android 17 flagship tablet (`OPD2514` / `1b0f0788`) including `PresetBrowserUiTest` and `FrankenLuccaStressTest`.
- **Signed Release APK:** `FrankenLuccaStudio-2.5.0.apk` (`43,988,027` bytes) deployed cleanly onto `1b0f0788` with companion Data Packs (`Base`, `Full Expansion`, `SoundFont CC0`).
