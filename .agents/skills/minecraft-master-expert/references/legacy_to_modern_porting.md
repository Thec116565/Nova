# Comprehensive Cross-Era Porting Guide (1.8.9 → 1.21.11 → 26.x)

This reference covers the complete pipeline for porting **Resource Packs** and **Mod Assets** across major architectural boundaries, especially direct jumps from **1.8.9 (`pack_format: 1`) to 1.21.11 (`pack_format: 75`) or 26.x (`pack_format: 84+`)**.

---

## 1. Archive Sanitization & Structural Normalization
1. **Unwrap Nested Root Folders**: If an archive contains `MyPack/MyPack/pack.mcmeta`, hoist contents so `pack.mcmeta` and `assets/` are at the root.
2. **Purge OS & Editor Junk**: Remove `.DS_Store`, `Thumbs.db`, `desktop.ini`, `__MACOSX/`, and AppleDouble `._*` files.
3. **Deduplicate Root `sounds.json`**: Many 1.8 packs accidentally ship a copy of `sounds.json` at the zip root alongside `assets/minecraft/sounds.json`. Delete the root copy.
4. **Strict Lowercase Enforcement (1.11+)**: Rename all directories and filenames under `assets/` and `data/` to lowercase `[a-z0-9_.-]`.

---

## 2. Blocks & Items Conversion (1.8.9 → 1.13 Flattening → 1.21.11)

### Folder Renames
- `assets/<ns>/textures/blocks/` → `assets/<ns>/textures/block/`
- `assets/<ns>/textures/items/` → `assets/<ns>/textures/item/`

### Systematic Stem Mapping Rules (1.8.9 → 1.21.11)
1. **Color Normalization**: Replace `silver` → `light_gray` everywhere (`wool_colored_silver` → `light_gray_wool`).
2. **Wood Normalization**: Replace `big_oak` → `dark_oak` and `wood` → `oak` (for doors/trapdoors) or `wooden` (for tools/weapons).
3. **Prefix-to-Suffix Reversals**:
   - `planks_<wood>` → `<wood>_planks`
   - `log_<wood>` → `<wood>_log` (`log_<wood>_top` → `<wood>_log_top`)
   - `leaves_<wood>` → `<wood>_leaves`
   - `sapling_<wood>` → `<wood>_sapling`
   - `wool_colored_<color>` → `<color>_wool`
   - `glass_<color>` → `<color>_stained_glass`
   - `glass_pane_top_<color>` → `<color>_stained_glass_pane_top`
   - `hardened_clay_stained_<color>` → `<color>_terracotta` (`hardened_clay` → `terracotta`)
   - `door_<wood>_lower` → `<wood>_door_bottom` | `door_<wood>_upper` → `<wood>_door_top`
   - `dye_powder_<color>` → corresponding 1.14+ dye (`dye_powder_black` → `ink_sac`, `dye_powder_white` → `bone_meal`, `dye_powder_blue` → `lapis_lazuli`, `dye_powder_brown` → `cocoa_beans`, `dye_powder_red` → `red_dye`, `dye_powder_green` → `green_dye`, `dye_powder_yellow` → `yellow_dye`, `dye_powder_silver` → `light_gray_dye`, etc.)
4. **High-Frequency Exact Block Renames**:
   - `grass_top` → `grass_block_top`, `grass_side` → `grass_block_side`, `grass_side_overlay` → `grass_block_side_overlay`, `grass_side_snowed` → `grass_block_snow`
   - `tallgrass` → `grass` (1.13–1.20.2) → **`short_grass`** (**1.20.3+ / 1.21.11**)
   - `double_plant_grass_bottom/top` → `tall_grass_bottom/top`
   - `stone_andesite` → `andesite`, `stone_andesite_smooth` → `polished_andesite` (same for `diorite`, `granite`)
   - `stonebrick` → `stone_bricks`, `stonebrick_mossy` → `mossy_stone_bricks`, `stonebrick_cracked` → `cracked_stone_bricks`, `stonebrick_carved` → `chiseled_stone_bricks`
   - `cobblestone_mossy` → `mossy_cobblestone`, `brick` → `bricks`, `netherbrick` → `nether_bricks`
   - `sandstone_normal` → `sandstone`, `sandstone_smooth` → `cut_sandstone`, `sandstone_carved` → `chiseled_sandstone` (same for `red_sandstone_*`)
   - `stone_slab_top` → `smooth_stone`, `stone_slab_side` → `smooth_stone_slab_side`
   - `furnace_front_off` → `furnace_front`, `comparator_off` → `comparator`, `dispenser_front_horizontal` → `dispenser_front`, `dropper_front_horizontal` → `dropper_front`
   - `farmland_dry` → `farmland`, `farmland_wet` → `farmland_moist`
   - `fire_layer_0/1` → `fire_0/1`, `torch_on` → `torch`, `redstone_torch_on` → `redstone_torch`
   - `noteblock` → `note_block`, `web` → `cobweb`, `reeds` → `sugar_cane`, `waterlily` → `lily_pad`, `mob_spawner` → `spawner`, `sponge_wet` → `wet_sponge`, `trapdoor` → `oak_trapdoor`
   - `anvil_top_damaged_0/1/2` → `anvil_top`, `chipped_anvil_top`, `damaged_anvil_top`
   - `rail_normal` → `rail`, `rail_golden` → `powered_rail`, `rail_Golden_powered` → `powered_rail_on`, `rail_detector` → `detector_rail`, `rail_activator` → `activator_rail`
