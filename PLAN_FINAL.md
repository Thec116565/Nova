# PLAN_FINAL.md — Convert 12 Minecraft resource packs from 1.8.x to Java 1.21.11

> **This file is the single source of truth.** It replaces every earlier plan version. Put only this file, `PROMPTS.md`, `1.21.11.jar` and the `packs/` folder in the workspace.
>
> **Decisions already made**
> - Target: Minecraft Java **1.21.11** only. Resource pack format is **75** according to the wiki, but ALWAYS read the real value and the `pack.mcmeta` schema from the jar and the official wiki; never hard-code it.
> - Output keeps CTM, sky, colormap, lightmap, random-mob data under `assets/minecraft/optifine/`. Acceptance testing is done with OptiFine or a Fabric mod set that reads that folder. Forge 1.21.11 mod support is unverified and does NOT block producing the zips.
> - Every item marked **[VERIFY]** must be proven with jar content or an official documentation URL, and recorded in `reports/verification_notes.md`. If it cannot be proven, leave the feature out and report it.
>
> **Contents:** A scan data · B mapping tables · C work items · D task prompts C0–C10 · E in-game test · F open items · G review history · H workspace layout.

---

## A. SCAN DATA (measured from the real zips)

### A1. The 12 packs

| # | Slug | Zip file | Total files | Real resolution | Notes |
|---|---|---|---|---|---|
| 1 | `hutao` | `01_HuTao.zip` | 2221 | 16x | Riru family; BASE for the family |
| 2 | `hutao_nsfw` | `02_HuTao_NSFW.zip` | 2221 | 16x | Riru family variant |
| 3 | `yae_miko` | `03_YaeMiko_NSFW.zip` | 2225 | 16x | Riru family variant; extra `mcpatcher/anim` |
| 4 | `herta` | `04_Herta.zip` | 2100 | 16x | Riru family variant; ~110 fewer item files than hutao |
| 5 | `miku_sky` | `05_HatsuneMiku_Sky_NSFW.zip` | 7 | — | Sky only; PILOT |
| 6 | `avery` | `06_Avery_55k.zip` | 1145 | 16x | Junk `.psd/.pdn` files |
| 7 | `lunar_private` | `07_Lunar_Private_32x.zip` | 2498 | **16x** (named 32x) | Duplicate CTM sets, few block textures |
| 8 | `cerulean` | `08_Cerulean.zip` | 1141 | 16x | Legacy shader file |
| 9 | `dragonfruit` | `09_Dragonfruit_REVAMP_32x.zip` | 3366 | **16x** (named 32x) | 48 sky rules, custom font |
| 10 | `dewier` | `10_Dewier_35k.zip` | 2526 | 16x | Lang file, sword models, font |
| 11 | `zen32x` | `11_Zen_32x.zip` | 1443 | **32x** (real) | 105 ogg, font, lots of macOS junk |
| 12 | `meow` | `12_Meow_100Sud.zip` | 530 | 16x | PILOT; 14 ogg; `sounds.json` duplicated |

### A2. Key findings

1. All packs use `pack_format: 1` and the 1.8 folders `textures/blocks` and `textures/items`.
2. **Riru family** (hutao, hutao_nsfw, yae_miko, herta) are 90–94% identical files: convert `hutao` once, then only the differences.
3. **CTM covers only glass and glass panes.** About 34 CTM `.properties` files per pack (avery has 1; cerulean, zen32x, meow, miku_sky have none). There are **no numeric IDs** like `95:8`; rules use `matchBlocks=stained_glass` plus a separate `metadata=0..15` key. `lunar_private`, `dragonfruit` and `avery` rules have **no `matchBlocks`/`matchTiles` at all**: the old mod derived the match from the FILE NAME. `lunar_private` and `dragonfruit` have **duplicate CTM sets** (folder names with spaces and capitals).
4. **CIT** (213 rules, Riru family only) is Hypixel-style: it matches `nbt.display.Name` / `nbt.display.Lore` on items such as `paper`, `map`, `diamond`, `fishing_rod`, `arrow`. Since 1.20.5 names are data components, so the old syntax may not match. Default: disabled.
5. **Sky rules** use clock-style times (`18:00`), `blend` (`replace`, `add`, `screen`, `burn`), `rotate`, `axis`, `speed`. **Pre-existing defects in the ORIGINAL packs:**
   - `miku_sky`: `sky1.properties` points to `./cloud2.png`, which is NOT in the pack.
   - `meow`: `sky4.properties` → `./starfield01.png` and `sky5.properties` → `./starfield02.png`, both NOT in the pack.
