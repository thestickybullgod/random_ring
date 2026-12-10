# Google Play Store Submission - Assets Ready

**Random Ring v1.0.0 - December 10, 2026**

## What's Been Prepared

### ✓ Text Content
- **Short Description** (79 chars): "Hear a different part of your song on every call"
- **Full Description** (3,847 chars): Complete feature list, permissions, requirements, known quirks
- Both files in `PLAY_STORE_ASSETS/`

### ✓ Graphics
- **app_icon.svg** (512×512) - Adaptive icon source (bell + ring + yellow dots on purple)
- **feature_graphic.svg** (1024×500) - Store listing banner with headline and features
- Both SVG files ready for conversion to PNG

### ✓ Screenshots (5 captured from real device)
Captured from Moto G 5G 2024 (Android 15):
1. `01_main_screen.png` - Main interface with "Choose song" button
2. `02_settings_menu.png` - Settings and navigation
3. `03_status_screen.png` - Status with clip info and permissions
4. `04_shuffle_options.png` - Shuffle frequency controls
5. `05_timer_options.png` - Advanced timer and options

All in: `PLAY_STORE_ASSETS/screenshots/`

## Next Steps Before Submission

### 1. Convert SVG Graphics to PNG
You'll need to convert the SVG files to PNG at the required resolutions:
- `app_icon.svg` → `app_icon_512x512.png`
- `feature_graphic.svg` → `feature_graphic_1024x500.png`

**Options:**
- **Online**: https://cloudconvert.com/ or https://convertio.co/
- **Local**: Install Inkscape and run:
  ```bash
  inkscape -w 512 -h 512 PLAY_STORE_ASSETS/app_icon.svg -o PLAY_STORE_ASSETS/app_icon_512x512.png
  inkscape -w 1024 -h 500 PLAY_STORE_ASSETS/feature_graphic.svg -o PLAY_STORE_ASSETS/feature_graphic_1024x500.png
  ```

### 2. Build Release APK with -Pplay Flag
```bash
./gradlew assembleRelease -Pplay
```
This hides the donate link (Play Store policy). Output: `app/build/outputs/apk/release/app-release.apk`

### 3. Verify Signature
```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

### 4. Create Google Play Console Account
- Go to: https://play.google.com/console/
- Sign in with Google account that will own the app
- Create new app

### 5. Upload to Play Console
In "Store Listings > Default":
- **Title**: "Random Ring"
- **Short description**: Copy from `short_description.txt`
- **Full description**: Copy from `full_description.txt`
- **App icon**: Upload converted `app_icon_512x512.png`
- **Feature graphic**: Upload converted `feature_graphic_1024x500.png`
- **Screenshots**: Upload all 5 PNGs from `screenshots/` folder

### 6. Content Rating
- Complete questionnaire (should result in "Everyone" rating)
- No sensitive content

### 7. Pricing & Distribution
- Free app
- Available worldwide

### 8. Upload APK & Submit
- In "Releases > Production": Upload signed release APK
- Add release notes
- Review policies compliance
- Submit for review

## Important Reminders
- ✓ App has NO Internet permission (privacy-friendly)
- ✓ App is GPL-3.0 licensed (open source)
- ✓ Keystore passwords stay safe (never commit `keystore.properties`)
- ✓ APK must be signed with release keystore
- ✓ Build with `-Pplay` to hide donation link

## Estimated Timeline
- Submission: ~5 minutes
- Google Play review: 1-24 hours
- App goes live: Same day once approved

## Files Location
```
D:\dev\random-ring\PLAY_STORE_ASSETS\
├── short_description.txt
├── full_description.txt
├── SUBMISSION_GUIDE.md
├── app_icon.svg
├── feature_graphic.svg
├── screenshots/
│   ├── 01_main_screen.png
│   ├── 02_settings_menu.png
│   ├── 03_status_screen.png
│   ├── 04_shuffle_options.png
│   └── 05_timer_options.png
└── capture_screenshots.py (for future captures)
```

---

**Everything is ready to go! The only remaining items are:**
1. Convert SVG graphics to PNG
2. Build the release APK with `-Pplay` flag
3. Upload to Google Play Console

Good luck with the submission!