5. **High-Frequency Exact Item Renames**:
   - `wood_<tool>` → `wooden_<tool>` (`sword`, `pickaxe`, `axe`, `shovel`, `hoe`)
   - `gold_<tool/armor>` → `golden_<tool/armor>` (`sword`, `pickaxe`, `axe`, `shovel`, `hoe`, `helmet`, `chestplate`, `leggings`, `boots`, `apple`, `carrot`, `horse_armor`)
   - `potion_bottle_drinkable` → `potion`, `potion_bottle_splash` → `splash_potion`, `potion_bottle_empty` → `glass_bottle`
   - `bucket_empty` → `bucket`, `bucket_water` → `water_bucket`, `bucket_lava` → `lava_bucket`, `bucket_milk` → `milk_bucket`
   - `fish_cod_raw/cooked` → `cod`/`cooked_cod`, `fish_salmon_raw/cooked` → `salmon`/`cooked_salmon`, `fish_clownfish_raw` → `tropical_fish`, `fish_pufferfish_raw` → `pufferfish`
   - `beef_raw/cooked` → `beef`/`cooked_beef`, `porkchop_raw/cooked` → `porkchop`/`cooked_porkchop`, `chicken_raw/cooked` → `chicken`/`cooked_chicken`, `mutton_raw/cooked` → `mutton`/`cooked_mutton`, `rabbit_raw/cooked` → `rabbit`/`cooked_rabbit`
   - `potato_baked` → `baked_potato`, `potato_poisonous` → `poisonous_potato`, `melon` → `melon_slice`, `melon_speckled` → `glistering_melon_slice`
   - `slimeball` → `slime_ball`, `redstone_dust` → `redstone`, `fireball` → `fire_charge`, `fireworks` → `firework_rocket`, `fireworks_charge` → `firework_star`, `book_normal` → `book`, `book_writable` → `writable_book`, `book_written` → `written_book`, `book_enchanted` → `enchanted_book`, `record_*` → `music_disc_*`

---

## 3. Block & Item Models + 1.21.4+ Client Item Definitions (`items/<id>.json`)

1. **1.8 `"display"` Transform Removal on Handheld Items**:
   - In 1.8.9, `models/item/diamond_sword.json` (and other tools/weapons) used `parent: "builtin/generated"` with hardcoded `"display": {"thirdperson": {...}, "firstperson": {...}}` rotations.
   - In 1.9+, `minecraft:item/handheld` provides the standard rotations, and 1.8 `"thirdperson"`/`"firstperson"` keys were replaced by `"thirdperson_righthand"`, `"firstperson_righthand"`, etc.
   - **Fix**: When porting a 1.8 sword/tool model whose only purpose is standard handheld rendering, set `"parent": "minecraft:item/handheld"`, update `"textures": {"layer0": "minecraft:item/<name>"}`, and **remove the legacy 1.8 `"display"` block** (unless it is a custom 3D voxel model with `"elements"`).
2. **Legacy 3D/Block Replacements**:
   - **Beds**: In 1.8, beds used block models (`bed_head.json`, `bed_foot.json`) and item texture `textures/items/bed.png`. Since 1.12, beds are block-entity rendered (`textures/entity/bed/*.png`). Drop `bed_head.json` and `bed_foot.json`.