6. **Lightmaps:** avery, lunar_private, dragonfruit (`world0`); cerulean, meow, zen32x (`world-1`, `world0`, `world1`); dewier (also a non-standard `world0_bright.png`). Meow's files are tiny (136 bytes).
7. **Colormap:** `sky0`, `swampgrass`, `swampfoliage`, `water` (avery, cerulean, zen32x); lunar_private and dragonfruit have only `sky0`. `color.properties`: avery and cerulean have 42 keys (`potion.*`, `drop.water`, `lilypad`…); meow has one (`text.xpbar`); zen32x is empty.
8. **Random mobs:** avery 76, cerulean 69, dragonfruit 69 images (`bat2.png`, `cow/cow2.png`…).
9. **Custom fonts:** dragonfruit 227, dewier 454, zen32x 229 files (zen32x also has `glyph_sizes.bin`).
10. **Junk files** (very many in zen32x and meow): `._*` AppleDouble files such as `._sky1.properties`, `.DS_Store`, `Thumbs.db`, `.psd`, `.pdn`.

---

## B. MAPPING TABLES (starting points; every target name must exist in `work/vanilla_manifest.json`)

### B1. Metadata → color (CTM glass)

| meta | color | meta | color |
|---|---|---|---|
| 0 | white | 8 | light_gray (old name: silver) |
| 1 | orange | 9 | cyan |
| 2 | magenta | 10 | purple |
| 3 | light_blue | 11 | blue |
| 4 | yellow | 12 | brown |
| 5 | lime | 13 | green |
| 6 | pink | 14 | red |
| 7 | gray | 15 | black |

### B2. CTM glass

| Old (1.8) | New (1.21) |
|---|---|
| `matchBlocks=glass_pane` | `matchBlocks=minecraft:glass_pane` |
| `matchBlocks=stained_glass` + `metadata=N` | `matchBlocks=minecraft:<color>_stained_glass` (delete `metadata`) |
| `matchBlocks=stained_glass_pane` + `metadata=N` | `matchBlocks=minecraft:<color>_stained_glass_pane` (delete `metadata`) |
| `matchTiles=glass` | `matchTiles=glass` |
| file name `glass_<color>.properties` (no match keys) | add `matchBlocks=minecraft:<color>_stained_glass` (`silver → light_gray`) |
| glass texture `glass_<color>` | `<color>_stained_glass` |
| pane top/bottom texture `glass_pane_top_<color>` | `<color>_stained_glass_pane_top` |

Real values in the data: `tiles` = `0-46`, `0-47`, and `60-71 76-87 92-103 108-118`; `connect` = `block` or `tile`; `faces` = `sides`.
Glass panes reuse the full-glass texture on their sides; only the top/bottom edge has a separate `*_pane_top` texture. Always confirm in the manifest.

### B3. Common block/item renames (STARTING POINT ONLY)

**Blocks:** `planks_<wood>→<wood>_planks` (`big_oak→dark_oak`) · `log_<wood>→<wood>_log`, `log_<wood>_top→<wood>_log_top` · `leaves_<wood>→<wood>_leaves` · `sapling_<wood>→<wood>_sapling` · `grass_top→grass_block_top` · `grass_side→grass_block_side` · `grass_side_overlay→grass_block_side_overlay` · `grass_side_snowed→grass_block_snow` · `dirt_podzol_top→podzol_top` · `dirt_podzol_side→podzol_side` · `stone_andesite→andesite` · `stone_andesite_smooth→polished_andesite` · `stone_diorite→diorite` · `stone_diorite_smooth→polished_diorite` · `stone_granite→granite` · `stone_granite_smooth→polished_granite` · `stonebrick→stone_bricks` · `stonebrick_mossy→mossy_stone_bricks` · `stonebrick_cracked→cracked_stone_bricks` · `stonebrick_carved→chiseled_stone_bricks` · `cobblestone_mossy→mossy_cobblestone` · `hardened_clay→terracotta` · `hardened_clay_stained_<color>→<color>_terracotta` · `wool_colored_<color>→<color>_wool` · `glass_<color>→<color>_stained_glass` · `glass_pane_top_<color>→<color>_stained_glass_pane_top` · `furnace_front_off→furnace_front` · `dispenser_front_horizontal→dispenser_front` · `dropper_front_horizontal→dropper_front` · `sandstone_normal→sandstone` · `sandstone_smooth→cut_sandstone` · `sandstone_carved→chiseled_sandstone` · same pattern for `red_sandstone_*` · `stone_slab_top→smooth_stone` · `stone_slab_side→smooth_stone_slab_side` · `farmland_dry→farmland` · `farmland_wet→farmland_moist` · `door_wood_lower→oak_door_bottom` · `door_wood_upper→oak_door_top` · `door_<wood>_lower→<wood>_door_bottom` · `trapdoor→oak_trapdoor` · `fire_layer_0→fire_0` · `fire_layer_1→fire_1` · `tallgrass→short_grass` · `anvil_top_damaged_0→anvil_top`, `_1→chipped_anvil_top`, `_2→damaged_anvil_top` · `redstone_dust_*` → `redstone_dust_dot` / `line0` / `line1` [VERIFY] · rails, torches, flowers, double plants: follow the manifest.

