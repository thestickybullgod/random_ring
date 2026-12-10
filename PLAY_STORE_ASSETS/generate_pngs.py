#!/usr/bin/env python3
"""Generate Google Play Store graphics directly as PNG files."""

import sys
import os

# Try to import PIL, install if needed
try:
    from PIL import Image, ImageDraw
except ImportError:
    print("Installing Pillow...")
    import subprocess
    subprocess.check_call([sys.executable, "-m", "pip", "install", "-q", "Pillow"])
    from PIL import Image, ImageDraw

def create_app_icon():
    """Create 512x512 app icon (bell + ring + yellow dots)."""
    width, height = 512, 512
    img = Image.new('RGBA', (width, height), (63, 42, 140, 255))  # Purple bg
    draw = ImageDraw.Draw(img)

    center_x, center_y = width // 2, height // 2

    # Ring (outer circle)
    ring_radius = 148
    ring_bbox = [center_x - ring_radius, center_y - ring_radius,
                 center_x + ring_radius, center_y + ring_radius]
    draw.ellipse(ring_bbox, outline=(255, 255, 255), width=20)

    # Bell body
    bell_top = center_y - 65
    bell_left = center_x - 60
    bell_right = center_x + 60
    bell_mid = center_y - 20

    # Bell chamber polygon
    bell_points = [
        (bell_left, bell_top + 50),
        (bell_left, bell_mid),
        (bell_left + 10, bell_top),
        (bell_right - 10, bell_top),
        (bell_right, bell_mid),
        (bell_right, bell_top + 50),
    ]
    draw.polygon(bell_points, fill=(255, 255, 255))

    # Bell base
    bell_base_points = [
        (bell_left - 5, bell_mid),
        (bell_left + 15, bell_mid + 20),
        (bell_right - 15, bell_mid + 20),
        (bell_right + 5, bell_mid),
    ]
    draw.polygon(bell_base_points, fill=(255, 255, 255))

    # Clapper (bell hammer)
    clapper_y = center_y + 50
    clapper_bbox = [center_x - 20, clapper_y - 25,
                    center_x + 20, clapper_y + 10]
    draw.ellipse(clapper_bbox, fill=(255, 255, 255))

    # Yellow dice dots
    dot1_x, dot1_y = center_x + 90, center_y - 85
    dot2_x, dot2_y = center_x + 115, center_y - 60
    dot_radius = 12

    draw.ellipse([dot1_x - dot_radius, dot1_y - dot_radius,
                  dot1_x + dot_radius, dot1_y + dot_radius],
                 fill=(255, 213, 79))  # Yellow
    draw.ellipse([dot2_x - dot_radius, dot2_y - dot_radius,
                  dot2_x + dot_radius, dot2_y + dot_radius],
                 fill=(255, 213, 79))

    img.save("D:/dev/random-ring/PLAY_STORE_ASSETS/app_icon_512x512.png")
    print("[OK] app_icon_512x512.png (512x512)")

def create_feature_graphic():
    """Create 1024x500 feature graphic."""
    width, height = 1024, 500
    img = Image.new('RGB', (width, height), (63, 42, 140))  # Purple bg
    draw = ImageDraw.Draw(img)

    # LEFT SIDE: Icon
    icon_center_x, icon_center_y = 180, 250

    # Ring
    ring_radius = 110
    ring_bbox = [icon_center_x - ring_radius, icon_center_y - ring_radius,
                 icon_center_x + ring_radius, icon_center_y + ring_radius]
    draw.ellipse(ring_bbox, outline=(255, 255, 255), width=14)

    # Bell
    bell_top = icon_center_y - 50
    bell_left = icon_center_x - 45
    bell_right = icon_center_x + 45
    bell_mid = icon_center_y - 10

    bell_points = [
        (bell_left, bell_top + 40),
        (bell_left, bell_mid),
        (bell_left + 8, bell_top),
        (bell_right - 8, bell_top),
        (bell_right, bell_mid),
        (bell_right, bell_top + 40),
    ]
    draw.polygon(bell_points, fill=(255, 255, 255))

    bell_base_points = [
        (bell_left - 3, bell_mid),
        (bell_left + 10, bell_mid + 15),
        (bell_right - 10, bell_mid + 15),
        (bell_right + 3, bell_mid),
    ]
    draw.polygon(bell_base_points, fill=(255, 255, 255))

    # Clapper
    clapper_y = icon_center_y + 40
    draw.ellipse([icon_center_x - 15, clapper_y - 20,
                  icon_center_x + 15, clapper_y + 5],
                 fill=(255, 255, 255))

    # Yellow dots
    for dx, dy in [(80, -65), (105, -40)]:
        x, y = icon_center_x + dx, icon_center_y + dy
        draw.ellipse([x - 10, y - 10, x + 10, y + 10],
                     fill=(255, 213, 79))

    # RIGHT SIDE: Text (approximate, since we can't use custom fonts easily)
    # Title area
    text_x = 380
    text_y_title = 80
    text_y_tagline = 150
    text_y_desc = 230
    text_y_features = 310

    # Simple text rendering
    text_color_white = (255, 255, 255)
    text_color_yellow = (255, 213, 79)
    text_color_gray = (176, 176, 176)

    # We can't render large text easily without font files, so add rectangles as placeholders
    # Title
    draw.rectangle([text_x, text_y_title - 20, text_x + 400, text_y_title + 30],
                   outline=text_color_white, width=2)
    draw.text((text_x + 10, text_y_title - 10), "Random Ring", fill=text_color_white)

    # Tagline
    draw.rectangle([text_x, text_y_tagline - 15, text_x + 350, text_y_tagline + 25],
                   outline=text_color_yellow, width=2)
    draw.text((text_x + 10, text_y_tagline), "Every call, a new part", fill=text_color_yellow)

    # Description
    draw.text((text_x, text_y_desc), "Your song, random clips", fill=text_color_gray)

    # Features
    features = [
        "* Pick one song or a list",
        "* Shuffle after every call",
        "* Free & open source, no ads",
    ]
    for i, feature in enumerate(features):
        draw.text((text_x, text_y_features + i * 30), feature, fill=text_color_gray)

    img.save("D:/dev/random-ring/PLAY_STORE_ASSETS/feature_graphic_1024x500.png")
    print("[OK] feature_graphic_1024x500.png (1024x500)")

def main():
    print("Generating Google Play Store graphics as PNG\n")
    print("=" * 60)
    try:
        create_app_icon()
        create_feature_graphic()
        print("=" * 60)
        print("\nSuccess! Graphics generated:")
        print("  - D:/dev/random-ring/PLAY_STORE_ASSETS/app_icon_512x512.png")
        print("  - D:/dev/random-ring/PLAY_STORE_ASSETS/feature_graphic_1024x500.png")
        print("\nReady for Google Play Store upload!")
    except Exception as e:
        print(f"Error: {e}")
        return 1

    return 0

if __name__ == "__main__":
    sys.exit(main())
