# ProVideo Development Status

Last updated: 2027-01-01
Environment: Linux x86_64 headless container (OpenJDK 21, Gradle 8.13, AGP 8.13.2, Kotlin 2.2.21, Android SDK platforms 34/35/36, build-tools 35.0.0). No `/dev/kvm` and no physical Android device attached.

## Milestone Tracker

- [x] **Milestone 1: Project Foundation & Media3 Playback**
  - Multi-module Gradle Kotlin DSL project (`:app`, `:domain`, `:core:common`, `:core:design`, `:core:database`, `:core:network`, `:data`, `:playback`) with centralized `gradle/libs.versions.toml`
  - True black (`#000000`) AMOLED Material 3 theme and typography
  - Hilt DI, Room v1 database (exported schema), DataStore preferences, Coil `VideoFrameDecoder` with 128 MB disk cache
  - Primary navigation (`Home`, `Videos`, `Folders`, `History`, `Settings`) + `Favorites` and `FolderDetail`
  - MediaStore discovery across Android 8–16 (incl. Android 14+ partial access) + SAF manual folder scanning
  - `Media3PlaybackEngine` full-screen playback verified via compilation and APK packaging
- [x] **Milestone 2: Professional Playback, Gestures & History**
  - Conflict-free axis-locked `PlayerGestureLayer` (single tap, double tap left/center/right, vertical left brightness, vertical right volume, horizontal swipe seek, long-press speed boost, pinch zoom, optional two-finger zoom reset, haptics, live HUD pills)
  - 0.25x–4x speed control, track selection sheets, aspect ratios, rotation, screen lock, manual Intro/Outro skip points
  - Periodic & lifecycle playback progress saving and resume/start-over/clear history via Room
- [x] **Milestone 3: Dual Playback Engines (LibVLC)**
  - Integrated `org.videolan.android:libvlc-all:3.7.8` with native `.so` libraries packaged for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`
  - Unified `VideoPlaybackEngine` interface implemented by both `Media3PlaybackEngine` and `LibVLCPlaybackEngine`
  - `PlaybackEngineManager`, `PlaybackCapabilityManager`, and `PlaybackStateManager` with honest capability detection, position/speed/language preservation across engine switches, and single-attempt automatic fallback on error
- [x] **Milestone 4: Subtitle System & OpenSubtitles API**
  - Embedded track selection, local SAF external subtitle loading (`.srt`, `.ass`, `.ssa`, `.vtt`), live style preview (`SubtitleSettingsScreen`)
  - OpenSubtitles REST API v1 Retrofit client (`OpenSubtitlesApi`, `OpenSubtitlesDataSource`) with title/filename/IMDb ID/64-bit file hash search (`OpenSubtitlesHashCalculator`)
  - Secure architecture: backend proxy URL support + optional personal API key stored in Android Keystore (`SecureSecretStore`); no private keys bundled in the APK
  - `SubtitleDownloadValidator` enforcing bounded downloads, text verification, path-traversal/zip-slip protection, and safe archive extraction
- [x] **Milestone 5: Cinema Experience Mode**
  - Dedicated `CinemaController` supporting `Cinema Dark`, `Home Theatre`, and `Pure Immersion` presets across both engines
  - Aspect ratios (`Original`, `Fit`, `Fill`, `Zoom`, `16:9`, `21:9`, `2.35:1`, `Custom`), cinematic white/yellow subtitle styles, brightness control, auto-landscape, theatre lock, manual skip points, and resume previous cinema session
- [x] **Milestone 6: Audio Equalizer, Boost & Night Mode**
  - `AudioEffectAdapter` (Android `Equalizer`, `BassBoost`, `Virtualizer`, `LoudnessEnhancer`) for Media3 + `LibVLCEqualizerAdapter` (10-band native EQ + preamp) for LibVLC, coordinated by `AudioEngineCoordinator`
  - Presets (`Normal`, `Cinema`, `Bass`, `Treble`, `Vocal`, `Night`, `Headphone`, custom Room presets), safe loudness boost capped at +15 dB with hearing safety warning above +6 dB, clipping protection, night mode, and reset
- [x] **Milestone 7: Background Playback, MediaSession & PiP**
  - `ProVideoMediaSessionService` (`MediaSessionService`) declared with `foregroundServiceType="mediaPlayback"` for Media3 background playback and media controls
  - `LibVLCBackgroundService` foreground service with audio focus handling and Play/Pause/Rewind/Forward/Stop notification actions
  - Picture-in-Picture in `MainActivity` with dynamic video aspect `Rational`, `RemoteAction` controls, `setAutoEnterEnabled` (API 31+), and `onUserLeaveHint` fallback (API 26–30)
- [x] **Milestone 8: Network Streaming & Full Settings**
  - `NetworkStreamingScreen` supporting HTTP, HTTPS, HLS, MPEG-DASH, RTSP, SMB, FTP, and SFTP URL validation, Keystore-encrypted passwords, favorite/recent streams, and engine recommendation
  - Dedicated `PlaybackEngineSettingsScreen`, `GestureSettingsScreen`, `VideoInfoScreen`, and `AboutScreen` (with thumbnail cache size, Clear Cache, Prune Missing, and open-source notices)
- [~] **Milestone 9: Testing, Optimization, Security Review, APK & Docs**
  - **Completed**: JVM unit and integration tests passing across `:domain`, `:core:common`, `:core:network` (`MockWebServer` + zip-slip/binary validation), `:core:database` (Room schema v1 verification), and `:playback` (`CinemaController` + capability differentiation); universal debug APK built (`app/build/outputs/apk/debug/app-debug.apk`); `README.md` with build and release signing instructions completed; no hardcoded secrets or TODO stubs.
  - **Pending real-device execution (environment blocked)**: Physical Android device / emulator runtime playback tests (MP4/MKV/HEVC/4K, live LibVLC rendering, Bluetooth media keys, real PiP transitions, AudioEffect hardware behavior, long-duration playback) and live OpenSubtitles API tests require an Android device/emulator and user-supplied API key/proxy.

## Licensing & Limitations

- **LibVLC (`org.videolan.android:libvlc-all:3.7.8`)**: GNU LGPL v2.1. Universal debug APK is 229 MB due to bundling all 4 ABI native libs; configure ABI splits for release distribution and comply with LGPL v2.1 relinking/notice obligations.
- **Media3 live A/V delay & ASS styling**: Stock Media3 ExoPlayer does not expose live subtitle/audio offset delay or full ASS/SSA styling; capability flags report these honestly and direct users to LibVLC.
- **Audio processing**: Uses standard Android `AudioEffect` APIs (`Virtualizer` is device-dependent and explicitly NOT advertised as Dolby Atmos or DTS).
- **OpenSubtitles**: No private API keys are bundled in the APK. Configure a backend proxy URL (recommended) or personal API key in Settings > Subtitles.
- **Gradle unit test note**: Maven Central returned HTTP 429 (24h IP rate limit) for Robolectric's `nativeruntime-dist-compat` jar; therefore live SQLite DAO tests should be run as Android instrumentation tests on a device/emulator while schema integrity and validator/MockWebServer tests run on JVM.
