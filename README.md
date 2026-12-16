<!--
  SPDX-License-Identifier: GPL-3.0-or-later
  Copyright (C) 2026 Planet Archives
-->

# Random Ring

An Android app that starts your ringtone at a **different, random point of a song you choose** on every call.

Android plays a ringtone file from the beginning every time. Random Ring works around that: after each call it cuts a new random clip from your song and sets that clip as the ringtone, so the next call plays a different part of the song.

Free and open source, with no ads, tracking, accounts or network access.

## Features

- Pick one song or a whole list (up to 100) from your phone: MP3, M4A/AAC, and anything else your phone can decode, such as FLAC, OGG, Opus or WAV. With a list, each shuffle picks a random song (never the same one twice in a row), then a random point in it. Or choose what a shuffle changes: **part only** keeps the current song and plays a different part of it, **song only** plays a different song from its beginning. Songs that can't be read are skipped and named in Status.
- Choose the clip length, from 10 to 60 seconds. With **Shorter clips for short songs** (on by default), a clip is at most a third of its song (never under 10 s), so short songs still ring from clearly different parts.
- Any point of the song can be the start. A clip that reaches the end of the song carries on from the beginning, so the last seconds get their turn too.
- **Shuffle now** makes a new clip immediately; **Preview** plays the current one.
- **New clip after calls**, on by default. Choose when: after **every incoming ring** (answered, missed or declined; the default), after **every call** (outgoing too), after **every Nth ring** (2, 3, 5 or 10), or after **missed calls only**.
- Optional timer: **also shuffle every 15 min to 24 h**.
- **Stop and restore my ringtone**: turns off automatic shuffles, deletes Random Ring's clips and puts back the ringtone you had before (remembered the first time Random Ring replaced it). If none was saved, you pick one from Android's ringtone list.
- Choose the line: **SIM 1 (default)**, **SIM 2**, or **both** (see [Dual SIM](#dual-sim--esim)).
- Status: permissions, when the last clip was made and which part of the song it uses (e.g. `1:42–2:12`), and when the last call end was detected.

### How clips are made

| Song format | Method | Quality |
|---|---|---|
| MP3 | Whole MP3 frames are copied as-is | Original, no re-encoding |
| M4A / AAC | Samples are remuxed into a new `.m4a` with `MediaMuxer` | Original, no re-encoding |
| Others (FLAC, OGG, Opus, WAV, ALAC…) | Decoded with `MediaCodec`, re-encoded to AAC (192 kbps) | Near-original; hi-res audio is downsampled to ≤ 48 kHz |

Only Android's own media APIs are used. There are no bundled codecs or ffmpeg.

Clips are saved to `Ringtones/RandomRing/` through MediaStore. Each new clip gets a fresh entry, and older clips are deleted once it's set, so they don't pile up.

## Permissions

| Permission | Why | If you deny it |
|---|---|---|
| Modify system settings (`WRITE_SETTINGS`) | To set each new clip as the ringtone. Granted on a system settings screen the app opens for you. | The app can't change the ringtone. |
| Phone state (`READ_PHONE_STATE`) | Only to notice when a call ends. The app never reads phone numbers or call logs. | Manual and timer shuffle still work. |
| Run at startup (`RECEIVE_BOOT_COMPLETED`) | To restart the optional timer after a reboot. | — |
| Storage (`WRITE_EXTERNAL_STORAGE`), **Android 8–9 only** | Those versions can't add a ringtone through MediaStore without it. Not requested on Android 10+. | The app can't save clips on Android 8–9. |

The song itself is opened through the system file picker, so the app needs no storage permission to read it. There is no `INTERNET` permission.

## Requirements

- Android 8.0 (API 26) or newer.

## Google Play and APK installs

From 1.0.2 the app ID is `com.planetarchives.random_ring`, and Google Play and the APKs on GitHub and planetarchives.org are signed with the same key, so either can update the other. Versions 1.0.0 and 1.0.1 used other app IDs: uninstall them before installing 1.0.2 or later (your song list and settings are reset).

## Building

You need:

- JDK 17 or newer
- Android SDK with **Platform 37.2** (`platforms/android-37.2`), Build-Tools and Platform-Tools. Compose 1.13 requires API 37.1 or later.
- `ANDROID_HOME` pointing at the SDK (or a `local.properties` with `sdk.dir=...`)

```sh
# Windows
.\gradlew.bat assembleDebug
# macOS / Linux
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To install it, enable USB debugging on the phone, connect it, and run:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Run the unit tests (MP3 frame parsing, clip ranges) with `./gradlew testDebugUnitTest`.

## First run

1. Tap **Open settings** and allow **Modify system settings** for Random Ring, then go back.
2. Tap **Choose song** and pick a song. A first clip is made straight away.
3. Allow phone-state access when asked, so a new clip is made after every call.
4. Tap **Preview** to hear the current clip.

## After-call trigger: status

The app listens for the phone going back to idle (`android.intent.action.PHONE_STATE`) with a manifest receiver, then hands the work to WorkManager. Android still delivers this broadcast to apps that are closed, but phone makers' battery savers can block it.

**This hasn't been checked on a real device yet.** To check it on your phone:

1. Close Random Ring (swipe it away from recents).
2. Call your phone from another phone, then hang up.
3. Open Random Ring. **Status → "Last call end detected"** should show the time of that call, and **Last clip** should have changed.

If the call isn't detected, turn on **Also shuffle on a timer**, and exempt Random Ring from battery optimisation (Settings → Apps → Random Ring → Battery → Unrestricted).

## Known phone-specific quirks

- **Dual SIM / eSIM.** See below.
- **Samsung** caches the ringtone by URI. Random Ring writes every clip as a new MediaStore entry (alternating A/B slot names), so the change takes effect.
- **Xiaomi, Huawei, Oppo, OnePlus, Vivo** (and other aggressive battery savers) may stop the call broadcast or delay background work. Allow autostart and set battery usage to unrestricted.
- **You changed the ringtone yourself?** Status says so. Tap **Shuffle now** to switch back to Random Ring.
- **Reinstalling** the app loses ownership of the clips it made before, so Android won't let the new install delete them. Remove leftover files from `Ringtones/RandomRing/` with a file manager.
- **Bluetooth headphones or speakers**: Preview plays like a ringtone, so it follows the ring volume and also plays on the phone speaker. Headphones connected to both the phone and a PC may miss phone audio while the PC is using them.
- **Moved or deleted the song?** Status shows "Can't read the song anymore". Pick it again.
- **Songs from cloud apps** (OneDrive, Google Drive, Dropbox...) are copied in full on every shuffle, which needs the cloud app and a connection. If one can't be read, Status names the app; download the song to your phone and add it from there.
- **"Vibrate first, then ring gradually"** (also called "Ring gradually", under Sound & vibration → Vibration & haptics) keeps the ring silent for about 6 seconds and then raises the volume slowly. A call that rings for 10 seconds is barely audible with any ringtone, so turn it off to hear your clips from the first second.
- **SIM 2 fixed file on Motorola**: the ringer's first attempt to open the file is refused, and the phone plays it through a second player about half a second later. The ringtone still plays.
- **The first fraction of a second** of an MP3 clip can sound slightly rough, because MP3 frames can borrow data from the frame before. This is usually inaudible.

### Dual SIM / eSIM

Android's public API sets only **the default ringtone**, which on most dual-SIM phones is SIM 1. There's no standard API for SIM 2's ringtone, so with **SIM 2** or **Both** selected, Random Ring offers two methods:

- **Fixed file** (default): Random Ring keeps one file, "Random Ring (SIM 2)", in `Ringtones/RandomRing/`. You select it once as the SIM 2 ringtone: **Set as SIM 2 ringtone** opens your phone's sound settings at that entry (highlighted on phones that support it), and Random Ring rewrites what it plays on each shuffle. The file is always M4A, so MP3 songs are re-encoded for it. Phones that cache ringtones (some Samsung models) may keep playing an older clip.
- **Phone setting**: writes the phone maker's own setting (`ringtone_2` on Samsung, Motorola and MediaTek phones, `ringtone_sim2` on Oppo/OnePlus/realme, `ringtone_sound_slot_2` on Xiaomi). Since Android 6 many phones refuse this; a Moto G 5G (2024) on Android 15 does.

With **Both**, you can give SIM 2 a **separate song list**. After a call, only the line that rang gets a new clip, when the phone reports which SIM it was; otherwise both do. **Stop and restore** puts back SIM 1's ringtone; with the fixed file, pick another SIM 2 ringtone yourself in the sound settings.

## Making a release

Releases are signed APKs attached to a GitHub Release.

**Never commit the keystore or its passwords.** `.gitignore` already excludes `keystore.properties`, `*.jks` and `*.keystore`.

1. Create a signing key once, and keep it (and a backup) somewhere safe outside the repo. If you lose it, you can't publish updates that install over the old version.

   ```sh
   keytool -genkeypair -v -keystore random-ring-release.jks -alias randomring \
     -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Tell Gradle where it is, using **either** a `keystore.properties` file in the repo root (git-ignored):

   ```properties
   storeFile=C:/keys/random-ring-release.jks
   storePassword=...
   keyAlias=randomring
   keyPassword=...
   ```

   **or** environment variables: `RANDOMRING_STORE_FILE`, `RANDOMRING_STORE_PASSWORD`, `RANDOMRING_KEY_ALIAS`, `RANDOMRING_KEY_PASSWORD`.

   For Google Play, add a separate upload key; `-Pplay` builds are then signed with it, and Play re-signs them with the app signing key above:

   ```properties
   uploadStoreFile=C:/keys/random-ring-upload.jks
   uploadStorePassword=...
   uploadKeyAlias=upload
   uploadKeyPassword=...
   ```

   (or `RANDOMRING_UPLOAD_STORE_FILE`, `RANDOMRING_UPLOAD_STORE_PASSWORD`, `RANDOMRING_UPLOAD_KEY_ALIAS`, `RANDOMRING_UPLOAD_KEY_PASSWORD`).

   Build the APK and the Play bundle with separate commands: `-Pplay` applies to everything in its command, so an APK built alongside the bundle would get the upload key and no Donate button.

   ```sh
   ./gradlew assembleRelease          # APK for GitHub and the website (app signing key)
   ./gradlew bundleRelease -Pplay     # AAB for Google Play (upload key)
   ```

3. Bump `versionCode` and `versionName` in `app/build.gradle.kts`, then build:

   ```sh
   ./gradlew assembleRelease
   ```

   The signed APK is `app/build/outputs/apk/release/app-release.apk`. Without signing settings, Gradle produces an unsigned APK instead.

4. Check the signature with `apksigner verify --print-certs app-release.apk` (in the SDK's `build-tools`), then attach the APK to a new GitHub Release with a tag such as `v1.0.0`.

## F-Droid

The app uses only open-source dependencies (AndroidX, Jetpack Compose, WorkManager, DataStore; all Apache 2.0), no Google Play Services or Firebase, and doesn't embed the dependency-info block, so it should qualify for F-Droid.

## Roadmap

- Fade-in over the first 2 seconds
- Start clips at quiet moments or on a beat, not mid-word
- Per-contact ringtones

## Support

Random Ring is free, with no ads or paid features. If you enjoy it, you can [donate to Planet Archives](https://www.planetarchives.org/donate.html), which makes it. The About screen has the same link, except in builds for Google Play (`./gradlew assembleRelease -Pplay`), because Play doesn't allow linking to outside donation pages.

## License

Random Ring is free software, licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [LICENSE](LICENSE) or <https://www.gnu.org/licenses/gpl-3.0.html>.

Copyright © 2026 Planet Archives
