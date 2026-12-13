# Lucid Player

[English](README.md) | [Tiếng Việt](README.vi.md)

Lucid Player is an Android music player focused on audio stored on your
device. Scan and organize a local music library, create playlists, and control
playback without connecting a music account.

## Features

- Browse songs, artists, albums, folders, and playlists.
- Search local music; view recently played and newly added songs.
- Create playlists and manage favorites.
- Shuffle playback and repeat a track or queue.
- Control playback in the app, notification, and Android media controls.
- Display embedded album artwork when available.
- Import lyrics from `.lrc` or `.txt` files, or search for lyrics online using
  LRCLIB.
- Use a sleep timer and the system audio-effects panel when supported.
- Scan local audio and exclude folders or tracks shorter than 60 seconds.
- Customize the accent color, background, and in-app logo with JPG, PNG, or
  SVG images. A custom logo may also be pinned as a home-screen shortcut when
  supported by the launcher.
- On Android 16 and later, show a playback-progress Live Update.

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

Open the repository root in Android Studio and build the `app` configuration,
or run this from the repository root with Gradle 8.11.1 and the Android SDK
configured:

```shell
gradle assembleDebug --no-daemon
```

The debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk`. This repository does not include
a Gradle wrapper. GitHub Actions installs Gradle 8.11.1, builds the APK on
pushes and manual dispatches, and publishes the `LucidPlayer-apk` artifact.

## Lyrics

Open the lyrics view while a local song is playing to search LRCLIB or import
a local `.lrc`/`.txt` file. Timed LRC lyrics can follow playback position.
Online lyrics require an Internet connection; imported lyrics remain available
locally.

## Permissions

Lucid Player requests access to audio stored on your device to scan and play
your local library. It also uses Internet access for optional online lyrics,
and notification and foreground-service permissions for playback controls
and background playback.
