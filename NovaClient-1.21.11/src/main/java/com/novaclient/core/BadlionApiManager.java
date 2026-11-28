package com.novaclient.core;

import com.google.gson.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Handles BadlionClientModAPI ("badlion:mods") packets on Fabric 1.21.11.
 */
public final class BadlionApiManager {
    private static final Path POLICY_FILE = ConfigManager.CONFIG_DIR.resolve("server_policy.json");
    private static final Map<String, List<String>> BLC_TO_NOVA = new HashMap<>();

    static {
        map("animations", "old_animations");
        map("armorstatus", "hud_armor");
        map("blockoverlay", "block_overlay");
        map("bossbar", "hide_bossbar");
        map("chat", "chat_tweaks");
        map("combocounter", "hud_combo");
        map("coordinates", "hud_coords");
        map("cps", "hud_cps");
        map("crosshair", "custom_crosshair");
        map("enchantglint", "no_glint");
        map("fogcustomizer", "no_fog");
        map("fps", "hud_fps");
        map("fullbright", "fullbright");
        map("hitcolor", "hit_color");
        map("keystrokes", "hud_keystrokes");
        map("packdisplay", "hud_pack");
        map("packtweaks", "pack_optimizer");
        map("particles", "hit_particles");
        map("perspective", "freelook");
        map("freelook", "freelook");
        map("ping", "hud_ping");
        map("potionstatus", "hud_potions");
        map("scoreboard", "scoreboard_hide", "scoreboard");
        map("speedometer", "hud_speed");
        map("timechanger", "time_changer");
        map("tnttime", "tnt_timer");
        map("togglesprint", "toggle_sprint", "hud_togglesprint");
        map("weatherchanger", "weather_changer");
        map("zoom", "zoom");
    }

    private static void map(String blcKey, String... novaIds) {
        BLC_TO_NOVA.put(blcKey, Arrays.asList(novaIds));
    }

    private static boolean initialized = false;
    private static boolean serverActive = false;
    private static int leftCpsLimit = 0;
    private static int rightCpsLimit = 0;
    private static boolean toggleSneakLocked = false;
    private static boolean biomeLocked = false;
    private static final Set<String> lockedModIds = new LinkedHashSet<>();
    private static final List<String> rawDisallowedNames = new ArrayList<>();
    private static String lastPayloadHash = "";

    private BadlionApiManager() {}

    public static void init() {
        if (initialized) return;
        initialized = true;
        try {
            PayloadTypeRegistry.playS2C().register(BadlionModsPayload.TYPE, BadlionModsPayload.STREAM_CODEC);
        } catch (IllegalArgumentException ignored) {}

        ClientPlayNetworking.registerGlobalReceiver(BadlionModsPayload.TYPE, (payload, context) ->
            context.client().execute(() -> applyPayload(payload.rawBytes())));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
            client.execute(BadlionApiManager::reset));