**Items:** `wood_<tool>→wooden_<tool>` · `gold_<tool|armor>→golden_<tool|armor>` · `apple_golden→golden_apple` · `bucket_empty→bucket` · `bucket_water→water_bucket` · `bucket_lava→lava_bucket` · `bucket_milk→milk_bucket` · `bow_standby→bow` · `fireball→fire_charge` · `fishing_rod_uncast→fishing_rod` · `potion_bottle_empty→glass_bottle` · `potion_bottle_drinkable→potion` · `potion_bottle_splash→splash_potion` · `redstone_dust→redstone` · `bed→red_bed` · `door_wood→oak_door` · `door_<wood>→<wood>_door` · `dye_powder_<color>` → individual dye items (`black→ink_sac`, `brown→cocoa_beans`, `blue→lapis_lazuli`, `white→bone_meal`, `silver→light_gray_dye`, others `<color>_dye`) · `record_<name>→music_disc_<name>` · `spawn_egg*`: drop.

### B4. Armor (verify in the manifest)
`textures/models/armor/<material>_layer_1.png` → `textures/entity/equipment/humanoid/<material>.png`; `_layer_2.png` → `humanoid_leggings/<material>.png`. Do NOT apply the item rule `gold→golden`; use the exact names in the manifest.

### B5. Hard-coded list of entities whose UV layout or structure changed (always manual)
`chest/*`, `bed/*`, `villager/*`, `zombie_villager/*`, `signs/*`, `banner/*`, `boat/*`, `horse/*`, `cat/*`, `ocelot/*`, `shulker/*`. This list also applies to random-mob variants under `mcpatcher/mob`.

---

## C. WORK ITEMS

| WI | What | Packs |
|---|---|---|
| 00 | Build vanilla manifest; read version, pack format, `pack.mcmeta` schema | all |
| 01 | Normalize structure, remove junk, normalize names, fix references | all |
| 02 | Rewrite `pack.mcmeta` | all |
| 03 | `blocks→block`, `items→item`, rename files, animations | all |
| 04 | Special cases (dyes, gold/wood, doors, spawn eggs) | all |
| 05 | Check `.png.mcmeta` animations | dewier (44), meow, others |
| 06 | Entities (hard-coded list + aspect ratio) | avery, lunar_private, cerulean, dragonfruit, meow |
| 07 | Armor | most |
| 08 | GUI (safe containers, atlas splitting with scaled `.mcmeta`) | most |
| 09 | Particles | low priority |
| 10 | environment, misc, map, painting, effect | low priority |
| 11 | `mcpatcher → optifine` (CTM, sky, colormap, lightmap, mob, font, anim, CIT) | many |
| 12 | Custom model JSON (dewier swords, bed and ladder in zen32x/meow) | dewier, zen32x, meow |
| 13 | Sounds | zen32x, meow |
| 14 | Lang, splashes, shaders | dewier, lunar_private, cerulean |
| 15 | Miku Sky | miku_sky |
| 16 | Riru merge via `path_map.json` | 4 Riru packs |
| 17 | Automatic QA (including alpha warnings) | all |
| 18 | In-game test (user) | all |
| 19 | Packaging | all |

**Run phases:** Phase 1 Pilot (`meow`, `miku_sky`) → Phase 2 Riru base + test variant (`hutao`, `herta`) → Phase 3 everything else (`hutao_nsfw`, `yae_miko`, `avery`, `lunar_private`, `cerulean`, `dragonfruit`, `dewier`, `zen32x`).

**Out of scope:** drawing new textures for 1.9–1.21 blocks/items; guaranteeing Hypixel CIT works; 1.8 PvP-specific effects; re-publishing converted packs without the authors' permission.

---

## D. TASK PROMPTS FOR ANTIGRAVITY (executed in order C0 → C10)

> `PROMPTS.md` tells the agent which tasks to run for which packs. The text below is the detailed specification of each task.

### C0 — Master rules

