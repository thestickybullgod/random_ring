# Handoff: "Random Ring" Android app

## Goal
Build a small Android app that makes the phone's ringtone start at a **different, random point of a chosen song** on every call.

Android's ringtone is a single file that always plays from the beginning. So the app works by **cutting a new random clip from the song after each call and setting that clip as the default ringtone.** The next call then plays a different part of the song.

## Free and open source
- The app is **free**: no price, ads, in-app purchases, subscriptions, accounts, analytics or tracking.
- License: **GNU GPL v3.0 or later** (SPDX: `GPL-3.0-or-later`).
  - Put the full, unmodified GPLv3 text (from gnu.org/licenses/gpl-3.0.txt) in `LICENSE` at the repo root.
  - Start every source file with a short notice: `// SPDX-License-Identifier: GPL-3.0-or-later` plus a copyright line. Ask the user what name to use as the copyright holder.
  - Add a License section to the README stating "GPL-3.0-or-later" and linking the license.
  - Add an About screen in the app that shows the license and a link to the source code.
  - Make sure all dependencies are GPLv3-compatible. Apache 2.0 (AndroidX, Compose, WorkManager, DataStore) is.
- Use only open-source dependencies, with no Google Play Services or Firebase, so the app could later be listed on F-Droid. AndroidX, Compose, WorkManager and DataStore (all Apache 2.0) are fine.
- Release by attaching a signed APK to a GitHub Release. Put the steps for making a release signing key in the README, and never commit the keystore or its passwords.

## Rejected approach (don't build this)
Do not set a silent ringtone and then play the song from a random point when a call comes in. On Android 10 and later, background limits make that unreliable unless the app replaces the phone app. Build the "regenerate a ringtone file" design instead.

## Stack
- Kotlin, single-activity app, Jetpack Compose UI
- `minSdk 26`, `targetSdk`/`compileSdk` = latest stable (35 or newer)
- Gradle Kotlin DSL with the Gradle wrapper checked in
- WorkManager for background work
- DataStore (Preferences) for settings
- No third-party audio libraries. Use the platform's `MediaExtractor`, `MediaMuxer` and `MediaCodec`. Don't bundle ffmpeg.

## Features (v1)
1. **Pick a track.** Use `ACTION_OPEN_DOCUMENT` filtered to `audio/*`. Call `takePersistableUriPermission` so the app can still read the song later from the background. Show the track's title and duration.
2. **Clip settings:**
   - clip length (slider, 10–60 s, default 30 s)
   - fade-in toggle (optional, see Stretch goals)
3. **Shuffle now** button: makes a new clip right away and sets it as the ringtone.
4. **Auto-shuffle after every call** toggle (default on).
5. **Preview** button: plays the current ringtone clip.
6. **Status line:** whether the permission is granted, when the last clip was made, and its offset range (e.g. "1:42–2:12").

## Core pipeline (`ClipGenerator`)
1. Read the duration with `MediaMetadataRetriever`.
2. Pick `start = random(0, duration - clipLen)`. If the song is shorter than the clip, use the whole song.
3. Copy samples without re-encoding:
   - **AAC / M4A / MP4 audio:** use `MediaExtractor`, seek with `SEEK_TO_PREVIOUS_SYNC`, and copy samples into a `MediaMuxer` (`MUXER_OUTPUT_MPEG_4`) until `start + clipLen`. Shift the timestamps so the clip starts at 0.
   - **MP3:** `MediaMuxer` can't write MP3. Instead, use `MediaExtractor` to read MP3 frames and write the raw frame bytes one after another into a `.mp3` file. MP3 frames are self-contained, so this plays fine.
   - **Other formats (OGG, FLAC, WAV, …):** decode with `MediaCodec`, then re-encode to AAC into an `.m4a`. This path can be slower. Run it off the main thread. It's acceptable to ship it after v1 if time is short, but show a clear "format not supported yet" message until then.
4. Write the clip to a cache file first, then publish it (next section).

