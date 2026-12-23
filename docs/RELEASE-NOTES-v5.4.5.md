# FrankenLucca Studio 5.4.5 (Android) — Linear MIDI & MIDI LIB Patch

Patch release (`versionCode = 66`) bundling **FrankenLucca Unleashed `v5.44`** and fixing silent chunk drops during `DECK › LINEAR MIDI` uploads.

## What's Fixed
- **Reliable ACK-Paced Linear MIDI Upload (`PanelFeed.kt`, `DeckMutateSeqMidiTab.kt`):**
  - Exposed `@Volatile lmidUploadAckGen` and `lastLmidUploadAck` on `WorkstationTelemPoller` / `PanelFeed` for `ED_CRV op 92 sub 6` (`LinearMidiUploadAck`) replies.
  - Replaced burst upload with ACK-paced `sendUploadStep()` (up to 4 retries, `250 ms` wait per step, live `LOADING X%` progress, pauses status polling while uploading).
  - Fails cleanly with an error toast instead of marking `loaded = true` if begin/chunk/commit fails.
  - Spaces `lmidGetTrackInfo()` queries (`15 ms`) and triggers an immediate `lmidGetStatus()` refresh `20 ms` after `PLAY`.
- **Bundled Native Core `v5.44`:**
  - Automatic `/data/midi/` scanning, `64`-char `.mid`/`.midi` filename support, extension filtering, basename deduplication, `ul_lmid_host_ensure_bound()` tick binding, and fixed `LOAD & PLAY` auto-start in `SEQ › MIDI LIB`.

## Verification
- `.\gradlew.bat testDebugUnitTest releaseApk --no-daemon`: **510/510 PASS**
- Signed Release APK live-verified on `OPD2514` (`1b0f0788`): `versionName=5.4.5`, `versionCode=66`, zero `DEBUGGABLE` flag, all 10 `.mid` files visible and playing cleanly (`PAUSE`, `SOURCES: 3`, `9/32v`).
