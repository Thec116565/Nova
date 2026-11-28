# Minecraft Java Version Facts, Toolchains & `pack_format` Reference

> **Ground-Truth Rule**: Version numbers and formats evolve rapidly. Always verify versions newer than the table below via official sources or the target version's `<version>.jar`.

## 1. Version Schemes: `1.x` vs. `26.x` (Year-Based)
- **Legacy & Modern `1.x` Series**: Ended at **1.21.11** (released Dec 2025).
- **Year-Based `YY.D.H` Series (2026+)**: Started with **26.1** (24 Mar 2026), **26.1.1**, **26.1.2** (9 Apr 2026), **26.2** (16 Jun 2026), **26.3** (Sep 2026+).
- **Unobfuscated Milestone (`26.1+`)**:
  - Starting in **26.1**, Minecraft Java Edition is **completely unobfuscated**. Mojang's official class, method, and field names are shipped directly in the binary.
  - **Fabric (`26.1+`)**:
    - Requires **Java 25**, **Gradle ≥ 9.4**, **Loom ≥ 1.15**.
    - Use plugin ID `net.fabricmc.fabric-loom` (NOT `fabric-loom` or `fabric-loom-remap`).
    - Remove the `mappings` dependency block completely.
    - Replace `modImplementation` / `modCompileOnly` / `modApi` with standard `implementation` / `compileOnly` / `api`.
    - Replace `remapJar` task references with `jar`.
    - **Yarn is discontinued for 26.x**: Migrate Yarn → Mojang mappings on **1.21.11** first (`gradlew migrateMappings`), commit, and then upgrade to 26.x.
    - Fabric API mod ID is strictly `fabric-api` (legacy alias `fabric` was removed).
  - **NeoForge (`26.1+`)**:
    - Version numbering: `26.1.0.N[-beta]` (matches MC version).
    - Use **ModDevGradle** (`net.neoforged.moddev`, `2.0.141+`), **Gradle ≥ 9.1**, **Java 25**.
    - Remove Parchment mapping blocks (no longer needed).
  - **Binary Incompatibility**: No mod JAR compiled for `≤ 1.21.11` can load on `26.x`.

---

## 2. Java Version & Class File Major Version Matrix

| Minecraft Version Range | Required Java | Class Major Version (`Java + 44`) | Typical Gradle Range |
| :--- | :---: | :---: | :---: |
| **1.6.1 – 1.16.5** (incl. **1.8.9**, **1.12.2**) | **Java 8** | `52` | Gradle 4.x – 7.x (FG 2.x–5.x) |
| **1.17 – 1.17.1** | **Java 16** | `60` | Gradle 7.x |
| **1.18 – 1.20.4** | **Java 17** | `61` | Gradle 7.4 – 8.6 |
| **1.20.5 – 1.21.11** | **Java 21** | `65` | Gradle 8.8 – 8.12 |
| **26.1+** | **Java 25** | `69` | Gradle 9.1 – 9.4+ |

---

## 3. Complete Resource Pack `pack_format` Table (`pack.mcmeta`)

