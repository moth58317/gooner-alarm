# Alarm App — Progress Log

Native Android alarm app (`com.gooner.alarm`), Kotlin + Jetpack Compose (Material 3),
minSdk 26, target/compileSdk 35. Milestones **M0–M11 complete**.
Published: **https://github.com/moth58317/gooner-alarm** (public), releases `v1.0`–`v1.5`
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
| M6 | Reliability: reboot reschedule, permissions screen, large-alarm stress, final APK | ✅ done, verified |
| M7 | Theme system: 8 palettes × light/dark/pure-black, Settings screen (mode + gallery + toggles) | ✅ done, verified (v1.1) |
| M8 | Custom seed color (hue+saturation sliders, derived secondary/tertiary) + app font selector incl. bundled Maple Mono | ✅ done (v1.2) |
| M9 | Custom-color coherence (+120°/+210° rotations kept in-family) + FilterChip selector rows | ✅ done (v1.3) |
| M10 | Wallpaper under all widgets (blur/brightness, ring-screen checkbox) + background overlay effects + About screen + QR download + bottom taskbar + 12h toggle | ✅ done (v1.4) |
| M11 | Alarm audio features: defaults store + "use defaults", gentle volume ramp, spoken time/weather/label reminders, extra-loud burst, Settings sample buttons | ✅ done, verified (v1.5) |
| M12 | Sleep tab: mic-based sleep tracking (foreground service, RMS quietness score, session history) + runtime-generated ambience sounds | ✅ done, verified (v1.5) |
| M13 | Post-v1.5 device-feedback patch: back navigation + taskbar placement, wallpaper blur/crop/pickers/speed, editor samples + direct QR download, ambience realism/volume/silent, sleep calendar + stage breakdown, city-first weather | ✅ done (patch on top of v1.5, not yet released) |

## Key architecture decisions

- **One system alarm at a time.** `AlarmManager.setAlarmClock()` holds exactly one
  `RTC_WAKEUP` for the next due ring. `RingService` queues further due alarms itself
  (window slots, snooze chains) — verified with a large alarm set → 1 registered alarm.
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
- **Alarm defaults (v1.5):** `data/DefaultsStore.kt` follows the `ThemeStore` pattern
  (object + `mutableStateOf` + SharedPreferences) for default volume/vibrate/snooze/
  ramp/TTS flags. Each alarm row carries a `useDefaults` flag; `AlarmRepository.save`
  normalizes through `DefaultsStore.applyTo(alarm)` so the ring path only ever reads row
  fields — no defaults lookup at fire time.
- **Ramp + loud burst (v1.5):** gentle wake-up ramps in 40 steps from 15% to the alarm's
  volume over `gentleRampSeconds`; the loud burst cancels the ramp job and sets 100% at
  30 s after ringing starts, then **stays** at 100% until dismissed. Editor ramp chips are
  presets only (15s/30s/1min/5min); a custom ramp length lives in Settings defaults.
- **Spoken reminders (v1.5):** `speech/SpeechAnnouncer.speakAll(lines)` suspends until the
  TTS batch completes and `startNextFromQueue` speaks time/weather/label before playback;
  failures are logged and the alarm rings anyway. `speech/WeatherService.kt` calls
  Open-Meteo (no API key) with the device location.
