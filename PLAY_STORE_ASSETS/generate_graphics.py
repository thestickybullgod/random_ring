#!/usr/bin/env python3
"""Generate Google Play Store graphics for Random Ring."""

from PIL import Image, ImageDraw
import math

# Color palette
PURPLE_BG = (63, 42, 140)  # #FF3F2A8C
WHITE = (255, 255, 255)
YELLOW_DOT = (255, 213, 79)  # #FFFFD54F

def create_app_icon():
    """Create 512x512 app icon (adaptive icon safe zone centered at 256x256, radius 108/2*2.54)."""
    img = Image.new('RGBA', (512, 512), (63, 42, 140, 255))
    draw = ImageDraw.Draw(img)

    center = 256

    # Ring (stroke width ~20)
    ring_radius = 148
    draw.ellipse([center-ring_radius, center-ring_radius,
                  center+ring_radius, center+ring_radius],
                 outline=WHITE, width=20)

    # Bell body
    bell_left = center - 61
    bell_right = center + 61
    bell_top = center - 61
    bell_mid = center - 15
    bell_bottom = center + 61

    # Bell shape
    bell_points = [
        (bell_left, bell_top + 40),  # left side start
        (bell_left, bell_mid),        # bell top left
        (center - 20, bell_top),      # peak left
        (center + 20, bell_top),      # peak right
        (bell_right, bell_mid),       # bell top right
        (bell_right, bell_top + 40),  # right side
        (bell_right - 20, bell_mid + 20),  # bottom right
        (bell_right - 20, bell_mid + 40),  # bottom notch right
        (bell_left + 20, bell_mid + 40),   # bottom notch left
        (bell_left + 20, bell_mid + 20),   # bottom left
    ]

    # Simplified bell
    draw.polygon([
        (bell_left + 10, bell_top + 70),
        (bell_left + 10, bell_mid - 30),
        (center, bell_top),
        (bell_right - 10, bell_mid - 30),
        (bell_right - 10, bell_top + 70),
        (bell_right - 20, bell_top + 90),
        (bell_left + 20, bell_top + 90),
    ], fill=WHITE)

    # Clapper
    draw.ellipse([center - 23, bell_bottom - 30,
                  center + 23, bell_bottom - 10],
                 fill=WHITE)

    # Dice dots (yellow)
    dot1_x, dot1_y = center + 94, center - 90
    dot2_x, dot2_y = center + 120, center - 60
    dot_radius = 15

    draw.ellipse([dot1_x - dot_radius, dot1_y - dot_radius,
                  dot1_x + dot_radius, dot1_y + dot_radius],
                 fill=YELLOW_DOT)
    draw.ellipse([dot2_x - dot_radius, dot2_y - dot_radius,
                  dot2_x + dot_radius, dot2_y + dot_radius],
                 fill=YELLOW_DOT)

    img.save('D:/dev/random-ring/PLAY_STORE_ASSETS/app_icon_512x512.png')
    print("✓ App icon created: app_icon_512x512.png")

def create_feature_graphic():
    """Create 1024x500 feature graphic."""
    img = Image.new('RGB', (1024, 500), PURPLE_BG)
    draw = ImageDraw.Draw(img)

    # Left side: large icon
    center_left = 180
    center_top = 250
    ring_radius = 110

    # Ring
    draw.ellipse([center_left-ring_radius, center_top-ring_radius,
                  center_left+ring_radius, center_top+ring_radius],
                 outline=WHITE, width=16)

    # Bell (simplified for feature)
    bell_height = 140
    bell_width = 80
    draw.polygon([
        (center_left - bell_width//2, center_top - 40),
        (center_left - bell_width//2, center_top + 40),
        (center_left - bell_width//2 + 15, center_top + 50),
        (center_left + bell_width//2 - 15, center_top + 50),
        (center_left + bell_width//2, center_top + 40),
        (center_left + bell_width//2, center_top - 40),
    ], fill=WHITE)

    # Clapper
    draw.ellipse([center_left - 20, center_top + 50,
                  center_left + 20, center_top + 90],
                 fill=WHITE)

    # Dice dots
    draw.ellipse([center_left + 95, center_top - 95,
                  center_left + 125, center_top - 65],
                 fill=YELLOW_DOT)
    draw.ellipse([center_left + 125, center_top - 65,
                  center_left + 155, center_top - 35],
                 fill=YELLOW_DOT)

    # Right side: text (gradient concept)
    text_x = 420
    text_y = 150

    # Try to add text - using basic font
    try:
        # Headline
        draw.text((text_x, text_y),
                 "Every call,\na new part",
                 fill=WHITE)
        draw.text((text_x, text_y + 120),
                 "Pick a song. Shuffle after calls.",
                 fill=(200, 200, 200))
    except:
        # Fallback if font issue
        pass

    img.save('D:/dev/random-ring/PLAY_STORE_ASSETS/feature_graphic_1024x500.png')
    print("✓ Feature graphic created: feature_graphic_1024x500.png")

if __name__ == '__main__':
    create_app_icon()
    create_feature_graphic()
    print("\n✓ All graphics generated successfully!")
