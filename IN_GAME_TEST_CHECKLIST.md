# In-Game Test Checklist — Phase 1 Pilot

## Setup Instructions
1. Copy `out/Meow_1.21.11.zip` and `out/MikuSky_1.21.11.zip` to your `.minecraft/resourcepacks/` directory.
2. Launch Minecraft Java 1.21.11 using a client with OptiFine (or Fabric with Continuity / ETF / EMF / Custom Colors).
3. In Options -> Resource Packs, move the converted pack to the top of the selected list.

## Test Matrix

### 1. Meow (`out/Meow_1.21.11.zip`)
- [ ] **Pack Selection Screen**: Pack appears without incompatibility warning; description displays `By:zasua999 16x `; icon displays cleanly.
- [ ] **Basic Blocks**: Inspect stone, dirt, grass, cobblestone, wooden planks, and stained glass blocks. Verify transparency and culling.
- [ ] **HUD & Widgets**: Check hotbar, selection box, crosshair, hearts, armor, air, and hunger bars.
- [ ] **GUI Containers**: Open chest, furnace, dispenser, crafting table, and hopper. Verify inventory slot alignment.
- [ ] **Items**: Hold swords, pickaxes, axes, bows, and food items. Verify hand transforms.
- [ ] **Armor**: Equip chainmail, iron, gold, diamond, and leather armor. Check 3D equipment rendering.
- [ ] **Custom Sounds**: Verify explosion sound effects (`entity.generic.explode`) and Ender Dragon growls (`entity.ender_dragon.growl`). Check that other vanilla sounds (footsteps, ambient) continue playing normally.
- [ ] **Custom Sky**: Look at the sky at daytime (12:00), sunset (18:00), and nighttime (20:00). (Note: starfield01/02 are pre-existing missing files).
- [ ] **Custom Colors**: Verify XP level number text color matches `#ec90ad` (OptiFine custom color).

### 2. Miku Sky (`out/MikuSky_1.21.11.zip`)
- [ ] **Pack Selection Screen**: Pack loads cleanly at root with description `vRiru`.
- [ ] **Custom Skybox Day**: Set time to day (`/time set 6000`). Verify day clouds and rotation.
- [ ] **Custom Skybox Sunset / Night**: Set time to sunset (`/time set 12500`) and night (`/time set 18000`). Verify transition and starfield. (Note: cloud2.png was pre-existing missing in the original pack).