- **Sleep tracking (v1.5):** `sleep/SleepService.kt` is a foreground service
  (`foregroundServiceType=microphone`) so the mic survives screen-off, with a wake lock and
  an `AudioRecord` RMS loop (16 kHz, 100 ms frames, threshold 0.06). Quality is a
  noise-based quietness score: more/louder noise events → lower score. Sessions persist in
  Room DB v2 (`SleepSession` + `MIGRATION_1_2`). Quit releases the mic and saves the
  session. `SleepService` builds its `AmbiencePlayer` in `onCreate()` (a field initializer
  NPEs because the service context isn't attached yet).
- **Ambience audio (v1.5):** white/pink/rain/ocean/fan are synthesized at runtime
  (`AmbiencePlayer` noise generators + `AudioTrack`, session-id keyed) — no bundled audio
  assets; the only bundled sound remains `res/raw/default_alarm.ogg`. Imported files
  (wallpaper ≤20 MB, ambience ≤50 MB) are copied into app-private `filesDir` under UUID
  names with the absolute path stored.
- **Permission tiers (v1.5):** `PermissionsScreen` splits critical (notifications, exact
  alarm, full-screen) from optional (microphone, location); optional cards are excluded
  from `PermissionStatus.allOk`. RECORD_AUDIO is requested only when tracking starts.
- **Post-v1.5 patch (M13, unreleased):**
  - Navigation: `BackHandler` in `MainActivity` sends Android back from Sleep/Settings to
    the Alarms tab; `navigationBarsPadding()` keeps the bottom taskbar above the system
    nav buttons; the redundant top-right gear icon was removed from Home.
  - Wallpaper rendering: `WallpaperStore.blur` (0..1) is converted to pixels in
    `BackgroundLayer` (`MAX_BLUR_PX = 48f`) — the old code multiplied dp, which did
    nothing visible. Crop is two prefs (`wallpaper_crop_top`/`wallpaper_crop_bottom`,
    each 0..0.5) applied via `Bitmap.createBitmap` after decode; brightness floor 0.05
    enforced in `load`/`setBrightness`; pure-black shows an error-colored notice when a
    wallpaper exists.
  - Effect speed: pref `background_effect_speed` (0.5..2, default 1) divides
    `LOOP_SECONDS` in `EffectsLayer`; sakura petals and galaxy particles are bigger and
    denser. Slider only shown when an effect is selected.
  - Picker: Settings sheet offers "Browse files" (in-app `FileBrowserScreen`, image-only)
    and "Browse in another app" via `ActivityResultContracts.OpenDocument` with
    `arrayOf("image/*")` (Drive/gallery/etc.). The unused `PickVisualMedia` launcher was
    removed.
  - Editor samples: per-control play/stop for time/weather/label via a single
    `activeSample` state; `SpeechAnnouncer.previewLine` flushes the queue;
    `DisposableEffect` stops speech on dispose. Editor QR row gains a direct
    "Download PNG" button (`QrCodeUtils.generate`/`saveToDownloads`/`fileNameFor`).
  - Ambience: `AmbiencePlayer.play` checks SILENT before any custom-file lookup (truly
    silent); rain = low-passed hiss + incommensurate sin modulators (3.1/5.7 Hz) +
    droplet ticks; ocean = brown noise + asymmetric 8 s swell + high-passed surf hiss on
    wave peaks. `SleepState.ambiencePlayer` (`@JvmField @Volatile`, nullable) is
    published by `SleepService` onCreate/onDestroy so the Sleep slider adjusts the live
    player. `AmbienceRow` is a single-row `LazyRow`.
  - Sleep stages: DB v3 (`MIGRATION_2_3` adds `stages TEXT` to `sleep_sessions`).
    `SleepService` buckets mic RMS into 30-min averages; UI maps quiet `<0.03` → deep,
    `0.03..0.06` → REM, `>0.06` → awake (not clinical). Sleep report is a month calendar
    tinted per night by quality; tapping a day shows an inline stage breakdown. No
    real-time quality during tracking (neutral dial, "scoring your night…").
  - Weather: city-first. New `data/WeatherStore.kt` (prefs `alarm_weather`:
    city_name/city_lat/city_lon, observable states) stores a city geocoded via
    Open-Meteo (`searchCities` + `CityMatch`). `WeatherService.currentWeatherSentence`
    uses city coords when set, else device location (permission optional); 30-min cache
    keyed by rounded lat/lon. Settings gets a "Weather city" row with a search dialog
    and a "Use location" fallback button.

## Verified end-to-end (emulator `alarm_test`, API 35, lock screen enabled)

1. **Fixed alarm rings full-screen over lock screen** with screen off — `05_ring_fixed_off.png`
2. **Snooze** (+1 min reschedule, re-ring) — `06_after_snooze.png`, `07_snooze_rering.png`
3. **Hold-to-dismiss** — `08_after_hold_dismiss.png`
4. **Window alarm**: slots ring at interval, last slot, auto-disable after window — `09`–`11`
5. **QR modes**: generated-QR ring + scanner, wrong code rejected while ringing, QR dismiss → home — `12`–`15b`, `17`; Any-QR ring + dismiss — `18`, `19`; My-code dialog — `20`, `21`
6. **Notification actions** (Snooze 5 min / Dismiss) work from shade — `24`, `25`
7. **Large alarm set**: home renders + search bar; exactly ONE system alarm registered — `22`
8. **Search filter**: query narrows the list and the count updates — `23_search_filtered.png`
9. **Reboot reschedule**: after `adb reboot`, `RescheduleReceiver` re-registers the single `RTC_WAKEUP`; alarm still shows in app — `26_after_reboot.png`
10. **Permissions screen**: missing state with Allow button + all-granted state — `27_permissions_missing.png`, `27_permissions_screen.png`
11. **v1.5 defaults section + samples** (Settings): volume/vibrate/snooze chips, gentle ramp, TTS×3, loud burst, and the Gentle/Loud/Default/Speak sample buttons all run without crashing.
12. **v1.5 editor controls**: "Use alarm defaults", gentle wake-up switch revealing the ramp chips, three spoken rows, loud burst; ramp choice persists across save/reopen.
13. **v1.5 mic permission flow**: RECORD_AUDIO dialog appears only when "Track my sleep" is tapped.
14. **v1.5 sleep session**: tracking runs as a foreground mic service (`isForeground=true`, type microphone), quality dial shows a live score, "Quit tracking" stops the service and releases the mic, and the session appears in the Sleep report with duration/score/noise count.

## Screenshot index (`screenshots/`)

Key UI screens were **re-taken in the dark violet theme** (marked ◆):

- ◆ `01_home_seeded.png` — home with seeded alarm
- ◆ `02_editor_window_top.png`, ◆ `03_editor_window_bottom.png` — window editor
- ◆ `04_home_single_test_alarm.png` — home, single alarm
- ◆ `05_ring_fixed_off.png` — full-screen ring over lock screen (screen was off)
- ◆ `12_ring_qr_generated.png` — ring screen in My-code QR mode
- ◆ `13b_scanner_camera_ready.png` — QR scanner camera UI
- ◆ `20_editor_generated_qr_top.png`, ◆ `21_my_code_dialog.png` — editor + generated QR dialog
- ◆ `22_home_many_alarms.png` — stress-test home with a large alarm set
- ◆ `23_search_filtered.png` — search filter screenshot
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
- Sleep quality is a **noise-based quietness score** (mic RMS events per night), not a
  clinical sleep measurement; the emulator mic is silent, so scores there read 100.
- Debug seeding extras exist only in debug builds.