```
ROLE
You convert Minecraft Java resource packs from the 1.8.x format (pack_format 1)
to Minecraft Java 1.21.11. Work only inside the workspace. Never modify the
original zips.

WORKSPACE
- PLAN_FINAL.md : the ONLY plan. If anything conflicts, PLAN_FINAL.md wins.
- PROMPTS.md    : the phase instructions.
- 1.21.11.jar   : vanilla client jar (if missing, ask me for the path; do not
                  search the whole disk).
- packs/*.zip   : 12 original packs. Slug map:
  01_HuTao=hutao, 02_HuTao_NSFW=hutao_nsfw, 03_YaeMiko_NSFW=yae_miko,
  04_Herta=herta, 05_HatsuneMiku_Sky_NSFW=miku_sky, 06_Avery_55k=avery,
  07_Lunar_Private_32x=lunar_private, 08_Cerulean=cerulean,
  09_Dragonfruit_REVAMP_32x=dragonfruit, 10_Dewier_35k=dewier,
  11_Zen_32x=zen32x, 12_Meow_100Sud=meow.

RULES (highest priority first)
1. NEVER guess a texture, sound, language or model name from memory. The only
   source of truth is the vanilla jar: build work/vanilla_manifest.json first.
   If a target name is not in the manifest, do not invent it; put the file in an
   unmatched_*.csv with the top-3 fuzzy suggestions and continue.
2. Never overwrite originals. Work in work/<slug>/stageN/. Final zips go to out/.
3. Deterministic and idempotent: scripts in scripts/, every rename/delete/skip
   logged as CSV in reports/.
4. Do not process the same file twice: the four Riru packs share ~90% of their
   files. Convert "hutao" once (base) and only the differences of the others.
5. Anything marked [VERIFY] must be proven with a source (jar content or an
   official-doc URL) and recorded in reports/verification_notes.md. If it cannot
   be proven, leave the feature out and report it.
6. Defects that already exist in the ORIGINAL packs (e.g. sky rules pointing to
   missing images) are "pre-existing": report them, never invent replacement
   files, never count them as conversion failures.
7. Ask me one concise question (with options) when a decision is needed.
8. Keep console output short; write long lists to files. After EVERY task append
   5 lines to reports/STATUS.md: converted / skipped / unmatched / report paths /
   open questions. If I say "continue", resume from reports/STATUS.md and do not
   redo finished tasks.
9. The packs contain NSFW-themed artwork. It is the user's own content: only
   convert files; never describe or evaluate the artwork.
10. Run only the phase I name. Never start a later phase on your own.
11. If the workspace path contains non-ASCII characters or lives inside a
    cloud-sync folder (OneDrive), tell me before starting.
```

### C1 — Vanilla reference (WI-00)

```
TASK C1.
1. Find 1.21.11.jar in the workspace root.
2. Extract into work/vanilla/: assets/minecraft/{textures,models,items,
   equipment,font,sounds.json,lang/en_us.json} and version.json.
3. Read version.json; record the RESOURCE pack version in
   work/mc_version_info.json.
4. Read the official Minecraft Wiki "Pack format" page and determine the exact
   pack.mcmeta schema for THIS version (pack_format, supported_formats,
   min_format/max_format). Do NOT use hard-coded ranges. Save it in
   work/pack_mcmeta_schema.json and cite the URL in reports/verification_notes.md.
   If wiki and jar disagree, trust the jar.
5. Build work/vanilla_manifest.json:
   { "textures": {"block/oak_planks": {"w":16,"h":16,"animated":false}, ...},
     "models": [...], "items": [...], "equipment": [...],
     "sound_events": [...], "lang_keys": [...], "font_files": [...] }
   (paths relative to assets/minecraft/textures, without .png)
6. Copy the zips to work/original/ (read-only); unzip each into
   work/<slug>/stage0/.
7. Print counts of textures, sound events, lang keys.
Done when the manifest exists, counts are plausible (>1000 block+item textures)
and the pack version and schema are recorded with their sources.
```

### C2 — Structure, junk, names, mcmeta, family diff (WI-01, WI-02)

