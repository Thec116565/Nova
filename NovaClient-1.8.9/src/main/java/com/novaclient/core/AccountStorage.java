package com.novaclient.core;

import com.google.gson.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.Session;
import net.minecraftforge.fml.client.FMLClientHandler;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Shared offline/cracked account storage synced with NovaLauncher & Legacy Launcher,
 * supporting Lunar-style instant in-game Session switching and server reconnect.
 */
public final class AccountStorage {
    public static final class AccountEntry {
        public final String username;
        public final String uuid;
        public final String sourceLabel;
        public final boolean active;

        public AccountEntry(String username, String uuid, String sourceLabel, boolean active) {
            this.username = username;
            this.uuid = uuid;
            this.sourceLabel = sourceLabel;
            this.active = active;
        }
    }

    private AccountStorage() {}

    public static String sanitizeUsername(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        String trimmed = raw.trim();
        for (int i = 0; i < trimmed.length() && sb.length() < 16; i++) {
            char c = trimmed.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String computeOfflineUuid(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static File getAppDataDir() {
        String env = System.getenv("APPDATA");
        if (env != null && !env.trim().isEmpty()) {
            return new File(env);
        }
        return new File(System.getProperty("user.home"), "AppData/Roaming");
    }

    private static File getLauncherSettingsFile() {
        return new File(getAppDataDir(), ".novaclient/launcher/launcher_settings.json");
    }

    private static JsonObject readJsonObjectSafe(File file) {
        if (file == null || !file.isFile()) return null;
        try (Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            JsonElement el = new JsonParser().parse(r);
            return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void writeJsonObjectSafe(File file, JsonObject obj) {
        if (file == null || obj == null) return;
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            ConfigManager.GSON.toJson(obj, w);
        } catch (Exception ignored) {}
    }

    private static Set<String> readHiddenAccounts(JsonObject settingsObj) {
        Set<String> hidden = new HashSet<>();
        if (settingsObj != null && settingsObj.has("hidden_accounts") && settingsObj.get("hidden_accounts").isJsonArray()) {
            for (JsonElement el : settingsObj.getAsJsonArray("hidden_accounts")) {
                if (el.isJsonPrimitive()) {
                    String s = el.getAsString().trim().toLowerCase(Locale.ROOT);
                    if (!s.isEmpty()) hidden.add(s);
                }
            }
        }
        return hidden;
    }

    public static List<AccountEntry> listAccounts() {
        Minecraft mc = Minecraft.getMinecraft();
        String currentName = (mc != null && mc.getSession() != null)
            ? sanitizeUsername(mc.getSession().getUsername())
            : "NovaPlayer";
        if (currentName.isEmpty()) currentName = "NovaPlayer";
        String currentKey = currentName.toLowerCase(Locale.ROOT);

        File settingsFile = getLauncherSettingsFile();
        JsonObject settingsObj = readJsonObjectSafe(settingsFile);
        Set<String> hidden = readHiddenAccounts(settingsObj);

        LinkedHashMap<String, AccountEntry> map = new LinkedHashMap<>();
        upsert(map, currentName, "Trong game", currentKey, hidden);

        if (settingsObj != null) {
            if (settingsObj.has("username") && settingsObj.get("username").isJsonPrimitive()) {
                upsert(map, settingsObj.get("username").getAsString(), "Nova", currentKey, hidden);
            }
            if (settingsObj.has("account_history") && settingsObj.get("account_history").isJsonArray()) {
                for (JsonElement el : settingsObj.getAsJsonArray("account_history")) {
                    String u = null;
                    if (el.isJsonObject() && el.getAsJsonObject().has("username")) {
                        u = el.getAsJsonObject().get("username").getAsString();
                    } else if (el.isJsonPrimitive()) {
                        u = el.getAsString();
                    }
                    upsert(map, u, "Nova", currentKey, hidden);
                }
            }
        }

        File appData = getAppDataDir();
        // Legacy Launcher tl.properties & tlauncher_profiles.json
        File tlProps = new File(appData, ".tlauncher/legacy/Minecraft/tl.properties");
        if (tlProps.isFile()) {
            try {
                Properties props = new Properties();
                try (Reader r = new InputStreamReader(new FileInputStream(tlProps), StandardCharsets.UTF_8)) {
                    props.load(r);
                }
                upsert(map, props.getProperty("login.account"), "Legacy", currentKey, hidden);
            } catch (Exception ignored) {}
        }

        List<File> profileFiles = Arrays.asList(
            new File(mc.mcDataDir, "tlauncher_profiles.json"),
            new File(mc.mcDataDir, "TlauncherProfiles.json"),
            new File(appData, ".tlauncher/legacy/Minecraft/game/tlauncher_profiles.json"),
            new File(appData, ".minecraft/TlauncherProfiles.json")
        );
        for (File pf : profileFiles) {
            JsonObject pObj = readJsonObjectSafe(pf);
            if (pObj == null) continue;
            if (pObj.has("userSet") && pObj.get("userSet").isJsonObject()) {
                JsonObject us = pObj.getAsJsonObject("userSet");
                if (us.has("selected") && us.get("selected").isJsonObject() && us.getAsJsonObject("selected").has("username")) {
                    upsert(map, us.getAsJsonObject("selected").get("username").getAsString(), "Legacy", currentKey, hidden);
                }
                if (us.has("list") && us.get("list").isJsonArray()) {
                    for (JsonElement el : us.getAsJsonArray("list")) {
                        if (el.isJsonObject() && el.getAsJsonObject().has("username")) {
                            upsert(map, el.getAsJsonObject().get("username").getAsString(), "Legacy", currentKey, hidden);
                        }
                    }
                }
            }
            if (pObj.has("accounts") && pObj.get("accounts").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : pObj.getAsJsonObject("accounts").entrySet()) {
                    if (e.getValue().isJsonObject()) {
                        JsonObject ae = e.getValue().getAsJsonObject();
                        if (ae.has("username")) upsert(map, ae.get("username").getAsString(), "Legacy", currentKey, hidden);
                        else if (ae.has("displayName")) upsert(map, ae.get("displayName").getAsString(), "Legacy", currentKey, hidden);
                    }
                }
            }
        }

        // Local Forge usernamecache.json
        JsonObject cacheObj = readJsonObjectSafe(new File(mc.mcDataDir, "usernamecache.json"));
        if (cacheObj != null) {
            for (Map.Entry<String, JsonElement> e : cacheObj.entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    upsert(map, e.getValue().getAsString(), "Cache", currentKey, hidden);
                }
            }
        }

        return new ArrayList<>(map.values());
    }

    private static void upsert(Map<String, AccountEntry> map, String rawName, String source, String currentKey, Set<String> hidden) {
        String clean = sanitizeUsername(rawName);
        if (clean.isEmpty()) return;
        String key = clean.toLowerCase(Locale.ROOT);
        boolean isCurrent = key.equals(currentKey);
        if (!isCurrent && hidden.contains(key)) return;
        if (!map.containsKey(key)) {
            map.put(key, new AccountEntry(clean, computeOfflineUuid(clean), isCurrent ? "Đang dùng" : source, isCurrent));
        }
    }

    public static void persistAccountChoice(String cleanUsername, boolean selectActive) {
        if (cleanUsername == null || cleanUsername.isEmpty()) return;
        File settingsFile = getLauncherSettingsFile();
        JsonObject root = readJsonObjectSafe(settingsFile);
        if (root == null) root = new JsonObject();

        if (selectActive) {
            root.addProperty("username", cleanUsername);
        }

        JsonArray newHist = new JsonArray();
        JsonObject first = new JsonObject();
        first.addProperty("username", cleanUsername);
        first.addProperty("last_used", System.currentTimeMillis() / 1000L);
        newHist.add(first);

        Set<String> seen = new HashSet<>();
        seen.add(cleanUsername.toLowerCase(Locale.ROOT));
        if (root.has("account_history") && root.get("account_history").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("account_history")) {
                String u = null;
                long ts = 0L;
                if (el.isJsonObject() && el.getAsJsonObject().has("username")) {
                    u = sanitizeUsername(el.getAsJsonObject().get("username").getAsString());
                    if (el.getAsJsonObject().has("last_used") && el.getAsJsonObject().get("last_used").isJsonPrimitive()) {
                        try { ts = el.getAsJsonObject().get("last_used").getAsLong(); } catch (Exception ignored) {}
                    }
                } else if (el.isJsonPrimitive()) {
                    u = sanitizeUsername(el.getAsString());
                }
                if (u == null || u.isEmpty()) continue;
                String k = u.toLowerCase(Locale.ROOT);
                if (seen.contains(k)) continue;
                seen.add(k);
                JsonObject item = new JsonObject();
                item.addProperty("username", u);
                if (ts > 0L) item.addProperty("last_used", ts);
                newHist.add(item);
                if (newHist.size() >= 50) break;
            }
        }
        root.add("account_history", newHist);

        if (root.has("hidden_accounts") && root.get("hidden_accounts").isJsonArray()) {
            JsonArray newHidden = new JsonArray();
            String targetKey = cleanUsername.toLowerCase(Locale.ROOT);
            for (JsonElement el : root.getAsJsonArray("hidden_accounts")) {
                if (el.isJsonPrimitive() && !el.getAsString().trim().equalsIgnoreCase(targetKey)) {
                    newHidden.add(el);
                }
            }
            root.add("hidden_accounts", newHidden);
        }

        writeJsonObjectSafe(settingsFile, root);
    }

    public static void removeAccount(String username) {
        String clean = sanitizeUsername(username);
        if (clean.isEmpty()) return;
        String targetKey = clean.toLowerCase(Locale.ROOT);

        File settingsFile = getLauncherSettingsFile();
        JsonObject root = readJsonObjectSafe(settingsFile);
        if (root == null) root = new JsonObject();

        JsonArray newHist = new JsonArray();
        if (root.has("account_history") && root.get("account_history").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("account_history")) {
                String u = el.isJsonObject() && el.getAsJsonObject().has("username")
                    ? sanitizeUsername(el.getAsJsonObject().get("username").getAsString())
                    : (el.isJsonPrimitive() ? sanitizeUsername(el.getAsString()) : "");
                if (!u.isEmpty() && !u.toLowerCase(Locale.ROOT).equals(targetKey)) {
                    newHist.add(el);
                }
            }
        }
        root.add("account_history", newHist);

        JsonArray hidden = root.has("hidden_accounts") && root.get("hidden_accounts").isJsonArray()
            ? root.getAsJsonArray("hidden_accounts")
            : new JsonArray();
        boolean alreadyHidden = false;
        for (JsonElement el : hidden) {
            if (el.isJsonPrimitive() && el.getAsString().trim().equalsIgnoreCase(targetKey)) {
                alreadyHidden = true;
                break;
            }
        }
        if (!alreadyHidden) hidden.add(new JsonPrimitive(targetKey));
        root.add("hidden_accounts", hidden);
        writeJsonObjectSafe(settingsFile, root);
    }

