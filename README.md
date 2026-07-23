# Semar TV — Android TV (Native)

Fully native Kotlin Android TV app for streaming Rodja TV, Makkah Live, and Madinah Live.

Uses **ExoPlayer** for HLS playback and a native overlay UI — no WebView.

## Prerequisites

- Android Studio or JDK 17+
- Android SDK API 34
- Android TV emulator or physical device

## Build

```bash
cd semartv-android
./gradlew assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Install

```bash
adb connect <TV_IP>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Controls

| Key | Action |
|-----|--------|
| Up / Down | Switch channel |
| Left / Right | Cycle stream source (failover URLs) |
| OK (short) | Retry playback |
| OK (hold ~1.5s) | Toggle debug log |
| Menu / Info / TV | Toggle debug log (if your remote has these) |
| 0 | Toggle debug log (keypad remotes) |
| Back | Exit |

## Architecture

```
MainActivity.kt      — D-pad input, native overlay UI
StreamPlayer.kt      — ExoPlayer HLS playback
ChannelRepository.kt — Gist → assets/channels.json → hardcoded fallback
```

Channel list is fetched from the same gist as the Tizen app (`semartv/`), with `assets/channels.json` as offline fallback.

## Project layout

```
semartv-android/
  app/src/main/
    java/id/knk/semartv/
      MainActivity.kt
      StreamPlayer.kt
      ChannelRepository.kt
      Channel.kt
    assets/channels.json
    res/layout/activity_main.xml
```

The Samsung Tizen web app remains in `../semartv/`. This Android project is independent.