## Saving and setting the ringtone
- Insert the clip into `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI` with:
  - `IS_RINGTONE = 1`, `IS_NOTIFICATION = 0`, `IS_ALARM = 0`, `IS_MUSIC = 0`
  - `RELATIVE_PATH = "Ringtones/RandomRing/"`
  - `IS_PENDING = 1` while writing, then `0`
- **Alternate between two entries (A/B).** Write the new clip to the slot that isn't active, set it, then delete or overwrite the old one. Some phones (Samsung especially) cache the ringtone by URI, so rewriting one file in place may not take effect.
- Check `Settings.System.canWrite(context)`. If it's false, show an explainer and open `Settings.ACTION_MANAGE_WRITE_SETTINGS` for the app's package.
- Set the ringtone with `RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)`.

## Triggers
- **After a call:** watch for the phone going back to idle after it was ringing or in a call. Then queue a `OneTimeWorkRequest` that runs `ClipGenerator`.
  - Try a manifest-registered receiver for `android.intent.action.PHONE_STATE` (needs `READ_PHONE_STATE`, requested at runtime).
  - **Check on a real device that the receiver actually fires while the app is closed on current Android versions.** If it doesn't, use the fallback below and say so in the README.
- **Fallback / backup:** an optional `PeriodicWorkRequest` (minimum 15 min) that shuffles on a timer. Expose it as a setting: "Also shuffle every N minutes".
- **After reboot:** a `BOOT_COMPLETED` receiver that reschedules the periodic work.
- Don't run audio work in a receiver's `onReceive`. Always hand it to WorkManager.

## Permissions
- `READ_PHONE_STATE` (runtime): needed only for the after-call trigger
- `WRITE_SETTINGS`: special access, granted through the settings screen
- `RECEIVE_BOOT_COMPLETED`
- No storage permission. Reading the song goes through the document picker, and writing goes through MediaStore.

## Suggested structure
```
app/src/main/java/.../randomring/
  MainActivity.kt          // Compose UI
  ui/                      // screens, state
  audio/ClipGenerator.kt   // extract/mux/transcode
  audio/Mp3FrameCopier.kt
  ringtone/RingtoneSetter.kt  // MediaStore A/B + RingtoneManager
  work/ShuffleWorker.kt
  receivers/CallStateReceiver.kt
  receivers/BootReceiver.kt
  data/SettingsStore.kt    // DataStore
```

## Build environment (Windows host)
- Needs JDK 17 and the Android SDK (platform-tools, build-tools, the platform matching `compileSdk`).
- First check whether they're installed: `ANDROID_HOME`/`ANDROID_SDK_ROOT`, `java -version`, `adb version`. If they're missing, tell the user what to install rather than guessing paths.
- Build: `.\gradlew.bat assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- Install: `adb install -r app-debug.apk`, with the phone connected and USB debugging enabled. The user does this step.

## Done when
- [ ] The project builds with `assembleDebug` without errors.
- [ ] The user can pick an MP3 and an M4A, and after Shuffle now each plays as the ringtone from a different point.
- [ ] Clips are the chosen length (±1 s), start at a random offset, and never run past the end of the song.
- [ ] After a call ends, a new clip is set within a few seconds (or the fallback timer works, and the README says which one).
- [ ] Each permission is requested with a one-line explanation, and the app keeps working (manual shuffle only) if phone-state access is denied.
- [ ] Old clips get cleaned up and don't pile up in `Ringtones/`.
- [ ] The README covers setup, building, permissions and known phone-specific quirks.
- [ ] A `LICENSE` file (GPLv3 text) and SPDX `GPL-3.0-or-later` headers are present, the About screen shows the license, the app has no `INTERNET` permission, and it uses no proprietary dependencies.

## Stretch goals (after v1)
- Fade-in over the first 2 s (needs the decode/re-encode path)
- Snap the start point to quiet moments or beats so clips don't start mid-word
- A playlist mode that picks a random song as well as a random offset
- Per-contact ringtones

## Out of scope
- Replacing the phone app or using `InCallService`
- Network access (don't declare the `INTERNET` permission), analytics, ads, payments
- Publishing to the Play Store (possible later as a free listing)
