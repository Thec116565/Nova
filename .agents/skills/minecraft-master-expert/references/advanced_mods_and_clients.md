# Advanced Mods & Custom Clients Mastery: Litematica, Wurst, TACZ & Modern Ecosystem

This reference provides deep technical expertise for configuring, troubleshooting, porting, and creating custom content for **Litematica**, **Wurst Client**, **TACZ (Timeless and Classics Zero)**, and modern rendering/compatibility mods (**Sodium, Iris, Continuity, ETF/EMF, CIT Resewn, ViaFabricPlus**).

---

## 1. Litematica (& MaLiLib) — Schematics, EasyPlace, Printer & Cross-Version Conversion

### A. Architecture & Dependencies
- **Litematica** requires **MaLiLib** (`malilib`) matching the exact Minecraft minor version and loader (primarily Fabric; NeoForge/Forge ports include **Forgematica** / **Litematica-NeoForge**).
- Config files live in:
  - `.minecraft/config/litematica.json` (global settings, hotkeys, colors, EasyPlace, rendering)
  - `.minecraft/config/litematica/<server_or_world_name>.json` (per-world placement manager, render layer state)
  - `.minecraft/schematics/` (default directory for `.litematic`, `.schem`, `.schematic`, `.nbt`)

### B. Schematic Formats & Legacy 1.8.9 / 1.12.2 → 1.21.11 Conversion
| Extension | Format Origin | Structure & Compatibility Notes |
| :--- | :--- | :--- |
| `.litematic` | Litematica native (1.13+) | NBT-compressed file containing `MinecraftDataVersion`, `Regions`, `BlockStatePalette` (string blockstates + properties), packed `BlockStates` long array, `TileEntities`, `Entities`. |
| `.schem` | Sponge Schematic (v2/v3, WorldEdit 1.13+) | Palette-based string blockstates. Litematica imports `.schem` natively via *Schematic Manager → Import*. |
| `.schematic` | MCEdit / Schematica (1.8.9 – 1.12.2) | Uses legacy numeric `Blocks` (byte array) + `Data` (nibble/byte metadata). **Caution**: When loading a 1.8.9 `.schematic` directly in Litematica 1.21.11, Litematica runs an internal 1.12→1.13 flattening converter, then DataFixerUpper upgrades block names (e.g. `grass` → `short_grass` in 1.20.3+). Always **Import & Save as `.litematic`** in Litematica Schematic Manager so the palette is upgraded and cached! |
| `.nbt` | Vanilla Structure Block | Limited to 48×48×48 per file unless bypassed; supported natively by Litematica. |

### C. Key Configuration & Troubleshooting (`config/litematica.json`)
1. **Menu & Hotkeys**:
   - Open Main Menu: `M` | Open Config GUI: `M + C`
   - Toggle Schematic Rendering: `M + R` | Toggle All Rendering: `M + G`
   - Execute Operation (Paste in Creative): `ExecuteOperation` hotkey while in mode `9) Paste schematic in world` (requires Creative/OP; set `pasteReplaceBehavior` to `None`, `With non-air`, or `All`).
   - **Common Issue — Keys Not Working**: Either another mod (or Wurst/Sodium) bound `M`, or `MaLiLib` input handler is blocked. Check `Generic -> openGuiMainMenu` in `litematica.json`.
2. **EasyPlace Mode & Server Anti-Cheat Compatibility**:
   - Toggle EasyPlace: `easyPlaceMode` (`M + X` or configured hotkey) + hold `easyPlaceUseKey` (`Right Click`).
   - **`easyPlaceProtocol`** (Critical for Multiplayer):
     - `Auto` / `V3` (Carpet Accurate Block Placement): Sends encoded orientation in item/hit-vector protocol. Best for technical servers running **Carpet Extra (`accurateBlockPlacement = true`)** or **Servux**. Breaks or kicks (`Invalid move player packet` / `Illegal block placement`) on strict Paper/GrimAC/Vulcan servers!
     - `V2`: Legacy Carpet protocol.
     - `Slabs Only` / `None` (`Vanilla`): Safe for vanilla/Paper servers without Carpet; places blocks using normal player look angles (cannot place upside-down stairs/observers facing away without player rotation).
   - **Printer (Litematica Printer Addon)**: Third-party addon mod (`litematica-printer`). For Paper/Spigot servers with anti-cheat, reduce `printingInterval` (e.g., `2`–`4` ticks), limit `printingRange` (`<= 4.5`), enable `rotatePlayer`, and disable `placeThroughWalls`.
3. **Schematic Verifier & Material List**:
   - **Schematic Verifier** (`M + V`): Highlights **Wrong Blocks** (red), **Wrong Block States** (orange, e.g., repeater delay or stair facing), **Extra Blocks** (magenta), and **Missing Blocks** (cyan).
   - **Material List** (`M + L`): Exports missing block counts to CSV/HUD; interacts with **ItemScroller** / **Tweakeroo** for fast shulker box restocking.