3. **1.21.4+ Client Item Model Definitions (`assets/<ns>/items/<id>.json`)**:
   - Starting in **1.21.4 (`pack_format: 46`)**, the game looks up item models via `assets/<ns>/items/<id>.json` instead of `models/item/<id>.json`'s `"overrides"` array.
   - Standard item definition:
     ```json
     {
       "model": {
         "type": "minecraft:model",
         "model": "minecraft:item/diamond_sword"
       }
     }
     ```
   - Bow pulling example (1.21.4+ `condition` + `range_dispatch` replacing legacy `"overrides"`):
     ```json
     {
       "model": {
         "type": "minecraft:condition",
         "property": "minecraft:using_item",
         "on_false": { "type": "minecraft:model", "model": "minecraft:item/bow" },
         "on_true": {
           "type": "minecraft:range_dispatch",
           "property": "minecraft:use_duration",
           "scale": 0.05,
           "entries": [
             { "threshold": 0.65, "model": { "type": "minecraft:model", "model": "minecraft:item/bow_pulling_1" } },
             { "threshold": 0.9, "model": { "type": "minecraft:model", "model": "minecraft:item/bow_pulling_2" } }
           ],
           "fallback": { "type": "minecraft:model", "model": "minecraft:item/bow_pulling_0" }
         }
       }
     }
     ```

---

## 4. Armor & Equipment Migration (1.8.9 → 1.21.2 → 1.21.11)
- In **1.8.9 – 1.21.1**, armor layer textures lived at:
  - `assets/minecraft/textures/models/armor/<material>_layer_1.png` (helmet, chestplate, boots)
  - `assets/minecraft/textures/models/armor/<material>_layer_2.png` (leggings)
- In **1.21.2+ and 1.21.11 (`pack_format: 75`)**, they moved to:
  - `assets/minecraft/textures/entity/equipment/humanoid/<material>.png`
  - `assets/minecraft/textures/entity/equipment/humanoid_leggings/<material>.png`
- Verify that the texture aspect ratio matches vanilla (`64×32` or a power-of-two multiple like `128×64`, `256×128`).
- Remove the empty `assets/minecraft/textures/models/armor/` directory after migration.

---

## 5. Entities & UV Compatibility Guardrails (1.8.9 → 1.21.11)
- **Safe Direct Renames** (UV unchanged, validate aspect ratio + power-of-two width against target jar):
  - `entity/snowman.png` → `entity/snow_golem.png`
  - `entity/sheep/sheep_fur.png` → `entity/sheep/sheep_wool.png`
  - `entity/endercrystal/endercrystal.png` → `entity/end_crystal/end_crystal.png`
  - `entity/endercrystal/endercrystal_beam.png` → `entity/end_crystal/end_crystal_beam.png`
  - `entity/arrow.png` → `entity/projectiles/arrow.png`
  - `entity/squid.png` → `entity/squid/squid.png`
  - `entity/iron_golem.png` → `entity/iron_golem/iron_golem.png`
- **Quarantine List (UV / Geometry Changed Since 1.8.9 — Move to `needs_manual/`)**:
  - `zombie_pigman.png` / `pigzombie.png` (1.16 replaced Zombie model with Piglin model — UVs are incompatible!)
  - `chest/*` (1.15 flipped chest UV coordinates upside-down)
  - `bed/*`, `villager/*`, `zombie/zombie_villager*`, `signs/*`, `banner/*`, `boat/*`, `horse/*`, `cat/*`, `ocelot/*` (models/layers restructured between 1.9 and 1.14).

---

## 6. GUI & Particle Slicing (1.8.9 → 1.20.2+ / 1.21.11)

### A. Slicing `widgets.png` and `icons.png` into `gui/sprites/` (1.20.2+)
In 1.20.2 (`pack_format: 18+`), `textures/gui/widgets.png` and `textures/gui/icons.png` were split into individual sprite files under `assets/minecraft/textures/gui/sprites/`.
For any 256×256 base sheet (multiply coordinates by `img.width / 256.0` for HD 512×512 / 1024×1024 packs):
- **From `widgets.png`**:
  - `gui/sprites/hud/hotbar.png`: `(0, 0, 182, 22)`
  - `gui/sprites/hud/hotbar_selection.png`: `(0, 22, 24, 45)` (note: 24×23 in 1.20.2+)
  - `gui/sprites/widget/button_disabled.png`: `(0, 46, 200, 66)` + 9-slice `.png.mcmeta`
  - `gui/sprites/widget/button.png`: `(0, 66, 200, 86)` + 9-slice `.png.mcmeta`
  - `gui/sprites/widget/button_highlighted.png`: `(0, 86, 200, 106)` + 9-slice `.png.mcmeta`