    public static String switchSession(String rawUsername, boolean reconnectIfOnServer, GuiScreen returnScreen) {
        String clean = sanitizeUsername(rawUsername);
        if (clean.isEmpty()) return null;

        Minecraft mc = Minecraft.getMinecraft();
        String uuid = computeOfflineUuid(clean);
        Session nextSession = new Session(clean, uuid, "0", "legacy");
        applySessionOnMinecraft(mc, nextSession);
        persistAccountChoice(clean, true);

        if (mc.theWorld != null && !mc.isIntegratedServerRunning()) {
            ServerData serverData = mc.getCurrentServerData();
            if (reconnectIfOnServer && serverData != null) {
                mc.theWorld.sendQuittingDisconnectingPacket();
                mc.loadWorld(null);
                FMLClientHandler.instance().connectToServer(new GuiMultiplayer(new GuiMainMenu()), serverData);
                return clean;
            }
        }

        if (returnScreen != null) {
            mc.displayGuiScreen(returnScreen);
        }
        return clean;
    }

    private static void applySessionOnMinecraft(Minecraft mc, Session session) {
        try {
            if (mc instanceof ISessionSetter) {
                ((ISessionSetter) (Object) mc).novaclient$setSession(session);
                return;
            }
        } catch (Throwable ignored) {}
        for (String name : new String[]{"session", "field_71449_j"}) {
            try {
                java.lang.reflect.Field f = Minecraft.class.getDeclaredField(name);
                f.setAccessible(true);
                f.set(mc, session);
                return;
            } catch (Throwable ignored) {}
        }
    }
}
