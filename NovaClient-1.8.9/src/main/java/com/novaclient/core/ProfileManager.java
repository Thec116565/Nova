package com.novaclient.core;

import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Manages saved user configuration profiles (config/novaclient/profiles/*.json),
 * includes the pre-configured "LilKick Profile" matching LilKick_Profile.zip (info.json + data.json),
 * and supports importing Badlion Client profile .zip / data.json files directly.
 */
public final class ProfileManager {
    public static final File PROFILES_DIR = new File(ConfigManager.CONFIG_DIR, "profiles");
    public static final File IMPORT_DIR = new File(PROFILES_DIR, "import");
    private static String activeProfileName = "";

    public static class ProfileEntry {
        public final File file;
        public final String name;
        public final String description;
        public final long updatedAt;
        public final int enabledCount;
        public final int totalCount;
        public final boolean builtin;

        public ProfileEntry(File file, String name, String description, long updatedAt,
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

    public static String getActiveProfileName() {
        return activeProfileName;
    }

    public static void setActiveProfileName(String name) {
        activeProfileName = name == null ? "" : name;
    }

    public static void init() {
        if (!PROFILES_DIR.exists()) PROFILES_DIR.mkdirs();
        if (!IMPORT_DIR.exists()) IMPORT_DIR.mkdirs();
        ensureDefaultProfiles(false);
    }

    public static void ensureDefaultProfiles(boolean forceReset) {
        if (!PROFILES_DIR.exists()) PROFILES_DIR.mkdirs();
        File toiUuFps = new File(PROFILES_DIR, "toi_uu_fps.json");
        if (forceReset || !toiUuFps.exists()) {
            writeProfileJson(toiUuFps, buildToiUuFpsBedwarsProfileJson());
        }
        File lilkick = new File(PROFILES_DIR, "lilkick_profile.json");
        if (forceReset || !lilkick.exists()) {
            writeProfileJson(lilkick, buildLilKickProfileJson());
        }
        File pvpStd = new File(PROFILES_DIR, "pvp_tieu_chuan.json");
        if (forceReset || !pvpStd.exists()) {
            writeProfileJson(pvpStd, buildStandardPvpProfileJson());
        }
        File ultraFps = new File(PROFILES_DIR, "sieu_fps_may_yeu.json");
        if (forceReset || !ultraFps.exists()) {
            writeProfileJson(ultraFps, buildUltraFpsProfileJson());
        }
        File dragonTheme = new File(PROFILES_DIR, "chu_de_long_vuong_dragon.json");
        if (forceReset || !dragonTheme.exists()) {
            writeProfileJson(dragonTheme, buildDragonEmperorProfileJson());
        }
    }

    public static List<ProfileEntry> listProfiles() {
        if (!PROFILES_DIR.exists()) PROFILES_DIR.mkdirs();
        File[] files = PROFILES_DIR.listFiles(new FilenameFilter() {
            @Override
            public boolean accept(File dir, String name) {
                return name.toLowerCase(Locale.ROOT).endsWith(".json");
            }
        });
        List<ProfileEntry> out = new ArrayList<>();
        if (files == null) return out;

        for (File f : files) {
            try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                JsonObject obj = new JsonParser().parse(r).getAsJsonObject();
                String name = obj.has("name") ? obj.get("name").getAsString() : stripExt(f.getName());
                String desc = obj.has("description") ? obj.get("description").getAsString() : "";
                long updatedAt = obj.has("updatedAt") ? obj.get("updatedAt").getAsLong() : f.lastModified();
                boolean builtin = obj.has("builtin") && obj.get("builtin").getAsBoolean();

                int enabled = 0;
                int total = 0;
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
                out.add(new ProfileEntry(f, name, desc, updatedAt, enabled, Math.max(total, ModuleManager.getAll().size()), builtin));
            } catch (Exception ignored) {}
        }

        Collections.sort(out, new Comparator<ProfileEntry>() {
            @Override
            public int compare(ProfileEntry a, ProfileEntry b) {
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
            }
        });
        return out;
    }

    public static ProfileEntry saveNew(String rawName, String rawDesc) {
        if (!PROFILES_DIR.exists()) PROFILES_DIR.mkdirs();
        String cleanName = (rawName == null || rawName.trim().isEmpty())
            ? ("Cau hinh " + (listProfiles().size() + 1))
            : rawName.trim();
        String cleanDesc = (rawDesc == null || rawDesc.trim().isEmpty())
            ? "C\u1ea5u h\u00ecnh t\u00f9y ch\u1ec9nh \u0111\u00e3 l\u01b0u"
            : rawDesc.trim();

        String slug = toSafeSlug(cleanName);
        File target = new File(PROFILES_DIR, slug + ".json");
        int idx = 2;
        while (target.exists()) {
            target = new File(PROFILES_DIR, slug + "_" + idx + ".json");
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
        if (entry == null || entry.file == null || !entry.file.exists()) return false;
        try (Reader r = new InputStreamReader(new FileInputStream(entry.file), StandardCharsets.UTF_8)) {
            JsonObject obj = new JsonParser().parse(r).getAsJsonObject();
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
        if (entry == null || entry.file == null || !entry.file.exists()) return false;
        boolean ok = entry.file.delete();
        if (ok && entry.name.equalsIgnoreCase(activeProfileName)) {
            activeProfileName = "";
            ConfigManager.save();
        }
        return ok;
    }

    public static boolean apply(ProfileEntry entry) {
        if (entry == null || entry.file == null || !entry.file.exists()) return false;
        try (Reader r = new InputStreamReader(new FileInputStream(entry.file), StandardCharsets.UTF_8)) {
            JsonObject obj = new JsonParser().parse(r).getAsJsonObject();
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
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        net.minecraft.client.settings.GameSettings gs = mc.gameSettings;
        if (gs == null) return;
        JsonObject vs = obj.getAsJsonObject("videoSettings");
        if (vs.has("fancyGraphics")) gs.fancyGraphics = vs.get("fancyGraphics").getAsBoolean();
        if (vs.has("ambientOcclusion")) gs.ambientOcclusion = vs.get("ambientOcclusion").getAsInt();
        if (vs.has("viewBobbing")) gs.viewBobbing = vs.get("viewBobbing").getAsBoolean();
        if (vs.has("entityShadows")) gs.entityShadows = vs.get("entityShadows").getAsBoolean();
        if (vs.has("clouds")) gs.clouds = vs.get("clouds").getAsInt();
        if (vs.has("useVbo")) gs.useVbo = vs.get("useVbo").getAsBoolean();
        if (vs.has("enableVsync")) gs.enableVsync = vs.get("enableVsync").getAsBoolean();
        if (vs.has("maxRenderDistance")) gs.renderDistanceChunks = Math.min(gs.renderDistanceChunks, vs.get("maxRenderDistance").getAsInt());
        if (vs.has("particleSetting")) gs.particleSetting = vs.get("particleSetting").getAsInt();
        if (vs.has("minFpsLimit")) gs.limitFramerate = Math.max(gs.limitFramerate, vs.get("minFpsLimit").getAsInt());
        gs.saveOptions();
    }

    public static boolean applyByName(String name) {
        if (name == null || name.trim().isEmpty()) return false;
        String q = name.trim().toLowerCase(Locale.ROOT);
        for (ProfileEntry e : listProfiles()) {
            if (e.name.toLowerCase(Locale.ROOT).equals(q) || stripExt(e.file.getName()).toLowerCase(Locale.ROOT).equals(q)) {
                return apply(e);
            }
        }
        for (ProfileEntry e : listProfiles()) {
            if (e.name.toLowerCase(Locale.ROOT).contains(q)) {
                return apply(e);
            }
        }
        return false;
    }

    /**
     * Scans config/novaclient/profiles/import/ for Badlion Client .zip archives (info.json + data.json)
     * or NovaClient .json profiles and imports them cleanly.
     */
    public static int importAllFromImportFolder() {
        if (!IMPORT_DIR.exists()) IMPORT_DIR.mkdirs();
        File[] files = IMPORT_DIR.listFiles(new FilenameFilter() {
            @Override
            public boolean accept(File dir, String name) {
                String lower = name.toLowerCase(Locale.ROOT);
                return lower.endsWith(".zip") || lower.endsWith(".json");
            }
        });
        if (files == null || files.length == 0) return 0;
        int count = 0;
        for (File f : files) {
            if (importFromFile(f) != null) {
                count++;
            }
        }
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
                            JsonObject info = new JsonParser().parse(ir).getAsJsonObject();
                            if (info.has("name")) name = info.get("name").getAsString();
                            if (info.has("description")) desc = info.get("description").getAsString();
                        }
                    }
                    ZipEntry dataEntry = findZipEntry(zip, "data.json");
                    if (dataEntry != null) {
                        try (Reader dr = new InputStreamReader(zip.getInputStream(dataEntry), StandardCharsets.UTF_8)) {
                            dataObj = new JsonParser().parse(dr).getAsJsonObject();
                        }
                    }
                }
            } else {
                try (Reader dr = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                    dataObj = new JsonParser().parse(dr).getAsJsonObject();
                }
            }

            if (dataObj == null) return null;

            JsonObject novaProfile;
            if (dataObj.has("modules") && dataObj.get("modules").isJsonObject()) {
                novaProfile = dataObj;
                if (!novaProfile.has("name")) novaProfile.addProperty("name", name);
                if (!novaProfile.has("description")) novaProfile.addProperty("description", desc);
            } else {
                novaProfile = convertBadlionDataToNovaProfile(name, desc, dataObj);
            }
            novaProfile.addProperty("builtin", false);
            novaProfile.addProperty("updatedAt", System.currentTimeMillis());

            String slug = toSafeSlug(name);
            File outFile = new File(PROFILES_DIR, slug + ".json");
            writeProfileJson(outFile, novaProfile);
            return findByFile(outFile);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static ZipEntry findZipEntry(ZipFile zip, String targetName) {
        ZipEntry direct = zip.getEntry(targetName);
        if (direct != null) return direct;
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry ze = en.nextElement();
            String n = ze.getName();
            if (n.equalsIgnoreCase(targetName) || n.toLowerCase(Locale.ROOT).endsWith("/" + targetName)) {
                return ze;
            }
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

        // Map betterframes + FPS settings
        setModBool(mods, "fps_boost", getBool(bf, "fpsBoost", true));
        setModSetting(mods, "fps_boost", "no_vsync", true);
        setModSetting(mods, "fps_boost", "no_shadows", true);
        setModSetting(mods, "unfocused_fps", "fps_limit", Math.max(10.0, Math.min(60.0, getDouble(bf, "unfocusedFPSLimitValue", 60.0))));
        setModBool(mods, "unfocused_fps", getBool(bf, "limitUnfocusedFPS", true));
        setModBool(mods, "no_fog", getBool(bf, "noFog", false));
        setModBool(mods, "no_glint", getBlcEnabled(blc, "enchantGlint", false));
        setModBool(mods, "weather_changer", getBlcEnabled(blc, "weatherChanger", false));
        setModBool(mods, "pack_optimizer", getBlcEnabled(blc, "packTweaks", true));

        // Map HUD enabled flags
        setModBool(mods, "hud_fps", getBlcEnabled(blc, "showFPS", true));
        setModBool(mods, "hud_cps", getBlcEnabled(blc, "showCPS", true));
        setModBool(mods, "hud_keystrokes", getBlcEnabled(blc, "keyStroke", true));
        setModBool(mods, "hud_ping", getBlcEnabled(blc, "showPing", true));
        setModBool(mods, "hud_coords", getBlcEnabled(blc, "coordinates", true));
        setModBool(mods, "hud_armor", getBlcEnabled(blc, "armorStatus", false));
        setModBool(mods, "hud_potions", getBlcEnabled(blc, "potionStatus", true));
        setModBool(mods, "hud_togglesprint", getBlcEnabled(blc, "toggleSprint", true));
        setModBool(mods, "hud_speed", getBlcEnabled(blc, "speedometer", false));
        setModBool(mods, "hud_combo", getBlcEnabled(blc, "comboCounter", false));
        setModBool(mods, "hud_pack", getBlcEnabled(blc, "resourcePackDisplay", false));

        // Map HUD box positions from boxes[]
        if (blc.has("boxes") && blc.get("boxes").isJsonArray()) {
            for (JsonElement el : blc.getAsJsonArray("boxes")) {
                if (!el.isJsonObject()) continue;
                JsonObject box = el.getAsJsonObject();
                String id = box.has("identifier") ? box.get("identifier").getAsString().toLowerCase(Locale.ROOT) : "";
                if (!box.has("xPosition") || !box.has("yPosition")) continue;
                double xp = box.get("xPosition").getAsDouble();
                double yp = box.get("yPosition").getAsDouble();
                if (Double.isNaN(xp) || Double.isNaN(yp)) continue;

                String novaHudId = null;
                if ("fps".equals(id)) novaHudId = "hud_fps";
                else if ("cps".equals(id)) novaHudId = "hud_cps";
                else if ("keystrokes".equals(id)) novaHudId = "hud_keystrokes";
                else if ("ping".equals(id)) novaHudId = "hud_ping";
                else if ("coordinates".equals(id)) novaHudId = "hud_coords";
                else if ("potion status".equals(id)) novaHudId = "hud_potions";
                else if ("togglesprint".equals(id)) novaHudId = "hud_togglesprint";
                else if ("speedometer".equals(id)) novaHudId = "hud_speed";
                else if ("pack display".equals(id)) novaHudId = "hud_pack";

                if (novaHudId != null && mods.has(novaHudId)) {
                    JsonObject m = mods.getAsJsonObject(novaHudId);
                    m.addProperty("xPct", Math.max(0.0f, Math.min(1.0f, (float) xp)));
                    m.addProperty("yPct", Math.max(0.0f, Math.min(1.0f, (float) yp)));
                }
            }
        }

        // Detailed color + feature mappings
        if (blc.has("coordinates") && blc.get("coordinates").isJsonObject()) {
            JsonObject co = blc.getAsJsonObject("coordinates");
            setModSetting(mods, "hud_coords", "show_biome", getBool(co, "biomeEnabled", false));
            Integer col = extractBlcColor(co, "primaryColor");
            if (col != null) setModSetting(mods, "hud_coords", "color", col);
        }
        if (blc.has("showPing") && blc.get("showPing").isJsonObject()) {
            Integer col = extractBlcColor(blc.getAsJsonObject("showPing"), "foregroundColor");
            if (col != null) setModSetting(mods, "hud_ping", "color", col);
        }

        // PvP modules
        setModBool(mods, "toggle_sprint", getBlcEnabled(blc, "toggleSprint", true));
        setModSetting(mods, "toggle_sprint", "toggle_sneak", getBlcEnabled(blc, "toggleSneak", false));
        setModBool(mods, "zoom", getBlcEnabled(blc, "zoom", true));
        setModBool(mods, "freelook", getBlcEnabled(blc, "perspective", true));
        setModBool(mods, "tnt_timer", getBlcEnabled(blc, "tntTime", true));

        setModBool(mods, "custom_crosshair", getBlcEnabled(blc, "crosshair", false));
        if (blc.has("crosshair") && blc.get("crosshair").isJsonObject()) {
            JsonObject ch = blc.getAsJsonObject("crosshair");
            Integer col = extractBlcColor(ch, "crosshairColor");
            if (col != null) setModSetting(mods, "custom_crosshair", "color", col);
            setModSetting(mods, "custom_crosshair", "size", Math.max(2.0, Math.min(14.0, getDouble(ch, "width", 4.0))));
            setModSetting(mods, "custom_crosshair", "gap", Math.max(0.0, Math.min(8.0, getDouble(ch, "gap", 0.0))));
            setModSetting(mods, "custom_crosshair", "thickness", Math.max(1.0, Math.min(3.0, getDouble(ch, "thickness", 2.0))));
            setModSetting(mods, "custom_crosshair", "dot", getBool(ch, "dot", false));
        }

        setModBool(mods, "hit_color", getBlcEnabled(blc, "hitColor", false));
        if (blc.has("hitColor") && blc.get("hitColor").isJsonObject()) {
            Integer col = extractBlcColor(blc.getAsJsonObject("hitColor"), "damageColor");
            if (col != null) setModSetting(mods, "hit_color", "hit_color", col);
        }

        boolean partOn = getBlcEnabled(blc, "particles", false);
        setModBool(mods, "hit_particles", partOn);
        if (partOn && blc.has("particles") && blc.get("particles").isJsonObject()) {
            setModSetting(mods, "hit_particles", "multiplier", Math.max(1.0, Math.min(5.0, getDouble(blc.getAsJsonObject("particles"), "particleMulti", 1.0))));
        }

        // Visual & 1.7
        setModBool(mods, "old_animations", getBlcEnabled(blc, "animations", true));
        setModBool(mods, "fullbright", getBlcEnabled(blc, "fullbright", true));
        setModBool(mods, "hide_bossbar", getBlcEnabled(blc, "bossBar", false));
        setModBool(mods, "scoreboard", getBlcEnabled(blc, "scoreboard", true));
        if (blc.has("scoreboard") && blc.get("scoreboard").isJsonObject()) {
            JsonObject sb = blc.getAsJsonObject("scoreboard");
            setModSetting(mods, "scoreboard", "hide_numbers", !getBool(sb, "showNumbers", false));
        }

        setModBool(mods, "block_overlay", getBlcEnabled(blc, "blockOverlay", false));
        if (blc.has("blockOverlay") && blc.get("blockOverlay").isJsonObject()) {
            JsonObject bo = blc.getAsJsonObject("blockOverlay");
            setModSetting(mods, "block_overlay", "fill", getBool(bo, "fill", true));
            setModSetting(mods, "block_overlay", "line_width", Math.max(1.0, Math.min(5.0, getDouble(bo, "thickness", 2.0))));
            Integer fillCol = extractBlcColor(bo, "fillColor");
            if (fillCol != null) setModSetting(mods, "block_overlay", "color", fillCol);
        }

        setModBool(mods, "time_changer", getBlcEnabled(blc, "timeChanger", false));
        if (blc.has("timeChanger") && blc.get("timeChanger").isJsonObject()) {
            double t = getDouble(blc.getAsJsonObject("timeChanger"), "time", 0.0);
            setModSetting(mods, "time_changer", "preset", "T\u00f9y Ch\u1ec9nh");
            setModSetting(mods, "time_changer", "custom_time", Math.max(0.0, Math.min(24000.0, t)));
        }

        setModBool(mods, "chat_tweaks", getBlcEnabled(blc, "chat", true));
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

        // FPS & Optimization (matching bf.fpsBoost + safe MC defaults)
        setModBool(mods, "fps_boost", true);
        setModSetting(mods, "fps_boost", "no_shadows", true);
        setModSetting(mods, "fps_boost", "fast_clouds", true);
        setModSetting(mods, "fps_boost", "no_vsync", true);
        setModSetting(mods, "fps_boost", "fast_leaves", false);
        setModBool(mods, "memory_fix", true);
        setModBool(mods, "inject_optimizer", true);
        setModBool(mods, "pack_optimizer", true);
        setModBool(mods, "entity_culling", true);
        setModSetting(mods, "entity_culling", "item_dist", 24.0);
        setModSetting(mods, "entity_culling", "stand_dist", 18.0);
        setModSetting(mods, "entity_culling", "mob_dist", 42.0);
        setModSetting(mods, "entity_culling", "occlusion", true);
        setModSetting(mods, "entity_culling", "keep_players", true);
        setModBool(mods, "tile_culling", true);
        setModBool(mods, "particle_optimizer", true);
        setModSetting(mods, "particle_optimizer", "max_particles", 220.0);
        setModSetting(mods, "particle_optimizer", "keep_crits", true);
        setModBool(mods, "unfocused_fps", true);
        setModSetting(mods, "unfocused_fps", "unfocused_limit", 60.0);
        setModBool(mods, "no_glint", false);        // enchantGlint.enabled = false
        setModBool(mods, "no_fog", false);          // bf.noFog = false, fogEnabled = true
        setModBool(mods, "weather_changer", false); // weatherChanger.enabled = false

        // HUD exact layout & colors from LilKick_Profile.zip boxes[]
        setHud(mods, "hud_keystrokes", true, 0.0125f, 0.0265f, false, 0xFFFFFFFF);
        setModSetting(mods, "hud_keystrokes", "show_mouse", true);
        setModSetting(mods, "hud_keystrokes", "show_space", true);

        setHud(mods, "hud_fps", true, 0.456f, 0.006f, true, 0xFFFFFFFF);
        setHud(mods, "hud_ping", true, 0.995f, 0.005f, true, 0xFF00FF21);
        setHud(mods, "hud_cps", true, 0.133f, 0.99f, true, 0xFFFFFFFF);
        setModSetting(mods, "hud_cps", "show_rmb", true);

        setHud(mods, "hud_togglesprint", true, 0.664f, 0.767f, true, 0xFFFFFFFF);
        setHud(mods, "hud_potions", true, 0.005f, 0.6375f, true, 0xFFFFFFFF);
        setHud(mods, "hud_coords", true, 0.75f, 0.78f, true, 0xFFFF4500);
        setModSetting(mods, "hud_coords", "show_biome", true);

        setModBool(mods, "hud_armor", false);
        setModBool(mods, "hud_pack", false);
        setModBool(mods, "hud_speed", false);
        setModBool(mods, "hud_combo", false);

        // PvP modules from LilKick Profile
        setModBool(mods, "toggle_sprint", true);
        setModSetting(mods, "toggle_sprint", "toggle_sneak", false);
        setModBool(mods, "mouse_delay_fix", true);
        setModBool(mods, "hit_delay_fix", false);
        setModBool(mods, "hit_particles", true);
        setModSetting(mods, "hit_particles", "particle_type", "Ch\u00ed M\u1ea1ng + Ph\u00e9p");
        setModSetting(mods, "hit_particles", "multiplier", 1.0);
        setModBool(mods, "tnt_timer", true);
        setModSetting(mods, "tnt_timer", "bg", true);
        setModBool(mods, "zoom", true);
        setModSetting(mods, "zoom", "zoom_fov", 18.0);
        setModSetting(mods, "zoom", "smooth_cam", true);

        setModBool(mods, "custom_crosshair", true);
        setModSetting(mods, "custom_crosshair", "style", "Ch\u1eef Th\u1eadp");
        setModSetting(mods, "custom_crosshair", "size", 4.0);
        setModSetting(mods, "custom_crosshair", "gap", 0.0);
        setModSetting(mods, "custom_crosshair", "thickness", 2.0);
        setModSetting(mods, "custom_crosshair", "dot", false);
        setModSetting(mods, "custom_crosshair", "color", 0xFFFFFFFF);

        setModBool(mods, "hit_color", true);
        setModSetting(mods, "hit_color", "hit_color", 0x63000000);
        setModBool(mods, "freelook", true);
        setModSetting(mods, "freelook", "invert_pitch", false);

        // Visual & 1.7 Animations from LilKick Profile
        setModBool(mods, "old_animations", true);
        setModSetting(mods, "old_animations", "block_hit", true);
        setModSetting(mods, "old_animations", "use_swing", true);
        setModSetting(mods, "old_animations", "armor_tint", true);
        setModSetting(mods, "old_animations", "bow_rod", true);

        setModBool(mods, "block_overlay", true);
        setModSetting(mods, "block_overlay", "chroma", false);
        setModSetting(mods, "block_overlay", "color", 0x65000000);
        setModSetting(mods, "block_overlay", "line_width", 2.0);
        setModSetting(mods, "block_overlay", "fill", true);

        setModBool(mods, "fullbright", true);
        setModBool(mods, "low_fire", true);
        setModSetting(mods, "low_fire", "fire_offset", 0.35);
        setModBool(mods, "no_hurt_cam", true);
        setModSetting(mods, "no_hurt_cam", "shake_pct", 0.0);

        setModBool(mods, "time_changer", true);
        setModSetting(mods, "time_changer", "preset", "T\u00f9y Ch\u1ec9nh");
        setModSetting(mods, "time_changer", "custom_time", 0.0);

        setModBool(mods, "scoreboard", true);
        setModSetting(mods, "scoreboard", "hide_numbers", true);
        setModSetting(mods, "scoreboard", "hide_bg", false);
        setModSetting(mods, "scoreboard", "scale", 1.0);

        setModBool(mods, "hide_bossbar", false);
        setModBool(mods, "chat_tweaks", true);
        setModSetting(mods, "chat_tweaks", "clear_bg", true);
        setModSetting(mods, "chat_tweaks", "compact", true);

        return root;
    }

    private static JsonObject buildToiUuFpsBedwarsProfileJson() {
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", "T\u1ed1i \u01b0u FPS");
        root.addProperty("description", "C\u1ea5u h\u00ecnh BedWars + Max FPS: TNT Timer, Culling sau t\u01b0\u1eddng, 1.7, Potion/Armor HUD");
        root.addProperty("preset", PresetManager.Preset.ULTRA_FPS.name());
        root.addProperty("builtin", true);
        root.addProperty("updatedAt", System.currentTimeMillis());

        JsonObject vs = new JsonObject();
        vs.addProperty("fancyGraphics", false);
        vs.addProperty("ambientOcclusion", 0);
        vs.addProperty("viewBobbing", false);
        vs.addProperty("entityShadows", false);
        vs.addProperty("clouds", 0);
        vs.addProperty("useVbo", true);
        vs.addProperty("enableVsync", false);
        vs.addProperty("maxRenderDistance", 8);
        vs.addProperty("particleSetting", 1);
        vs.addProperty("minFpsLimit", 260);
        root.add("videoSettings", vs);

        JsonObject mods = root.getAsJsonObject("modules");

        // 1. Nhom Tang FPS & RAM toi da cho BedWars
        setModBool(mods, "fps_boost", true);
        setModSetting(mods, "fps_boost", "no_shadows", true);
        setModSetting(mods, "fps_boost", "fast_clouds", true);
        setModSetting(mods, "fps_boost", "no_vsync", true);
        setModSetting(mods, "fps_boost", "fast_leaves", true);
        setModBool(mods, "memory_fix", true);
        setModSetting(mods, "memory_fix", "clean_disconnect", true);
        setModSetting(mods, "memory_fix", "heap_guard", true);
        setModBool(mods, "inject_optimizer", true);
        setModSetting(mods, "inject_optimizer", "no_profiler", true);
        setModSetting(mods, "inject_optimizer", "gl_hygiene", true);
        setModSetting(mods, "inject_optimizer", "hud_throttle", true);
        setModBool(mods, "pack_optimizer", true);

        setModBool(mods, "entity_culling", true);
        setModSetting(mods, "entity_culling", "item_dist", 20.0);
        setModSetting(mods, "entity_culling", "stand_dist", 24.0);
        setModSetting(mods, "entity_culling", "mob_dist", 40.0);
        setModSetting(mods, "entity_culling", "tag_dist", 36.0);
        setModSetting(mods, "entity_culling", "hide_invis_stands", true);
        setModSetting(mods, "entity_culling", "occlusion", true);
        setModSetting(mods, "entity_culling", "keep_players", true);

        setModBool(mods, "tile_culling", true);
        setModSetting(mods, "tile_culling", "tile_dist", 36.0);
        setModSetting(mods, "tile_culling", "cull_signs", true);
        setModSetting(mods, "tile_culling", "keep_beacons", true);
        setModSetting(mods, "tile_culling", "tile_occlusion", true);

        setModBool(mods, "particle_optimizer", true);
        setModSetting(mods, "particle_optimizer", "max_particles", 120.0);
        setModSetting(mods, "particle_optimizer", "keep_crits", true);
        setModSetting(mods, "particle_optimizer", "skip_explosions", true);
        setModSetting(mods, "particle_optimizer", "skip_block_break", false);
        setModSetting(mods, "particle_optimizer", "skip_ambient", true);

        setModBool(mods, "unfocused_fps", true);
        setModSetting(mods, "unfocused_fps", "unfocused_limit", 30.0);
        setModBool(mods, "no_glint", true);
        setModSetting(mods, "no_glint", "items", true);
        setModSetting(mods, "no_glint", "armor", true);
        setModBool(mods, "no_fog", true);
        setModBool(mods, "weather_changer", true);
        setModSetting(mods, "weather_changer", "weather_mode", "Quang \u0110\u00e3ng");

        // 2. HUD BedWars gon nhe (giu thong tin can thiet, tat HUD thua giam draw call)
        setHud(mods, "hud_fps", true, 0.01f, 0.01f, true, 0xFF60A5FA);
        setModSetting(mods, "hud_fps", "show_min", true);
        setHud(mods, "hud_cps", true, 0.01f, 0.06f, true, 0xFFFFFFFF);
        setModSetting(mods, "hud_cps", "show_rmb", true);
        setHud(mods, "hud_ping", true, 0.01f, 0.11f, true, 0xFF34D399);
        setHud(mods, "hud_potions", true, 0.01f, 0.65f, true, 0xFFFFFFFF);
        setHud(mods, "hud_togglesprint", true, 0.01f, 0.96f, true, 0xFFFFFFFF);
        setHud(mods, "hud_armor", true, 0.99f, 0.88f, true, 0xFFFFFFFF);
        setModBool(mods, "hud_keystrokes", false);
        setModBool(mods, "hud_coords", false);
        setModBool(mods, "hud_speed", false);
        setModBool(mods, "hud_combo", false);
        setModBool(mods, "hud_pack", false);

        // 3. Tien ich PvP & BedWars thiet yeu
        setModBool(mods, "tnt_timer", true);
        setModSetting(mods, "tnt_timer", "bg", true);
        setModBool(mods, "toggle_sprint", true);
        setModSetting(mods, "toggle_sprint", "toggle_sneak", false);
        setModBool(mods, "mouse_delay_fix", true);
        setModBool(mods, "hit_delay_fix", false);
        setModBool(mods, "hit_particles", true);
        setModSetting(mods, "hit_particles", "particle_type", "Ch\u00ed M\u1ea1ng + Ph\u00e9p");
        setModSetting(mods, "hit_particles", "multiplier", 1.0);
        setModBool(mods, "zoom", true);
        setModSetting(mods, "zoom", "zoom_fov", 22.0);
        setModSetting(mods, "zoom", "smooth_cam", true);
        setModBool(mods, "custom_crosshair", true);
        setModSetting(mods, "custom_crosshair", "style", "Ch\u1eef Th\u1eadp");
        setModSetting(mods, "custom_crosshair", "size", 4.0);
        setModSetting(mods, "custom_crosshair", "gap", 2.0);
        setModSetting(mods, "custom_crosshair", "thickness", 1.0);
        setModSetting(mods, "custom_crosshair", "dot", false);
        setModSetting(mods, "custom_crosshair", "color", 0xFFFFFFFF);
        setModBool(mods, "hit_color", true);
        setModSetting(mods, "hit_color", "hit_color", 0x663B82F6);
        setModBool(mods, "freelook", true);
        setModSetting(mods, "freelook", "invert_pitch", false);

        // 4. Hinh anh & 1.7 cho tam nhin BedWars thoang nhat
        setModBool(mods, "old_animations", true);
        setModSetting(mods, "old_animations", "block_hit", true);
        setModSetting(mods, "old_animations", "use_swing", true);
        setModSetting(mods, "old_animations", "armor_tint", true);
        setModSetting(mods, "old_animations", "bow_rod", true);
        setModBool(mods, "block_overlay", true);
        setModSetting(mods, "block_overlay", "chroma", false);
        setModSetting(mods, "block_overlay", "color", 0xFF60A5FA);
        setModSetting(mods, "block_overlay", "line_width", 1.5);
        setModSetting(mods, "block_overlay", "fill", false);
        setModBool(mods, "fullbright", true);
        setModBool(mods, "low_fire", true);
        setModSetting(mods, "low_fire", "fire_offset", 0.45);
        setModBool(mods, "no_hurt_cam", true);
        setModSetting(mods, "no_hurt_cam", "shake_pct", 0.0);
        setModBool(mods, "time_changer", false);
        setModBool(mods, "scoreboard", true);
        setModSetting(mods, "scoreboard", "hide_numbers", true);
        setModSetting(mods, "scoreboard", "hide_bg", true);
        setModSetting(mods, "scoreboard", "scale", 0.85);
        setModBool(mods, "hide_bossbar", false);
        setModBool(mods, "chat_tweaks", true);
        setModSetting(mods, "chat_tweaks", "clear_bg", true);
        setModSetting(mods, "chat_tweaks", "compact", true);

        // 5. Tat Ngoai trang 3D de dat FPS toi da
        setModBool(mods, "cosmetic_wings", false);
        setModBool(mods, "cosmetic_cape", false);
        setModBool(mods, "cosmetic_bodywear", false);
        setModBool(mods, "cosmetic_headgear", false);
        setModBool(mods, "cosmetic_pet", false);
        setModBool(mods, "cosmetic_aura", false);
        setModBool(mods, "cosmetic_halo", false);

        return root;
    }

    private static JsonObject buildStandardPvpProfileJson() {
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", "PvP Ti\u00eau Chu\u1ea9n");
        root.addProperty("description", "C\u00e2n b\u1eb1ng FPS cao + giao di\u1ec7n BedWars/SkyWars g\u1ecdn m\u1eaft");
        root.addProperty("preset", PresetManager.Preset.BALANCED_PVP.name());
        root.addProperty("builtin", true);
        root.addProperty("updatedAt", System.currentTimeMillis());

        JsonObject mods = root.getAsJsonObject("modules");
        setModBool(mods, "fps_boost", true);
        setModBool(mods, "memory_fix", true);
        setModBool(mods, "entity_culling", true);
        setModBool(mods, "tile_culling", true);
        setModBool(mods, "particle_optimizer", true);
        setModBool(mods, "no_fog", true);
        setModBool(mods, "weather_changer", true);
        setHud(mods, "hud_fps", true, 0.01f, 0.01f, true, 0xFFFFFFFF);
        setHud(mods, "hud_cps", true, 0.01f, 0.06f, true, 0xFFFFFFFF);
        setHud(mods, "hud_ping", true, 0.01f, 0.11f, true, 0xFFFFFFFF);
        setHud(mods, "hud_armor", true, 0.99f, 0.85f, true, 0xFFFFFFFF);
        setHud(mods, "hud_potions", true, 0.01f, 0.65f, true, 0xFFFFFFFF);
        setHud(mods, "hud_togglesprint", true, 0.01f, 0.96f, true, 0xFFFFFFFF);
        setModBool(mods, "hud_keystrokes", false);
        setModBool(mods, "custom_crosshair", false);
        setModBool(mods, "old_animations", true);
        setModBool(mods, "low_fire", true);
        setModBool(mods, "no_hurt_cam", true);
        setModBool(mods, "time_changer", false);
        return root;
    }

    private static JsonObject buildUltraFpsProfileJson() {
        JsonObject root = ConfigManager.exportCurrentSnapshot();
        root.addProperty("name", "Si\u00eau FPS M\u00e1y Y\u1ebfu");
        root.addProperty("description", "\u00c9p FPS t\u1ed1i \u0111a, gi\u1ea3m h\u1ea1t & t\u1eaft \u00e1nh kim Enchant cho m\u00e1y y\u1ebfu");
        root.addProperty("preset", PresetManager.Preset.ULTRA_FPS.name());
        root.addProperty("builtin", true);
        root.addProperty("updatedAt", System.currentTimeMillis());

        JsonObject mods = root.getAsJsonObject("modules");
        setModBool(mods, "fps_boost", true);
        setModSetting(mods, "fps_boost", "fast_leaves", true);
        setModBool(mods, "memory_fix", true);
        setModBool(mods, "entity_culling", true);
        setModSetting(mods, "entity_culling", "item_dist", 16.0);
        setModSetting(mods, "entity_culling", "stand_dist", 14.0);
        setModSetting(mods, "entity_culling", "mob_dist", 28.0);
        setModSetting(mods, "entity_culling", "occlusion", true);
        setModBool(mods, "tile_culling", true);
        setModSetting(mods, "tile_culling", "tile_dist", 24.0);
        setModSetting(mods, "tile_culling", "tile_occlusion", true);
        setModBool(mods, "particle_optimizer", true);
        setModSetting(mods, "particle_optimizer", "max_particles", 80.0);
        setModBool(mods, "no_glint", true);
        setModBool(mods, "no_fog", true);
        setModBool(mods, "weather_changer", true);
        setHud(mods, "hud_fps", true, 0.01f, 0.01f, true, 0xFF60A5FA);
        setModBool(mods, "hud_cps", false);
        setModBool(mods, "hud_keystrokes", false);
        setModBool(mods, "hud_coords", false);
        setModBool(mods, "hud_potions", false);
        setModBool(mods, "hud_armor", false);
        return root;
    }

    public static JsonObject buildDragonEmperorProfileJson() {
        JsonObject root = buildToiUuFpsBedwarsProfileJson();
        root.addProperty("name", "Ch\u1ee7 \u0110\u1ec1 Long V\u01b0\u01a1ng (Dragon)");
        root.addProperty("description", "Full Set R\u1ed3ng 3D: C\u00e1nh Th\u1ea7n Long 6 kh\u1edbp, S\u1eebng Long V\u01b0\u01a1ng, \u0110u\u00f4i R\u1ed3ng 10 \u0111\u1ed1t, R\u1ed3ng Con, Long Kh\u00ed & B\u1ea7u Tr\u1eddi R\u1ed3ng");
        root.addProperty("preset", PresetManager.Preset.BALANCED_PVP.name());
        root.addProperty("builtin", true);
        root.addProperty("updatedAt", System.currentTimeMillis());

        JsonObject mods = root.getAsJsonObject("modules");
        // 1. Enable Full 3D Dragon Emperor Cosmetics Set
        setModBool(mods, "cosmetic_wings", true);
        setModSetting(mods, "cosmetic_wings", "style", "Th\u1ea7n Long");
        setModSetting(mods, "cosmetic_wings", "scale", 1.0);
        setModSetting(mods, "cosmetic_wings", "speed", 1.0);
        setModSetting(mods, "cosmetic_wings", "chroma", false);
        setModSetting(mods, "cosmetic_wings", "color", 0xFFFFFFFF);

        setModBool(mods, "cosmetic_headgear", true);
        setModSetting(mods, "cosmetic_headgear", "style", "S\u1eebng Long V\u01b0\u01a1ng");
        setModSetting(mods, "cosmetic_headgear", "scale", 1.0);
        setModSetting(mods, "cosmetic_headgear", "chroma", false);
        setModSetting(mods, "cosmetic_headgear", "color", 0xFFDC2626);

        setModBool(mods, "cosmetic_bodywear", true);
        setModSetting(mods, "cosmetic_bodywear", "style", "\u0110u\u00f4i R\u1ed3ng 3D");
        setModSetting(mods, "cosmetic_bodywear", "scale", 1.0);
        setModSetting(mods, "cosmetic_bodywear", "chroma", false);
        setModSetting(mods, "cosmetic_bodywear", "color", 0xFFDC2626);

        setModBool(mods, "cosmetic_pet", true);
        setModSetting(mods, "cosmetic_pet", "style", "R\u1ed3ng Con");
        setModSetting(mods, "cosmetic_pet", "scale", 1.0);
        setModSetting(mods, "cosmetic_pet", "chroma", false);
        setModSetting(mods, "cosmetic_pet", "color", 0xFFDC2626);

        setModBool(mods, "cosmetic_aura", true);
        setModSetting(mods, "cosmetic_aura", "style", "Long Kh\u00ed");
        setModSetting(mods, "cosmetic_aura", "speed", 1.0);
        setModSetting(mods, "cosmetic_aura", "chroma", false);
        setModSetting(mods, "cosmetic_aura", "color", 0xFFEF4444);

        setModBool(mods, "cosmetic_cape", false);
        setModSetting(mods, "cosmetic_cape", "style", "Long B\u00e0o");
        setModSetting(mods, "cosmetic_cape", "primary", 0xFF991B1B);
        setModSetting(mods, "cosmetic_cape", "secondary", 0xFF18181B);

        setModBool(mods, "cosmetic_halo", true);
        setModSetting(mods, "cosmetic_halo", "style", "V\u00f2ng Sao");
        setModSetting(mods, "cosmetic_halo", "color", 0xFFFACC15);

        // 2. Pair with Daytime 1000 ticks for the Dragon Skybox + Crimson-Gold Dragon HUD accents
        setModBool(mods, "time_changer", true);
        setModSetting(mods, "time_changer", "preset", "Ban Ng\u00e0y");
        setModBool(mods, "weather_changer", true);
        setModSetting(mods, "weather_changer", "weather_mode", "Quang \u0110\u00e3ng");
        setHud(mods, "hud_fps", true, 0.01f, 0.01f, true, 0xFFFACC15);
        setHud(mods, "hud_cps", true, 0.01f, 0.06f, true, 0xFFEF4444);
        setHud(mods, "hud_ping", true, 0.01f, 0.11f, true, 0xFFFACC15);
        setModSetting(mods, "block_overlay", "color", 0xFFFACC15);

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
        if (mods.has(id) && mods.get(id).isJsonObject()) {
            mods.getAsJsonObject(id).addProperty("enabled", enabled);
        }
    }

    private static void setModSetting(JsonObject mods, String id, String key, boolean val) {
        if (!mods.has(id)) return;
        JsonObject s = getSettingsObj(mods.getAsJsonObject(id));
        s.addProperty(key, val);
    }

    private static void setModSetting(JsonObject mods, String id, String key, double val) {
        if (!mods.has(id)) return;
        JsonObject s = getSettingsObj(mods.getAsJsonObject(id));
        s.addProperty(key, val);
    }

    private static void setModSetting(JsonObject mods, String id, String key, int val) {
        if (!mods.has(id)) return;
        JsonObject s = getSettingsObj(mods.getAsJsonObject(id));
        s.addProperty(key, val);
    }

    private static void setModSetting(JsonObject mods, String id, String key, String val) {
        if (!mods.has(id)) return;
        JsonObject s = getSettingsObj(mods.getAsJsonObject(id));
        s.addProperty(key, val);
    }

    private static JsonObject getSettingsObj(JsonObject modObj) {
        if (!modObj.has("settings") || !modObj.get("settings").isJsonObject()) {
            modObj.add("settings", new JsonObject());
        }
        return modObj.getAsJsonObject("settings");
    }

    private static boolean getBlcEnabled(JsonObject blc, String key, boolean def) {
        if (!blc.has(key) || !blc.get(key).isJsonObject()) return def;
        return getBool(blc.getAsJsonObject(key), "enabled", def);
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

    private static void writeProfileJson(File file, JsonObject root) {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            ConfigManager.GSON.toJson(root, w);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static ProfileEntry findByFile(File file) {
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
        String s = input.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
        s = s.replaceAll("^_+|_+$", "");
        return s.isEmpty() ? "profile" : s;
    }
}