```
TASK C2. For each pack in scope, from work/<slug>/stage0/:
1. Find the real root = the folder containing pack.mcmeta. Move assets/ and
   pack.mcmeta directly into work/<slug>/stage1/.
2. Delete junk: .DS_Store, ._* (macOS AppleDouble files such as ._sky1.properties
   and ._world0.png), Thumbs.db, desktop.ini, *.psd, *.pdn, *.db, *.ini.
   For *.bin: list first; keep only files referenced by a font or lang file.
   Log to reports/<slug>_cleanup.csv.
3. Normalize all paths under assets/ to lowercase [a-z0-9/._-]: replace spaces
   with underscores (e.g. "glass black" -> glass_black). Record old->new in
   reports/<slug>_rename_log.csv. IMMEDIATELY update every relative path
   reference in .properties and .json files that pointed to an old name, and list
   unresolved references in reports/<slug>_unresolved_refs.csv.
4. Detect DUPLICATE CTM sets in lunar_private and dragonfruit (e.g. "glass black"
   and "glass/Black Glass"): compare CRC32 of tile PNGs and .properties text.
   Identical -> keep ONE set (prefer the shorter path) and log in
   reports/<slug>_ctm_dedup.csv. Different -> keep both, put the second under
   optifine/ctm/_alt/<name>/ so it does not override the first, and log it.
5. Rewrite pack.mcmeta using work/pack_mcmeta_schema.json and
   work/mc_version_info.json. Keep the description text exactly; UTF-8 without
   BOM; validate with json.load.

Riru family only (hutao = base; hutao_nsfw, yae_miko, herta = variants):
6. Compute CRC32 of every file in stage1 of the four packs. For each variant write
   work/<variant>/diff/ with ONLY added or changed files (same relative paths as
   hutao) and reports/riru_family_diff.csv (pack, path, status
   same/changed/added/removed).
7. From then on, C3..C8 run on "hutao" in full and on the diff/ folders of the
   variants.
Done when there is no junk, pack.mcmeta is valid, rename logs exist and the diff
totals match the pack file counts.
```

### C3 — Blocks, items, animations (WI-03 to WI-05)

```
TASK C3. Valid names come only from work/vanilla_manifest.json. PLAN_FINAL.md B3
is a starting rename map; validate every target.
For each pack in scope (hutao full; diff/ for the other Riru packs):
1. Move textures/blocks/* -> textures/block/* and textures/items/* ->
   textures/item/*.
2. For each PNG: (a) new path already in the manifest -> keep; (b) old stem in the
   map AND mapped target in the manifest -> rename (move its .png.mcmeta too);
   (c) otherwise copy to work/<slug>/unmatched/ and add a row to
   reports/<slug>_unmatched.csv (old_path, size, top-3 fuzzy suggestions).
3. Handle 1.8-only splits per the map: dye_powder_* -> individual dye items,
   wood_* -> wooden_*, gold_* -> golden_*, door_wood_* etc. Skip
   spawn_egg/spawn_egg_overlay and log.
4. While converting "hutao" record EVERY path change (rename, move, drop) as
   old_stage1_path -> final_converted_path (null if dropped) in
   work/hutao/path_map.json. Keep updating it through C4..C8.
5. Write reports/<slug>_missing_vs_vanilla.csv (informational).
6. Animations: for each *.png.mcmeta check it was renamed with its PNG, that
   height % width == 0 (or width/height are in the mcmeta) and that frame indices
   are below the frame count. Problems -> reports/<slug>_animation_issues.csv.
7. Never resize or edit pixels.
Done when every file in textures/block and textures/item is in the manifest or in
unmatched.
```

### C4 — mcpatcher → optifine (WI-11, part 1)

