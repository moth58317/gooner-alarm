# Alarm

A native Android alarm app built with Kotlin and Jetpack Compose (Material 3).

## Download

Grab the latest signed APK from the releases page:

**[Releases → alarm-v1.6.apk](https://github.com/moth58317/gooner-alarm/releases/latest)**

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
- **Scalable**: only one system alarm is ever registered, however many alarms you add.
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
- **Wallpaper (v1.4, refined in the post-v1.5 patch)**: any image becomes the background
  under every screen; blur and brightness sliders (brightness never drops below 5%),
  slightly dimmed in dark mode, fully inactive in pure-black mode — Settings says so
  explicitly. Crop sliders trim the top and bottom of the picture to focus the part you
  care about. The picker offers "Browse files" (in-app browser, images only) and
  "Browse in another app" (Google Drive, your gallery, anything that shares images).
  A checkbox decides whether the ring screen also shows it.
- **Background effects (v1.4, refined)**: animated overlays — snow, particles, rain,
  sakura, star field, galaxy, fireworks — drawn on a canvas under all widgets, off by
  default, one at a time. A speed slider (shown only when an effect is active) slows or
  speeds the animation; sakura petals and the galaxy are bigger and denser now.
- **Bottom taskbar (v1.4, refined)**: Alarms / Sleep / Settings tabs sit above the
  Android navigation buttons and are always tappable; the redundant top-right gear icon
  is gone. Android back from Sleep or Settings returns to the Alarms tab.
- **QR download (v1.4, refined)**: the editor's QR row has a direct "Download PNG"
  button that saves the QR image to Downloads without opening the dialog; the dialog
  keeps Save-to-Downloads and Share.
- **About screen (v1.4)**: version at the top, GitHub repo link, and a "Check for
  updates" button that queries GitHub's releases API.
- **12-hour format toggle (v1.4)**: force 12-hour clock display regardless of the
  system setting; off by default.
- **Alarm defaults (v1.5)**: a Defaults section in Settings sets the default volume,
  vibrate, snooze length, gentle ramp length and the three spoken reminders. Each alarm
  has a **"Use alarm defaults"** checkbox in the editor — tick it and the alarm takes the
  saved defaults instead of its own values (unticked alarms keep whatever you set).
- **Gentle wake-up (v1.5)**: instead of jumping straight to full volume, the alarm ramps
  up in 40 steps from 15% to your alarm volume. Pick a ramp length of 15s / 30s / 1 min /
  5 min (or set the default length in Settings), and press **Sample** in Settings to hear
  the ramp before you commit to it.
- **Spoken reminders (v1.5, refined)**: the alarm can speak out loud before it starts
  ringing — the current time, today's weather, and the alarm's label. Three independent
  switches per alarm ("Speak the time", "Weather", "Label"), each with a sample button
  (in Settings and beside each control in the editor — pressing again stops it). Weather
  comes from Open-Meteo for **the city you choose in Settings**; the location permission
  stays optional and is only used when no city is set. If TTS or weather is unavailable
  the app logs it and rings normally anyway.
- **Extra-loud effect (v1.5)**: the alarm starts at your chosen volume and jumps to 100%
  30 seconds after ringing begins, then **stays** loud until dismissed — so a gentle
  ramp alarm still wakes you if you sleep through the ramp. Press **Sample** in Settings
  to preview it.
- **Sleep tracking (v1.5, refined)**: the Sleep tab measures how quiet your night was
  with the microphone. **"Track my sleep"** starts a foreground service (tracking
  survives the screen turning off), asks for the microphone only at that moment, and
  shows a thin, mic-reactive wave. Quality is scored when the night ends — no live score
  is shown while tracking. **Quit tracking** releases the microphone and saves the
  session. The **Sleep report** is a month calendar: every tracked night is tinted by
  its quality, and tapping a day shows that night's duration, noise count and an
  estimated stage breakdown (deep / REM / awake from the mic quietness buckets) inline
  on the Sleep tab. Nights tracked before this update have no stage data. A first-run
  dialog reminds you to plug your phone in before starting.
- **Sleep ambience (v1.5, refined)**: play a sound while your phone listens — Silent
  (truly silent, wins over any custom file), White, Pink, Rain or Ocean (reworked
  generators — layered hiss, swell and droplet detail, much more realistic) or Fan, or
  **Pick audio file** for your own track. The ambience chips fit on one row and the
  volume slider adjusts the running player live.
- **Sleep tab (v1.4)**: was a placeholder; the tracker above replaced it in v1.5.

## Tech

- Kotlin, Jetpack Compose / Material 3, single `:app` module, package `com.gooner.alarm`.
- Room database for alarms and sleep sessions (DB v3: `MIGRATION_1_2`, `MIGRATION_2_3`
  adding the sleep-stage column); pure `java.time` scheduling engine with unit tests.
- `AlarmManager.setAlarmClock()` for the single next ring; a foreground
  `RingService` queues further due rings (window slots, snoozes) and drives the
  gentle ramp / loud burst / spoken reminders.
- A second foreground `SleepService` (`foregroundServiceType=microphone`) runs an
  `AudioRecord` RMS loop (16 kHz, 100 ms frames, threshold 0.06) with a wake lock.
- Android `TextToSpeech` for spoken reminders; Open-Meteo (no API key) for weather.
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
- `VIBRATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`.
- `RECORD_AUDIO` — sleep tracking only, requested the moment you tap "Track my sleep"
  and released when you tap "Quit tracking".
- `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION` — optional. Only used to fetch
  weather for the spoken reminder when no city was chosen; pick a city in Settings to
  skip the permission entirely.
- `INTERNET` — the "Check for updates" button (GitHub releases API) and Open-Meteo weather.

The in-app **Setup & permissions** screen guides the user through each one. Notifications,
exact alarms and full-screen intent are the required cards; microphone and location are
listed as optional cards and are not needed for alarms to work.

## Font license

The bundled **Maple Mono** typeface (Regular/Medium/Bold, TTF AutoHint build) is ©
subframe7536, licensed under the [SIL Open Font License 1.1](https://scripts.sil.org/OFL).
The other selectable fonts are system fonts.

See `PROGRESS.md` for the milestone log and the screenshot index in `screenshots/`.
