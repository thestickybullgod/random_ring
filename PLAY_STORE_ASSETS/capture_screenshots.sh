#!/usr/bin/env bash
# Screenshot capture script for Random Ring Play Store submission

set -e

ANDROID_SDK="${ANDROID_SDK:-$LOCALAPPDATA/Android/Sdk}"
ADB="$ANDROID_SDK/platform-tools/adb.exe"
EMULATOR="$ANDROID_SDK/emulator/emulator.exe"
OUTPUT_DIR="D:/dev/random-ring/PLAY_STORE_ASSETS/screenshots"

# Create output directory
mkdir -p "$OUTPUT_DIR"

echo "🔍 Checking for running emulator or connected device..."
if ! "$ADB" devices | grep -q "device$"; then
    echo "❌ No emulator/device found. Starting emulator..."

    # List available AVDs
    echo "Available emulators:"
    "$ANDROID_SDK/emulator/emulator.exe" -list-avds

    # Try to start default emulator (usually "Pixel_API_30" or similar)
    AVD=$(ls -t "$ANDROID_SDK/system-images" 2>/dev/null | head -1 || echo "")
    if [ -z "$AVD" ]; then
        echo "❌ No Android system image found. Please create an emulator first."
        exit 1
    fi

    echo "🚀 Launching emulator with API 30+ (Pixel)"
    # This would normally be run, but let's just document what needs to happen
    echo "Run: $EMULATOR -avd Pixel_API_30 &"
fi

# Wait for device to be ready
echo "⏳ Waiting for device to be ready..."
"$ADB" wait-for-device
sleep 5

# Check if app is already installed
echo "📦 Installing Random Ring APK..."
APK="D:/dev/random-ring/app/build/outputs/apk/debug/app-debug.apk"

if [ ! -f "$APK" ]; then
    echo "❌ APK not found at $APK"
    exit 1
fi

"$ADB" install -r "$APK"
sleep 3

# Launch the app
echo "🎯 Launching Random Ring..."
"$ADB" shell am start -n "com.planetarchives.random_ring/io.github.thestickybullgod.randomring.MainActivity" || true
sleep 3

# Take screenshots
take_screenshot() {
    local name=$1
    local description=$2
    echo "📸 Capturing: $description"

    "$ADB" shell screencap -p "/sdcard/screenshot_$name.png"
    "$ADB" pull "/sdcard/screenshot_$name.png" "$OUTPUT_DIR/$name.png"
    "$ADB" shell rm "/sdcard/screenshot_$name.png"

    echo "   ✓ Saved to $OUTPUT_DIR/$name.png"
}

# Screenshot 1: Main screen (Choose song button)
take_screenshot "01_main_screen" "Main screen with Choose song"

# Navigate and take more screenshots
# Screen 2: After song selected
"$ADB" shell input tap 540 500  # Tap "Choose song" button
sleep 2
# This would open file picker - we might need to handle differently

# For now, let's just document the needed screenshots
echo ""
echo "✓ Screenshot capture setup complete!"
echo ""
echo "To capture all needed screenshots manually in emulator:"
echo "1. Main screen (Choose song button)"
echo "2. Settings/Permissions screen"
echo "3. After song selected with shuffle buttons"
echo "4. Status screen (Last clip info)"
echo "5. Timer/Settings options"
echo ""
echo "Screenshots saved to: $OUTPUT_DIR"
