package com.novaclient.core;

import com.google.gson.*;
import com.novaclient.modules.fps.FPSBoostModule;
import net.fabricmc.loader.api.FabricLoader;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class ConfigManager {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("novaclient");
    private static final Path CONFIG_FILE = CONFIG_DIR.resolve("config.json");

    private ConfigManager() {}

    public static void load() {
        if (!Files.exists(CONFIG_FILE)) {
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(CONFIG_FILE, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            applySnapshot(root, false);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static JsonObject exportCurrentSnapshot() {
        JsonObject root = new JsonObject();
        root.addProperty("preset", PresetManager.getActivePreset().name());
        root.addProperty("activeProfile", ProfileManager.getActiveProfileName());

        JsonObject modsObj = new JsonObject();
        for (Module mod : ModuleManager.getAll()) {
            JsonObject modObj = new JsonObject();
            modObj.addProperty("enabled", mod.isUserEnabled());
            if (mod instanceof HudModule hud) {
                modObj.addProperty("xPct", hud.getXPct());
                modObj.addProperty("yPct", hud.getYPct());
            }
            JsonObject setObj = new JsonObject();
            for (Setting<?> s : mod.getSettings()) {
                if (s instanceof Setting.BooleanSetting b) setObj.addProperty(s.getKey(), b.isEnabled());
                else if (s instanceof Setting.SliderSetting sl) setObj.addProperty(s.getKey(), sl.getValue());
                else if (s instanceof Setting.ModeSetting m) setObj.addProperty(s.getKey(), m.getValue());
                else if (s instanceof Setting.ColorSetting c) setObj.addProperty(s.getKey(), c.getArgb());
            }
            modObj.add("settings", setObj);
            modsObj.add(mod.getId(), modObj);
        }
        root.add("modules", modsObj);
        return root;
    }

    public static void applySnapshot(JsonObject root, boolean saveAfter) {
        if (root == null) return;
        if (root.has("preset")) {
            try {
                PresetManager.setActivePreset(PresetManager.Preset.valueOf(root.get("preset").getAsString()));
            } catch (IllegalArgumentException ignored) {}
        }
        if (root.has("activeProfile")) {
            ProfileManager.setActiveProfileName(root.get("activeProfile").getAsString());
        }
        if (root.has("modules") && root.get("modules").isJsonObject()) {
            JsonObject modsObj = root.getAsJsonObject("modules");
            for (Map.Entry<String, JsonElement> entry : modsObj.entrySet()) {
                Module mod = ModuleManager.getById(entry.getKey());
                if (mod == null || !entry.getValue().isJsonObject()) continue;

                JsonObject modObj = entry.getValue().getAsJsonObject();
                if (modObj.has("enabled")) mod.setEnabled(modObj.get("enabled").getAsBoolean());
                if (mod instanceof HudModule hud && modObj.has("xPct") && modObj.has("yPct")) {
                    hud.setPositionPct(modObj.get("xPct").getAsFloat(), modObj.get("yPct").getAsFloat());
                }
                if (modObj.has("settings") && modObj.get("settings").isJsonObject()) {
                    JsonObject setObj = modObj.getAsJsonObject("settings");
                    for (Setting<?> s : mod.getSettings()) {
                        if (!setObj.has(s.getKey())) continue;
                        JsonElement el = setObj.get(s.getKey());
                        if (s instanceof Setting.BooleanSetting bs) bs.setValue(el.getAsBoolean());
                        else if (s instanceof Setting.SliderSetting sl) sl.setValue(el.getAsDouble());
                        else if (s instanceof Setting.ModeSetting ms) ms.setValue(el.getAsString());
                        else if (s instanceof Setting.ColorSetting cs) cs.setValue(el.getAsInt());
                    }
                }
            }
        }
        FPSBoostModule fps = ModuleManager.get(FPSBoostModule.class);
        if (fps != null && fps.isEnabled()) {
            fps.applySettings();
        }
        if (saveAfter) {
            save();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_DIR);
            JsonObject root = exportCurrentSnapshot();
            try (Writer w = Files.newBufferedWriter(CONFIG_FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
