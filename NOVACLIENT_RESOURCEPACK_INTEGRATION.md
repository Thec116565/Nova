# NovaClient ↔ Resource_Packs_Bundle Integration & Bug Handoff

> **Purpose**: Shared compatibility contract and bug handoff between the `Resource_Packs_Bundle` workspace and the `NovaClient` projects (`NovaClient-1.8.9`, `NovaClient-1.21.11`, `NovaClient-26.1`, `NovaClient-26.2`) without modifying active source files across concurrent sessions.

---

## 1. Urgent Bug Report for `NovaClient-1.8.9` (`OptiFine_1.8.9_HD_U_M5` Crash)

### Observed Crash
When launching **Forge 1.8.9 (`11.15.1.2318`)** with:
- `NovaClient-1.8.9-1.0.0.jar`
- `OptiFine_1.8.9_HD_U_M5.jar` (required by 1.8.9 Resource Packs for `mcpatcher/sky/world0/` Custom Sky, Custom Colors, and FPS optimizations)
- `cpsdisplay-mc1.8.9-2.2.2.jar`
- `ResourcePackOrganizer  MC-1.8.9  v1.0.3.jar`
- Resource Pack: `Cosmic_Nebula_FPS_1.8.9.zip` (texture atlas finishes loading cleanly: `Created: 1024x512 textures-atlas`)

The client crashes during `Minecraft.func_71384_a(Minecraft.java:497)` (`new GuiIngameForge(this)`):
```text
java.lang.NoClassDefFoundError: com/novaclient/mixin/MixinGuiIngame
    at net.minecraft.client.Minecraft.func_71384_a(Minecraft.java:497)
Caused by: java.lang.ClassNotFoundException: com.novaclient.mixin.MixinGuiIngame
    at net.minecraft.launchwrapper.LaunchClassLoader.findClass(LaunchClassLoader.java:101)
```

### Root Cause Analysis (Read-Only Inspection)
1. `NovaClient-1.8.9/build.gradle` embeds `org.spongepowered:mixin:0.6.12-SNAPSHOT` with `TweakOrder: 0` in the jar manifest.
2. `OptiFine_1.8.9_HD_U_M5.jar` loads `optifine.OptiFineForgeTweaker` (`OptiFineClassTransformer`) which patches `avo.class` (`net.minecraft.client.gui.GuiIngame`).
3. `NovaClient-1.8.9/src/main/java/com/novaclient/mixin/MixinGuiIngame.java` targets `@Mixin(GuiIngame.class)` (`renderBossHealth`, `renderScoreboard`, `@Shadow getFontRenderer()`, `StackMapTable` local frames referencing `MixinGuiIngame`).
4. Under Mixin `0.6.12` + `OptiFine_1.8.9_HD_U_M5`, transforming/verifying `GuiIngame` leaves a runtime reference to `com/novaclient/mixin/MixinGuiIngame` (which Mixin blocks `LaunchClassLoader` from loading directly), triggering `NoClassDefFoundError` when `GuiIngameForge` instantiates.

### Recommended Fixes for `NovaClient-1.8.9`
1. **Preferred (Zero OptiFine Conflict)**: Move `BossBarModule` (`renderBossHealth`) and `ScoreboardModule` (`renderScoreboard`) out of `@Mixin(GuiIngame.class)` into a Forge event handler listening to **`net.minecraftforge.client.event.RenderGameOverlayEvent.Pre`** (`ElementType.BOSSHEALTH`, or cancelling/replacing HUD scoreboard rendering cleanly). Removing `MixinGuiIngame` eliminates all `avo.class` bytecode collisions with OptiFine M5.
2. **If keeping Mixin on `GuiIngame`**:
   - Upgrade Mixin (`0.6.12-SNAPSHOT` -> `0.7.11-SNAPSHOT` if compatible with ForgeGradle 2.1 / Java 8) and verify `TweakOrder` / `OptiFine` compatibility so `StackMapTable` frames are always remapped.
   - Or target `GuiIngameForge` / verify `MixinGuiIngame` runs without leaving `com/novaclient/mixin/MixinGuiIngame` in `StackMapTable` when `OptiFine_1.8.9_HD_U_M5.jar` is present in `run/mods/`.
3. **Mandatory Verification Gate before releasing `NovaClient-1.8.9` builds**:
   - Launch test MUST include **`OptiFine_1.8.9_HD_U_M5.jar`** + a 1.8.9 Custom Sky pack (`Cosmic_Nebula_FPS_1.8.9.zip` or `Rem_32x_Sky_Effects_1.8.9.zip`) and reach the main menu + enter a world without crash.

---

## 2. Two-Way Compatibility Contract (Client ↔ Resource Packs)

### A. Guarantees from `Resource_Packs_Bundle`
All generated & converted 1.8.9 / 1.21+ Resource Packs follow these rules so `NovaClient`'s `PackOptimizerModule` and renderer never hit OOM, mipmap drops, or broken sprites:
- **Valid Metadata**: `pack.mcmeta` (`pack_format: 1` for 1.8.9, `[34, 99]` for 1.21.x), valid JSON across all `.json` and `.mcmeta` files.
- **Power-of-2 & Atlas Discipline**: Static block/item PNGs strictly power-of-2 (`16×16` or `32×32`) so mipmap level stays at 4; non-sky PNGs capped at `<= 512×512`.
- **Custom Sky Standard (1.8.9)**: `assets/minecraft/mcpatcher/sky/world0/` using verified `3×2` cubemaps (`1536×1024`), standard time format (`5:30`–`18:40`, `18:30`–`5:25`), `blend=replace` / `blend=add`, no missing `source=` references.
- **Clean Archive**: Zero OS junk (`.DS_Store`, `Thumbs.db`, `desktop.ini`, `._*`, `- kopie`).

### B. Guarantees Requested from `NovaClient`
1. **OptiFine Coexistence**: Never break `OptiFine_1.8.9_HD_U_M5.jar` loading (`OptiFineForgeTweaker`) or `avo.class` (`GuiIngame`).
2. **Resource Pack Folder Compatibility**: Keep `PackFolderHelper.shouldUseBuiltinFolderBrowser()` yielding cleanly when `ResourcePackOrganizer` is loaded, and continue scanning subfolders (e.g., `resourcepacks/pack-custum/`) without loading `pack.png` at full resolution into OOM.
3. **Custom Sky / Visual Module Respect**:
   - `TimeChangerModule` (`MixinWorldInfo`) and `WeatherChangerModule` must preserve OptiFine's sky time interpolation without breaking `mcpatcher/sky/world0/` fade windows.
   - `LowFireModule`, `NoEnchantGlintModule`, and `ParticleOptimizerModule` should cleanly toggle off without corrupting custom `particles.png`, `fire_layer_0/1.png`, or `enchanted_item_glint.png` when disabled.
4. **3D Rendering Isolation**: `VoxelRenderer3D` and `CosmeticRenderer` must preserve GL matrix/blend/depth/texture state (`glPushAttrib` / explicit restore) so custom skies, transparent GUIs (`widgets.png`), and particle textures render without tint or state leaks.