4. **Visual / Shader Bugs (Invisible or Black Ghost Blocks)**:
   - When using **Iris Shaders**, translucent schematic ghost blocks may render invisible, solid black, or without color tinting.
   - **Fix**: In `M + C` → `Visuals`, toggle `renderCollidingSchematicBlocks`, adjust `ghostBlockAlpha` (`0.5`–`0.7`), or disable Shader Pack shadow pass on translucent overlays (update Iris + Sodium + Litematica to matching builds).

---

## 2. Wurst Client (& Utility Clients) — Configuration, Profiles & Mod Compatibility

### A. Directory Structure & Configuration Files (`.minecraft/wurst/`)
Wurst stores all configuration as plain JSON files inside `.minecraft/wurst/` (independent of `.minecraft/config/`):
- `settings.json`: Nested JSON object mapping each Hack/Feature name (e.g., `"Fullbright"`, `"Flight"`, `"Killaura"`, `"X-Ray"`, `"AutoTotem"`, `"Freecam"`) to its key-value settings.
- `enabled-hacks.json`: JSON array of hack names enabled on startup (`["Fullbright", "NoFall", "Zoom"]`). **Crash Recovery Tip**: If enabling a visual or packet hack causes an immediate crash on world join or startup, edit `.minecraft/wurst/enabled-hacks.json` and remove the offending hack from the array!
- `keybinds.json`: Maps key names (`"key.keyboard.r"`, `"key.keyboard.right.shift"`) to dot-commands (`".t killaura"`, `".t freecam"`, `".viewnbt"`). Default ClickGUI keybind is `Right Shift` (`key.keyboard.right.shift`).
- `xray-blocks.json`: Array of block registry IDs (`"minecraft:ancient_debris"`, `"minecraft:diamond_ore"`, `"minecraft:deepslate_diamond_ore"`) visible when X-Ray is active. When migrating a `1.8.9` or `1.12.2` Wurst config to `1.21.11`, convert legacy names (`lit_redstone_ore` → `minecraft:redstone_ore`, add `deepslate_*_ore` and `ancient_debris`).
- `friends.json`, `alts.json` (encrypted), `toomanyhax.json`, `translations/`, `autobuild/` (custom `.json` structure templates).

### B. Multi-Version Protocol Spoofing (Connecting 1.21.11 Client to 1.8.9 Servers)
- To use a modern **1.21.11 Fabric** client (with Wurst, Litematica, and 1.21.11 resource packs) on **1.8.9** or **1.12.2** servers:
  - Install **ViaFabricPlus** (`viafabricplus`).
  - ViaFabricPlus translates network packets, movement physics, sword blocking (`1.8.9` block-hit animations), hitboxes, and cooldowns to exact 1.8.9 behavior while keeping the client on 1.21.11.
  - **Config Note**: When connected to a 1.8.9 server via ViaFabricPlus, configure Wurst combat modules to disable 1.9+ attack cooldown waiting (`Attack Speed` / `Cooldown` setting) so hits match 1.8 CPS mechanics.

### C. Troubleshooting Wurst + Sodium / Iris / Modpack Crashes
1. **Missing `fabric-api`**: Wurst on Fabric strictly requires the complete `fabric-api` jar matching the exact Minecraft minor version (`1.21.11` ≠ `1.21.1`).
2. **X-Ray Not Hiding Blocks with Sodium**:
   - Sodium replaces vanilla's chunk meshing pipeline (`BlockModelRenderer`).
   - **Fix**: Ensure Sodium and Wurst are both updated to the latest build for that MC version, OR in Sodium Video Settings → *Performance*, disable `Use Block Face Culling` if cave/ore culling hides exposed ores, and On older MC versions (`≤ 1.20.1`) install **Indium**.
3. **Mixin Conflicts (`MixinApplyError` in `ClientPlayerEntity` / `GameRenderer` / `WorldRenderer`)**:
   - Caused by overlapping `@Redirect` hooks between Wurst and camera/movement/HUD mods (e.g., CameraOverhaul, Feather Client mixins, Essential Mod, or OptiFabric).
   - **Never combine Wurst with OptiFine/OptiFabric**: Use the modern Fabric rendering stack (**Sodium + Iris + Continuity + Entity Texture Features + Entity Model Features + CIT Resewn**) instead.

---

## 3. TACZ (Timeless and Classics Zero) — Gunpack Architecture, Porting & Config

**TACZ** (`tacz`) is the premier data/asset-driven firearm framework for modern Minecraft (Forge 1.20.1, NeoForge 1.21.1+, Fabric ports). Custom weapons, attachments, and ammo are loaded via **Gunpacks**.

### A. Gunpack Directory Evolution & Packaging
- **Legacy TACZ (`≤ 1.1.3`)**: Gunpacks were placed as `.zip` or folders inside `.minecraft/config/tacz/custom/`.
- **Modern TACZ (`≥ 1.1.4+`)**: Gunpacks reside in `.minecraft/tacz/` (or `config/tacz/custom/` depending on loader build — TACZ auto-migrates or reads `tacz/` at the instance root) and follow a strict namespace layout with `gunpack.meta.json` at the root.

