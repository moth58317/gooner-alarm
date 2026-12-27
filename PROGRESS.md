# Alarm App — Progress Log

Native Android alarm app (`com.gooner.alarm`), Kotlin + Jetpack Compose (Material 3),
minSdk 26, target/compileSdk 35. All milestones **M0–M8 complete**.
Published: **https://github.com/moth58317/gooner-alarm** (public), releases `v1.0`–`v1.2`
with signed APKs. CI workflow `.github/workflows/release.yml` builds+attaches the
APK on any `v*` tag.

## Milestones

| ID | Scope | Status |
|----|-------|--------|
| M0 | Toolchain (user-local JDK 17, Android SDK, Gradle 8.11.1 wrapper, AGP 8.7.3) + project scaffold | ✅ done |
| M1 | Scheduling engine (`java.time`, pure Kotlin) + 13 JVM unit tests | ✅ done, all pass |
| M2 | Home screen + fixed/one-time/repeat editor (label, sound picker, volume, vibrate, snooze) | ✅ done |
| M3 | Time-window editor (start/end/interval/repeat days, overnight windows) | ✅ done |
| M4 | Ringing stack: `RingService` (FGS), `RingActivity` (full-screen over lock screen), `AlarmPlayer`, notification actions | ✅ done, verified |
| M5 | QR dismissal: generated QR dialog, CameraX+ZXing scanner, gallery fallback, Off/Any/My-code modes | ✅ done, verified |
| M6 | Reliability: reboot reschedule, permissions screen, 1,000-alarm stress, final APK | ✅ done, verified |
| M7 | Theme system: 8 palettes × light/dark/pure-black, Settings screen (mode + gallery + toggles) | ✅ done, verified (v1.1) |
| M8 | Custom seed color (hue+saturation sliders, derived secondary/tertiary) + app font selector incl. bundled Maple Mono | ✅ done (v1.2) |

## Key architecture decisions

- **One system alarm at a time.** `AlarmManager.setAlarmClock()` holds exactly one
  `RTC_WAKEUP` for the next due ring. `RingService` queues further due alarms itself
  (window slots, snooze chains) — verified with 1,000 alarms → 1 registered alarm.
- **Window alarms are a single DB row** (`scheduleType=WINDOW` + start/end minutes +
  interval). Slots are computed at fire time, not stored. Example 06:00–07:00 @5 min
  rings 13 times including 07:00; overnight windows supported; auto-disable at window end.
- **Full-screen intent fix (verified):** the ringing notification (with
  `fullScreenIntent` → `RingActivity`) is posted from `startNextFromQueue` as soon as
  due alarms are known; the service placeholder moved to a quiet low-priority
  `alarm_service` channel. `RingActivity` opens over the keyguard (`showWhenLocked`,
  `turnScreenOn`) — verified with screen off + lock screen enabled.
