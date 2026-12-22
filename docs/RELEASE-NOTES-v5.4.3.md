# FrankenLucca Studio `5.4.3` (`versionCode = 64`) — Cumulative Release Notes

**Paired Core:** [`FrankenLucca-Unleashed v5.43`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.43) (`cibernakaq/FrankenLucca`)

This cumulative release (`5.3.9` → `5.4.3`, `versionCode = 64`) embeds the **`v5.43` 73-engine / 3,473-preset core** with native Core Pattern Phrase preview, a Full Linear MIDI Player with direct `IMPORT -> STEP`, zero-hijack `REC`/`SEQ` layers, `PAUSE→PLAY` resume, `DECK` visual polish, and DSP clarity upgrades across `#58 FRODHES`, `#48 POLY-600`, `#72 WIND-BOW`, and `#18 CS-POLY`.

## Highlights (`5.3.9` → `5.4.3`)

### Sequencer, Pattern Phrases & Linear MIDI Workflow
- **Native Core `GR_PATS` 50/50 Split `PREVIEW`:** All **`72` Pattern Phrases across `8` genres** now preview directly inside the core `800×600` LCD (`AUTO: OFF` default, `2×5` genre chips, mini step grid, `PREV` knob, `PREVIEW` / `AUTO: OFF` / `LOAD -> T1`).
- **Full Linear MIDI Player (`DECK › LINEAR MIDI` + `SEQ › 9D`):** Adds `PLAY/PAUSE/STOP`, `ALL`, **`SOLO: EXCL` default / `MULTI` toggle**, `MUTE_ALL`, and HD `MIDI LIB` / `MIDI MIX` / `MIDI>SEQ` pages.
- **Direct `MIDI → STEP` Import:** Adds `IMPORT -> STEP` (`->STEP ALL` GM Bus → `T1..T8` auto-map, `->STEP ACT` active solo track) with `UNDO_PAT` safety and existing track engine/preset preservation.
- **True `PAUSE→PLAY` Resume & Live `HOME` Telemetry:** Preserves exact playhead position on resume with distinct playhead vs edit cursor, `DECK` `ST X/32`, and high-contrast `AUDITION:` pill.
- **100% Zero-Hijack `REC`/`SEQ` Hold Layers:** Stops keyboard LED lighting and `kb_mask` hijacking during `REC`/`SEQ` hold.

### UI Polish & Paired `v5.43` Core Fixes
- **`DECK` `MUTATE RADAR` Clipping Fix (`DeckVisualizers.kt`):** Reduced radar canvas height (`98.dp → 72.dp`) so all 4 bottom status LED badges (`HEXAGON`, `WASM DSP`, `ARP`, `MIDI`) display completely unobstructed.
- **`SEQ > PATTERN` Header Overlap Fix (`ui_graph.c`):** Eliminated the duplicate `G1:STEP / PATTERN` header overlay inside `DECK → 6 · SEQ → PATTERN`.
- **`#58 FRODHES`, `#48 POLY-600`, `#72 WIND-BOW`, `#18 CS-POLY` Polish & `P_APROB=127` Fix:** Ships anti-click/clean drive `FRODHES`, CEM3320 HF damping on `POLY-600` (eliminating `18 kHz` rail-to-rail scream), viscothermal reed HF loss on `WIND-BOW`, refined `CS BELL`, zero `P_APROB=127` arp note drops, and 28 contiguous `FAM_SEQ` pages (`12 G1:STEP`, `9 G2:TESSERA`, `4 G3:GEN LAB`, `3 G9:MIDI`).
- **`#63 USER DSP` Confirmed Wired:** SAF `.wasm` folder scanning (`MOUNT SAF`/`RESCAN SAF`), curated 13 C-DSP + 8 Faust + 4 PlugData `hvcc` chips, `ALL`/`ACTIVE`/`CH 1..16`/`MPE` routing, per-param CC picker + `LEARN`, live voice/RX/peak telemetry, and trap reset.

## Verification (`5.4.3` / `code = 64`)
- **Core QA (`v5.43`):** `audit` **6/6**, `sbc` **6/6**, `test_seq_all3_groups_exhaustive` **72/72**, `master_qc --strict` **PASS** (`3,540` slots, `0` defects), `clarity` **PASS** (`73/73 flagged=0`), `diversity` **73/73** (`low_div=0`), `diff_engine_audio_qa.py` **69/73 bit-identical**, DAW Release **4/4**, Wasm **all ok**.
- **Android JVM Suite (`.\gradlew.bat testDebugUnitTest --no-daemon`):** **511/511 PASS** (`0` failures, `0` errors, `0` skipped).
- **Signed Release APK (`.\gradlew.bat releaseApk`):** `FrankenLuccaStudio-5.4.3.apk` (`48,776,017` bytes) verified on physical tablet **`OPD2514` (`1b0f0788`)** Release-only (`versionName=5.4.3`, `versionCode=64`, zero `DEBUGGABLE`, zero `.test` packages, `States/` & `RemoteFM1/` preserved).
- **Cross-Repo Checks:** `check_versions.py --target all` **PASS**.