```
TASK C4. Do NOT convert CIT here (see C5).
Every target name must exist in the manifest; otherwise do not write it and list
it in reports/<slug>_ctm_unmapped.csv. When validating references (tiles=,
source=, texture=, parent=) inside a Riru variant diff/ folder, resolve against
(that diff/ folder UNION the converted hutao folder).

1. CTM: move mcpatcher/ctm -> optifine/ctm. In this corpus CTM only targets glass
   and glass panes. Convert:
   - matchBlocks=glass_pane -> matchBlocks=minecraft:glass_pane
   - matchBlocks=stained_glass + metadata=N ->
     matchBlocks=minecraft:<color>_stained_glass
   - matchBlocks=stained_glass_pane + metadata=N ->
     matchBlocks=minecraft:<color>_stained_glass_pane
   - matchTiles=glass -> matchTiles=glass
   Metadata->color: 0 white, 1 orange, 2 magenta, 3 light_blue, 4 yellow, 5 lime,
   6 pink, 7 gray, 8 light_gray, 9 cyan, 10 purple, 11 blue, 12 brown, 13 green,
   14 red, 15 black. REMOVE the "metadata" key afterwards. Unknown metadata ->
   reports/<slug>_ctm_unmapped.csv and leave the file unchanged.
2. Rules WITHOUT matchBlocks/matchTiles (lunar_private, dragonfruit, avery): the
   old mod derived the match from the FILE or FOLDER NAME. Take the name without
   extension: "glass_<color>" -> matchBlocks=minecraft:<color>_stained_glass
   (silver -> light_gray) plus matchTiles=<color>_stained_glass when that texture
   exists in the manifest; pane names/folders ->
   minecraft:<color>_stained_glass_pane or minecraft:glass_pane; "glass" ->
   matchBlocks=minecraft:glass. Keep tiles/method/connect/faces unchanged. If the
   metadata contradicts the file name color, trust the file name and log
   reports/<slug>_ctm_conflicts.csv. "Grey Glass/glass.properties" (lunar_private)
   is ambiguous: log and skip it.
3. Validate tiles= against the folder. Real values: "0-46", "0-47" and
   "60-71 76-87 92-103 108-118". Listed numbered PNGs must exist. Do not change
   connect (block|tile) or faces (sides). Missing tiles ->
   reports/<slug>_ctm_missing_tiles.csv.
4. Sky: mcpatcher/sky -> optifine/sky (keep world0/). Keep time values like 18:00
   and keys startFadeIn, endFadeIn, startFadeOut, endFadeOut, blend, rotate, axis,
   speed, source. Check every source= file exists. Sources already missing in the
   ORIGINAL pack are pre-existing: miku_sky sky1 -> ./cloud2.png; meow sky4 ->
   ./starfield01.png and sky5 -> ./starfield02.png. Do NOT create them; keep the
   .properties file; log reports/<slug>_sky_preexisting_missing.csv.
5. mcpatcher/colormap and color.properties -> optifine/colormap and
   optifine/color.properties. Keep sky0, swampgrass, swampfoliage, water. Check
   color.properties keys (potion.*, drop.water, lilypad, text.xpbar) against the
   current OptiFine/mod documentation [VERIFY]; keep unknown keys but list them.
6. mcpatcher/lightmap -> optifine/lightmap. Keep world-1, world0, world1. Drop
   non-standard files (e.g. world0_bright.png) and log. Custom lightmaps may
   behave differently in 1.21.x [VERIFY]; copy as is.
7. mcpatcher/mob -> optifine/random/entity (avery, cerulean, dragonfruit). Check
   the current random-entity convention in the OptiFine/ETF documentation and cite
   the URL. Apply the hard-coded entity list from PLAN_FINAL.md B5: variants of
   chest, bed, villager, zombie_villager, signs, banner, boat, horse, cat,
   ocelot, shulker go to reports/<slug>_entity_needs_manual/, not into the pack.
8. mcpatcher/font: put everything in work/<slug>/font_pending/ (NOT in the final
   pack). Copy ascii.png to textures/font/ascii.png ONLY IF the manifest contains
   font/ascii.png AND its size and character grid match the vanilla file;
   otherwise leave it in font_pending/. Legacy width .properties files may be
   ignored by modern fonts [VERIFY].
9. mcpatcher/anim -> optifine/anim (yae_miko).
10. scripts/check_optifine_refs.py: every texture/tiles/source path in every
    .properties file must exist. Failures -> reports/<slug>_optifine_refs.csv.
Done when only CIT remains under mcpatcher/, and every failure is fixed or
explained in a report.
```

### C5 — CIT and custom models (WI-11 part 2, WI-12)

```
TASK C5.
A. CIT (Riru family only): move mcpatcher/cit -> optifine/cit.
   1. The rules match items (paper, map, diamond, fishing_rod, arrow...) by
      nbt.display.Name and nbt.display.Lore. Look up the CURRENT syntax for
      matching custom names/lore in the CIT implementation we will use
      (OptiFine or CIT Resewn) and cite the URL. On servers the name may be a
      JSON text component, so plain-text patterns may fail.
   2. If the new syntax is confirmed, rewrite the rules and validate every
      texture= path. Otherwise move the whole folder to
      assets/minecraft/_disabled/cit/ (not loaded by the game) and report it.
      Default expectation: disabled.
   3. Inside a variant diff/, resolve references against (diff/ UNION converted
      hutao).
B. Custom models:
   1. dewier: models/item/*_sword.json. Rename to current item ids; change
      "textures" from items/x to item/x; verify "parent"; REMOVE any 1.8-style
      "display" block (keys like "firstperson", "thirdperson") because newer
      versions use keys such as "firstperson_righthand"; inherit transforms from
      the parent (item/handheld). Keep a display block that already uses current
      keys. If 1.21.11 needs assets/minecraft/items/<id>.json, generate the
      minimal definition from the wiki schema and cite the URL.
   2. zen32x, meow: models/block/bed_foot.json and bed_head.json -> remove (beds
      are entity-rendered) and log. zen32x models/block/ladder.json -> fix
      textures (blocks/ -> block/) and validate "parent".
   3. zen32x textures/blockbench/*: delete only if no model references it.
Done when all JSON parses and all references resolve.
```

### C6 — Sounds, lang, shaders (WI-13, WI-14)

