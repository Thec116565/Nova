package com.novaclient.core;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Saved user profiles manager for modern Fabric editions (1.21.11 / 26.x),
 * with built-in "LilKick Profile" matching LilKick_Profile.zip and Badlion .zip import support.
 */
public final class ProfileManager {
    public static final Path PROFILES_DIR = ConfigManager.CONFIG_DIR.resolve("profiles");
    public static final Path IMPORT_DIR = PROFILES_DIR.resolve("import");
    private static String activeProfileName = "";

    public static class ProfileEntry {
        public final Path file;
        public final String name;
        public final String description;
        public final long updatedAt;
        public final int enabledCount;
        public final int totalCount;
        public final boolean builtin;

        public ProfileEntry(Path file, String name, String description, long updatedAt,
                            int enabledCount, int totalCount, boolean builtin) {
            this.file = file;
            this.name = name;
            this.description = description;
            this.updatedAt = updatedAt;
            this.enabledCount = enabledCount;
            this.totalCount = totalCount;
            this.builtin = builtin;
        }
    }

    private ProfileManager() {}

    public static String getActiveProfileName() { return activeProfileName; }
    public static void setActiveProfileName(String name) { activeProfileName = name == null ? "" : name; }

    public static void init() {
        try {
            Files.createDirectories(PROFILES_DIR);
            Files.createDirectories(IMPORT_DIR);
        } catch (IOException ignored) {}
        ensureDefaultProfiles(false);
    }

    public static void ensureDefaultProfiles(boolean forceReset) {
        try { Files.createDirectories(PROFILES_DIR); } catch (IOException ignored) {}
        Path toiUuFps = PROFILES_DIR.resolve("toi_uu_fps.json");
        if (forceReset || !Files.exists(toiUuFps)) writeProfileJson(toiUuFps, buildToiUuFpsBedwarsProfileJson());
        Path lilkick = PROFILES_DIR.resolve("lilkick_profile.json");
        if (forceReset || !Files.exists(lilkick)) writeProfileJson(lilkick, buildLilKickProfileJson());
        Path pvpStd = PROFILES_DIR.resolve("pvp_tieu_chuan.json");
        if (forceReset || !Files.exists(pvpStd)) writeProfileJson(pvpStd, buildStandardPvpProfileJson());
        Path ultra = PROFILES_DIR.resolve("sieu_fps_may_yeu.json");
        if (forceReset || !Files.exists(ultra)) writeProfileJson(ultra, buildUltraFpsProfileJson());
    }

    public static List<ProfileEntry> listProfiles() {
        List<ProfileEntry> out = new ArrayList<>();
        try {
            Files.createDirectories(PROFILES_DIR);
            try (var stream = Files.list(PROFILES_DIR)) {
                stream.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                    .forEach(p -> {
                        try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                            JsonObject obj = JsonParser.parseReader(r).getAsJsonObject();
                            String name = obj.has("name") ? obj.get("name").getAsString() : stripExt(p.getFileName().toString());
                            String desc = obj.has("description") ? obj.get("description").getAsString() : "";
                            long updated = obj.has("updatedAt") ? obj.get("updatedAt").getAsLong() : Files.getLastModifiedTime(p).toMillis();
                            boolean builtin = obj.has("builtin") && obj.get("builtin").getAsBoolean();
                            int enabled = 0, total = 0;
                            if (obj.has("modules") && obj.get("modules").isJsonObject()) {
                                JsonObject mods = obj.getAsJsonObject("modules");
                                total = mods.entrySet().size();
                                for (Map.Entry<String, JsonElement> e : mods.entrySet()) {
                                    if (e.getValue().isJsonObject() && e.getValue().getAsJsonObject().has("enabled")
                                            && e.getValue().getAsJsonObject().get("enabled").getAsBoolean()) {
                                        enabled++;
                                    }
                                }
                            }
                            out.add(new ProfileEntry(p, name, desc, updated, enabled, Math.max(total, ModuleManager.getAll().size()), builtin));
                        } catch (Exception ignored) {}
                    });
            }
        } catch (IOException ignored) {}