| Minecraft Version | `pack_format` | Major Architectural / Asset Breaking Changes |
| :--- | :---: | :--- |
| **1.6.1 – 1.8.9** | `1` | `textures/blocks/`, `textures/items/`, `en_US.lang`, numeric metadata, `mcpatcher/`, 1.8 model `"display"` rotations |
| **1.9 – 1.10.2** | `2` | Off-hand slot, revamped item model `"display"` transforms (`item/handheld` introduced) |
| **1.11 – 1.12.2** | `3` | Strict lowercase file paths enforced (`pack_format: 3`); beds become 3D block entities (1.12) |
| **1.13 – 1.14.4** | `4` | **The Flattening**: `blocks/` → `block/`, `items/` → `item/`, massive ID renames, `.lang` → `.json` (`en_us.json`), particles split (1.14) |
| **1.15 – 1.16.1** | `5` | New rendering engine (Blaze3D); chest texture UV flipped; Zombie Pigman → Zombified Piglin (1.16) |
| **1.16.2 – 1.16.5** | `6` | Piglin Brutes, experimental worldgen |
| **1.17 – 1.17.1** | `7` | OpenGL 3.2 Core Profile shaders (`assets/minecraft/shaders/core/`); legacy `program/` shaders broken |
| **1.18 – 1.18.2** | `8` | GUI sprite adjustments, world height expansion |
| **1.19 – 1.19.2** | `9` | Mangrove, Warden, new sound events |
| **1.19.3** | `12` | **Custom Atlas Configurations** (`assets/<ns>/atlases/blocks.json`); textures outside standard folders must be declared |
| **1.19.4** | `13` | Cherry grove, armor trim foundations |
| **1.20 – 1.20.1** | `15` | Armor trims, calibrated sculk sensors |
| **1.20.2** | `18` | **GUI Atlas Split**: `widgets.png`, `icons.png`, `bars.png` split into individual sprites in `textures/gui/sprites/` with 9-slice `.mcmeta` |
| **1.20.3 – 1.20.4** | `22` | `grass` renamed to `short_grass` (block, item, texture, model); Bat & Breeze model rewrites |
| **1.20.5 – 1.20.6** | `32` | **Item Data Components** replace NBT (`custom_model_data`, `custom_data`); wolf variants |
| **1.21 – 1.21.1** | `34` | **Singular Data Folders** (`recipe/`, `loot_table/`, `advancement/`, `function/`, `structure/`, `tags/item/`, `tags/block/`) |
| **1.21.2 – 1.21.3** | `42` | **Equipment Asset Definitions** (`assets/<ns>/equipment/<id>.json`) for armor/elytra/wolf armor |
| **1.21.4** | `46` | **Client Item Model Definitions** (`assets/<ns>/items/<id>.json`) replace `"overrides"` in `models/item/*.json` |
| **1.21.5** | `55` | Spring drop updates, mob variant components |
| **1.21.6** | `63` | Summer drop updates |
| **1.21.7 – 1.21.8** | `64` | Minor asset format refinements |
| **1.21.9 – 1.21.10** | `69` | **`min_format` / `max_format`** introduced in `pack.mcmeta` |
| **1.21.11** | `75` | **Final 1.x release**; equipment textures standardized under `assets/minecraft/textures/entity/equipment/humanoid/` and `humanoid_leggings/` |
| **26.1 – 26.1.2** | `84` | First year-based unobfuscated release; villager trades data-driven |
| **26.2** | `88` | 26.2 drop |
| **26.3+** | *Verify* | Look up on `https://minecraft.wiki/w/Pack_format` |

> **Note**: Data packs use a separate `pack_format` numbering progression (e.g., 1.21 = 48, 1.21.4 = 61). Always check `minecraft.wiki/w/Pack_format#Data_Packs` when packaging data packs.

### `pack.mcmeta` Syntax by Era
- **Legacy (`1.8.9` – `1.20.1`)**:
  ```json
  {
    "pack": {
      "pack_format": 1,
      "description": "My Resource Pack"
    }
  }
  ```
- **Multi-Version (`1.20.2` – `1.21.8`)**:
  ```json
  {
    "pack": {
      "pack_format": 46,
      "supported_formats": { "min_inclusive": 34, "max_inclusive": 75 },
      "description": "Compatible 1.21 - 1.21.11 Pack"
    }
  }
  ```
- **Modern (`1.21.9` – `1.21.11` – `26.x`)**:
  ```json
  {
    "pack": {
      "pack_format": 75,
      "min_format": 75,
      "max_format": 75,
      "description": "1.21.11 Resource Pack"
    }
  }
  ```
  *(Including `pack_format` alongside `min_format`/`max_format` ensures backward compatibility with third-party tools and older loaders.)*

---

## 4. Authoritative Lookup Sources
1. **Target Version Vanilla `.jar`**: Ground truth for all `assets/minecraft/` and `data/minecraft/` schemas (`python scripts/vanilla_lookup.py <version.jar> list ...`).
2. **Minecraft Wiki**: `https://minecraft.wiki/w/Pack_format` & `https://minecraft.wiki/w/Java_Edition_version_history`
3. **Fabric Documentation**: `https://docs.fabricmc.net/develop/porting`
4. **NeoForged Migration Primers**: `https://neoforged.net` (search "Mod Migration Primer")
5. **Mojang Version Manifest**: `https://piston-meta.mojang.com/mc/game/version_manifest_v2.json`
