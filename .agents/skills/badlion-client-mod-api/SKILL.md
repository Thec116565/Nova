---
name: badlion-client-mod-api
description: >-
  Implement server-side mod compatibility and restriction handling using the official
  BadlionClientModAPI protocol (channel badlion:mods, modsDisallowed, extra_data, forced
  settings, and CPS limits) across Minecraft Forge 1.8.9 and Fabric 1.21.11 / 26.x clients.
---

# BadlionClientModAPI Protocol Integration (`badlion:mods`)

Use this skill when adding server-controlled mod restrictions, CPS caps, and feature locks compatible with [BadlionClient/BadlionClientModAPI](https://github.com/BadlionClient/BadlionClientModAPI) and [Solar-MC/bomf](https://github.com/Solar-MC/bomf)-style PvP clients.

## Protocol Specification

- **Channel Identifier**: `badlion:mods`
- **Transport**:
  - **Forge 1.8.9**: `S3FPacketCustomPayload` received in `NetHandlerPlayClient.handleCustomPayload` (restore `PacketBuffer.readerIndex` after copying bytes so downstream handlers remain unaffected).
  - **Fabric 1.21.11**: Register `PayloadTypeRegistry.playS2C().register(...)` and `ClientPlayNetworking.registerGlobalReceiver(...)` on `Identifier.fromNamespaceAndPath("badlion", "mods")`.
  - **Fabric 26.1 / 26.2+**: Register `PayloadTypeRegistry.clientboundPlay().register(...)` (note `playS2C` was renamed to `clientboundPlay` in `fabric-networking-api-v1` 6.3.x).
- **Payload Format**: UTF-8 JSON bytes sent via Bukkit/Bungee `sendPluginMessage(plugin, "badlion:mods", bytes)`. Strip any leading framing bytes before `{` if a proxy wraps a length prefix.
  ```json
  {
    "clicksPerSecondLimit": 10,
    "clicksPerSecondLimitRight": 20,
    "modsDisallowed": {
      "Waypoints": { "disabled": true },
      "ToggleSneak": {
        "disabled": false,
        "extra_data": {
          "inventorySneak": { "disabled": true }
        }
      },
      "Animations": {
        "disabled": false,
        "extra_data": {
          "removeHitDelay": { "forced": true }
        }
      }
    }
  }
  ```

## Client-Side State Isolation Rules (Critical)

1. **Preserve User Preferences**: Keep `userEnabled` separate from `serverLocked`. `isEnabled()` returns `userEnabled && !serverLocked`, while `ConfigManager.exportCurrentSnapshot()` MUST serialize `userEnabled` so temporary server bans never overwrite the player's `config.json`.
2. **Disconnect Cleanup**: Listen to `FMLNetworkEvent.ClientDisconnectionFromServerEvent` (1.8.9) and `ClientPlayConnectionEvents.DISCONNECT` (Fabric) to clear all `serverLocked`, `extra_data`, and CPS cap states immediately on leave.
3. **Sub-Feature & Forced Flags**:
   - `ToggleSneak.disabled` or `ToggleSneak.extra_data.inventorySneak.disabled` locks `toggleSneak` sub-setting on `ToggleSprintModule`.
   - `Coordinates.extra_data.biomeEnabled.disabled` / `hideBiome` hides biome text without disabling XYZ coordinates.
   - `Animations.extra_data.removeHitDelay.forced` (1.8.9) permits/forces `HitDelayFixModule`.
   - `clicksPerSecondLimit` / `clicksPerSecondLimitRight` (`<= 0` = unlimited) enforce or display server CPS limits.
4. **UI & Launcher Sync**:
   - Show `[SERVER KHÓA]` badge on locked module cards in `GuiNovaMenu` and block manual toggle while locked.
   - Write active server policy snapshot to `config/novaclient/server_policy.json` (and clear on disconnect) so the external Launcher can display real-time server compliance status.

## Verification
- Build all client targets (`1.8.9`, `1.21.11`, `26.1`, `26.2`) after updating networking/mixin files.
- Test JSON parsing with real `BadlionClientModAPI` sample payloads (full `modsDisallowed`, `extra_data`, `forced`, CPS caps, and disconnect reset).
