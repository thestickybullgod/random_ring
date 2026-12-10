# Google Play submission guide — Random Ring 1.0.0

Everything to upload is in this folder. Check Play Console's own wording as you go: its forms change.

## 1. Build the App Bundle

Play takes an **Android App Bundle (.aab)** for new apps, not an APK. `-Pplay` hides the donate link (Play doesn't allow donation links outside Google Play Billing).

```sh
./gradlew bundleRelease -Pplay
# -> app/build/outputs/bundle/release/app-release.aab
```

Run it on its own: an APK built in the same command would also get `-Pplay` (upload key, no Donate button).

Keys: the app signing key is `random-ring-release.jks` (SHA-256 `F4:9D:87…A8:A3`), the same key that signs the GitHub/website APKs. The upload key is `random-ring-upload.jks` (`B4:9B:94…92:DA`, valid on Play from December 12, 2026). Both are configured in `keystore.properties`; never commit either.

- `versionCode` must go up with every upload (Play rejects a reused one). 1.0.2 is versionCode 3. The app ID is com.planetarchives.random_ring; earlier IDs (io.github.thestickybullgod.randomring, com.planetarchives.randomring) are retired.
- Bundles, APKs and `.idsig` files are git-ignored; never commit them.

### Signing: decide this before the first upload

Play App Signing re-signs what users install. Pick one of these when Play Console asks:

- **Use your own key (recommended here):** upload the existing `random-ring-release.jks` key through Play's encrypted export. Play installs and the GitHub/website APKs then share one signature, so users can switch between sources and keep updating.
- **Let Google generate the key:** simpler, but Play installs and the GitHub APK will have different signatures. Users must uninstall to switch, and the README should say so.

Either way, keep `random-ring-release.jks` and its password backed up. They never go in git.

## 2. Closed test first (new personal accounts)

Personal developer accounts created after November 2023 must run a **closed test with at least 12 testers, opted in for 14 days in a row**, before applying for production. This is where the GitHub Discussions call for beta testers fits: collect testers' Google account emails, add them to the closed-test list, and share the opt-in link.

Organization accounts skip this step.

## 3. Store listing (Grow → Store presence → Main store listing)

| Field | Use |
| --- | --- |
| App name | Random Ring |
| Short description (≤ 80) | `short_description.txt` |
| Full description (≤ 4000) | `full_description.txt` |
| App icon, 512×512 PNG | `app_icon_512x512.png` |
| Feature graphic, 1024×500 PNG | `feature_graphic_1024x500.png` |
| Phone screenshots, 1080×1920 | `screenshots/01.png` – `05.png`, in that order |

- Category: **Personalization** (Music & Audio also fits).
- Contact email: required, and shown publicly.
- Website: <https://www.planetarchives.org/random-ring/>
- Tablet, foldable and XR screenshots are optional; skip them for 1.0.0.

## 4. App content (Policy → App content)

- **Privacy policy:** <https://www.planetarchives.org/random-ring/privacy.html>
- **Ads:** no ads.
- **App access:** all features are available without an account or login.
- **Content rating (IARC questionnaire):** category "Utility, productivity, communication or other". Answer no to violence, sexual content, profanity, drugs, gambling, user interaction, sharing location and digital purchases. Expect "Everyone" / PEGI 3.
- **Target audience:** 13+ or 18+. Don't select under-13 age groups: that brings in the Families policy for no benefit.
- **Data safety:** no data collected and none shared. The app has no INTERNET permission, so nothing leaves the phone. Song choices and settings stay on the device.
- **Permissions** (no special declaration form is needed; say this if asked):
  - `READ_PHONE_STATE`: notices when a call rings or ends, to make the next clip. Call details aren't read or stored.
  - `WRITE_SETTINGS`: sets the clip as the ringtone.
  - `RECEIVE_BOOT_COMPLETED`: restores the optional shuffle timer after a restart.
  - `FOREGROUND_SERVICE` (from WorkManager): used for a few seconds on Android 8–11 while a clip is made.

## 5. Release

- Track: the closed test first; production once the 14 days are done.
- Release name: `1.0.0`
- Release notes (≤ 500 characters):

  ```
  First release of Random Ring.
  • A new random clip of your songs as the ringtone after every call
  • One song or a whole list, any part of it, even across the end
  • Shuffle after every ring, every call, every Nth ring or missed calls only
  • Dual SIM support
  • MP3, M4A, FLAC, OGG and more
  • Free and open source (GPL-3.0), no ads, no internet access
  ```

- Countries: all; price: free. A free app can never be made paid later.
- Review of a new app often takes several days, sometimes a week or more.

## 6. After approval

- Add the Play link to `README.md` and to the website page (`D:\planetarchives\random-ring\index.html`, which says "Coming to Google Play").
- Announce it in GitHub Discussions.

## Editing the graphics

The PNGs are rendered from `app_icon.svg` and `feature_graphic.svg` with headless Edge. Inkscape works too:

```sh
inkscape -w 512 -h 512 app_icon.svg -o app_icon_512x512.png
inkscape -w 1024 -h 500 feature_graphic.svg -o feature_graphic_1024x500.png
```

Don't run `generate_graphics.py`: it overwrites the SVGs with the old design.

## Also worth knowing

- The app already qualifies for F-Droid (GPL, no proprietary dependencies, no network). F-Droid builds from source and signs with its own key unless reproducible builds are set up.
- Before each release, bump `versionCode` and `versionName` in `app/build.gradle.kts`.