        out.sort((a, b) -> {
            boolean aAct = a.name.equalsIgnoreCase(activeProfileName);
            boolean bAct = b.name.equalsIgnoreCase(activeProfileName);
            if (aAct != bAct) return aAct ? -1 : 1;
            boolean aTu = "T\u1ed1i \u01b0u FPS".equalsIgnoreCase(a.name);
            boolean bTu = "T\u1ed1i \u01b0u FPS".equalsIgnoreCase(b.name);
            if (aTu != bTu) return aTu ? -1 : 1;
            boolean aLk = "LilKick Profile".equalsIgnoreCase(a.name);
            boolean bLk = "LilKick Profile".equalsIgnoreCase(b.name);
            if (aLk != bLk) return aLk ? -1 : 1;
            return Long.compare(b.updatedAt, a.updatedAt);
        });
        return out;
    }

    public static ProfileEntry saveNew(String rawName, String rawDesc) {
        try { Files.createDirectories(PROFILES_DIR); } catch (IOException ignored) {}
        String cleanName = (rawName == null || rawName.trim().isEmpty())
            ? ("Cau hinh " + (listProfiles().size() + 1)) : rawName.trim();
        String cleanDesc = (rawDesc == null || rawDesc.trim().isEmpty())
            ? "C\u1ea5u h\u00ecnh t\u00f9y ch\u1ec9nh \u0111\u00e3 l\u01b0u" : rawDesc.trim();

        String slug = toSafeSlug(cleanName);
        Path target = PROFILES_DIR.resolve(slug + ".json");
        int idx = 2;
        while (Files.exists(target)) {
            target = PROFILES_DIR.resolve(slug + "_" + idx + ".json");
            idx++;
        }
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", cleanName);
        root.addProperty("description", cleanDesc);
        root.addProperty("builtin", false);
        root.addProperty("updatedAt", System.currentTimeMillis());
        writeProfileJson(target, root);
        activeProfileName = cleanName;
        ConfigManager.save();
        return findByFile(target);
    }

    public static boolean overwrite(ProfileEntry entry) {
        if (entry == null || entry.file == null) return false;
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", entry.name);
        root.addProperty("description", entry.description);
        root.addProperty("builtin", entry.builtin);
        root.addProperty("updatedAt", System.currentTimeMillis());
        writeProfileJson(entry.file, root);
        activeProfileName = entry.name;
        ConfigManager.save();
        return true;
    }

    public static boolean rename(ProfileEntry entry, String newName, String newDesc) {
        if (entry == null || entry.file == null || !Files.exists(entry.file)) return false;
        try (Reader r = Files.newBufferedReader(entry.file, StandardCharsets.UTF_8)) {
            JsonObject obj = JsonParser.parseReader(r).getAsJsonObject();
            String finalName = (newName == null || newName.trim().isEmpty()) ? entry.name : newName.trim();
            String finalDesc = (newDesc == null || newDesc.trim().isEmpty()) ? entry.description : newDesc.trim();
            obj.addProperty("name", finalName);
            obj.addProperty("description", finalDesc);
            obj.addProperty("updatedAt", System.currentTimeMillis());
            writeProfileJson(entry.file, obj);
            if (entry.name.equalsIgnoreCase(activeProfileName)) {
                activeProfileName = finalName;
                ConfigManager.save();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean delete(ProfileEntry entry) {
        if (entry == null || entry.file == null) return false;
        try {
            boolean ok = Files.deleteIfExists(entry.file);
            if (ok && entry.name.equalsIgnoreCase(activeProfileName)) {
                activeProfileName = "";
                ConfigManager.save();
            }
            return ok;
        } catch (IOException e) {
            return false;
        }
    }

    public static boolean apply(ProfileEntry entry) {
        if (entry == null || entry.file == null || !Files.exists(entry.file)) return false;
        try (Reader r = Files.newBufferedReader(entry.file, StandardCharsets.UTF_8)) {
            JsonObject obj = JsonParser.parseReader(r).getAsJsonObject();
            obj.addProperty("activeProfile", entry.name);
            ConfigManager.applySnapshot(obj, false);
            applyOptionalVideoSettings(obj);
            activeProfileName = entry.name;
            ConfigManager.save();
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private static void applyOptionalVideoSettings(JsonObject obj) {
        if (!obj.has("videoSettings") || !obj.get("videoSettings").isJsonObject()) return;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.options == null) return;
        JsonObject vs = obj.getAsJsonObject("videoSettings");
        if (vs.has("viewBobbing")) mc.options.bobView().set(vs.get("viewBobbing").getAsBoolean());
        if (vs.has("entityShadows")) mc.options.entityShadows().set(vs.get("entityShadows").getAsBoolean());
        if (vs.has("enableVsync")) mc.options.enableVsync().set(vs.get("enableVsync").getAsBoolean());
        if (vs.has("clouds") && vs.get("clouds").getAsInt() == 0) mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        if (vs.has("maxRenderDistance")) {
            int maxR = vs.get("maxRenderDistance").getAsInt();
            if (mc.options.renderDistance().get() > maxR) mc.options.renderDistance().set(maxR);
        }
        if (vs.has("minFpsLimit") && mc.options.framerateLimit().get() < vs.get("minFpsLimit").getAsInt()) {
            mc.options.framerateLimit().set(vs.get("minFpsLimit").getAsInt());
        }
        mc.options.save();
    }

    public static boolean applyByName(String name) {
        if (name == null || name.trim().isEmpty()) return false;
        String q = name.trim().toLowerCase(Locale.ROOT);
        for (ProfileEntry e : listProfiles()) {
            if (e.name.toLowerCase(Locale.ROOT).equals(q) || stripExt(e.file.getFileName().toString()).toLowerCase(Locale.ROOT).equals(q)) {
                return apply(e);
            }
        }
        for (ProfileEntry e : listProfiles()) {
            if (e.name.toLowerCase(Locale.ROOT).contains(q)) return apply(e);
        }
        return false;
    }

    public static int importAllFromImportFolder() {
        try { Files.createDirectories(IMPORT_DIR); } catch (IOException ignored) {}
        int count = 0;
        try (var stream = Files.list(IMPORT_DIR)) {
            for (Path p : stream.toList()) {
                String lower = p.getFileName().toString().toLowerCase(Locale.ROOT);
                if (Files.isRegularFile(p) && (lower.endsWith(".zip") || lower.endsWith(".json"))) {
                    if (importFromFile(p.toFile()) != null) count++;
                }
            }
        } catch (IOException ignored) {}
        return count;
    }

    public static ProfileEntry importFromFile(File file) {
        if (file == null || !file.isFile()) return null;
        try {
            String name = stripExt(file.getName());
            String desc = "\u0110\u00e3 nh\u1eadp t\u1eeb " + file.getName();
            JsonObject dataObj = null;
            if (file.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
                try (ZipFile zip = new ZipFile(file)) {
                    ZipEntry infoEntry = findZipEntry(zip, "info.json");
                    if (infoEntry != null) {
                        try (Reader ir = new InputStreamReader(zip.getInputStream(infoEntry), StandardCharsets.UTF_8)) {
                            JsonObject info = JsonParser.parseReader(ir).getAsJsonObject();
                            if (info.has("name")) name = info.get("name").getAsString();
                            if (info.has("description")) desc = info.get("description").getAsString();
                        }
                    }
                    ZipEntry dataEntry = findZipEntry(zip, "data.json");
                    if (dataEntry != null) {
                        try (Reader dr = new InputStreamReader(zip.getInputStream(dataEntry), StandardCharsets.UTF_8)) {
                            dataObj = JsonParser.parseReader(dr).getAsJsonObject();
                        }
                    }
                }
            } else {
                try (Reader dr = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                    dataObj = JsonParser.parseReader(dr).getAsJsonObject();
                }
            }
            if (dataObj == null) return null;

            JsonObject nova = dataObj.has("modules") ? dataObj : convertBadlionDataToNovaProfile(name, desc, dataObj);
            if (!nova.has("name")) nova.addProperty("name", name);
            if (!nova.has("description")) nova.addProperty("description", desc);
            nova.addProperty("builtin", false);
            nova.addProperty("updatedAt", System.currentTimeMillis());

            Path outFile = PROFILES_DIR.resolve(toSafeSlug(name) + ".json");
            writeProfileJson(outFile, nova);
            return findByFile(outFile);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public static void openProfilesFolder() {
        try {
            Files.createDirectories(PROFILES_DIR);
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                new ProcessBuilder("explorer.exe", PROFILES_DIR.toAbsolutePath().toString()).start();
            } else {
                new ProcessBuilder("xdg-open", PROFILES_DIR.toAbsolutePath().toString()).start();
            }
        } catch (Exception ignored) {}
    }

    private static ZipEntry findZipEntry(ZipFile zip, String targetName) {
        ZipEntry direct = zip.getEntry(targetName);
        if (direct != null) return direct;
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry ze = en.nextElement();
            String n = ze.getName();
            if (n.equalsIgnoreCase(targetName) || n.toLowerCase(Locale.ROOT).endsWith("/" + targetName)) return ze;
        }
        return null;
    }

    private static JsonObject convertBadlionDataToNovaProfile(String name, String desc, JsonObject blc) {
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", name);
        root.addProperty("description", desc);
        root.addProperty("preset", PresetManager.Preset.BALANCED_PVP.name());

        JsonObject mods = root.getAsJsonObject("modules");
        JsonObject bf = blc.has("betterframesConfig") && blc.get("betterframesConfig").isJsonObject()
            ? blc.getAsJsonObject("betterframesConfig") : new JsonObject();

        setModBool(mods, "fps_boost", getBool(bf, "fpsBoost", true));
        setModSetting(mods, "fps_boost", "unfocused_fps", Math.max(5.0, Math.min(60.0, getDouble(bf, "unfocusedFPSLimitValue", 20.0))));
        setModBool(mods, "no_fog", getBool(bf, "noFog", false));
        setModBool(mods, "pack_optimizer", getBlcEnabled(blc, "packTweaks", true));

        setModBool(mods, "hud_fps", getBlcEnabled(blc, "showFPS", true));
        setModBool(mods, "hud_cps", getBlcEnabled(blc, "showCPS", true));
        setModBool(mods, "hud_keystrokes", getBlcEnabled(blc, "keyStroke", true));
        setModBool(mods, "hud_ping", getBlcEnabled(blc, "showPing", true));
        setModBool(mods, "hud_coords", getBlcEnabled(blc, "coordinates", true));
        setModBool(mods, "hud_togglesprint", getBlcEnabled(blc, "toggleSprint", true));
        setModBool(mods, "hud_speed", getBlcEnabled(blc, "speedometer", false));
        setModBool(mods, "hud_pack", getBlcEnabled(blc, "resourcePackDisplay", false));

        if (blc.has("boxes") && blc.get("boxes").isJsonArray()) {
            for (JsonElement el : blc.getAsJsonArray("boxes")) {
                if (!el.isJsonObject()) continue;
                JsonObject box = el.getAsJsonObject();
                String id = box.has("identifier") ? box.get("identifier").getAsString().toLowerCase(Locale.ROOT) : "";
                if (!box.has("xPosition") || !box.has("yPosition")) continue;
                double xp = box.get("xPosition").getAsDouble();
                double yp = box.get("yPosition").getAsDouble();
                if (Double.isNaN(xp) || Double.isNaN(yp)) continue;

                String novaId = switch (id) {
                    case "fps" -> "hud_fps";
                    case "cps" -> "hud_cps";
                    case "keystrokes" -> "hud_keystrokes";
                    case "ping" -> "hud_ping";
                    case "coordinates" -> "hud_coords";
                    case "togglesprint" -> "hud_togglesprint";
                    case "speedometer" -> "hud_speed";
                    case "pack display" -> "hud_pack";
                    default -> null;
                };
                if (novaId != null && mods.has(novaId)) {
                    JsonObject m = mods.getAsJsonObject(novaId);
                    m.addProperty("xPct", Math.max(0.0f, Math.min(1.0f, (float) xp)));
                    m.addProperty("yPct", Math.max(0.0f, Math.min(1.0f, (float) yp)));
                }
            }
        }

        if (blc.has("coordinates") && blc.get("coordinates").isJsonObject()) {
            Integer col = extractBlcColor(blc.getAsJsonObject("coordinates"), "primaryColor");
            if (col != null) setModSetting(mods, "hud_coords", "color", col);
        }
        if (blc.has("showPing") && blc.get("showPing").isJsonObject()) {
            Integer col = extractBlcColor(blc.getAsJsonObject("showPing"), "foregroundColor");
            if (col != null) setModSetting(mods, "hud_ping", "color", col);
        }

        setModBool(mods, "toggle_sprint", getBlcEnabled(blc, "toggleSprint", true));
        setModSetting(mods, "toggle_sprint", "toggle_sneak", getBlcEnabled(blc, "toggleSneak", false));
        setModBool(mods, "zoom", getBlcEnabled(blc, "zoom", true));

        setModBool(mods, "custom_crosshair", getBlcEnabled(blc, "crosshair", false));
        if (blc.has("crosshair") && blc.get("crosshair").isJsonObject()) {
            JsonObject ch = blc.getAsJsonObject("crosshair");
            Integer col = extractBlcColor(ch, "crosshairColor");
            if (col != null) setModSetting(mods, "custom_crosshair", "color", col);
            setModSetting(mods, "custom_crosshair", "size", Math.max(2.0, Math.min(12.0, getDouble(ch, "width", 4.0))));
            setModSetting(mods, "custom_crosshair", "gap", Math.max(0.0, Math.min(8.0, getDouble(ch, "gap", 0.0))));
        }

        setModBool(mods, "fullbright", getBlcEnabled(blc, "fullbright", true));
        setModBool(mods, "hide_bossbar", getBlcEnabled(blc, "bossBar", false));
        setModBool(mods, "scoreboard_hide", !getBlcEnabled(blc, "scoreboard", true));
        setModBool(mods, "chat_tweaks", getBlcEnabled(blc, "chat", true));
        setModBool(mods, "time_changer", getBlcEnabled(blc, "timeChanger", false));
        if (blc.has("timeChanger") && blc.get("timeChanger").isJsonObject()) {
            setModSetting(mods, "time_changer", "preset", "Ban Ng\u00e0y");
        }
        return root;
    }

    private static JsonObject buildLilKickProfileJson() {
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", "LilKick Profile");
        root.addProperty("description", "Hack prf - C\u1ea5u h\u00ecnh PvP chu\u1ea9n Badlion (LilKick_Profile.zip)");
        root.addProperty("preset", PresetManager.Preset.BALANCED_PVP.name());
        root.addProperty("builtin", true);
        root.addProperty("updatedAt", System.currentTimeMillis());

        JsonObject mods = root.getAsJsonObject("modules");
        setModBool(mods, "fps_boost", true);
        setModSetting(mods, "fps_boost", "no_shadows", true);
        setModSetting(mods, "fps_boost", "fast_clouds", true);
        setModSetting(mods, "fps_boost", "no_vsync", true);
        setModBool(mods, "entity_culling", true);
        setModBool(mods, "tile_culling", true);
        setModBool(mods, "particle_optimizer", true);
        setModBool(mods, "no_fog", false);
        setModBool(mods, "pack_optimizer", true);

        setHud(mods, "hud_keystrokes", true, 0.0125f, 0.0265f, false, 0xFFFFFFFF);
        setModSetting(mods, "hud_keystrokes", "show_mouse", true);
        setModSetting(mods, "hud_keystrokes", "show_space", true);
        setHud(mods, "hud_fps", true, 0.456f, 0.006f, true, 0xFFFFFFFF);
        setHud(mods, "hud_ping", true, 0.995f, 0.005f, true, 0xFF00FF21);
        setHud(mods, "hud_cps", true, 0.133f, 0.99f, true, 0xFFFFFFFF);
        setModSetting(mods, "hud_cps", "show_rmb", true);
        setHud(mods, "hud_togglesprint", true, 0.664f, 0.767f, true, 0xFFFFFFFF);
        setHud(mods, "hud_coords", true, 0.75f, 0.78f, true, 0xFFFF4500);
        setModBool(mods, "hud_speed", false);
        setModBool(mods, "hud_pack", false);

        setModBool(mods, "toggle_sprint", true);
        setModSetting(mods, "toggle_sprint", "toggle_sneak", false);
        setModBool(mods, "zoom", true);
        setModSetting(mods, "zoom", "zoom_fov", 18.0);
        setModBool(mods, "custom_crosshair", true);
        setModSetting(mods, "custom_crosshair", "style", "Ch\u1eef Th\u1eadp");
        setModSetting(mods, "custom_crosshair", "size", 4.0);
        setModSetting(mods, "custom_crosshair", "gap", 0.0);
        setModSetting(mods, "custom_crosshair", "color", 0xFFFFFFFF);

        setModBool(mods, "fullbright", true);
        setModBool(mods, "no_hurt_cam", true);
        setModBool(mods, "time_changer", true);
        setModSetting(mods, "time_changer", "preset", "Ban Ng\u00e0y");
        setModBool(mods, "scoreboard_hide", false);
        setModBool(mods, "hide_bossbar", false);
        setModBool(mods, "chat_tweaks", true);
        return root;
    }

    private static JsonObject buildToiUuFpsBedwarsProfileJson() {
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", "T\u1ed1i \u01b0u FPS");
        root.addProperty("description", "C\u1ea5u h\u00ecnh BedWars + Max FPS: ToggleSprint, Culling sau t\u01b0\u1eddng, Chat/Scoreboard g\u1ecdn");
        root.addProperty("preset", PresetManager.Preset.ULTRA_FPS.name());
        root.addProperty("builtin", true);
        root.addProperty("updatedAt", System.currentTimeMillis());

        JsonObject vs = new JsonObject();
        vs.addProperty("viewBobbing", false);
        vs.addProperty("entityShadows", false);
        vs.addProperty("enableVsync", false);
        vs.addProperty("clouds", 0);
        vs.addProperty("maxRenderDistance", 8);
        vs.addProperty("minFpsLimit", 260);
        root.add("videoSettings", vs);

        JsonObject mods = root.getAsJsonObject("modules");
        setModBool(mods, "fps_boost", true);
        setModSetting(mods, "fps_boost", "no_shadows", true);
        setModSetting(mods, "fps_boost", "fast_clouds", true);
        setModSetting(mods, "fps_boost", "no_vsync", true);
        setModSetting(mods, "fps_boost", "unfocused_fps", 30.0);
        setModBool(mods, "entity_culling", true);
        setModSetting(mods, "entity_culling", "item_dist", 20.0);
        setModSetting(mods, "entity_culling", "stand_dist", 24.0);
        setModSetting(mods, "entity_culling", "mob_dist", 40.0);
        setModBool(mods, "tile_culling", true);
        setModSetting(mods, "tile_culling", "tile_dist", 36.0);
        setModBool(mods, "particle_optimizer", true);
        setModSetting(mods, "particle_optimizer", "max_particles", 120.0);
        setModSetting(mods, "particle_optimizer", "keep_crits", true);
        setModSetting(mods, "particle_optimizer", "skip_smoke", true);
        setModBool(mods, "no_fog", true);
        setModBool(mods, "pack_optimizer", true);

        setHud(mods, "hud_fps", true, 0.01f, 0.01f, true, 0xFF60A5FA);
        setModSetting(mods, "hud_fps", "show_min", true);
        setHud(mods, "hud_cps", true, 0.01f, 0.06f, true, 0xFFFFFFFF);
        setModSetting(mods, "hud_cps", "show_rmb", true);
        setHud(mods, "hud_ping", true, 0.01f, 0.11f, true, 0xFF34D399);
        setHud(mods, "hud_togglesprint", true, 0.01f, 0.96f, true, 0xFFFFFFFF);
        setModBool(mods, "hud_keystrokes", false);
        setModBool(mods, "hud_coords", false);
        setModBool(mods, "hud_speed", false);
        setModBool(mods, "hud_pack", false);

        setModBool(mods, "toggle_sprint", true);
        setModSetting(mods, "toggle_sprint", "toggle_sneak", false);
        setModBool(mods, "zoom", true);
        setModSetting(mods, "zoom", "zoom_fov", 22.0);
        setModBool(mods, "custom_crosshair", true);
        setModSetting(mods, "custom_crosshair", "style", "Ch\u1eef Th\u1eadp");
        setModSetting(mods, "custom_crosshair", "size", 4.0);
        setModSetting(mods, "custom_crosshair", "gap", 2.0);
        setModSetting(mods, "custom_crosshair", "color", 0xFFFFFFFF);

        setModBool(mods, "fullbright", true);
        setModBool(mods, "no_hurt_cam", true);
        setModBool(mods, "time_changer", false);
        setModBool(mods, "scoreboard_hide", false);
        setModBool(mods, "hide_bossbar", false);
        setModBool(mods, "chat_tweaks", true);
        return root;
    }

    private static JsonObject buildStandardPvpProfileJson() {
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", "PvP Ti\u00eau Chu\u1ea9n");
        root.addProperty("description", "C\u00e2n b\u1eb1ng FPS cao + HUD g\u1ecdn g\u00e0ng");
        root.addProperty("preset", PresetManager.Preset.BALANCED_PVP.name());
        root.addProperty("builtin", true);
        root.addProperty("updatedAt", System.currentTimeMillis());

        JsonObject mods = root.getAsJsonObject("modules");
        setModBool(mods, "fps_boost", true);
        setModBool(mods, "entity_culling", true);
        setModBool(mods, "tile_culling", true);
        setModBool(mods, "particle_optimizer", true);
        setModBool(mods, "no_fog", true);
        setHud(mods, "hud_fps", true, 0.01f, 0.01f, true, 0xFFFFFFFF);
        setHud(mods, "hud_cps", true, 0.01f, 0.06f, true, 0xFFFFFFFF);
        setHud(mods, "hud_ping", true, 0.01f, 0.11f, true, 0xFFFFFFFF);
        setHud(mods, "hud_togglesprint", true, 0.01f, 0.96f, true, 0xFFFFFFFF);
        setModBool(mods, "hud_keystrokes", false);
        setModBool(mods, "custom_crosshair", false);
        setModBool(mods, "no_hurt_cam", true);
        setModBool(mods, "time_changer", false);
        return root;
    }

    private static JsonObject buildUltraFpsProfileJson() {
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", "Si\u00eau FPS M\u00e1y Y\u1ebfu");
        root.addProperty("description", "\u00c9p FPS t\u1ed1i \u0111a, gi\u1ea3m entity v\u00e0 h\u1ea1t cho m\u00e1y y\u1ebfu");
        root.addProperty("preset", PresetManager.Preset.ULTRA_FPS.name());
        root.addProperty("builtin", true);
        root.addProperty("updatedAt", System.currentTimeMillis());

        JsonObject mods = root.getAsJsonObject("modules");
        setModBool(mods, "fps_boost", true);
        setModBool(mods, "entity_culling", true);
        setModSetting(mods, "entity_culling", "item_dist", 16.0);
        setModSetting(mods, "entity_culling", "mob_dist", 28.0);
        setModBool(mods, "tile_culling", true);
        setModSetting(mods, "tile_culling", "tile_dist", 24.0);
        setModBool(mods, "particle_optimizer", true);
        setModSetting(mods, "particle_optimizer", "max_particles", 80.0);
        setModBool(mods, "no_fog", true);
        setHud(mods, "hud_fps", true, 0.01f, 0.01f, true, 0xFF60A5FA);
        setModBool(mods, "hud_cps", false);
        setModBool(mods, "hud_keystrokes", false);
        setModBool(mods, "hud_coords", false);
        return root;
    }

    private static void setHud(JsonObject mods, String id, boolean enabled, float xPct, float yPct, boolean bg, int color) {
        if (!mods.has(id)) return;
        JsonObject m = mods.getAsJsonObject(id);
        m.addProperty("enabled", enabled);
        m.addProperty("xPct", xPct);
        m.addProperty("yPct", yPct);
        setModSetting(mods, id, "background", bg);
        setModSetting(mods, id, "chroma", false);
        setModSetting(mods, id, "color", color);
    }

    private static void setModBool(JsonObject mods, String id, boolean enabled) {
        if (mods.has(id) && mods.get(id).isJsonObject()) mods.getAsJsonObject(id).addProperty("enabled", enabled);
    }

    private static void setModSetting(JsonObject mods, String id, String key, boolean val) {
        if (mods.has(id)) getSettingsObj(mods.getAsJsonObject(id)).addProperty(key, val);
    }

    private static void setModSetting(JsonObject mods, String id, String key, double val) {
        if (mods.has(id)) getSettingsObj(mods.getAsJsonObject(id)).addProperty(key, val);
    }

    private static void setModSetting(JsonObject mods, String id, String key, int val) {
        if (mods.has(id)) getSettingsObj(mods.getAsJsonObject(id)).addProperty(key, val);
    }

    private static void setModSetting(JsonObject mods, String id, String key, String val) {
        if (mods.has(id)) getSettingsObj(mods.getAsJsonObject(id)).addProperty(key, val);
    }

    private static JsonObject getSettingsObj(JsonObject modObj) {
        if (!modObj.has("settings") || !modObj.get("settings").isJsonObject()) modObj.add("settings", new JsonObject());
        return modObj.getAsJsonObject("settings");
    }

    private static boolean getBlcEnabled(JsonObject blc, String key, boolean def) {
        return blc.has(key) && blc.get(key).isJsonObject() ? getBool(blc.getAsJsonObject(key), "enabled", def) : def;
    }

    private static boolean getBool(JsonObject obj, String key, boolean def) {
        if (obj == null || !obj.has(key)) return def;
        JsonElement el = obj.get(key);
        if (el.isJsonPrimitive()) return el.getAsBoolean();
        if (el.isJsonObject() && el.getAsJsonObject().has("value")) return el.getAsJsonObject().get("value").getAsBoolean();
        return def;
    }

    private static double getDouble(JsonObject obj, String key, double def) {
        if (obj == null || !obj.has(key)) return def;
        JsonElement el = obj.get(key);
        if (el.isJsonPrimitive()) return el.getAsDouble();
        if (el.isJsonObject() && el.getAsJsonObject().has("value")) return el.getAsJsonObject().get("value").getAsDouble();
        return def;
    }

    private static Integer extractBlcColor(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonObject()) return null;
        JsonObject wrap = obj.getAsJsonObject(key);
        JsonObject c = wrap.has("color") && wrap.get("color").isJsonObject() ? wrap.getAsJsonObject("color") : wrap;
        if (!c.has("red") || !c.has("green") || !c.has("blue")) return null;
        int r = c.get("red").getAsInt() & 0xFF;
        int g = c.get("green").getAsInt() & 0xFF;
        int b = c.get("blue").getAsInt() & 0xFF;
        int a = c.has("alpha") ? (c.get("alpha").getAsInt() & 0xFF) : 0xFF;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static void writeProfileJson(Path file, JsonObject root) {
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            ConfigManager.GSON.toJson(root, w);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static ProfileEntry findByFile(Path file) {
        for (ProfileEntry e : listProfiles()) {
            if (e.file.equals(file)) return e;
        }
        return null;
    }

    private static String stripExt(String s) {
        int i = s.lastIndexOf('.');
        return i > 0 ? s.substring(0, i) : s;
    }

    private static String toSafeSlug(String input) {
        String s = input.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return s.isEmpty() ? "profile" : s;
    }
}
