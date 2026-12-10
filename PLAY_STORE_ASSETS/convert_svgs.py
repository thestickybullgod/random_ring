#!/usr/bin/env python3
"""Convert SVG graphics to PNG for Google Play Store."""

import subprocess
import sys
from pathlib import Path

# Try different conversion methods

def convert_with_inkscape(svg_path, output_path, width, height):
    """Convert SVG to PNG using Inkscape."""
    try:
        cmd = [
            "inkscape",
            f"-w={width}",
            f"-h={height}",
            str(svg_path),
            "-o", str(output_path)
        ]
        result = subprocess.run(cmd, capture_output=True, text=True, timeout=30)
        return result.returncode == 0
    except (FileNotFoundError, subprocess.TimeoutExpired):
        return False

def convert_with_cairosvg(svg_path, output_path, width, height):
    """Convert SVG to PNG using cairosvg."""
    try:
        import cairosvg
        cairosvg.svg2png(url=str(svg_path), write_to=str(output_path),
                         output_width=width, output_height=height)
        return True
    except ImportError:
        return False
    except Exception as e:
        print(f"  cairosvg error: {e}")
        return False

def convert_with_svglib(svg_path, output_path, width, height):
    """Convert SVG to PNG using svglib + reportlab."""
    try:
        from svglib.svglib import svg2rlg
        from reportlab.graphics import renderPM

        drawing = svg2rlg(str(svg_path))
        if drawing:
            drawing.width = width
            drawing.height = height
            renderPM.drawToFile(drawing, str(output_path), fmt="PNG")
            return True
        return False
    except ImportError:
        return False
    except Exception as e:
        print(f"  svglib error: {e}")
        return False

def convert_svg_to_png(svg_path, output_path, width, height):
    """Convert SVG to PNG using available method."""
    output_path = Path(output_path)

    # Try methods in order of preference
    methods = [
        ("Inkscape", lambda: convert_with_inkscape(svg_path, output_path, width, height)),
        ("cairosvg", lambda: convert_with_cairosvg(svg_path, output_path, width, height)),
        ("svglib", lambda: convert_with_svglib(svg_path, output_path, width, height)),
    ]

    for method_name, method_func in methods:
        print(f"  Trying {method_name}...", end=" ", flush=True)
        try:
            if method_func():
                if output_path.exists():
                    size_kb = output_path.stat().st_size / 1024
                    print(f"OK ({size_kb:.1f} KB)")
                    return True
        except Exception as e:
            print(f"failed ({e})")
            continue

    return False

def main():
    base_dir = Path("d:/dev/random-ring/PLAY_STORE_ASSETS")

    conversions = [
        ("app_icon.svg", "app_icon_512x512.png", 512, 512),
        ("feature_graphic.svg", "feature_graphic_1024x500.png", 1024, 500),
    ]

    print("Converting SVG graphics to PNG for Google Play Store\n")
    print("=" * 60)

    success_count = 0
    for svg_name, png_name, width, height in conversions:
        svg_path = base_dir / svg_name
        png_path = base_dir / png_name

        if not svg_path.exists():
            print(f"[x] {svg_name}: file not found")
            continue

        print(f"\n[*] Converting {svg_name} ({width}x{height})...")
        if convert_svg_to_png(svg_path, png_path, width, height):
            success_count += 1
            print(f"    -> {png_name}")
        else:
            print(f"[!] Failed to convert {svg_name}")
            print(f"    Manual conversion needed: online tool or Inkscape")

    print("\n" + "=" * 60)
    if success_count == len(conversions):
        print(f"OK All {success_count} graphics converted successfully!")
    elif success_count > 0:
        print(f"Partial success: {success_count}/{len(conversions)} converted")
        print("Note: Some may need manual conversion using an online tool")
    else:
        print("No automatic conversion method available")
        print("\nPlease use an online tool or install Inkscape:")
        print("  Inkscape: https://inkscape.org/")
        print("  Online: https://cloudconvert.com/ or https://convertio.co/")

if __name__ == "__main__":
    main()