```
TASK C6.
1. meow: two sounds.json files exist (zip root and assets/minecraft/), same size.
   Confirm identical content, then delete the root one.
2. zen32x (105 ogg), meow (14 ogg): compare every event in sounds.json with the
   vanilla sound-event list. Map legacy 1.8 names (random.click, mob.zombie.say)
   ONLY if the target exists; otherwise write
   reports/<slug>_sounds_unmatched.csv. Verify each .ogg is Ogg Vorbis and lives
   under assets/minecraft/sounds/.
3. dewier lang/en_US.lang -> lang/en_us.json; keep only keys that exist in the
   vanilla en_us.json; log the rest in reports/dewier_lang_dropped.csv.
4. lunar_private texts/splashes.txt: keep (verify the path).
5. cerulean shaders/post/phosphor.json: delete (legacy) and log.
```

### C7 — Entities and armor (WI-06, WI-07)

```
TASK C7. Packs: avery, lunar_private, cerulean, dragonfruit, meow (+7 files in the
Riru family).
1. Hard-coded list (PLAN_FINAL.md B5) always goes to
   reports/<slug>_entity_needs_manual/ and is NOT converted.
2. Other files under textures/entity: the path must exist in the manifest (after
   verified renames). Do NOT require exact pixel size. Accept when
   (width/height) equals the vanilla aspect ratio AND width is a power-of-two
   multiple of the vanilla width. Otherwise list in
   reports/<slug>_entity_unmatched.csv.
3. Armor: textures/models/armor/<material>_layer_1.png -> the equipment/humanoid
   path and _layer_2.png -> the humanoid_leggings path found in the manifest
   (include leather_overlay). Do NOT blindly apply gold->golden; check the exact
   names under work/vanilla/assets/minecraft/textures/entity/equipment/humanoid/
   and humanoid_leggings/. Same aspect-ratio and power-of-two rule.
4. Never rescale or edit pixels. Print counts: kept / renamed / needs_manual /
   unmatched.
```

### C8 — GUI, particles, small folders (WI-08 to WI-10; best effort)

```
TASK C8. Accuracy over coverage.
1. textures/gui/container/*: use aspect ratio + power-of-two multiples instead of
   exact size. These must NOT be auto-kept (layout changed since 1.8): inventory,
   horse, anvil, beacon, brewing_stand, enchanting_table, villager -> move to
   reports/<slug>_gui_needs_manual/. Auto-keep only generic_54, crafting_table,
   furnace, dispenser, hopper after checking against the manifest.
2. Atlas splitting: widgets.png and icons.png (256x256 scaled by width/256) ->
   sprites under gui/sprites/** with names and sizes from the manifest. When a
   vanilla sprite has a .png.mcmeta (nine-slice / gui.scaling), copy it and
   multiply every pixel value (width, height, border) by the same scale factor.
   If a crop box or target name cannot be verified, skip the sprite and list it in
   reports/<slug>_gui_needs_manual.csv.
3. Particles: slice particle/particles.png (16x16 grid) into individual files using
   a verified 1.8 index order and manifest names; skip unverified ones.
4. environment, misc, map, colormap, effect, painting: keep only when path and
   aspect ratio match the manifest; treat clouds.png as optional (keep only if in
   the manifest). Paintings: lowest priority.
5. Fonts: keep font/ascii.png only if the manifest has it; unicode_page_XX.png only
   if the manifest has them.
```

### C9 — Miku Sky and Riru merge (WI-15, WI-16)

```
TASK C9.
A. miku_sky: mcpatcher/sky/world0/* -> optifine/sky/world0/* (3 png + 3
   properties; cloud2.png is missing in the original, see C4.4). Write
   pack.mcmeta from work/pack_mcmeta_schema.json. No README inside the zip.
B. Riru merge, for each variant in scope (hutao_nsfw, yae_miko, herta):
   1. Start from a copy of converted(hutao).
   2. For every file marked "removed" or "changed" in
      reports/riru_family_diff.csv, look up its final_converted_path in
      work/hutao/path_map.json and DELETE that target from the copy FIRST (skip if
      null).
   3. Overlay converted(diff) on top.
   4. Run the same checks as every other pack and list failures.
```

### C10 — QA and packaging (WI-17, WI-19)

```
TASK C10.
1. scripts/qa.py for every pack in scope -> reports/qa_<slug>.md:
   - pack.mcmeta valid, at zip root, schema from work/pack_mcmeta_schema.json
   - all PNG open with Pillow; animated textures valid
   - every texture exists in the manifest or is explicitly allowed
   - all JSON parses; "textures"/"parent" references resolve
   - all optifine .properties references resolve (pre-existing missing sources
     listed separately)
   - no blocks/, items/ or mcpatcher/ folders remain
   - ALPHA CHECK: for leaves, grass_block_side_overlay, glass and stained glass
     count pixels with 0<alpha<255; list in reports/<slug>_alpha_warnings.csv
   - counts: converted / dropped / needs manual
2. Package out/<Name>_1.21.11.zip (Deflate, pack.mcmeta at the root, no wrapper
   folder). Names: HuTao, HuTaoNSFW, YaeMiko, Herta, MikuSky, Avery, LunarPrivate,
   Cerulean, Dragonfruit, Dewier, Zen32x, Meow.
3. Re-open every zip; verify the root and the file count.
4. When all packs of the phase are done, write CONVERSION_SUMMARY.md (converted /
   dropped / needs manual / known risks) and IN_GAME_TEST_CHECKLIST.md.
5. STOP at the end of the phase and print the zip paths and the qa_*.md contents.
```

