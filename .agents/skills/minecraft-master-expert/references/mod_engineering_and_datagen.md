# Mod Java Engineering & Data-Driven Content Reference

## 1. Professional Java Architecture for Minecraft Mods
1. **Before Writing Any Code**:
   - Determine the **Fact Sheet**: Target MC version (`1.20.1`, `1.21.1`, `1.21.11`, `26.1+`), Loader (`Fabric`, `NeoForge`, `Forge`, `Quilt`), and Java version (`17`, `21`, `25`).
   - **Never guess API signatures**: Inspect decompiled vanilla/loader classes in the workspace or official porting primers.
   - Match the project's existing package layout and coding conventions.
2. **Clean Multi-Loader Separation**:
   - **Common Module** (`common/`): Pure game logic, registries via abstractions/suppliers, codecs, data components, packet payload records. Zero direct loader imports.
   - **Loader Modules** (`fabric/`, `neoforge/`): Entrypoints (`ModInitializer`, `@Mod`), `DeferredRegister` / `Registry.register`, event bus wiring, networking registration.
   - **Client Subpackage** (`client/`): Screens, renderers, key mappings, particle providers, HUD overlays. Must NEVER be referenced by common or server classes.
3. **Ten Commandments of Bug-Free Modding**:
   - **Registration**: Register only during the registration phase (`DeferredRegister` on NeoForge/Forge; `Registry.register` inside `onInitialize()` on Fabric). Store `Supplier<T>` or `Holder<T>`, never raw instances in static fields before registration.
   - **Logical vs. Physical Sides**: Check `!level.isClientSide()` (or `!world.isClient()`) for gameplay logic. Isolate `net.minecraft.client.*` imports strictly behind `@Environment(EnvType.CLIENT)` / `Dist.CLIENT` entrypoints. Always test on a **Dedicated Server** (`./gradlew runServer`).
   - **Thread Safety**: Mutate world/entity/chunk state ONLY on the main server/render thread (`server.execute(...)` / `client.execute(...)` inside network payload handlers). Never perform blocking HTTP/disk I/O on the tick thread.
   - **World-Scoped State**: Never store world/player state in `static` collections (leaks across singleplayer world switches). Use `SavedData` / `PersistentState`, `DataComponentType`, or Loader Attachments (`AttachmentType`).
   - **Item Data Components (`1.20.5+`)**: Raw `ItemStack.getOrCreateTag()` (NBT) was removed in 1.20.5. Define custom `DataComponentType<T>` backed by a `Codec<T>` (disk persistence) and `StreamCodec<RegistryFriendlyByteBuf, T>` (network sync), using a Java `record` as `T`.
   - **Modern Networking (`1.20.5+`)**: Use `CustomPacketPayload` records with `CustomPacketPayload.Type<T>` and `StreamCodec`. Always validate ranges, distances, and permissions on the server when handling client-to-server payloads.
   - **ResourceLocation Construction (`1.21+`)**: `new ResourceLocation(ns, path)` constructor is private/removed in 1.21+; use `ResourceLocation.fromNamespaceAndPath(MOD_ID, path)` or `ResourceLocation.withDefaultNamespace(path)`.
   - **Performance**: Zero object allocations or reflection inside `tick()`, `render()`, or `getShape()`. Cache `BlockPos.MutableBlockPos` where appropriate; profile with **Spark** before micro-optimizing.
   - **Cross-Mod Compatibility**: Use Common Tags (`c:ingots/copper`, `c:ores`) instead of hardcoding mod IDs. Guard optional mod integrations with `FabricLoader.getInstance().isModLoaded("id")` or `ModList.get().isLoaded("id")`.
   - **Logging**: Use SLF4J (`LoggerFactory.getLogger(MOD_ID)`), never `System.out.println` or `e.printStackTrace()`.

---

## 2. Data-Driven Content (`data/` and `assets/`)

### Golden Rule of Data/Resource JSON
JSON schemas and folder names change between minor versions. **Extract a vanilla reference file from the target version's `<version>.jar` first**:
```bash
python scripts/vanilla_lookup.py <client.jar> list 'data/minecraft/recipe/*sword*'
python scripts/vanilla_lookup.py <client.jar> cat  'data/minecraft/recipe/diamond_sword.json'
python scripts/vanilla_lookup.py <client.jar> cat  'assets/minecraft/items/diamond_sword.json'
```

