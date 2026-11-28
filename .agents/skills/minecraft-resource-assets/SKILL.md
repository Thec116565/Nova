---
name: minecraft-resource-assets
description: Kiểm tra cấu trúc Resource Pack, định dạng pack_format, gán CustomModelData (CMD), texture và đóng gói .zip.
---
# Minecraft Asset Architecture & Resource Pack Compiling Skill
## Instructions
1. Enforce structural integrity check on target folder: Require `pack.mcmeta` at root and asset paths at `assets/minecraft/textures/`.
2. Automatically validate `pack_format` inside metadata json relative to engine specifications (e.g., Format 34 for 1.21).
3. Read and write custom model overrides into item predicate files to align with Paper Server item attachments.
4. Compress production packages securely using shell scripts:
   `Compress-Archive -Path "assets/*", "pack.mcmeta", "pack.png" -DestinationPath "build/ResourcePack.zip" -Force`
