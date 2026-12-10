#!/usr/bin/env python3
"""
Automated screenshot capture for Random Ring Play Store submission.
Uses adb to interact with the app and capture screenshots.
"""

import subprocess
import os
import time
import shutil
from pathlib import Path

ADB = os.path.join(os.environ.get("LOCALAPPDATA", ""), "Android", "Sdk", "platform-tools", "adb.exe")
OUTPUT_DIR = Path("D:/dev/random-ring/PLAY_STORE_ASSETS/screenshots")
DEVICE_PACKAGE = "com.planetarchives.random_ring"
DEVICE_ACTIVITY = f"{DEVICE_PACKAGE}/io.github.thestickybullgod.randomring.MainActivity"

OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

def run_adb(cmd):
    """Execute adb command."""
    full_cmd = [ADB] + cmd.split()
    result = subprocess.run(full_cmd, capture_output=True, text=True)
    return result.returncode, result.stdout, result.stderr

def screenshot(name, description):
    """Take a screenshot and save it."""
    print(f"[*] {description}...")
    # Use adb to take screenshot
    run_adb("shell screencap -p /sdcard/screen.png")
    time.sleep(1)
    # Pull to local
    output_path = OUTPUT_DIR / f"{name}.png"
    run_adb(f"pull /sdcard/screen.png {output_path}")
    run_adb("shell rm /sdcard/screen.png")

    if output_path.exists():
        size = output_path.stat().st_size / 1024
        print(f"   OK Saved: {name}.png ({size:.1f} KB)")
        return True
    return False

def tap(x, y):
    """Tap at coordinates."""
    run_adb(f"shell input tap {x} {y}")
    time.sleep(0.5)

def launch_app():
    """Launch Random Ring."""
    print("[*] Launching Random Ring...")
    run_adb(f"shell am start -n {DEVICE_ACTIVITY}")
    time.sleep(2)

def main():
    print("=" * 60)
    print("Random Ring - Play Store Screenshots")
    print("=" * 60)

    # Launch app
    launch_app()

    # Screenshot 1: Main screen
    screenshot("01_main_screen", "Main screen - Choose song button")

    # Screenshot 2: Tap Settings button (if visible)
    print("\n[*] Navigating to settings...")
    tap(540, 150)  # Tap menu/settings area (adjust coordinates as needed)
    time.sleep(1)
    screenshot("02_settings_menu", "Settings and options")

    # Go back
    run_adb("shell input keyevent 4")  # Back button
    time.sleep(1)

    # Screenshot 3: Status screen (scroll down)
    print("\n[*] Showing status information...")
    tap(540, 400)  # Tap Status area
    time.sleep(1)
    screenshot("03_status_screen", "Status and permissions")

    # Navigate to shuffle options
    print("\n[*] Navigating to shuffle options...")
    run_adb("shell input keyevent 4")  # Back
    time.sleep(1)

    # Try to find and tap shuffle settings
    tap(540, 300)  # Tap on a settings row
    time.sleep(1)
    screenshot("04_shuffle_options", "Shuffle frequency options")

    # Go back and show timer option
    run_adb("shell input keyevent 4")
    time.sleep(1)

    # Scroll down to show more options
    run_adb("shell input swipe 540 400 540 200")  # Swipe down
    time.sleep(1)
    screenshot("05_timer_options", "Timer and advanced options")

    print("\n" + "=" * 60)
    print("OK Screenshot capture complete!")
    print(f"Screenshots saved to: {OUTPUT_DIR}")
    print("=" * 60)
    print("\nNext steps:")
    print("1. Review screenshots in the output folder")
    print("2. Crop/resize if needed for 1080x1920 format")
    print("3. Add captions/text overlays if desired")
    print("4. Upload to Google Play Console")

if __name__ == "__main__":
    main()
