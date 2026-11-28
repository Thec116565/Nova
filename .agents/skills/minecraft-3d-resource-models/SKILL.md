---
name: minecraft-3d-resource-models
description: Design and validate 3D JSON item/block models, Blockbench (.bbmodel) exports, voxel-to-JSON geometry, and 1.8.9/1.21+ display transforms for Minecraft Resource Packs. Use when creating or optimizing 3D items, swords, hats, blocks, or CustomModelData models.
---

# Minecraft 3D Resource Pack Modeling Skill

## 1. Coordinate & Geometry Rules (Vanilla & OptiFine)
- **Model space**: `[0, 0, 0]` to `[16, 16, 16]` (units = 1/16 block). Elements may extend slightly (`-16` to `32`) in vanilla 1.8.9–1.21+, though keeping within `[-8, 24]` prevents frustum clipping.
- **Element rotation constraints**:
  - Single-axis rotation only (`"axis": "x" | "y" | "z"`).
  - Angle MUST be one of `[-45, -22.5, 0, 22.5, 45]` (unless using custom mod loaders).
  - Always specify `"origin": [x, y, z]` explicitly.
- **UV Precision**:
  - `uv` coordinates `[u1, v1, u2, v2]` always span `0..16` regardless of texture resolution (`16x16`, `32x32`, `64x64`).
  - Snap `uv` coordinates to pixel grid multiples (`16 / texture_size`) to prevent texture bleeding and shimmering.
  - Explicitly omit hidden interior faces (do not define faces pressed flush against opaque neighboring cubes) to cut quad count and boost FPS.

## 2. Version-Specific `display` Transforms
- **Minecraft 1.8.9 (`pack_format: 1`)**:
  - Uses `"thirdperson"`, `"firstperson"`, `"gui"`, `"head"`, `"ground"`, `"fixed"` inside `"display"`.
  - Short-sword PvP transform example (`models/item/*_sword.json`):
    - `"firstperson"`: `rotation: [0, -135, 25]`, `translation: [0, 4, 2]`, `scale: [1.5, 1.5, 1.5]`
    - `"thirdperson"`: `rotation: [0, 90, -35]`, `translation: [0, 1.25, -3.5]`, `scale: [0.85, 0.85, 0.85]`
- **Minecraft 1.9 – 1.21.11 (`pack_format: 2..75+`)**:
  - Splits into `"thirdperson_righthand"`, `"thirdperson_lefthand"`, `"firstperson_righthand"`, `"firstperson_lefthand"`, `"gui"`, `"ground"`, `"head"`, `"fixed"`.
  - For 1.21.4+, item model selectors live in `assets/minecraft/items/<id>.json` (`model` / `range_dispatch` / `select`) pointing to `assets/minecraft/models/item/...`.

## 3. Procedural 3D Voxel-to-JSON Workflow (Python)
1. Define voxel grid (e.g., `16×16×16` or `32×32×32`) or greedy-merged cuboids in Python (`from: [x1,y1,z1]`, `to: [x2,y2,z2]`).
2. **Greedy-merge adjacent same-color voxels** into minimal boxes before exporting JSON elements.
3. Enforce **FPS element budget**: target `<= 80` elements for held PvP items/tools and `<= 160` elements for special 3D cosmetics/hats; never exceed `250` elements in a single model.
4. Map palette swatches onto a clean power-of-2 texture atlas (`16×16` or `32×32` PNG) and compute exact `[u1, v1, u2, v2]` per face.
5. Set `"ambientocclusion": false` only when intentional glowing/unshaded look is needed; keep `"shade": true` on elements for crisp 3D depth.

## 4. Verification Checklist
- Validate every `.json` file parses with `json.load()` (zero trailing commas or comments).
- Verify every `"textures"` entry resolves to an existing `.png` inside `assets/minecraft/textures/`.
- Verify rotation angles are strictly in `{-45, -22.5, 0, 22.5, 45}`.
- Verify `display` keys match target Minecraft version (`1.8.9` vs `1.21+`).
