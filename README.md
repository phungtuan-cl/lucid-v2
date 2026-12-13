# Lucid Player

[English](README.md) | [Tiếng Việt](README.vi.md)

Lucid Player is an Android music player for audio stored on your device. Its
interface and library filtering are written in Rust with Slint; a small Kotlin
Android layer provides MediaStore access and background playback through
MediaPlayer and MediaSession.

## Features

- Scan and search audio indexed by Android MediaStore; the scanner does not
  depend on a fixed filename-extension allowlist.
- Detect MP4/M4V containers that contain an audio track and list them as audio.
- Play, pause, skip, and seek in the Slint interface, notification, and Android
  media controls.
- Continue playback in the background using Android MediaPlayer and
  MediaSession.

Lucid Player publishes playback metadata through Android's media session.
Compatible system interfaces and device software may show media controls on
the lock screen or other media surfaces. Their appearance and availability
depend on Android and the device manufacturer.

## Requirements

- Android 8.0 (API 26) or later.
- Application ID: `logzince.player`.
- Android Studio with Android SDK 36.
- JDK 17, Android Gradle Plugin 8.9.1, and Gradle 8.11.1.

## Build

The Android build requires Rust, the `aarch64-linux-android` Rust target,
Android NDK r30 or newer, and `cargo-ndk`. Build the native library and APK:

```shell
rustup target add aarch64-linux-android
cargo install cargo-ndk --locked
cargo ndk -t arm64-v8a --platform 26 -o app/src/main/jniLibs build --release --lib
gradle assembleDebug --no-daemon
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
GitHub Actions installs the Android and Rust toolchains, builds the APK on
pushes and manual dispatches, and publishes the `LucidPlayer-apk` artifact.

## Audio compatibility

MediaStore determines which local audio entries are discoverable, including
audio containers beyond a hard-coded extension list. MP4/M4V files are added
only when Android's media extractor finds an audio track. Playback still
depends on the codecs available on the device; a container or extension alone
cannot guarantee that a file is decodable. Video access is requested only to
inspect those containers.

## Permissions

Lucid Player requests audio access to scan and play your local library. It
also requests video access to discover MP4/M4V files with audio tracks, and
notification and foreground-service permissions for background playback.
