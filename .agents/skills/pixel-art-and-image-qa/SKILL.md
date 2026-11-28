---
name: pixel-art-and-image-qa
description: Image processing quality assurance for Minecraft textures, GUI sprites, skyboxes, and pixel art (resampling selection, alpha-halo prevention, power-of-2 enforcement, cubemap seam continuity, and automated pre-package verification). Use before finalizing any resource pack or generated texture.
---

# Pixel Art & Resource Pack Image QA Skill

## 1. Resampling Rules (Never Blur Pixel Art)
- **Pixel art (`16×16`, `32×32`, `widgets.png`, `icons.png`, pixel fonts)**: ALWAYS use `Image.NEAREST` when scaling up/down by integer factors. Never use `BICUBIC` or `LANCZOS` on hard-edged pixel sprites (causes blurry outlines and alpha halos).
- **Smooth / high-res artwork (skyboxes, anime sky cutouts, paintings, large `pack.png` emblems)**: Use `Image.LANCZOS` for crisp downscaling.
- **Alpha Halo Prevention**: When resizing RGBA images with `LANCZOS`, premultiply RGB by alpha before resizing and un-premultiply afterward (or clamp transparent-edge colors) to eliminate dark/white fringes around glowing stars and character cutouts.

## 2. Automated Pre-Packaging QA Gate
Run a Python verification pass on the final `.zip` before delivering to the user:
1. **Archive Hygiene**: Reject `.DS_Store`, `Thumbs.db`, `desktop.ini`, `._*`, `- Copy`, `- kopie`.
2. **Metadata & JSON**: Parse `pack.mcmeta`, every `.json`, and every `.mcmeta` with `json.loads()` (note: Minecraft `.mcmeta` files cannot contain `//` comments).
3. **Power-of-2 & Size Guard**:
   - Every static (`width == height`) PNG in `textures/blocks/` and `textures/items/` must have `width & (width - 1) == 0` (fixes mipmap drop warnings).
   - Non-sky PNGs should be `<= 512×512` for FPS-friendly atlas sizing.
4. **Sky Integrity**: Every `source=` inside `sky/world0/*.properties` must resolve to an existing `.png` inside the zip, and `3×2` cubemap opposite edges must have low color discontinuity (`mean abs diff < 3.0` on procedural layers).
5. **Visual Inspection**: Export preview renders of modified `widgets.png`, `icons.png`, `particles.png`, key swords/bows, and skyboxes, and inspect them directly via `read_file` before reporting completion.
