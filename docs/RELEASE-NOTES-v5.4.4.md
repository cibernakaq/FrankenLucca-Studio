# FrankenLucca Studio `5.4.4` (`versionCode = 65`) — Patch Release Notes

**Paired Core:** [`FrankenLucca-Unleashed v5.43`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.43) (`cibernakaq/FrankenLucca`)

Focused storage & MIDI usability patch making user files immediately visible in Android file managers and adding direct multi-file `.mid` import inside `MIDI LIB`.

## Changes (`5.4.3` → `5.4.4`)
- **Flat Top-Level `data/` Workspace Structure:** Replaces legacy `/RemoteFM1/data/felucca_unleashed/` with clean top-level **`data/{midi,projects,patterns,songs,presets,tunings,samples,wavetables,soundfonts,dsp}`** matching the Core's `/data/*` LCD paths while preserving `States/`, `Backups/`, and `Config/` untouched (`FileRemoteFolder.kt`, `SafRemoteFolder.kt`, `RemoteFolder.kt`).
- **Visible Default Workspace (`/sdcard/Documents/FrankenLuccaWorkspace`):** Adds `MANAGE_EXTERNAL_STORAGE` (plus Android 10 `READ`/`WRITE_EXTERNAL_STORAGE`) for sideload APK builds so the default workspace stays visible in all file managers, with clean fallback to app-private `Android/data/` if declined and a direct **`Grant /Documents folder access…`** row in **Settings › Workspace & Storage**.
- **Automatic Non-Destructive Migration:** `WorkspaceStorage.ensureDefaultLayout()` automatically copies existing files from legacy `RemoteFM1/data/felucca_unleashed/*`, `RemoteFM1/data/*`, and app-private `Android/data/` into `data/*` without ever deleting source files.
- **Direct `+ .MID` Import in `DECK › 6 · SEQ › MIDI LIB`:** Adds a multi-file **`+ .MID`** button (`OpenMultipleDocuments`) that copies `.mid`/`.midi` files directly into `data/midi/` and refreshes `MIDI LIB` immediately.
- **SAF Picker & `UserDspSafScanner` Polish:** Pre-points `Choose Folder (SAF)` to `Documents/`, updates onboarding/settings copy, and scans `data/dsp` alongside legacy paths.

## Verification (`5.4.4` / `code = 65`)
- **Android JVM Suite (`.\gradlew.bat testDebugUnitTest --no-daemon`):** **PASS** (incl. new `WorkspaceStorageTest` verifying `data/midi/`, dual legacy migration, and `FileRemoteFolder` `flatDataPrefix` mapping).
- **Signed Release APK (`.\gradlew.bat releaseApk`):** `FrankenLuccaStudio-5.4.4.apk` deployed Release-only to **`OPD2514` (`1b0f0788`)** (`versionCode=65`, `versionName=5.4.4`, `States/` & `RemoteFM1/` preserved).