---

## E. IN-GAME TEST

**Phase 1 (pilot)**
- **meow:** basic blocks, tools, armor, hotbar/inventory, sounds, offhand slot; sky by day and by night (two sky rules lack images from the ORIGINAL pack, so some stars may be missing); `text.xpbar` color.
- **miku_sky:** sky by day and by night; `sky1` lacks `cloud2.png` in the original, so part of the clouds may not appear.
- Use a profile with OptiFine or a Fabric mod set that reads `optifine/`; put the pack FIRST in the list. Send back screenshots and `qa_<slug>.md`.

**Phase 2 (hutao, herta):** connected glass (stained glass and panes), `connect=tile`, CIT items only if enabled, and the file-removal logic through `path_map.json` (herta).

**Phase 3:** the remaining packs, plus random mobs (avery, cerulean, dragonfruit), custom sounds (zen32x), models and lang (dewier).

---

## F. OPEN ITEMS

| Item | Status |
|---|---|
| Which mods read `optifine/` on 1.21.11 | **Unverified.** Argon confirmed Continuity/OptiFine understand `connect=tile`, `faces=sides`, `matchTiles`; not independently checked. Only a game test proves it. |
| Forge 1.21.11 | Forge builds exist for 1.21.11; Forge mods for skybox/ETF/CIT unverified. Does not block producing the zips. |
| New CIT syntax (`components.custom_name`) | [VERIFY] in C5. |
| `color.properties` keys and custom lightmap format in 1.21.x | [VERIFY] in C4. |
| Custom fonts (454/229/227 files) | Kept out of the pack until verified. |
| Versions 26.x | Exist but are out of scope; do a separate run after the pilot passes. |
| Playing 1.20.1 | Use the original zips or convert separately; the 1.21.11 output is not for 1.20.1. |

---

## G. REVIEW HISTORY (short)

- **Round 1 (Argon):** accepted — size-equality filter was wrong (C7), GUI containers lack newer slots (C8), CRC diff must come earlier (C2), references must be updated when renaming (C2), `.mcmeta` nine-slice (C8). Rejected — "1.21.11 does not exist" and the hard-coded `[15, 99]` range.
- **Round 2 (Argon + sources):** 1.21.11 exists; pack format 75; `min_format`/`max_format` since 1.21.9; patches N-01..N-05 (path_map, union diff, bit masks, pilot mode, gold armor names).
- **Round 3 (real scan):** CTM only for glass and glass panes, uses `metadata` not numeric IDs; missing sky sources already in the originals; macOS junk files; patches N-06..N-09 merged into C2 and C4.
- **Round 4 (cross-check of a second prompt set):** accepted — apply the entity UV list to random mobs, per-pack reminders, STATUS log and resume sentence; font copy only with a manifest check; move the workspace out of OneDrive / non-ASCII paths.
- **Dropped from the final plan:** numeric-ID tables (`35`, `95`, `159`, `160`…), `matchTiles` tables for wool/sandstone/bookshelf, wood/leaf bit masks — no pack uses them.

---

## H. WORKSPACE LAYOUT

```
Resource_Packs_Bundle\            <- keep it on a plain ASCII path, NOT inside OneDrive
├── PLAN_FINAL.md
├── PROMPTS.md
├── PUT_1.21.11.jar_HERE.txt
├── 1.21.11.jar                   <- you add it
└── packs\
    ├── 01_HuTao.zip
    ├── 02_HuTao_NSFW.zip
    ├── 03_YaeMiko_NSFW.zip
    ├── 04_Herta.zip
    ├── 05_HatsuneMiku_Sky_NSFW.zip
    ├── 06_Avery_55k.zip
    ├── 07_Lunar_Private_32x.zip
    ├── 08_Cerulean.zip
    ├── 09_Dragonfruit_REVAMP_32x.zip
    ├── 10_Dewier_35k.zip
    ├── 11_Zen_32x.zip
    └── 12_Meow_100Sud.zip
```

Open the folder `Resource_Packs_Bundle` in Antigravity (File → Open Folder). Do NOT unzip the packs. The agent creates `work/`, `scripts/`, `reports/` and `out/` next to them, so the originals stay untouched. If you keep the folder in OneDrive, set it to "Always keep on this device" first.