### B. Complete TACZ Gunpack File Structure
```text
<my_gunpack.zip or folder>/
├── gunpack.meta.json                                 # Pack metadata & namespace declaration
├── assets/
│   └── <namespace>/
│       ├── display/
│       │   ├── guns/<gun_id>_display.json            # Client visuals: model, textures, sounds, muzzle flash, Lua animation state machine
│       │   ├── ammo/<ammo_id>_display.json
│       │   └── attachments/<att_id>_display.json
│       ├── bedrock_models/                           # Bedrock-format geometry (.json) for guns/attachments/ammo
│       │   └── guns/<gun_id>_geo.json
│       ├── animations/                               # Bedrock-format .animation.json + Lua state machine scripts (.lua)
│       │   ├── <gun_id>.animation.json
│       │   └── <gun_id>_state_machine.lua            # (TACZ 1.1.4+ Lua animation controller)
│       ├── textures/
│       │   ├── gun/uv/<gun_id>.png
│       │   └── gun/hud/<gun_id>.png
│       ├── sounds/                                   # Mono/Stereo .ogg audio files (shoot, reload, bolt, draw)
│       │   └── <gun_id>/...
│       └── lang/
│           ├── en_us.json
│           └── vi_vn.json
└── data/
    └── <namespace>/
        ├── index/                                    # Registry entrypoints (links data + display + tab sorting)
        │   ├── guns/<gun_id>.json
        │   ├── ammo/<ammo_id>.json
        │   └── attachments/<att_id>.json
        ├── data/                                     # Server-authoritative gameplay stats
        │   ├── guns/<gun_id>_data.json               # RPM, damage, bullet speed, recoil pitch/yaw curves, reload times, allowed attachment types
        │   └── attachments/<att_id>_data.json        # Recoil/ADS/damage modifiers
        ├── recipes/                                  # Gun Smith Table crafting recipes
        │   └── gun/<gun_id>.json
        └── tags/
            └── attachments/...                       # Attachment compatibility tags
```

### C. Key TACZ Schemas & Debugging Checklist
1. **`gunpack.meta.json`** (Must be at root of gunpack):
   ```json
   {
     "namespace": "my_armory",
     "dependencies": {}
   }
   ```
2. **Index File (`data/<ns>/index/guns/<gun_id>.json`)**:
   ```json
   {
     "name": "my_armory.gun.ak47.name",
     "display": "my_armory:ak47_display",
     "data": "my_armory:ak47_data",
     "tooltip": "my_armory.gun.ak47.desc",
     "type": "rifle",
     "item_type": "modern_kinetic",
     "sort": 10
   }
   ```
   *(Valid `"type"` values: `"pistol"`, `"sniper"`, `"rifle"`, `"shotgun"`, `"smg"`, `"rpg"`, `"mg"`.)*
3. **Common TACZ Gunpack Bugs & Fixes**:
   - **Gun Shows as Missing/Box Model or Invisible in Hand**:
     - Check `assets/<ns>/display/guns/<gun_id>_display.json` → verify `"model": "<ns>:gun/<gun_id>_geo"` matches `assets/<ns>/bedrock_models/gun/<gun_id>_geo.json`.
     - Ensure the Blockbench model was exported as **Bedrock Legacy/1.12.0+ Geometry** with bone hierarchy required by TACZ (`root`, `body`, `barrel`, `magazine`, `bolt`, `sights`, `muzzle_flash`, `shell`, `lefthand_pos`, `righthand_pos`, `idle_view`).
   - **Animations Frozen on TACZ 1.1.4+**:
     - TACZ 1.1.4 introduced **Lua State Machine** animations (`"state_machine": "<ns>:<gun_id>_state_machine"` in `*_display.json`). Legacy gunpacks without a state machine fall back to `tacz:default_state_machine`, which requires standard animation names (`shoot`, `reload_empty`, `reload_tactical`, `draw`, `put_away`, `inspect`, `idle`).
   - **No Gun Sound or Delayed Sound**:
     - Audio files in `assets/<ns>/sounds/` must be valid **Ogg Vorbis (`.ogg`)** (not renamed `.mp3` or `.wav` — check header `OggS`).
   - **Dedicated Server Disconnect / Gunpack Sync Failure**:
     - Both the server and client must have identical gunpack archives in the TACZ folder, or enable TACZ's built-in gunpack sync in `config/tacz/common/tacz-server.toml` (`enableTableFilter`, `syncGunPack`).
   - **Shader / Iris First-Person Hand Clipping or Glowing Scopes**:
     - In `config/tacz/client/tacz-client.toml` (or in-game Mod Config), toggle `disableShaderStencil` / `scopeIrisCompat` when using Iris shaders so PiP (Picture-in-Picture) scopes render properly instead of showing a black or warped lens.
