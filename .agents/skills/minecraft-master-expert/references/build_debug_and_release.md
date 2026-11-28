# Mod Build, Crash Debugging, Mixin & Release Reference

## 1. Build Audit & Compile-Fix Workflow
1. **Audit Toolchain First**:
   ```bash
   python scripts/check_build_setup.py <project_dir>
   ```
   Fix all `ERROR` items in `gradle.properties`, `build.gradle(.kts)`, `settings.gradle(.kts)`, and `gradle-wrapper.properties` **before** editing Java source code.
2. **Compile-Fix Loop**:
   - Run `./gradlew compileJava` (or `gradlew.bat build` on Windows).
   - **Fix the first compiler error first**: In Java, a single broken import or changed record signature causes dozens of cascading errors. Fix up to 5 root errors per iteration, then re-run compilation.
3. **Yarn → Mojang Mappings Migration (Required Before 26.x on Fabric)**:
   - On **1.21.11** (the final obfuscated release), run `./gradlew migrateMappings --mappings "net.minecraft:mappings:1.21.11"` (or switch `loom.officialMojangMappings()` in `build.gradle`), replace mapped sources, verify build, and commit before bumping to `26.1+`.

---

## 2. Crash Report & `latest.log` Triage Matrix

Always run `python scripts/analyze_crash.py <log_file>` first, then quote:
1. **Environment**: Minecraft version, Loader + version, Java version.
2. **Root Cause**: The **last** (deepest) `Caused by:` line in the stack trace.
3. **Culprit**: `Suspected Mod(s)` or the highest stack frame belonging to a mod package / Mixin handler.

| Exception / Log Signature | Root Cause | Definitive Fix |
| :--- | :--- | :--- |
| `UnsupportedClassVersionError: ... class file version 65.0 / 69.0` | Running with an older Java runtime than the mod/game was compiled for (`65` = Java 21, `69` = Java 25, `61` = Java 17, `52` = Java 8). | Switch launcher/IDE/Gradle JVM to match the Minecraft version's required JDK. |
| `NoSuchMethodError` / `NoSuchFieldError` / `NoClassDefFoundError` | Binary incompatibility: Mod compiled against different mappings (Yarn vs Mojang), wrong MC minor version (e.g., 1.21.1 mod on 1.21.4/1.21.11), or missing library. | Install the exact build for the target MC version + loader, or recompile against the target version's SDK. |
| `MixinApplyError` / `InvalidInjectionException` / `MixinTransformerError` | Mixin target method signature, bytecode descriptor, or `@At("INVOKE")` target changed across MC versions, or another mod `@Overwrite`/`@Redirect`ed the same method. | Inspect target class in the target MC version; update method descriptor/name; replace `@Redirect`/`@Overwrite` with `@Inject` or MixinExtras `@WrapOperation` / `@ModifyExpressionValue`. |
| `RuntimeException: Cannot load class ... in environment type SERVER` / `Dist.CLIENT` | Common/server code references a client-only class (`Minecraft`, `Screen`, `KeyMapping`, `RenderSystem`). | Move client references to the client entrypoint or client-only helper class; check mixin config `client` vs `mixins` arrays. |
| `IllegalStateException: Registry is already frozen` / `Registry object not present` | Registering content too late (after mod init) or calling `.get()` on a `DeferredHolder`/`RegistryObject` statically before registration runs. | Register strictly during mod initialization / `RegisterEvent`; pass `Supplier` references instead of calling `.get()` during class loading. |
| `CompletionException: json.JsonSyntaxException` / `Unable to load model` / `Missing texture` | Malformed JSON (trailing comma, comments), uppercase characters in resource path, missing `items/<id>.json` (1.21.4+), or missing atlas entry (1.19.3+). | Run `python scripts/validate_pack.py <dir>` and inspect `logs/latest.log` for `"Unable to load"` / `"Couldn't parse"`. |
| `Sodium` / `Iris` / `Indium` FRAPI Rendering Crash (`NullPointerException` at `BakedModel` / `MeshBuilder`) | Mod uses Fabric Rendering API (FRAPI) on Sodium `< 0.6.0` (MC `≤ 1.20.1/1.21`) without **Indium**, or uses incompatible custom core shaders with Iris. | For Sodium `< 0.6.0`, install **Indium**; for Sodium `≥ 0.6.0` (MC `1.21.1+`), remove Indium (FRAPI is built into Sodium 0.6+ and old Indium causes crashes!). |

---

## 3. Mixin Engineering Discipline
1. **Hierarchy of Safety** (most compatible → least compatible):
   - `@ModifyExpressionValue` / `@WrapOperation` (MixinExtras — composable across multiple mods!)
   - `@Inject` (non-cancellable or conditional `cir.setReturnValue(...)`)
   - `@ModifyVariable` / `@ModifyArg`
   - `@Redirect` (breaks if any second mod redirects the same call — avoid whenever possible)
   - `@Overwrite` (last resort only; guaranteed conflict with other mods touching the method)
2. **Client vs. Common Separation**:
   - Always split mixin declarations in `yourmod.mixins.json` into `"mixins": [...]` (common/server-safe) and `"client": [...]` (client-only targets).
3. **Compatibility Level**:
   - Set `"compatibilityLevel": "JAVA_21"` for 1.20.5–1.21.11, `"JAVA_25"` (or highest supported by Loader's Sponge/Fabric Mixin) for 26.x, `"JAVA_17"` for 1.18–1.20.4.

---

## 4. Pre-Release & Packaging Checklist
1. **Run JAR Inspector**:
   ```bash
   python scripts/inspect_jar.py build/libs/<mod-version>.jar
   ```
2. **Verify All Release Gate Criteria**:
   - [ ] **Version String**: Follows SemVer + MC version suffix (e.g., `1.2.0+1.21.11` or `2.0.0+26.1`).
   - [ ] **Placeholder Expansion**: No unexpanded `${version}` or `${mod_id}` in `fabric.mod.json` or `META-INF/neoforge.mods.toml`.
   - [ ] **Explicit Version Bounds**: Set both lower and upper Minecraft version bounds (e.g., `">=1.21.11 <=1.21.11"` or `"[26.1, 26.2)"`) so users don't crash loading a binary-incompatible jar.
   - [ ] **Fabric Dependency ID**: Uses `"fabric-api"` (never `"fabric"`).
   - [ ] **Bytecode Major Version**: Matches target MC Java version (`65` for 1.20.5–1.21.11, `69` for 26.x).
   - [ ] **License & Icon**: `LICENSE` file and square `icon.png` (128×128+) present inside the JAR.
   - [ ] **Resource Packs**: Validated with `scripts/validate_pack.py` (0 errors) and packaged with `scripts/pack_zip.py` so `pack.mcmeta` sits at the archive root.