        writePolicyFile();
    }

    public static boolean isServerActive() { return serverActive; }
    public static int getLeftCpsLimit() { return leftCpsLimit; }
    public static int getRightCpsLimit() { return rightCpsLimit; }
    public static boolean isToggleSneakLocked() { return toggleSneakLocked; }
    public static boolean isBiomeLocked() { return biomeLocked; }
    public static Set<String> getLockedModIds() { return Collections.unmodifiableSet(lockedModIds); }

    public static String getSummaryText() {
        if (!serverActive) return "Kh\u00f4ng c\u00f3 gi\u1edbi h\u1ea1n BadlionClientModAPI t\u1eeb server.";
        StringBuilder sb = new StringBuilder();
        sb.append("\u0110\u00e3 kh\u00f3a ").append(lockedModIds.size()).append(" module");
        if (leftCpsLimit > 0 || rightCpsLimit > 0) {
            sb.append(" | CPS Max: L=").append(leftCpsLimit > 0 ? leftCpsLimit : "\u221e")
              .append(" / R=").append(rightCpsLimit > 0 ? rightCpsLimit : "\u221e");
        }
        if (toggleSneakLocked) sb.append(" | C\u1ea5m ToggleSneak");
        if (biomeLocked) sb.append(" | \u1ea8n Biome");
        return sb.toString();
    }

    public static void applyPayload(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) return;
        String text = new String(rawBytes, StandardCharsets.UTF_8);
        int idx = text.indexOf('{');
        if (idx < 0) return;
        applyJson(text.substring(idx), true);
    }

    public static void applyJson(String jsonText, boolean announceInChat) {
        if (jsonText == null || jsonText.trim().isEmpty()) return;
        String normalized = jsonText.trim();
        if (normalized.equals(lastPayloadHash) && serverActive) return;

        try {
            JsonElement parsed = JsonParser.parseString(normalized);
            if (!parsed.isJsonObject()) return;
            JsonObject root = parsed.getAsJsonObject();

            clearLocksOnly();
            serverActive = true;
            lastPayloadHash = normalized;

            if (root.has("clicksPerSecondLimit") && root.get("clicksPerSecondLimit").isJsonPrimitive()) {
                leftCpsLimit = Math.max(0, root.get("clicksPerSecondLimit").getAsInt());
            }
            if (root.has("clicksPerSecondLimitRight") && root.get("clicksPerSecondLimitRight").isJsonPrimitive()) {
                rightCpsLimit = Math.max(0, root.get("clicksPerSecondLimitRight").getAsInt());
            }

            JsonObject modsObj = root.has("modsDisallowed") && root.get("modsDisallowed").isJsonObject()
                ? root.getAsJsonObject("modsDisallowed")
                : root;

            for (Map.Entry<String, JsonElement> entry : modsObj.entrySet()) {
                if (!entry.getValue().isJsonObject()) continue;
                String rawName = entry.getKey();
                String norm = normalizeModName(rawName);
                JsonObject rule = entry.getValue().getAsJsonObject();
                boolean disabled = rule.has("disabled") && rule.get("disabled").getAsBoolean();

                if (disabled) {
                    rawDisallowedNames.add(rawName);
                    List<String> novaIds = BLC_TO_NOVA.get(norm);
                    if (novaIds != null) {
                        for (String id : novaIds) {
                            Module mod = ModuleManager.getById(id);
                            if (mod != null) {
                                mod.setServerLocked(true, "B\u1ecb server t\u1eaft qua BadlionClientModAPI (" + rawName + ")");
                                lockedModIds.add(id);
                            }
                        }
                    }
                    if ("togglesneak".equals(norm)) {
                        toggleSneakLocked = true;
                    }
                }

                if (rule.has("extra_data") && rule.get("extra_data").isJsonObject()) {
                    JsonObject extra = rule.getAsJsonObject("extra_data");
                    if ("togglesneak".equals(norm) && isExtraDisabled(extra, "inventorySneak")) {
                        toggleSneakLocked = true;
                    }
                    if ("coordinates".equals(norm) && (isExtraDisabled(extra, "biomeEnabled")
                            || isExtraDisabled(extra, "textModShowBiome")
                            || isExtraDisabled(extra, "hideBiome")
                            || isExtraForced(extra, "hideBiome"))) {
                        biomeLocked = true;
                    }
                }
            }

            writePolicyFile();

            if (announceInChat) {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.player != null) {
                    mc.player.displayClientMessage(Component.literal("\u00a7b[NovaClient] \u00a7eServer \u00e1p d\u1ee5ng BadlionModAPI: \u00a7f" + getSummaryText()), false);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void reset() {
        clearLocksOnly();
        serverActive = false;
        lastPayloadHash = "";
        writePolicyFile();
    }

    private static void clearLocksOnly() {
        leftCpsLimit = 0;
        rightCpsLimit = 0;
        toggleSneakLocked = false;
        biomeLocked = false;
        lockedModIds.clear();
        rawDisallowedNames.clear();
        for (Module mod : ModuleManager.getAll()) {
            mod.setServerLocked(false, "");
        }
    }

    private static boolean isExtraDisabled(JsonObject extra, String key) {
        if (!extra.has(key)) return false;
        JsonElement el = extra.get(key);
        if (el.isJsonObject()) {
            JsonObject obj = el.getAsJsonObject();
            return obj.has("disabled") && obj.get("disabled").getAsBoolean();
        }
        return el.isJsonPrimitive() && el.getAsBoolean();
    }

    private static boolean isExtraForced(JsonObject extra, String key) {
        if (!extra.has(key) || !extra.get(key).isJsonObject()) return false;
        JsonObject obj = extra.getAsJsonObject(key);
        return obj.has("forced") && obj.get("forced").getAsBoolean();
    }

    private static String normalizeModName(String raw) {
        if (raw == null) return "";
        return raw.replace(" ", "").replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
    }

    public static void writePolicyFile() {
        try {
            Files.createDirectories(ConfigManager.CONFIG_DIR);
            JsonObject out = new JsonObject();
            out.addProperty("active", serverActive);
            out.addProperty("updatedAt", System.currentTimeMillis());
            out.addProperty("leftCpsLimit", leftCpsLimit);
            out.addProperty("rightCpsLimit", rightCpsLimit);
            out.addProperty("toggleSneakLocked", toggleSneakLocked);
            out.addProperty("biomeLocked", biomeLocked);

            JsonArray lockedArr = new JsonArray();
            for (String id : lockedModIds) lockedArr.add(id);
            out.add("lockedModules", lockedArr);

            JsonArray rawArr = new JsonArray();
            for (String n : rawDisallowedNames) rawArr.add(n);
            out.add("rawDisallowed", rawArr);

            try (Writer w = Files.newBufferedWriter(POLICY_FILE, StandardCharsets.UTF_8)) {
                ConfigManager.GSON.toJson(out, w);
            }
        } catch (Exception ignored) {}
    }
}