### Plural → Singular Folder Rename (`1.20.x` vs. `1.21+`)

| Content Type | Legacy (`≤ 1.20.6`) | Modern (`≥ 1.21` incl. `1.21.11` & `26.x`) |
| :--- | :--- | :--- |
| **Recipes** | `data/<ns>/recipes/` | `data/<ns>/recipe/` |
| **Loot Tables** | `data/<ns>/loot_tables/` | `data/<ns>/loot_table/` |
| **Advancements** | `data/<ns>/advancements/` | `data/<ns>/advancement/` |
| **Functions** | `data/<ns>/functions/` | `data/<ns>/function/` |
| **Structures** | `data/<ns>/structures/` | `data/<ns>/structure/` |
| **Predicates** | `data/<ns>/predicates/` | `data/<ns>/predicate/` |
| **Item Modifiers** | `data/<ns>/item_modifiers/` | `data/<ns>/item_modifier/` |
| **Block / Item Tags** | `data/<ns>/tags/blocks/`, `tags/items/` | `data/<ns>/tags/block/`, `tags/item/` |

### Era-Specific Resource & Data Changes
- **`≥ 1.19.3`**: Custom texture directories outside `textures/block/` and `textures/item/` must be stitched in `assets/<ns>/atlases/blocks.json`.
- **`≥ 1.20.5`**: Recipes (`result`) and loot functions (`set_components`) use `"components": {...}` instead of `"nbt"`. In 1.21.2+, shaped recipe `"key"` ingredients use concise string IDs or tags (`"minecraft:stick"`, `"#minecraft:planks"`).
- **`≥ 1.21.2`**: Custom armor rendering requires `assets/<ns>/equipment/<material>.json` and textures in `assets/<ns>/textures/entity/equipment/humanoid/` and `humanoid_leggings/`.
- **`≥ 1.21.4`**: Every item requires `assets/<ns>/items/<item_id>.json` pointing to `assets/<ns>/models/item/<item_id>.json`.
- **`26.1+`**: Villager trades and several previously hardcoded registries are now data-driven JSON files under `data/`.

### Complete Checklist for Adding a New Item or Block
1. **New Item**:
   - Register `Item` in code with ID `<ns>:<name>` and add to a `CreativeModeTab`.
   - `assets/<ns>/lang/en_us.json` → `"item.<ns>.<name>": "Display Name"` (note: in 1.21.2+, block/item translation keys check item model/registry conventions — verify against vanilla).
   - `assets/<ns>/textures/item/<name>.png` (16×16 RGBA PNG).
   - `assets/<ns>/models/item/<name>.json` (`"parent": "minecraft:item/generated"`, `"textures": {"layer0": "<ns>:item/<name>"}`).
   - `assets/<ns>/items/<name>.json` (required on **1.21.4+**).
   - `data/<ns>/recipe/<name>.json` + `data/c/tags/item/...` as appropriate.
2. **New Block**:
   - Register `Block` + `BlockItem`.
   - `assets/<ns>/lang/en_us.json` → `"block.<ns>.<name>": "Display Name"`.
   - `assets/<ns>/blockstates/<name>.json` → points to `assets/<ns>/models/block/<name>.json`.
   - `assets/<ns>/models/item/<name>.json` (`"parent": "<ns>:block/<name>"`) + `assets/<ns>/items/<name>.json` (on **1.21.4+**).
   - `assets/<ns>/textures/block/<name>.png`.
   - `data/<ns>/loot_table/blocks/<name>.json` (drop self or silk-touch/fortune ore drops).
   - `data/minecraft/tags/block/mineable/pickaxe.json` + `needs_iron_tool.json`.
3. **Prefer Datagen for >5 Assets**: Use `fabric-datagen` (`FabricDataGenerator`) or NeoForge `GatherDataEvent` (`./gradlew runData`) so version-specific JSON syntax is generated by the game engine itself.
