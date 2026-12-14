# FrankenLucca Studio `5.1.1` (`versionCode = 40`) Release Notes

**Release date:** 2026-12-14  
**Embedded Core:** **FrankenLucca Unleashed `v5.10`** (`NATIVE MC` `float32`, `800×600` HD UI, `32v / 8p` disableable per track w/ `T5..T8` tap auto-enable, `69` curated engines across `8` families, `2,460` calibrated presets w/ `32`-char names)  
**Companion Repo:** [cibernakaq/FrankenLucca (`v5.10`)](https://github.com/cibernakaq/FrankenLucca)

---

## Highlights in `5.1.1` — Always-Visible `DRAWERS ↗` Modal, WS-Synced Hardware Silkscreen Themes & In-App Update Notifier

### 1. Always-Visible `DRAWERS ↗` Floating Modal Launcher & Clean Studio Deck Bottom Bay
- **Permanent `DRAWERS ↗` Button Across All `6` Deck Tabs:** Placed directly beside the `LCD` badge inside the external **Studio Deck** utility strip (`1·OSC`, `2·FLT`, `3·ENV`, `4·MOD`, `5·FX`, `6·SEQ`) — plus in compact/embedded layouts — so every deep studio panel is one tap away regardless of which tab you are tweaking.
- **Unified `12`-Panel Floating Switcher Bar (`90% × 86%`):** Opens `VOX PRO`, `HYPER8`, `SEEDS`, `VITALIS`, `SURGE XT`, `VA / JN-80`, `PARAM 8`, `LINEAR MIDI`, `SCENES`, `DSP / AI`, `AUDIO→MIDI`, and `AI SEQ` inside one full-height floating overlay with both **`✕ HARDWARE`** and **`✕ CLOSE`** controls.
- **Clean Bottom Bays on `1·OSC` & `6·SEQ`:** Removes redundant flattened pill strips from the bottom of `1·OSC` and `6·SEQ`, dedicating the lower bay cleanly to the real-time oscilloscope, `SMART MUTATE`, and `ARP -> STEP ×1..×8 / FILL`.

### 2. Dynamic WS Theme Sync Across Studio Deck (Hardware Silkscreen Contrast)
- **`LocalDeckTheme` (`DeckThemePalette.fromTheme`):** **`DECK`** now dynamically follows all `14` active **`WS`** hardware themes (`Stellar Freak`, `Leviathan Teal`, `Titanium MK2`, `Mint`, `Cream`, `Studio Gray`, `Tangerine`, `Midnight`, `High Contrast Light`, etc.) plus custom user themes.
- **Hardware Silkscreen Readability (`Opción A` + WCAG `>= 5.5:1` Guard):** On light and mid-tone metallic chassis (`Titanium MK2`, `Mint`, `Cream`, `Studio Gray`, `Tangerine`, `Lilac`, `High Contrast Light`), module titles and labels render in crisp theme silkscreen ink (`theme.label`) while section colors highlight the LED dot, hairline bar, encoder LED rings, and dark OLED scopes/readouts (`DeckThemePaletteTest` verified across all `14` themes).

### 3. Automatic In-App GitHub Update Notifier & Clickable WS Top-Bar Badge
- **Dual-Source Version Check (`UpdateNotice.kt`):** Automatically checks both GitHub Releases (`/repos/cibernakaq/FrankenLucca-Studio/releases/latest`) and `release/android.json` on startup, comparing both numeric `versionCode` and semantic version (`v<major>.<minor>.<patch>`).
- **Immediate Alert + Persistent Top-Bar Badge (`⬆ v<ver>`):** Announces available updates with a bilingual dialog (**`Update Now`** / **`Later`**); if deferred for later, a compact amber **`⬆ v<ver>`** pill stays clickable beside the `CPU/RAM` meter in the **`WS`** top status bar so users can jump straight to the new release anytime.

---

## Verification (`5.1.1` / `versionCode = 40`)
- `:app:verifyVersions`: Synchronized (`versionName = 5.1.1`, `versionCode = 40`, paired core `v5.10`).
- **JVM Unit Tests (`:app:testDebugUnitTest`):** 100% passing including **`DeckThemePaletteTest`** (`14/14` themes WCAG verified), **`UpdateNoticeTest`** (`GitHub release` + semver checks), and **`WorkstationSysExTest`** (`5.1.1` / `40`).
- **Android Instrumentation Suite on Physical `OPD2514` (`18/18` Passing, `0` Failures, `0` Skipped):**
  - `UiControlsExhaustiveTest` (**`4/4`**), `UiControlsSettingsExhaustiveTest` (**`1/1`**), `PresetBrowserUiTest` (**`2/2`**), and `WorkstationFaceplateUiTest` (**`11/11`**).
- **Signed Release APK (`FrankenLuccaStudio-5.1.1.apk`):** Installed Release-only on `OPD2514` (`versionCode=40`, `versionName=5.1.1`, no `DEBUGGABLE`, `.test` absent, Data Packs intact) with live **Titanium MK2**, **Mint**, and **Stellar Freak** captures visually verified.
