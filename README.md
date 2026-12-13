# Lucid Player

[English](README.md) | [Tiếng Việt](README.vi.md)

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

YouTube Music playlist sync requires Google Play services, a Google account,
and an OAuth Android client registered for `logzince.player` and the signing
certificate used by the installed APK. This application ID differs from the
previous `com.lucid.player`, so Android installs it as a separate app instead
of updating the older package.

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

## YouTube Music playlist sync

This feature signs in with Google and uses the YouTube Data API v3 with the
read-only `youtube.readonly` scope to copy playlist names and track metadata
into Lucid Player. The app asks you to confirm before starting the connection
and displays the signed-in account and number of synced playlists when the
request succeeds. It does not upload, edit, or delete playlists.

Lucid Player does not stream YouTube audio. Choose a synced track to open it in
the official YouTube Music app (or a browser if that app is not installed).
Lyrics are searched separately through LRCLIB; playback position from the
external YouTube Music app is not available to Lucid Player.

### Google Cloud setup

The OAuth client must be configured by the developer of the APK. End users do
not need to add a client ID or secret to the app.

1. In [Google Cloud Console](https://console.cloud.google.com/), create or
   select a project and enable **YouTube Data API v3** under **APIs & Services
   → Library**.
2. Configure the OAuth consent screen. Set the app name and support email,
   select **External** if this is a personal Google account, and add your
   account under **Test users** while the app remains in testing.
3. Under **APIs & Services → Credentials**, create an **OAuth client ID** of
   type **Android**. Use the exact application ID `logzince.player` and the
   SHA-1 certificate fingerprint of the APK that will be installed. Do not
   create a Web application client for this Android sign-in flow and never
   place a client secret in the Android source.
4. Register every signing certificate used for testing and distribution. For
   a locally built debug APK, get the SHA-1 with:

   ```shell
   keytool -list -v -alias androiddebugkey \
     -keystore ~/.android/debug.keystore \
     -storepass android -keypass android
   ```

   Use the certificate of the actual build, not a fingerprint copied from a
   different machine or CI run. A release-signed APK needs the release
   certificate fingerprint. If Google Play App Signing is used, register the
   **App signing key certificate** shown in Play Console for the Play-installed
   build.
5. Install the APK, make sure Google Play services is present and updated, and
   ensure the device has Internet access.
6. In Lucid Player, open **Lists → YouTube Music → Sync YouTube Music
   playlists** (or choose the same item from the app menu). Review the
   connection explanation and tap **Continue**.
7. Choose a Google account. A successful account sign-in is followed by a
   separate Google authorization prompt for YouTube playlist access. Accept
   the read-only permission. Lucid then obtains an access token and requests
   the playlist and track data from YouTube Data API v3. On success, the app
   confirms the account and playlist count; synced playlists appear under the
   YouTube Music section. Account sign-in alone does not grant YouTube API
   access.

### Troubleshooting sign-in and connection

- **Google sign-in error 10 (`DEVELOPER_ERROR`)**: the Android OAuth client
  usually has the wrong package name or SHA-1. Confirm the installed APK uses
  `logzince.player`, register its exact signing certificate, then wait for
  Google Cloud configuration changes to propagate and retry.
- **Permission denied or canceled**: retry the connection and accept the
  YouTube read-only permission. The feature cannot sync playlists without it.
- **Account sign-in succeeds but playlist loading fails**: complete the
  separate YouTube read-only authorization prompt after choosing the account.
  The app now displays the YouTube API HTTP status and reason. Use that detail
  to distinguish a missing API enablement, denied scope, exhausted quota, or
  network failure; **Retry** requests authorization again.
- **HTTP 403 / access not configured**: enable YouTube Data API v3 in the same
  Google Cloud project as the Android OAuth client. Confirm the account is
  listed as a test user if the consent screen is still in testing.
- **Network or API errors**: check Internet access, update Google Play
  services, and retry. The sync confirmation is shown only after the playlist
  API requests complete successfully.
- **No playlists shown**: verify that the signed-in Google account has
  playlists visible to it, then run sync again. Private or deleted videos may
  be omitted from the displayed track list.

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
