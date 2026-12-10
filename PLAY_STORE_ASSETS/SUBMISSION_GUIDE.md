# Google Play Store Submission Guide
## Random Ring v1.0.0

### Pre-Submission Checklist

#### Build & Release
- [ ] Build release APK with `-Pplay` flag to hide donation link
  ```bash
  ./gradlew assembleRelease -Pplay
  ```
- [ ] Verify APK is signed with release keystore
- [ ] Run `apksigner verify` to confirm signature
- [ ] Save APK to safe location before uploading

#### Store Listing Assets

**Store Listings > Default:**

1. **Short Description** (max 80 characters)
   - File: `short_description.txt`
   - Current: "Hear a different part of your song on every call"

2. **Full Description** (max 4000 characters)
   - File: `full_description.txt`
   - Includes features, permissions, requirements, known quirks

3. **Graphics - Required:**
   - [ ] **App Icon** (512×512 PNG)
     - File: `app_icon.svg` (convert to PNG)
     - Background: #3F2A8C (purple)
     - Design: Bell + ring + yellow dots
     - Use safe zone radius for adaptive icon

   - [ ] **Feature Graphic** (1024×500 PNG)
     - File: `feature_graphic.svg` (convert to PNG)
     - Shows icon on left, headline + description on right
     - Used as banner on Play Store listing

4. **Screenshots** (up to 8 images per device type)
   - Format: 1080×1920 PNG (portrait, standard phones)
   - Location: Store Listings > Default > Screenshots
   - Required screens:
     1. Main screen - "Choose song" button
     2. Settings & permissions view
     3. After song selected - with shuffle buttons
     4. Status screen showing clip info
     5. Advanced options (timer, shuffle frequency)
   - Optional: more detailed feature screens

   - Alternative device types (all optional for first submission):
     - **Foldable**: 1440×1920
     - **Tablet**: wider aspect ratios
     - **Android XR**: specialized dimensions

5. **Category & Content Rating**
   - Category: Tools or Utilities
   - Content Rating: Fill out questionnaire (should be "Everyone" - no adult content)
   - Target audience: General

#### Sensitive Content Declaration
- [ ] No GDPR-sensitive personal data collection
- [ ] No sensitive personal information processed
- [ ] Privacy policy: https://www.planetarchives.org/privacy/ (create if needed)

#### Release Details
- [ ] Release name: "1.0.0 Release"
- [ ] Release notes (max 500 chars):
  ```
  First stable release of Random Ring!
  
  - Pick one song or a whole list
  - Automatic shuffling after calls
  - Dual SIM / eSIM support
  - Support for MP3, M4A, FLAC, OGG and more
  - Free & open source (GPL-3.0)
  ```

#### Privacy & Security
- [ ] Review privacy policy compliance
- [ ] Verify no INTERNET permission needed (✓ App has none)
- [ ] Confirm no tracking/analytics
- [ ] Check permissions are justified

#### Content Rating Questionnaire
When submitting, fill out the questionnaire:
- Violence: No
- Profanity: No
- Sexual content: No
- Gambling: No
- Alcohol/Tobacco: No
- Drugs: No
- Other mature content: No
→ **Result: Everyone (All ages)**

#### Publishing Steps

1. **Create/Log into Google Play Console**
   - https://play.google.com/console/

2. **Create New App**
   - App name: "Random Ring"
   - Default language: English
   - App type: Application
   - Category: Tools

3. **Fill in Store Listing**
   - Upload icon (512×512)
   - Upload feature graphic (1024×500)
   - Add title, short description, full description
   - Upload up to 8 screenshots
   - Select category & rating

4. **Content Rating**
   - Complete questionnaire
   - Publish rating

5. **Pricing & Distribution**
   - Countries: Available worldwide
   - Pricing: Free

6. **Release**
   - Upload signed APK
   - Add release notes
   - Set rollout percentage (100% for immediate release)

7. **Review & Submit**
   - Google Play Team reviews app
   - Typical review time: 1-24 hours
   - You'll receive email notification

#### After Approval
- [ ] App will be live in Google Play Store
- [ ] Update README with Play Store link
- [ ] Update website with Play Store badge
- [ ] Announce release (Discussions, social media, etc.)

---

## File Locations
- Short description: `PLAY_STORE_ASSETS/short_description.txt`
- Full description: `PLAY_STORE_ASSETS/full_description.txt`
- App icon (SVG): `PLAY_STORE_ASSETS/app_icon.svg`
- Feature graphic (SVG): `PLAY_STORE_ASSETS/feature_graphic.svg`
- Screenshots: `PLAY_STORE_ASSETS/screenshots/`

## SVG to PNG Conversion
To convert SVG files to PNG at the required resolutions:

```bash
# Using Inkscape (if installed):
inkscape -w 512 -h 512 app_icon.svg -o app_icon_512x512.png
inkscape -w 1024 -h 500 feature_graphic.svg -o feature_graphic_1024x500.png

# Or using an online converter:
# https://convertio.co/svg-png/ (temporary online tool)
```

## Important Notes
1. **Keystore Security**: Never commit `keystore.properties` or `.jks` file
2. **Keep backup**: Store release keystore and passwords in a safe place
3. **Version updates**: Increment `versionCode` and `versionName` before each release
4. **F-Droid compatibility**: This app qualifies for F-Droid (all open-source deps)
5. **Privacy policy**: Consider adding privacy policy page if Play Store requires it
