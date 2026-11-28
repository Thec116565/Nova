---
name: minecraft-client-optimization
description: Tối ưu client Minecraft 1.8.9 (ForgeGradle/MCP), chuẩn hóa SilentRotation/GCD/PacketOrder cho GrimAC & Hypixel, lọc Shop NPC/AntiBot và tối ưu BedBreaker, KillAura, chunk scanning.
---
# Minecraft 1.8.9 Client Optimization Skill

## Instructions
1. **Verify Environment & Build First**: Confirm Java 8 (`1.8`) and run `./gradlew compileJava compileAddonsJava --no-daemon` before and after edits. Respect the client/addon boundary (`src/main/java` cannot import default-package addons in `src/addons/`).
2. **Pre-Movement Tick Execution (Grim `Post` / `PacketOrder`)**:
   - Execute combat attacks, block breaking, and slot swaps inside `EventLiving` / `EventSilentRotation` / `EventSilentRotation.Post` / `EventTick` (before `C03PacketPlayer`), never in render callbacks (`EventRender2D` / `EventRenderWorldLast`).
   - Guard against `mc.thePlayer.isUsingItem()`, `BadPacketsManager.serverUsingItem()`, and `ServerInfo.isInGuiServerSide()` before attacking, swinging, swapping slots, or breaking blocks.
3. **Silent Rotations & GCD**:
   - Always write target yaw/pitch on every active tick so `SilentRotationManager` does not reset `modified = false` and snap back to camera angles.
   - Keep rotations patched on the mouse GCD and clamp pitch strictly to `[-90, 90]`.
4. **Shop NPC & AntiBot Filtering**:
   - Filter out server/shop NPCs (`EntityPlayer` dummies from Citizens2, Hypixel, BedWars1058, ZNPCs) via UUID version (`uuid.version() == 2`), invalid usernames (`§`, spaces, empty, `length > 16`, `CIT-`, `[NPC]` anywhere in stripped display name), and per-tick cached `EntityArmorStand` shop hologram proximity checks.
   - Memoize bot/NPC and tab-list lookups per `totalWorldTime` tick to prevent per-entity overhead.
5. **BedBreaker & Combat Coordination**:
   - Use `BlockPos.MutableBlockPos` and eye-to-AABB clamped distances when scanning/checking block reach.
   - Ignore liquids (`Material.isLiquid()`) and non-colliding blocks (`!block.canCollideCheck`) when checking bed exposure.
   - Coordinate hotbar swaps and active breaking via `Module.isSwappingHotbar()` and `Module.isBreakingBlock()` so `KillAura` and `AutoWeapon` do not fight `Breaker` rotations or slots.
6. **Render & Chunk Scan Performance**:
   - Skip `ExtendedBlockStorage == null` / `isEmpty()` sections before indexing blocks in chunk scanners (`BedPlates`), and batch GL state setup (`beginWorldOverlay` / `endWorldOverlay`) outside entity loops (`ESP`).
