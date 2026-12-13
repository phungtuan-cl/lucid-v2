# Lucid Player

Lucid Player is an offline music player for Android. It scans audio stored on
your device and provides a focused library, playlists, and playback controls
without requiring an online music service.

## Features

- Browse songs, artists, albums, folders, and playlists.
- Search your local music library.
- View recently played songs and newly added music.
- Create playlists and manage favorites.
- Play a selection or an entire list, shuffle playback, and repeat a track or
  queue.
- Control playback from the app, the notification, and Android media controls.
- See embedded album artwork when it is available.
- Use the sleep timer and the system audio effects panel, when supported by
  your device.
- Scan for local audio and exclude folders or tracks shorter than 60 seconds.
- Customize the accent color, app background, and in-app logo with JPG, PNG,
  or SVG images. A custom logo can also be pinned as a home-screen shortcut
  when the launcher supports it; Android keeps the installed app icon unchanged.
- Publish local playback state to Discord desktop Rich Presence through the
  optional LAN companion script.
- On Android 16 and later, show a playback progress Live Update while music
  is playing.

Lucid Player publishes playback metadata and state through Android's media
session. Compatible system interfaces and device software may use this
information for lock-screen controls or media surfaces, such as vivo Origin
Island on supported devices. The exact appearance and availability of these
surfaces are controlled by Android and the device manufacturer.

## Requirements

- Android 8.0 (API 26) or later.
- Android application ID: `logzince.player`.
- Android Studio with Android SDK 36 to build the app.
- JDK 17, Android Gradle Plugin 8.9.1, and Gradle 8.11.1.

The YouTube OAuth Android client must be registered for `logzince.player` and
the signing certificate used by the build. This application ID differs from
the previous `com.lucid.player`, so Android installs it as a separate app
instead of updating the older package.

## Build

Open the repository root in Android Studio and build the `app` configuration,
or run the following command from the repository root after installing Gradle
8.11.1 and configuring the Android SDK:

```shell
gradle assembleDebug --no-daemon
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

This repository does not include a Gradle wrapper. GitHub Actions installs
Gradle 8.11.1, builds the debug APK on pushes and manual dispatches, and
publishes it as the `LucidPlayer-apk` workflow artifact.

## Discord Rich Presence companion

Discord RPC runs on a desktop Discord client, so Lucid Player sends track
metadata to a small PC companion over the local network. The companion uses
the PC's Discord client session; it does not ask for a Discord password or
OAuth token. It sends no audio or album-cover files. Artwork and artist badges
are optional static image keys uploaded to the Discord application's Rich
Presence assets.

1. Create a Discord Developer Application and copy its Application ID. Upload
   optional static assets and note their keys.
2. On the PC, install Python 3.9 or later and run:

   ```shell
   python -m pip install -r scripts/requirements-discord-rpc.txt
   ```

3. Set `DISCORD_CLIENT_ID` to the Application ID. Optionally set
   `DISCORD_LARGE_IMAGE_KEY` and `DISCORD_SMALL_IMAGE_KEY` to uploaded asset
   keys. For example, in PowerShell:

   ```powershell
   $env:DISCORD_CLIENT_ID = "your-application-id"
   $env:DISCORD_LARGE_IMAGE_KEY = "lucid-player"
   $env:DISCORD_SMALL_IMAGE_KEY = "artist"
   ```

   Start Discord desktop, then run:

   ```shell
   python scripts/discord_rpc_companion.py
   ```

   The companion prints its private IPv4 address and a random pairing token.
   Keep the token private.
4. On Android, open the menu, choose **Discord RPC**, enter the PC address and
   pairing token, enable Rich Presence, and use **Test connection**.

Both devices must be on the same trusted LAN. The companion authenticates each
request with the pairing token and only accepts activity metadata; it does not
accept remote commands. The LAN connection uses HTTP, so use a trusted network
and do not expose or port-forward port 46321 to the Internet. Android only
connects to private IPv4 addresses. Discord throttles activity updates, so the
companion coalesces rapid changes. The Discord Application ID and static asset
keys must be configured by the user.

## Permissions

Lucid Player requests access to audio on your device so it can build and scan
your local music library. It also uses notification and foreground-service
permissions for playback notifications and background music playback.
