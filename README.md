# CleanTube

A minimalist, ad-free & Shorts-free Android YouTube client built with Jetpack Compose, Media3 (ExoPlayer), and [MediaServiceCore](https://github.com/yuliskov/MediaServiceCore).

## Features
- **No ads & no Shorts** — just videos, subscriptions, search, and watch history.
- **3 themes**:
  - **Cream** (default warm paper palette)
  - **Light** (YouTube Light style)
  - **Dark** (YouTube Dark style)
- **TV-code OAuth sign-in** (`youtube.com/activate`) — no MicroG or third-party account services required.
- **Background playback** and **Picture-in-Picture (PiP)** (Android 10+).
- **SponsorBlock** — automatic sponsor segment skipping (toggleable in Settings).
- **Player controls**: quality selector (up to 4K/1080p/720p/Audio-Only), playback speed, sleep timer, swipe-down to mini-player, double-tap ±10s seek.

## Installation
1. Download `app-release.apk` from the **Releases** page.
2. Install the APK on your Android device (Android 8.0+ / API 26+).

## Building from Source
Requirements: **JDK 17**, **Android SDK (API 35)**.

```bash
git clone --recursive https://github.com/robocatjj/CleanTube.git
cd CleanTube
```

Build debug APK:
```bash
./gradlew :app:assembleDebug
```

Build signed release APK:
1. Copy `keystore.properties.example` to `keystore.properties` and fill in your `.jks` keystore path and passwords (or set `CLEANTUBE_STORE_FILE`, `CLEANTUBE_STORE_PASSWORD`, `CLEANTUBE_KEY_ALIAS`, `CLEANTUBE_KEY_PASSWORD` environment variables).
2. Run:
```bash
./gradlew :app:assembleRelease
```

## Credits & License
- Powered by [yuliskov/MediaServiceCore](https://github.com/yuliskov/MediaServiceCore) and [yuliskov/SharedModules](https://github.com/yuliskov/SharedModules) (GPL-3.0).
