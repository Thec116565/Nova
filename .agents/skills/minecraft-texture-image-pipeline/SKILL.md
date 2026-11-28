---
name: minecraft-texture-image-pipeline
description: Procedural generation and processing of Minecraft resource pack textures (seamless 3D cubemap cosmic skies, 16x/32x PvP items & blocks, colored widgets/icons HUD, particle sheets, low fire, glint, and animated strips) for 1.8.9 and 1.21+. Use when creating or upgrading resource pack visuals.
---

# Minecraft Texture & Image Processing Pipeline

## 1. Seamless 3D Cubemap Skybox (`3×2` OptiFine Net)
- **Target resolution for FPS**: `1536×1024` (`512×512` per face) or `2304×1536` (`768×768` per face). Never use `4K/6K` skyboxes for FPS packs.
- **Verified `3×2` Face Mapping** (`u, v` in `[-1, 1]`, left→right, top→bottom):
  - Top-Left `(0,0)` `-Y`: `(u, -1, -v)`
  - Top-Mid `(1,0)` `+Y`: `(u, +1, +v)`
  - Top-Right `(2,0)` `-Z`: `(-u, -v, -1)`
  - Bottom-Left `(0,1)` `-X`: `(-1, -v, u)`
  - Bottom-Mid `(1,1)` `+Z`: `(u, -v, +1)`
  - Bottom-Right `(2,1)` `+X`: `(+1, -v, -u)`
- **3D Noise & Star Projection**: Evaluate fBm domain-warped 3D noise and project unit-sphere stars directly onto `(dx, dy, dz)` so cube edges have **zero seams** (`mean abs diff < 2.0/255`).
- **OptiFine 1.8.9 `mcpatcher/sky/world0/sky*.properties` Rules**:
  - Use explicit standard hours (`startFadeIn=5:30`, `endFadeIn=6:00`, `startFadeOut=17:50`, `endFadeOut=18:40`; night `18:30`–`5:25`) without `00:00..24:00` wrap ambiguity.
  - Keep high contrast (`#060c24` deep cosmos + vivid nebula/stars) even for daytime skies so Fullbright/Gamma 1000 doesn't wash out the sky.
  - Always verify every `source=./*.png` exists in `world0/`.

## 2. Colored Hotbar, HUD & Sprite-Sheet Coordinates (`1.8.9` vs `1.21+`)
- **`1.8.9` `textures/gui/widgets.png`** (`256×256` base, `512×512` at 2× crisp scale):
  - Hotbar bar: `(0, 0)` → `(182, 22)` (at 2×: `364×44`), slot pitch `20px` (`40px` at 2×).
  - Hotbar selection frame: `(0, 22)` → `(24, 45)` (at 2×: `0,44` → `48,90`).
  - Buttons (`disabled` / `normal` / `hover`): `(0, 46)`, `(0, 66)`, `(0, 86)` × `200×20` (`400×40` at 2×).
- **`1.8.9` `textures/gui/icons.png`** (`256×256` or `512×512` at 2×):
  - Crosshair: `(0, 0)` → `(15, 15)` (`30×30` at 2×).
  - XP bar empty/progress: `(0, 64)`→`(182, 69)` and `(0, 69)`→`(182, 74)`.
  - Combine with `mcpatcher/color.properties` (`text.xpbar=<hex>`) for colored XP level text.
- **`1.21+`**: Slice `widgets.png` and `icons.png` into `textures/gui/sprites/hud/*.png` and `textures/gui/sprites/widget/*.png` with nine-slice `.mcmeta`.

## 3. Effects (`particles.png`, Low Fire, Glint, Water)
- **`1.8.9` `textures/particle/particles.png`** (`256×256`, `16×16` grid of `16×16` tiles):
  - Row `0` (`0..7`): Smoke/Dust puffs (keep translucent & compact for TNT/fireball FPS).
  - Row `3` (`0,1`): Flame & Lava Spark.
  - Row `4` (`1`): **Crit**, (`2`): **Magic Crit / Sharpness** (draw crisp 4-point glowing stars).
  - Row `5` (`0`): Heart.
  - Row `8` (`0..7`): Potion Swirl (pure white grayscale so game tinting applies cleanly).
  - Row `9` (`0..7`): Instant Spell; Row `10` (`0..7`): Firework Spark.
  - Rows `14–15`: Preserve SGA Enchanting Table glyphs.
- **Low Fire**: `16×256` (16 frames of `16×16`), keeping flames within the bottom `5–6px` (`~35%` height) + `.mcmeta`.
- **Smooth Lightweight Water/Portal**: `16×128` (`still`) / `32×256` (`flow`) instead of `1024–4096px` strips to avoid VRAM/atlas bloat.

## 4. Pixel Art & Mipmap Integrity
- Always ensure solid diagonal blades (fill neighboring diagonal pixels so no checkerboard holes appear).
- Prefer crisp `32×32` shaded swords/bows (or clean `16×16` PvP icons) over noisy upscales.
- Keep all static `blocks/` and `items/` textures strictly power-of-2 (`16×16`, `32×32`) so Minecraft never drops mipmap levels (`4 -> 2`).
