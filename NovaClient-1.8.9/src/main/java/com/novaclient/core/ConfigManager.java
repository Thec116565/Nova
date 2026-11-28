package com.novaclient.core;

import com.google.gson.*;
import com.novaclient.modules.fps.FPSBoostModule;
import net.minecraft.client.Minecraft;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Saves and loads NovaClient module states, settings, and HUD positions to config/novaclient/config.json.
 */
public final class ConfigManager {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final File CONFIG_DIR = new File(Minecraft.getMinecraft().mcDataDir, "config/novaclient");
    private static final File CONFIG_FILE = new File(CONFIG_DIR, "config.json");

    private ConfigManager() {}

    public static void load() {
        if (!CONFIG_FILE.exists()) {
            save();
            return;
        }
        try (Reader reader = new InputStreamReader(new FileInputStream(CONFIG_FILE), StandardCharsets.UTF_8)) {
            JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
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
            if (mod instanceof HudModule) {
                HudModule hud = (HudModule) mod;
                modObj.addProperty("xPct", hud.getXPct());
                modObj.addProperty("yPct", hud.getYPct());
            }
            JsonObject setObj = new JsonObject();
            for (Setting<?> s : mod.getSettings()) {
                if (s instanceof Setting.BooleanSetting) {
                    setObj.addProperty(s.getKey(), ((Setting.BooleanSetting) s).isEnabled());
                } else if (s instanceof Setting.SliderSetting) {
                    setObj.addProperty(s.getKey(), ((Setting.SliderSetting) s).getValue());
                } else if (s instanceof Setting.ModeSetting) {
                    setObj.addProperty(s.getKey(), ((Setting.ModeSetting) s).getValue());
                } else if (s instanceof Setting.ColorSetting) {
                    setObj.addProperty(s.getKey(), ((Setting.ColorSetting) s).getArgb());
                }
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
                if (modObj.has("enabled")) {
                    mod.setEnabled(modObj.get("enabled").getAsBoolean());
                }
                if (mod instanceof HudModule && modObj.has("xPct") && modObj.has("yPct")) {
                    ((HudModule) mod).setPositionPct(modObj.get("xPct").getAsFloat(), modObj.get("yPct").getAsFloat());
                }
                if (modObj.has("settings") && modObj.get("settings").isJsonObject()) {
                    JsonObject setObj = modObj.getAsJsonObject("settings");
                    for (Setting<?> s : mod.getSettings()) {
                        if (!setObj.has(s.getKey())) continue;
                        JsonElement el = setObj.get(s.getKey());
                        if (s instanceof Setting.BooleanSetting) {
                            ((Setting.BooleanSetting) s).setValue(el.getAsBoolean());
                        } else if (s instanceof Setting.SliderSetting) {
                            ((Setting.SliderSetting) s).setValue(el.getAsDouble());
                        } else if (s instanceof Setting.ModeSetting) {
                            ((Setting.ModeSetting) s).setValue(el.getAsString());
                        } else if (s instanceof Setting.ColorSetting) {
                            ((Setting.ColorSetting) s).setValue(el.getAsInt());
                        }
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
            if (!CONFIG_DIR.exists()) {
                CONFIG_DIR.mkdirs();
            }
            JsonObject root = exportCurrentSnapshot();
            try (Writer writer = new OutputStreamWriter(new FileOutputStream(CONFIG_FILE), StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
