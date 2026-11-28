"""Generate crisp multi-resolution Windows .ico and PNG brand emblem for NovaLauncher."""
from __future__ import annotations

import math
from pathlib import Path
from PIL import Image, ImageDraw


def _hex_points(cx: float, cy: float, radius: float, rotation_deg: float = -90.0) -> list[tuple[float, float]]:
    pts = []
    for i in range(6):
        angle = math.radians(rotation_deg + i * 60.0)
        pts.append((cx + radius * math.cos(angle), cy + radius * math.sin(angle)))
    return pts


def render_nova_icon(size: int = 512) -> Image.Image:
    """Render high-craft NovaLauncher emblem (dark obsidian hex + cyan/violet crystal core + 'N' prism)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    cx = cy = size / 2.0

    # Subtle outer cyan ambient glow
    for step in range(8, 0, -1):
        alpha = int(12 * (9 - step))
        r = size * (0.44 + step * 0.008)
        draw.polygon(_hex_points(cx, cy, r), fill=(56, 189, 248, min(alpha, 45)))

    # Outer metallic border ring (sky cyan -> indigo accent)
    outer_pts = _hex_points(cx, cy, size * 0.46)
    draw.polygon(outer_pts, fill=(17, 25, 39, 255), outline=(56, 189, 248, 255))

    # Thicker outer glowing stroke
    stroke_w = max(2, int(size * 0.032))
    draw.line(outer_pts + [outer_pts[0]], fill=(56, 189, 248, 255), width=stroke_w, joint="curve")

    # Inner dark obsidian body
    inner_pts = _hex_points(cx, cy, size * 0.40)
    draw.polygon(inner_pts, fill=(11, 14, 20, 255))

    # Inner faceted top-left highlight & bottom-right shadow
    top_facet = [
        inner_pts[0],
        inner_pts[1],
        (cx, cy),
        inner_pts[5],
    ]
    draw.polygon(top_facet, fill=(20, 30, 48, 210))

    bottom_facet = [
        inner_pts[2],
        inner_pts[3],
        inner_pts[4],
        (cx, cy),
    ]
    draw.polygon(bottom_facet, fill=(8, 11, 17, 230))

    # Stylized stylized 'N' / star-core emblem in cyan & violet-blue
    pad_x = size * 0.165
    pad_top = size * 0.255
    pad_bot = size * 0.745
    bar_w = size * 0.072

    left_x0 = cx - pad_x
    left_x1 = left_x0 + bar_w
    right_x1 = cx + pad_x
    right_x0 = right_x1 - bar_w

    # Left pillar (electric cyan)
    draw.rounded_rectangle(
        [left_x0, pad_top, left_x1, pad_bot],
        radius=size * 0.025,
        fill=(56, 189, 248, 255),
    )
    # Right pillar (deep violet/sky gradient look)
    draw.rounded_rectangle(
        [right_x0, pad_top, right_x1, pad_bot],
        radius=size * 0.025,
        fill=(129, 140, 248, 255),
    )
    # Diagonal prism slash connecting top-left to bottom-right
    diag_poly = [
        (left_x0 + bar_w * 0.15, pad_top + size * 0.015),
        (left_x1 + bar_w * 0.35, pad_top + size * 0.015),
        (right_x1 - bar_w * 0.15, pad_bot - size * 0.015),
        (right_x0 - bar_w * 0.35, pad_bot - size * 0.015),
    ]
    draw.polygon(diag_poly, fill=(224, 242, 254, 255))

    # Crisp center spark diamond
    d_r = size * 0.048
    spark = [(cx, cy - d_r), (cx + d_r * 0.85, cy), (cx, cy + d_r), (cx - d_r * 0.85, cy)]
    draw.polygon(spark, fill=(56, 189, 248, 255))

    return img


def generate_icons(static_dir: Path | None = None) -> tuple[Path, Path]:
    if static_dir is None:
        static_dir = Path(__file__).resolve().parent / "static"
    static_dir.mkdir(parents=True, exist_ok=True)

    master = render_nova_icon(512)
    ico_path = static_dir / "nova_icon.ico"
    png_path = static_dir / "nova_icon.png"

    sizes = [(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)]
    master.save(str(ico_path), format="ICO", sizes=sizes)
    master.resize((128, 128), Image.Resampling.LANCZOS).save(str(png_path), format="PNG")
    return ico_path, png_path


if __name__ == "__main__":
    ico, png = generate_icons()
    print(f"Generated: {ico} ({ico.stat().st_size} bytes)")
    print(f"Generated: {png} ({png.stat().st_size} bytes)")
