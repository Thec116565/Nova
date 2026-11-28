---
name: minecraft-launcher-engine
description: >-
  Build and verify a multi-version Minecraft Java Launcher (1.8.9 Forge, 1.21.x/26.x Fabric)
  with version JSON inheritance resolution, Windows library/natives extraction, multi-JDK
  routing (Java 8/17/21/25), per-version mod isolation (-Dfabric.modsFolder & mods/<ver>),
  offline UUID v3 generation, and pre-launch validation.
---

# Minecraft Multi-Version Launcher Engine

Use this skill when building, debugging, or extending a Minecraft Java launcher targeting legacy Forge (1.8.9) and modern Fabric (1.21.11, 26.1, 26.2+) installations on Windows.

## Core Resolution Pipeline

1. **Game Directory Discovery & Fallback**
   - Probe candidate game directories in order:
     1. `%APPDATA%\.tlauncher\legacy\Minecraft\game`
     2. `%APPDATA%\.minecraft`
     3. Custom isolated directory (e.g., `%APPDATA%\.novaclient`)
   - Allow cross-directory fallback when resolving `libraries/` and `assets/` so incomplete profiles (such as `.minecraft` Forge lacking legacy jars) still launch cleanly if `.tlauncher` holds the jars.

2. **Version JSON Inheritance (`inheritsFrom`)**
   - Recursively merge child version JSON over parent (`inheritsFrom`) up to depth 5:
     - Concatenate `libraries` (child first, deduplicated by `group:artifact:classifier` keeping child priority).
     - Concatenate `arguments.jvm` and `arguments.game` when present; preserve legacy `minecraftArguments` string if modern `arguments` is absent.
     - Inherit `assetIndex`, `assets`, `javaVersion`, `jar`, and `mainClass` (child overrides parent).

3. **Multi-JDK Routing (Mandatory)**
   - Inspect `javaVersion.majorVersion` (or fall back by MC version):
     - `1.8.9` / `<= 1.16.5` -> **Java 8** (`jdk-8*` / `jre-legacy`)
     - `1.17` – `1.20.4` -> **Java 17** (`jdk-17*` / `java-runtime-gamma`)
     - `1.20.5` – `1.21.11` -> **Java 21** (`jre-21*` / `java-runtime-delta`)
     - `26.1` / `26.2`+ -> **Java 25** (`jdk-25*` / `java-runtime-epsilon`)
   - Never launch 1.8.9 Forge on Java 17/21/25 (`LaunchClassLoader` crashes on `URLClassLoader` assumptions), and never launch 26.x on Java 8/17.

4. **Libraries, Natives, and Classpath Assembly**
   - Evaluate `rules` on every library entry for `os.name == "windows"`.
   - Resolve jar path from `downloads.artifact.path` or Maven coordinate `group:artifact:version[:classifier][@ext]`.
   - For entries with `natives.windows` (substituting `${arch}` -> `64`), extract `.dll` files into `<gameDir>/versions/<id>/natives/` honoring `extract.exclude` (`META-INF/`), skipping already-present DLLs unless empty.
   - Append the version jar (`versions/<jar>/<jar>.jar`, falling back to `versions/<id>/<id>.jar`) at the end of the classpath.

5. **Per-Version Mod Isolation**
   - Store mods under `<gameDir>/mods/<mc_version>/` (`1.8.9`, `1.21.11`, `26.1`, `26.2`) instead of root `mods/`.
   - For Fabric launchers, inject `-Dfabric.modsFolder=${game_directory}/mods/<mc_version>` into JVM args (replacing any stale `-Dfabric.modsFolder=...`).
   - For Forge 1.8.9, keep root `mods/` free of cross-version jars because FML 1.8.9 scans both `mods/` and `mods/1.8.9/`.

6. **Offline Auth & Placeholder Substitution**
   - Generate deterministic Offline UUID v3 matching Minecraft's `UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(UTF_8))`.
   - Substitute all placeholders (`${auth_player_name}`, `${version_name}`, `${game_directory}`, `${assets_root}`, `${assets_index_name}`, `${auth_uuid}`, `${auth_access_token}`, `${user_type}`, `${user_properties}`, `${version_type}`, `${natives_directory}`, `${launcher_name}`, `${launcher_version}`, `${classpath}`).

## Verification Checklist
- Run a dry-run command builder test verifying:
  - Resolved `java.exe` reports the expected major version (`1.8` / `21` / `25`).
  - Zero missing classpath `.jar` files for every target profile (`Forge 1.8.9`, `Fabric 1.21.11`, `Fabric 26.1`, `Fabric 26.2`).
  - `natives/` contains `lwjgl*.dll` / platform DLLs.
  - `-Dfabric.modsFolder=...` points to the exact version subfolder.
