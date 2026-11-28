package com.novaclient.core;

import com.google.gson.*;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLEventChannel;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Handles server-side mod restriction policies compatible with BadlionClientModAPI ("badlion:mods").
 * Temporarily locks disallowed modules or sub-features while connected, preserving user config,
 * and writes an observable snapshot to config/novaclient/server_policy.json for the NovaLauncher UI.
 */
public final class BadlionApiManager {
    public static final String CHANNEL = "badlion:mods";
    private static final File POLICY_FILE = new File(ConfigManager.CONFIG_DIR, "server_policy.json");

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
        map("scoreboard", "scoreboard");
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

    private static boolean serverActive = false;
    private static int leftCpsLimit = 0;
    private static int rightCpsLimit = 0;
    private static boolean toggleSneakLocked = false;
    private static boolean biomeLocked = false;
    private static boolean hitDelayForced = false;
    private static final Set<String> lockedModIds = new LinkedHashSet<>();
    private static final List<String> rawDisallowedNames = new ArrayList<>();
    private static String lastPayloadHash = "";

    private BadlionApiManager() {}

    public static void init() {
        try {
            FMLEventChannel ch = NetworkRegistry.INSTANCE.newEventDrivenChannel(CHANNEL);
            ch.register(new ChannelHandler());
        } catch (Throwable ignored) {
            // MixinNetHandlerPlayClient remains active as fallback
        }
        MinecraftForge.EVENT_BUS.register(new DisconnectHandler());
        writePolicyFile();
    }

    public static class ChannelHandler {
        @SubscribeEvent
        public void onCustomPacket(FMLNetworkEvent.ClientCustomPacketEvent event) {
            if (event.packet == null || !CHANNEL.equals(event.packet.channel())) return;
            ByteBuf buf = event.packet.payload();
            if (buf == null) return;
            int idx = buf.readerIndex();
            final byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            buf.readerIndex(idx);
            Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                @Override
                public void run() {
                    applyPayload(bytes);
                }
            });
        }
    }

    public static class DisconnectHandler {
        @SubscribeEvent
        public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
            Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                @Override
                public void run() {
                    reset();
                }
            });
        }
    }

    public static boolean isServerActive() {
        return serverActive;
    }

    public static int getLeftCpsLimit() {
        return leftCpsLimit;
    }

    public static int getRightCpsLimit() {
        return rightCpsLimit;
    }

    public static boolean isToggleSneakLocked() {
        return toggleSneakLocked;
    }

    public static boolean isBiomeLocked() {
        return biomeLocked;
    }

    public static boolean isHitDelayForced() {
        return hitDelayForced;
    }

    public static Set<String> getLockedModIds() {
        return Collections.unmodifiableSet(lockedModIds);
    }

    public static String getSummaryText() {
        if (!serverActive) return "Không có giới hạn BadlionClientModAPI từ server.";
        StringBuilder sb = new StringBuilder();
        sb.append("Đã khóa ").append(lockedModIds.size()).append(" module");
        if (leftCpsLimit > 0 || rightCpsLimit > 0) {
            sb.append(" | CPS Max: L=")
              .append(leftCpsLimit > 0 ? leftCpsLimit : "∞")
              .append(" / R=")
              .append(rightCpsLimit > 0 ? rightCpsLimit : "∞");
        }
        if (toggleSneakLocked) sb.append(" | Cấm ToggleSneak");
        if (biomeLocked) sb.append(" | Ẩn Biome");
        if (hitDelayForced) sb.append(" | Bật HitDelayFix");
        return sb.toString();
    }

    public static void applyPayload(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0) return;
        String text = new String(rawBytes, StandardCharsets.UTF_8);
        int jsonStart = text.indexOf('{');
        if (jsonStart < 0) return;
        applyJson(text.substring(jsonStart), true);
    }

    public static void applyJson(String jsonText, boolean announceInChat) {
        if (jsonText == null || jsonText.trim().isEmpty()) return;
        String normalizedHash = jsonText.trim();
        if (normalizedHash.equals(lastPayloadHash) && serverActive) return;

        try {
            JsonElement parsed = new JsonParser().parse(normalizedHash);
            if (!parsed.isJsonObject()) return;
            JsonObject root = parsed.getAsJsonObject();

            clearLocksOnly();
            serverActive = true;
            lastPayloadHash = normalizedHash;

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
                                mod.setServerLocked(true, "Bị server tắt qua BadlionClientModAPI (" + rawName + ")");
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
                    if ("animations".equals(norm) && isExtraForced(extra, "removeHitDelay")) {
                        hitDelayForced = true;
                    }
                }
            }

            writePolicyFile();

            if (announceInChat) {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc != null && mc.thePlayer != null) {
                    mc.thePlayer.addChatMessage(new ChatComponentText("\u00a7b[NovaClient] \u00a7eServer \u00e1p d\u1ee5ng BadlionModAPI: \u00a7f" + getSummaryText()));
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
        hitDelayForced = false;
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
            if (!ConfigManager.CONFIG_DIR.exists()) {
                ConfigManager.CONFIG_DIR.mkdirs();
            }
            JsonObject out = new JsonObject();
            out.addProperty("active", serverActive);
            out.addProperty("updatedAt", System.currentTimeMillis());
            out.addProperty("leftCpsLimit", leftCpsLimit);
            out.addProperty("rightCpsLimit", rightCpsLimit);
            out.addProperty("toggleSneakLocked", toggleSneakLocked);
            out.addProperty("biomeLocked", biomeLocked);
            out.addProperty("hitDelayForced", hitDelayForced);

            JsonArray lockedArr = new JsonArray();
            for (String id : lockedModIds) lockedArr.add(new JsonPrimitive(id));
            out.add("lockedModules", lockedArr);

            JsonArray rawArr = new JsonArray();
            for (String n : rawDisallowedNames) rawArr.add(new JsonPrimitive(n));
            out.add("rawDisallowed", rawArr);

            try (Writer w = new OutputStreamWriter(new FileOutputStream(POLICY_FILE), StandardCharsets.UTF_8)) {
                ConfigManager.GSON.toJson(out, w);
            }
        } catch (Exception ignored) {}
    }
}
