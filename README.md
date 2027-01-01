# ProVideo — Professional Android Video Player

**ProVideo** is a native Kotlin + Jetpack Compose AMOLED video player built with Clean Architecture, MVVM, Hilt, Room, DataStore, Retrofit/OkHttp, Coil, AndroidX Media3 ExoPlayer, and LibVLC.

## Architecture

Modular Gradle Kotlin DSL project with centralized dependency management in `gradle/libs.versions.toml`:

- `:domain` — Pure Kotlin JVM models, repository interfaces, and use cases (`FilterAndSortVideosUseCase`, `ResolveStreamProtocolUseCase`, `EqPresetCurves`).
- `:core:common` — Formatting utilities, coroutine dispatcher bindings, version-aware `PermissionHelper`, Android Keystore AES-256-GCM `SecureSecretStore`, `UriHelpers`, and 64-bit `OpenSubtitlesHashCalculator`.
- `:core:design` — True black (`#000000`) AMOLED Material 3 theme, typography, and reusable Compose components with Coil `VideoFrameDecoder` thumbnail caching.
- `:core:database` — Room database (`videos`, `playback_history`, `subtitles`, `folder_meta`, `skip_points`, `network_streams`, `custom_eq_presets`) with schema export.
- `:core:network` — OpenSubtitles REST API v1 Retrofit client, backend proxy URL support, error mapping, and `SubtitleDownloadValidator` (safe bounded downloads, text verification, zip-slip protection).
- `:data` — `MediaStoreScanner`, Storage Access Framework tree scanning, DataStore `SettingsRepositoryImpl`, and Room repository implementations.
- `:playback` — Unified `VideoPlaybackEngine` interface implemented by both `Media3PlaybackEngine` and `LibVLCPlaybackEngine`, coordinated by `PlaybackEngineManager`, `PlaybackCapabilityManager`, `PlaybackStateManager`, `CinemaController`, `AudioEngineCoordinator` (`AudioEffectAdapter` + `LibVLCEqualizerAdapter`), `ProVideoMediaSessionService`, and `LibVLCBackgroundService`.
- `:app` — Jetpack Compose navigation shell and feature screens (`Home`, `Videos`, `Folders`, `History`, `Favorites`, `Player`, `OnlineSubtitles`, `SubtitleSettings`, `CinemaSettings`, `Equalizer`, `NetworkStreaming`, `PlaybackEngineSettings`, `GestureSettings`, `VideoInfo`, `About`).

## Key Features

- **Dual Playback Engines**: Default AndroidX Media3 ExoPlayer (HLS, DASH, RTSP, MediaSession, hardware/software decoding fallback) plus LibVLC (broad container/codec compatibility, full ASS/SSA rendering, live A/V delay sync, 10-band EQ, SMB/FTP/SFTP support). Position, speed, and language preferences carry over across switches, with optional automatic fallback on error.
- **AMOLED Library & Scoped Storage**: MediaStore automatic scanning (Android 8–16, including Android 14+ partial media access), manual SAF folder selection, hidden folders, search, sorting, resolution/favorite/unwatched filters, and Coil thumbnail caching (128 MB disk cache).
- **Professional Player & Gestures**: Full-screen landscape playback, 0.25x–4x speed, axis-locked gestures (single tap, double tap left/center/right, left vertical brightness, right vertical volume, horizontal seek, long-press speed boost, pinch zoom, optional two-finger zoom reset), haptics, HUD indicators, theatre screen lock, and manual Intro/Outro skip points.
- **Cinema Experience Mode**: Three presets (`Cinema Dark`, `Home Theatre`, `Pure Immersion`) via `CinemaController` with aspect ratios (`Original`, `Fit`, `Fill`, `Zoom`, `16:9`, `21:9`, `2.35:1`, `Custom`), letterbox framing, cinematic white/yellow subtitle styling, brightness control, theatre lock, and resume last cinema session.
- **Subtitles & OpenSubtitles**: Embedded tracks, SAF external files (`.srt`, `.ass`, `.ssa`, `.vtt`), live preview styling, OpenSubtitles search by title/filename/IMDb ID/64-bit file hash, and safe archive extraction. **No private API keys are bundled** — configure a backend proxy URL (recommended) or personal API key (stored encrypted in Android Keystore) in **Settings > Subtitles**.
- **Audio Equalizer & Boost**: Engine-aware 5-band (Android `AudioEffect`) / 10-band (LibVLC) EQ, presets, bass/vocal/treble shaping, Android Virtualizer (honestly labeled — not Dolby Atmos or DTS), safe loudness boost capped at +15 dB with hearing safety warning above +6 dB, clipping protection, night mode, and custom presets.
- **Background Playback & PiP**: `ProVideoMediaSessionService` for Media3, `LibVLCBackgroundService` foreground service with audio focus and notification actions for LibVLC, and Picture-in-Picture (`RemoteAction` play/pause/seek, dynamic aspect ratio, auto-enter on API 31+).
- **Network Streaming**: HTTP, HTTPS, HLS, MPEG-DASH, RTSP, SMB, FTP, and SFTP URL validation, Keystore-encrypted passwords (never logged), favorite/recent streams, and protocol-aware engine recommendation.

## Build Instructions

### Prerequisites
- JDK 17 or 21
- Android SDK with platform `android-36` and `build-tools 35.0.0`
- Set `sdk.dir` in `local.properties` (never commit `local.properties`)

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Run Unit & Integration Tests
```bash
./gradlew testDebugUnitTest :domain:test
```

### Build Signed Release APK
1. Generate a release keystore (keep outside the repository and out of git):
   ```bash
   keytool -genkey -v -keystore provideo-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias provideo
   ```
2. Configure signing credentials in a local `keystore.properties` file or CI environment variables, and add a `signingConfigs.release` block in `app/build.gradle.kts`.
3. Optionally enable ABI splits (`arm64-v8a`, `armeabi-v7a`) in `app/build.gradle.kts` to reduce APK size from bundled LibVLC native libraries.
4. Build the release bundle/APK:
   ```bash
   ./gradlew :app:assembleRelease
   ```

## Licensing Notes

- **AndroidX / Compose / Media3 / Room / Hilt / Retrofit / OkHttp / Coil**: Apache License 2.0.
- **LibVLC (`org.videolan.android:libvlc-all:3.7.8`)**: GNU LGPL v2.1. When distributing release binaries, preserve dynamic linking/relinking compliance and include the LGPL v2.1 notice and source offer.
- **OpenSubtitles REST API**: Subject to OpenSubtitles API terms and rate limits.
- **Audio Effects**: Simulated stereo width uses standard Android `Virtualizer`; no Dolby Atmos or DTS licensing is claimed.
