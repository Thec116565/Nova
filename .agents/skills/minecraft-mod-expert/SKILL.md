---
name: minecraft-mod-expert
description: Chuyên gia modding đa nền tảng (Fabric, Forge, NeoForge). Xử lý Mixin, Bytecode, Data Components và sửa lỗi crash.
---
# Minecraft Multi-Loader Advanced Modding Skill
## Instructions
1. Detect Mod Loader environment dynamically: Look for `fabric.mod.json` for Fabric or `mods.toml` for Forge/NeoForge.
2. Adapt targeted JDK toolchain parameters relative to system state:
   - For Minecraft 1.20.1 and lower: Invoke JDK 17 environment variables.
   - For Minecraft 1.21 and higher: Invoke JDK 21 environment variables.
3. Automatically perform decompilation workspace hooks on initialization: `./gradlew genSources`.
4. Resolve bytecode manipulation errors, mixin crashes, and data generation tasks via automated terminal execution: `./gradlew build --no-daemon`.
5. Isolate Client-only graphics/rendering code from dedicated server tasks to avoid "Physical Client on Dedicated Server" crashes.
