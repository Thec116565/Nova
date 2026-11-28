# Deterministic Pixel-Art & Texture Engineering Reference

> **Core Principle**: Draw Minecraft textures deterministically with **code (`scripts/make_texture.py` + Pillow)**, never by shipping raw diffusion model output. Minecraft requires crisp nearest-neighbor pixels, exact power-of-two dimensions (`16×16`, `32×32`), clean RGBA alpha (`0` or `255` on edges), and top-left lighting consistency.

---

## 1. Decision Order for Any Texture Task
1. **Reuse & Port**: If the user provides an older resource pack, mod jar, or vanilla jar, port/copy the existing asset via `scripts/port_assets.py` or `scripts/vanilla_lookup.py`.
2. **Recolor / Edit**: If a matching shape exists in vanilla or the pack (e.g., diamond sword → ruby sword), extract it and run `python scripts/make_texture.py recolor in.png out.png "#e02020"`.
3. **Draw from Scratch (ASCII-Grid Method)**: Design a 16×16 (or 32×32) character grid + hex palette JSON and render via `python scripts/make_texture.py grid spec.json out.png`.

---

## 2. Standard Vanilla-Style Material Palettes (Light from Top-Left)

| Material | Outline (`o`) | Highlight (`h`) | Midtone (`m`) | Shadow (`l`) | Deep Shadow (`d`) |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **Iron / Steel** | `#2b2b33` | `#f2f6fa` | `#b4bfcb` | `#7c8794` | `#525a65` |
| **Gold** | `#4a3410` | `#fff3a8` | `#f2c230` | `#c08a14` | `#875808` |
| **Copper** | `#3b1f12` | `#f0a070` | `#c4673a` | `#8a3f22` | `#5c2612` |
| **Diamond** | `#1b2a4a` | `#a8f0ff` | `#3ec6e8` | `#1a86b5` | `#12587a` |
| **Emerald** | `#0d3b1f` | `#9bf5b4` | `#2fc95c` | `#12803a` | `#0a5224` |
| **Ruby / Crimson** | `#3a0808` | `#ff8a8a` | `#e02020` | `#8f0f0f` | `#590606` |
| **Amethyst** | `#2a1245` | `#e0b8ff` | `#a06ae0` | `#6a3fa8` | `#432370` |
| **Netherite** | `#1c1719` | `#73696d` | `#4c4146` | `#33292d` | `#241c1f` |
| **Oak Wood** | `#3a2610` | `#c8a068` | `#9c7a45` | `#6b5030` | `#4a361e` |
| **Stone** | `#3d3d3d` | `#8b8b8b` | `#7d7d7d` | `#6f6f6f` | `#595959` |
| **Obsidian** | `#0b0714` | `#3a2d5c` | `#1c1530` | `#110b20` | `#080412` |

---

## 3. ASCII-Grid Drawing Workflow
1. Create a JSON specification (`spec.json`) — see [`examples/gem.json`](../examples/gem.json) and [`examples/ore_block.json`](../examples/ore_block.json):
   ```json
   {
     "palette": {
       ".": null,
       "o": "#1b2a4a",
       "h": "#a8f0ff",
       "m": "#3ec6e8",
       "l": "#1a86b5"
     },
     "rows": [
       "................",
       "....oooooooo....",
       "...ohhhmmmmlo...",
       "...16 rows total..."
     ]
   }
   ```
2. Render the 16×16 texture and a 256×256 (16×) visual preview:
   ```bash
   python scripts/make_texture.py grid spec.json out.png
   python scripts/make_texture.py scale out.png preview.png 16
   ```
3. **Inspect `preview.png` using `read_file`**: Verify silhouette readability, top-left highlight placement, seamless tiling (for blocks), and absence of stray pixels. Iterate at most 3 times.

---

## 4. Per-Asset Drawing Rules
- **Items (Tools, Weapons, Gems, Food)**:
  - Transparent background (`.` = `null`), 1px dark outline (`o`) around the exterior silhouette, 1px transparent margin near canvas edges where possible.
  - Weapons/tools orient diagonally from bottom-left (handle) to top-right (head/blade).
- **Blocks (Ores, Bricks, Planks, Terrain)**:
  - **No dark exterior outline**.
  - **Seamless Tiling**: Pixel `(0, y)` must blend smoothly with `(15, y)`, and `(x, 0)` with `(x, 15)`.
  - Ores: Start from the vanilla target stone/deepslate texture and embed 3–5 clusters of 2–5 ore pixels (highlight top-left, shadow bottom-right).
- **Animations (`.png.mcmeta`)**:
  - Stack square frames vertically (`width = W`, `height = W * num_frames`) and generate `<name>.png.mcmeta` via:
    ```bash
    python scripts/make_texture.py animate out.png 2 frame0.png frame1.png frame2.png
    ```
- **GUI / Entity / Armor Sheets**:
  - Never invent UV coordinates. Always extract the target version's vanilla texture with `scripts/vanilla_lookup.py` and modify it while preserving exact pixel dimensions and UV islands.