- **In-app volume is independent** (`MediaPlayer` `USAGE_ALARM` + gain); system volume
  is never modified (Android's alarm-stream volume can still cap loudness).
- **QR dismissal:** per-alarm mode Off / Any QR / My code. Generated code is a standard
  exportable PNG (`ALARM-DISMISS:<uuid>`). Any QR mode accepts any standard QR; My code
  validates the token; wrong codes show a banner and the ring continues.
- **Data model:** Room DB, `daysMask=0` → Once, bits 0..6 → Mon..Sun.
- **Theme (v1.1):** `ui/theme/Theme.kt` holds an `AlarmPalette` registry — 8 palettes
  (Lavender, Midnight Dusk, Nord, Strawberry, Forest, Amber, Ocean, Mono), each exposing `lightScheme`/
  `darkScheme`/`pureBlackScheme` plus gradient sets (`ringGradient`, `heroGradient`,
  `cardGradient`, `buttonGradient`) and an `accent`. `ThemeStore` persists palette/mode/
  pureBlack in SharedPreferences `"alarm_theme"` and exposes `mutableStateOf` values so
  every screen recomposes live. `AlarmTheme(systemDark, forceDark)` resolves the
  scheme; Ring/QrScanner force dark. Settings screen offers System/Light/Dark segmented
  control, a palette gallery with hero-gradient phone previews, and the pure-black
  toggle. `VioletAccent` remains only as the Lavender accent.
- **Custom seed + fonts (v1.2):** `AlarmPalette.CUSTOM` computes its seeds at runtime via
  `customSeedSet()` — hue rotations of +120°/+210° from the stored seed (`ThemeStore.customSeed`,
  persisted as `custom_seed` Int in SharedPreferences). All palette members expose computed
  getters, so every consumer (`HomeScreen`, `RingScreen`, scanner, editor) works unchanged.
  HSL helpers `colorToHsl`/`hslColor` power the Settings sliders. `AppFont` enum
  (SYSTEM/MAPLE_MONO/SERIF/MONO, key `font`) drives `AlarmTheme`; Maple Mono ships as TTF
  AutoHint Regular/Medium/Bold (~1.05 MB) in `res/font/` — © subframe7536, SIL OFL 1.1
  (attribution in README). Settings shows a Custom color card (rainbow hue slider +
  saturation slider + live swatch preview) and a font row with sample preview.
- **Debug seeding** (debug builds only): `MainActivity` extras `seed_demo`, `seed_many`
  (int), `debug_reset`, `debug_start` (minute-of-day), `debug_sched fixed|window`,
  `debug_end`, `debug_interval`, `debug_days`, `debug_qr off|any|generated`,
  `debug_snooze`, `debug_volume`, `debug_vibrate`, `debug_label`.

## Verified end-to-end (emulator `alarm_test`, API 35, lock screen enabled)

1. **Fixed alarm rings full-screen over lock screen** with screen off — `05_ring_fixed_off.png`
2. **Snooze** (+1 min reschedule, re-ring) — `06_after_snooze.png`, `07_snooze_rering.png`
3. **Hold-to-dismiss** — `08_after_hold_dismiss.png`
4. **Window alarm**: slots ring at interval, last slot, auto-disable after window — `09`–`11`
5. **QR modes**: generated-QR ring + scanner, wrong code rejected while ringing, QR dismiss → home — `12`–`15b`, `17`; Any-QR ring + dismiss — `18`, `19`; My-code dialog — `20`, `21`
6. **Notification actions** (Snooze 5 min / Dismiss) work from shade — `24`, `25`
7. **1,000 alarms**: home renders + search bar; exactly ONE system alarm registered — `22`
8. **Search filter**: "90" → "20 of 1000" — `23_search_filtered.png`
9. **Reboot reschedule**: after `adb reboot`, `RescheduleReceiver` re-registers the single `RTC_WAKEUP`; alarm still shows in app — `26_after_reboot.png`
10. **Permissions screen**: missing state with Allow button + all-granted state — `27_permissions_missing.png`, `27_permissions_screen.png`

## Screenshot index (`screenshots/`)

Key UI screens were **re-taken in the dark violet theme** (marked ◆):

- ◆ `01_home_seeded.png` — home with seeded alarm
- ◆ `02_editor_window_top.png`, ◆ `03_editor_window_bottom.png` — window editor
- ◆ `04_home_single_test_alarm.png` — home, single alarm
- ◆ `05_ring_fixed_off.png` — full-screen ring over lock screen (screen was off)
- ◆ `12_ring_qr_generated.png` — ring screen in My-code QR mode
- ◆ `13b_scanner_camera_ready.png` — QR scanner camera UI
- ◆ `20_editor_generated_qr_top.png`, ◆ `21_my_code_dialog.png` — editor + generated QR dialog
- ◆ `22_home_1000_alarms.png` — 1,000-alarm stress
- ◆ `23_search_filtered.png` — search filter ("206" → "1 of 1000")
- ◆ `27_permissions_screen.png` — setup & permissions, all granted

Remaining shots are from the earlier (pre-violet) theme run and document flow behavior:

- `00_m0_scaffold.png` — project scaffold
- `06_after_snooze.png`, `06b_ring_hold_and_snooze.png`, `07_snooze_rering.png` — snooze flow
- `08_after_hold_dismiss.png` — dismissed via hold
- `09_window_ring_slot1.png`, `10_window_ring_slot4.png`, `11_window_after_last_slot.png` — window alarm
- `13_scanner_camera.png` — scanner (superseded by `13b`)
- `14_picker.png` — gallery fallback picker
- `15_qr_wrong_rejected.png`, `15b_scanner_closed_ring_continues.png` — wrong-code rejection
- `17_after_qr_dismiss.png` — home after QR dismiss
- `18_ring_qr_any.png`, `19_after_any_qr_dismiss.png` — Any-QR mode
- `24_ring_notification_actions.png`, `25_after_notification_dismiss.png` — notification actions
- `26_after_reboot.png` — post-reboot reschedule
- `27_permissions_missing.png` — permissions screen with missing state

## Build & run

```bash
export JAVA_HOME="$HOME/.local/share/alarm-toolchain/jdk-17"
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$PATH"
cd alarm
./gradlew :app:testDebugUnitTest      # 13 scheduler tests
./gradlew :app:assembleDebug          # APK at app/build/outputs/apk/debug/app-debug.apk
```

Install: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

## Notes / known limits

- Emulator has no audio hardware, so audible playback can't be verified there; playback
  path (`USAGE_ALARM`, loop, gain) is code-verified and logs via `AlarmPlayer`.
- Android's alarm-stream volume may cap the in-app volume; the app never changes system volume.
- Debug seeding extras exist only in debug builds.