- **From `icons.png`**:
  - `gui/sprites/hud/crosshair.png`: `(0, 0, 15, 15)`
  - `gui/sprites/hud/heart/container.png`: `(16, 0, 25, 9)`
  - `gui/sprites/hud/heart/full.png`: `(52, 0, 61, 9)`
  - `gui/sprites/hud/heart/half.png`: `(61, 0, 70, 9)`
  - `gui/sprites/hud/armor_empty.png`: `(16, 9, 25, 18)`
  - `gui/sprites/hud/armor_half.png`: `(25, 9, 34, 18)`
  - `gui/sprites/hud/armor_full.png`: `(34, 9, 43, 18)`
  - `gui/sprites/hud/air.png`: `(16, 18, 25, 27)`
  - `gui/sprites/hud/air_bursting.png`: `(25, 18, 34, 27)`
  - `gui/sprites/hud/food_empty.png`: `(16, 27, 25, 36)`
  - `gui/sprites/hud/food_full.png`: `(52, 27, 61, 36)`
  - `gui/sprites/hud/food_half.png`: `(61, 27, 70, 36)`
  - `gui/sprites/hud/experience_bar_background.png`: `(0, 64, 182, 69)`
  - `gui/sprites/hud/experience_bar_progress.png`: `(0, 69, 182, 74)`

### B. Container Screens & Particles
- **Safe to keep directly**: `gui/container/{generic_54,crafting_table,furnace,dispenser,hopper}.png`, `gui/container/creative_inventory/{tab_inventory,tab_items,tab_item_search}.png`, `gui/book.png`, `gui/title/minecraft.png`.
- **Move to `needs_manual/`**: `gui/container/inventory.png` (1.9 added offhand slot + recipe book button shifts), `gui/container/anvil.png`, `gui/container/enchanting_table.png` (1.8 lapis slot changes), `gui/container/brewing_stand.png` (1.9 blaze powder fuel slot), and `particle/particles.png` (1.14 split into individual `particle/*.png` files).

---

## 7. MCPatcher → OptiFine & Modern Fabric/NeoForge Equivalents

| Feature | 1.8.9 Legacy Path | 1.13–1.21.11 OptiFine Path | Modern Fabric/NeoForge Mod Equivalent (1.21.11) |
| :--- | :--- | :--- | :--- |
| **Custom Sky** | `assets/minecraft/mcpatcher/sky/world0/` | `assets/minecraft/optifine/sky/world0/` | **FabricSkyboxes** + **FSB Interop** (or **Polytone**) |
| **Connected Textures (CTM)** | `mcpatcher/ctm/` | `optifine/ctm/` (update block IDs to 1.13+ names!) | **Continuity** |
| **Custom Item Textures (CIT)** | `mcpatcher/cit/` | `optifine/cit/` | **CIT Resewn** (or native 1.21.4+ `assets/minecraft/items/<id>.json` component selectors) |
| **Random Mobs** | `mcpatcher/mob/` | `optifine/random/entity/` | **Entity Texture Features (ETF)** |
| **Custom Entity Models** | `mcpatcher/cem/` | `optifine/cem/` | **Entity Model Features (EMF)** |
| **Custom Colors / Lightmap** | `mcpatcher/color.properties`, `mcpatcher/lightmap/` | `optifine/color.properties`, `optifine/lightmap/world0.png` | **Polytone** / **Colormatic** |
| **Custom Animations** | `mcpatcher/anim/` | `optifine/anim/` | **Animatica** / **MoreMcmeta** |

### CTM Block/Tile ID Updating (1.8.9 → 1.21.11)
In `.properties` files under `optifine/ctm/`:
- Replace numeric IDs (`matchBlocks=20` → `matchBlocks=minecraft:glass`, `matchBlocks=95:0` → `matchBlocks=minecraft:white_stained_glass`, `matchBlocks=102` → `matchBlocks=minecraft:glass_pane`, `matchBlocks=160:14` → `matchBlocks=minecraft:red_stained_glass_pane`).
- Update `matchTiles=` texture names using the 1.13+ block rename table (`glass_white` → `white_stained_glass`, `glass_pane_top_white` → `white_stained_glass_pane_top`).
