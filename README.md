# Alarm

A native Android alarm app built with Kotlin and Jetpack Compose (Material 3).

## Download

Grab the latest signed APK from the releases page:

**[Releases → alarm-v1.3.apk](https://github.com/moth58317/gooner-alarm/releases/latest)**

Install it on any Android 8.0+ (API 26) device — Android will ask you to allow
installing from unknown sources the first time.

## Features

- **Enable/disable** any alarm from the home list.
- **One-time** and **weekly repeat** alarms (pick any subset of weekdays).
- **Time-window alarms**: choose a start time, end time and ring interval — the alarm
  rings repeatedly inside the window (e.g. 06:00–07:00 every 5 min rings 13 times,
  including 07:00). Overnight windows are supported. Stored as a single alarm row.
- **Custom sound**: pick any audio file from your device; a built-in looping chime is
  the default.
- **Per-alarm volume**: in-app volume slider, independent of the system volume
  (the system volume is never modified).
- **Vibration** toggle per alarm.
- **Snooze**: configurable snooze minutes, reschedules a single re-ring.
- **Full-screen ringing**: the ring screen opens over the lock screen even when the
  phone is asleep (`showWhenLocked` + `turnScreenOn`), plus a heads-up notification
  with Snooze/Dismiss actions.
- **QR dismissal**: each alarm can require a QR scan to stop ringing.
  - **Off** — dismiss by holding the button (anti-accidental).
  - **My code** — the app generates a unique QR code you can export as a PNG and
    print/show on paper or another screen; only that code stops this alarm.
  - **Any QR** — any valid standard QR code stops the ring.
  - Scanning uses the camera (CameraX + ZXing) or a saved image from your gallery.
    Wrong codes are rejected with a banner and the ring continues.
- **Scalable**: tested with 1,000 alarms — only one system alarm is ever registered.
- **Survives reboot**: the next alarm is re-registered on `BOOT_COMPLETED`.
- **Themes (v1.1)**: 8 color palettes, each with matching light + dark variants, plus a
  pure-black dark option for OLED screens. Pick yours in **Settings** (gear icon):
  theme mode System/Light/Dark, a palette gallery with live previews, and rows for
  permissions and About. The ring and QR scanner screens follow the chosen palette.
- **Custom color (v1.2, refined in v1.3)**: pick any hue and saturation with two
  sliders (rainbow track + live swatch preview); the whole theme — light, dark,
  pure-black, gradients, ring and scanner screens — rebuilds from your seed color.
  Secondary tones stay in the same color family as your seed (no more clashing
  rotated hue), and the theme-mode/font selectors are pill chips instead of
  segmented buttons.
- **Font selector (v1.2)**: System, Maple Mono, Serif or Mono, applied app-wide with a
  live sample preview in Settings.

## Tech

- Kotlin, Jetpack Compose / Material 3, single `:app` module, package `com.gooner.alarm`.
- Room database for alarms; pure `java.time` scheduling engine with unit tests.
- `AlarmManager.setAlarmClock()` for the single next ring; a foreground
  `RingService` queues further due rings (window slots, snoozes).
- minSdk 26, compile/target SDK 35. AGP 8.7.3, Kotlin 2.0.21, KSP, Compose BOM 2024.12.01.

## Build

Requires JDK 17 and an Android SDK with platform 35.

```bash
export JAVA_HOME="$HOME/.local/share/alarm-toolchain/jdk-17"
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew :app:testDebugUnitTest   # scheduler unit tests
./gradlew :app:assembleDebug       # APK: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Permissions

- `POST_NOTIFICATIONS` — ringing notification + actions (Android 13+).
- `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` — exact ring timing.
- `USE_FULL_SCREEN_INTENT` — ring screen over the lock screen.
- `CAMERA` — QR scanning only, never in the background.
- `RECEIVE_BOOT_COMPLETED` — reschedule after reboot.
- `VIBRATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`.

The in-app **Setup & permissions** screen guides the user through each one.

## Font license

The bundled **Maple Mono** typeface (Regular/Medium/Bold, TTF AutoHint build) is ©
subframe7536, licensed under the [SIL Open Font License 1.1](https://scripts.sil.org/OFL).
The other selectable fonts are system fonts.

See `PROGRESS.md` for the milestone log and the screenshot index in `screenshots/`.
