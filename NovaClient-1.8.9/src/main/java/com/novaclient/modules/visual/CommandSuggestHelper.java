package com.novaclient.modules.visual;

import com.novaclient.core.ModuleManager;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.network.play.client.C14PacketTabComplete;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.ClientCommandHandler;
import org.lwjgl.input.Keyboard;

import java.util.*;

/**
 * 1.21+ Brigadier-style live command & argument suggestion popup for Minecraft 1.8.9.
 * Combines debounced server TabComplete queries, per-session root command caching,
 * online player name resolution, and inline ghost-text preview without spam packets.
 */
public final class CommandSuggestHelper {
    private static final int MAX_VISIBLE = 10;
    private static final long SERVER_DEBOUNCE_MS = 140L;

    private static final List<String> BUILTIN_ROOT_COMMANDS = Arrays.asList(
        "/help", "/lobby", "/hub", "/play", "/rejoin", "/leave", "/shout",
        "/p", "/party", "/f", "/friend", "/g", "/guild", "/clan",
        "/msg", "/tell", "/w", "/r", "/reply", "/report", "/ignore",
        "/spawn", "/home", "/sethome", "/warp", "/tpa", "/tpaccept", "/tp",
        "/pay", "/bal", "/balance", "/shop", "/kit", "/kits", "/ah",
        "/gamemode", "/give", "/effect", "/time", "/weather", "/clear", "/kill", "/list"
    );

    private static final Map<String, List<String>> SUBCOMMAND_HINTS = new HashMap<>();
    static {
        SUBCOMMAND_HINTS.put("party", Arrays.asList("invite", "accept", "leave", "list", "warp", "kick", "promote", "disband", "chat", "settings"));
        SUBCOMMAND_HINTS.put("p", Arrays.asList("invite", "accept", "leave", "list", "warp", "kick", "promote", "disband", "chat"));
        SUBCOMMAND_HINTS.put("friend", Arrays.asList("add", "remove", "list", "accept", "deny", "requests", "toggle"));
        SUBCOMMAND_HINTS.put("f", Arrays.asList("add", "remove", "list", "accept", "deny", "requests"));
        SUBCOMMAND_HINTS.put("guild", Arrays.asList("invite", "accept", "leave", "list", "info", "chat", "kick", "promote"));
        SUBCOMMAND_HINTS.put("g", Arrays.asList("invite", "accept", "leave", "list", "info", "chat"));
        SUBCOMMAND_HINTS.put("gamemode", Arrays.asList("survival", "creative", "adventure", "spectator", "0", "1", "2", "3"));
        SUBCOMMAND_HINTS.put("time", Arrays.asList("set", "add", "query"));
        SUBCOMMAND_HINTS.put("weather", Arrays.asList("clear", "rain", "thunder"));
    }

    private static int cachedNetIdentity = 0;
    private static final LinkedHashSet<String> cachedRootCommands = new LinkedHashSet<>();

    private static final List<String> suggestions = new ArrayList<>();
    private static int selectedIndex = 0;
    private static int scrollOffset = 0;
    private static int tokenStart = 0;
    private static String currentToken = "";
    private static String lastBeforeCursor = "";

    private static String dirtyQueryPrefix = "";
    private static long dirtySinceMs = 0L;
    private static String lastQueriedPrefix = "";
    private static volatile boolean pendingLiveRequest = false;
    private static volatile String pendingQueryPrefix = "";
    private static final LinkedHashSet<String> lastServerArgMatches = new LinkedHashSet<>();

    // Cached popup bounds for mouse hover/click/wheel
    private static int boxX = 0, boxY = 0, boxW = 0, boxH = 0;
    private static boolean boxVisible = false;
    private static boolean suggestionsNavigated = false;
    private static boolean applyingSuggestion = false;

    private CommandSuggestHelper() {}

    public static boolean isEnabled() {
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        return mod != null && mod.isEnabled() && mod.commandSuggest.isEnabled();
    }

    public static void onGuiOpened(Minecraft mc, GuiTextField input) {
        clearActiveSuggestions();
        syncNetSession(mc);
        if (input != null) {
            onInputChanged(mc, input);
        }
    }

    public static void onGuiClosed() {
        clearActiveSuggestions();
        pendingLiveRequest = false;
        pendingQueryPrefix = "";
        dirtyQueryPrefix = "";
    }

    private static void syncNetSession(Minecraft mc) {
        NetHandlerPlayClient nh = (mc != null) ? mc.getNetHandler() : null;
        int id = (nh != null) ? System.identityHashCode(nh) : 0;
        if (id != cachedNetIdentity) {
            cachedNetIdentity = id;
            cachedRootCommands.clear();
            lastServerArgMatches.clear();
            lastQueriedPrefix = "";
        }
    }

    private static void clearActiveSuggestions() {
        suggestions.clear();
        selectedIndex = 0;
        scrollOffset = 0;
        boxVisible = false;
        currentToken = "";
        tokenStart = 0;
        lastBeforeCursor = "";
        suggestionsNavigated = false;
    }

    public static void onInputChanged(Minecraft mc, GuiTextField input) {
        if (!applyingSuggestion) {
            suggestionsNavigated = false;
        }
        if (!isEnabled() || mc == null || input == null) {
            clearActiveSuggestions();
            return;
        }
        syncNetSession(mc);

        String text = input.getText();
        int cursor = Math.max(0, Math.min(input.getCursorPosition(), text.length()));
        String beforeCursor = text.substring(0, cursor);
        lastBeforeCursor = beforeCursor;

        if (!beforeCursor.startsWith("/")) {
            clearActiveSuggestions();
            dirtyQueryPrefix = "";
            return;
        }

        int lastSpace = beforeCursor.lastIndexOf(' ');
        tokenStart = lastSpace + 1;
        currentToken = beforeCursor.substring(tokenStart);
        boolean isRoot = (lastSpace < 0);

        // Schedule debounced server TabComplete if needed
        String queryKey = isRoot ? "/" : beforeCursor;
        if (isRoot && cachedRootCommands.isEmpty()) {
            if (!"/".equals(lastQueriedPrefix) && !"/".equals(dirtyQueryPrefix)) {
                dirtyQueryPrefix = "/";
                dirtySinceMs = System.currentTimeMillis();
            }
        } else if (!isRoot && !queryKey.equals(lastQueriedPrefix)) {
            dirtyQueryPrefix = queryKey;
            dirtySinceMs = System.currentTimeMillis();
            lastServerArgMatches.clear();
        }

        rebuildLocalSuggestions(mc, beforeCursor, isRoot);
    }

    public static void onTick(Minecraft mc, GuiTextField input) {
        if (!isEnabled() || mc == null || mc.thePlayer == null || mc.getNetHandler() == null) return;
        if (dirtyQueryPrefix.isEmpty()) return;
        if (System.currentTimeMillis() - dirtySinceMs < SERVER_DEBOUNCE_MS) return;

        String toQuery = dirtyQueryPrefix;
        dirtyQueryPrefix = "";
        lastQueriedPrefix = toQuery;
        sendLiveTabComplete(mc, toQuery);
    }

    private static void sendLiveTabComplete(Minecraft mc, String prefix) {
        try {
            if (mc.thePlayer == null || mc.getNetHandler() == null) return;
            ClientCommandHandler.instance.autoComplete(prefix, prefix);
            BlockPos pos = null;
            if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                pos = mc.objectMouseOver.getBlockPos();
            }
            pendingQueryPrefix = prefix;
            pendingLiveRequest = true;
            mc.getNetHandler().addToSendQueue(new C14PacketTabComplete(prefix, pos));
        } catch (Throwable ignored) {
            pendingLiveRequest = false;
        }
    }

    public static boolean isPendingLiveResponse() {
        return pendingLiveRequest;
    }

    public static void onLiveServerMatches(Minecraft mc, String[] matches) {
        pendingLiveRequest = false;
        if (!isEnabled() || matches == null || mc == null) return;

        if ("/".equals(pendingQueryPrefix)) {
            for (String m : matches) {
                if (m != null && !m.isEmpty()) {
                    cachedRootCommands.add(m.startsWith("/") ? m : "/" + m);
                }
            }
        } else {
            lastServerArgMatches.clear();
            for (String m : matches) {
                if (m != null && !m.isEmpty()) {
                    lastServerArgMatches.add(m);
                }
            }
        }

        if (!lastBeforeCursor.isEmpty() && lastBeforeCursor.startsWith("/")) {
            rebuildLocalSuggestions(mc, lastBeforeCursor, lastBeforeCursor.indexOf(' ') < 0);
        }
    }

    private static void rebuildLocalSuggestions(Minecraft mc, String beforeCursor, boolean isRoot) {
        String prevSelected = (selectedIndex >= 0 && selectedIndex < suggestions.size()) ? suggestions.get(selectedIndex) : null;
        String tokenLow = currentToken.toLowerCase(Locale.ROOT);

        LinkedHashSet<String> pool = new LinkedHashSet<>();
        if (isRoot) {
            pool.addAll(cachedRootCommands);
            if (ClientCommandHandler.instance.latestAutoComplete != null) {
                for (String s : ClientCommandHandler.instance.latestAutoComplete) {
                    if (s != null && !s.isEmpty()) {
                        pool.add(s.startsWith("/") ? s : "/" + s);
                    }
                }
            }
            pool.addAll(BUILTIN_ROOT_COMMANDS);
        } else {
            pool.addAll(lastServerArgMatches);
            if (ClientCommandHandler.instance.latestAutoComplete != null) {
                for (String s : ClientCommandHandler.instance.latestAutoComplete) {
                    if (s != null && !s.isEmpty()) pool.add(s);
                }
            }
            // Add subcommand hints for first argument
            String[] parts = beforeCursor.substring(1).split(" ", -1);
            if (parts.length == 2) {
                List<String> hints = SUBCOMMAND_HINTS.get(parts[0].toLowerCase(Locale.ROOT));
                if (hints != null) pool.addAll(hints);
            }
            // Add online players
            if (mc.getNetHandler() != null && mc.getNetHandler().getPlayerInfoMap() != null) {
                for (NetworkPlayerInfo info : mc.getNetHandler().getPlayerInfoMap()) {
                    if (info != null && info.getGameProfile() != null) {
                        String pname = info.getGameProfile().getName();
                        if (pname != null && !pname.isEmpty()) {
                            pool.add(pname);
                        }
                    }
                }
            }
        }

        List<String> prefixMatches = new ArrayList<>();
        List<String> containsMatches = new ArrayList<>();
        for (String cand : pool) {
            if (cand == null || cand.isEmpty()) continue;
            String low = cand.toLowerCase(Locale.ROOT);
            if (tokenLow.isEmpty() || low.startsWith(tokenLow)) {
                prefixMatches.add(cand);
            } else if (low.contains(tokenLow)) {
                containsMatches.add(cand);
            }
        }
        Comparator<String> alpha = new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return a.compareToIgnoreCase(b);
            }
        };
        Collections.sort(prefixMatches, alpha);
        Collections.sort(containsMatches, alpha);

        suggestions.clear();
        suggestions.addAll(prefixMatches);
        suggestions.addAll(containsMatches);

        // Hide popup if the only match is already typed verbatim
        if (suggestions.size() == 1 && suggestions.get(0).equalsIgnoreCase(currentToken)) {
            suggestions.clear();
        }

        if (suggestions.isEmpty()) {
            selectedIndex = 0;
            scrollOffset = 0;
            boxVisible = false;
            return;
        }

        int restoredIdx = (prevSelected != null) ? suggestions.indexOf(prevSelected) : -1;
        selectedIndex = restoredIdx >= 0 ? restoredIdx : 0;
        clampScroll();
    }

    private static void clampScroll() {
        int total = suggestions.size();
        if (total <= 0) {
            selectedIndex = 0;
            scrollOffset = 0;
            return;
        }
        selectedIndex = Math.max(0, Math.min(selectedIndex, total - 1));
        if (selectedIndex < scrollOffset) {
            scrollOffset = selectedIndex;
        } else if (selectedIndex >= scrollOffset + MAX_VISIBLE) {
            scrollOffset = selectedIndex - MAX_VISIBLE + 1;
        }
        int maxOffset = Math.max(0, total - MAX_VISIBLE);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxOffset));
    }

    public static boolean handleKeyPressed(Minecraft mc, GuiTextField input, int keyCode) {
        if (!isEnabled() || suggestions.isEmpty() || input == null) return false;

        // When suggestions have not been actively navigated (user just pressed / or typed command):
        // Allow KEY_UP and KEY_DOWN to fall through to Vanilla GuiChat to view sent command history!
        if (!suggestionsNavigated) {
            if (keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_DOWN) {
                return false;
            }
        }

        if (keyCode == Keyboard.KEY_TAB) {
            suggestionsNavigated = true;
            if (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) {
                selectedIndex = (selectedIndex - 1 + suggestions.size()) % suggestions.size();
            }
            clampScroll();
            applySuggestion(mc, input, suggestions.get(selectedIndex));
            return true;
        }

        if (suggestionsNavigated) {
            if (keyCode == Keyboard.KEY_UP) {
                selectedIndex = (selectedIndex - 1 + suggestions.size()) % suggestions.size();
                clampScroll();
                applySuggestion(mc, input, suggestions.get(selectedIndex));
                return true;
            }
            if (keyCode == Keyboard.KEY_DOWN) {
                selectedIndex = (selectedIndex + 1) % suggestions.size();
                clampScroll();
                applySuggestion(mc, input, suggestions.get(selectedIndex));
                return true;
            }
            if (keyCode == Keyboard.KEY_ESCAPE) {
                suggestionsNavigated = false;
                return false;
            }
        }
        return false;
    }

    public static boolean handleMouseWheel(int screenWidth, int screenHeight, int rawMouseX, int rawMouseY, int dWheel) {
        if (!isEnabled() || !boxVisible || suggestions.isEmpty() || dWheel == 0) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return false;
        ScaledResolution sr = new ScaledResolution(mc);
        int mx = rawMouseX * sr.getScaledWidth() / Math.max(1, mc.displayWidth);
        int my = sr.getScaledHeight() - rawMouseY * sr.getScaledHeight() / Math.max(1, mc.displayHeight) - 1;
        if (mx >= boxX && mx <= boxX + boxW && my >= boxY && my <= boxY + boxH) {
            suggestionsNavigated = true;
            int step = dWheel > 0 ? -1 : 1;
            int maxOffset = Math.max(0, suggestions.size() - MAX_VISIBLE);
            scrollOffset = Math.max(0, Math.min(maxOffset, scrollOffset + step));
            return true;
        }
        return false;
    }

    public static boolean handleMouseClick(Minecraft mc, GuiTextField input, int mouseX, int mouseY) {
        if (!isEnabled() || !boxVisible || suggestions.isEmpty() || input == null) return false;
        if (mouseX >= boxX && mouseX <= boxX + boxW && mouseY >= boxY && mouseY <= boxY + boxH) {
            int row = (mouseY - boxY - 2) / 12;
            int idx = scrollOffset + row;
            if (idx >= 0 && idx < suggestions.size()) {
                suggestionsNavigated = true;
                selectedIndex = idx;
                applySuggestion(mc, input, suggestions.get(idx));
                return true;
            }
        }
        return false;
    }

    private static void applySuggestion(Minecraft mc, GuiTextField input, String suggestion) {
        if (input == null || suggestion == null) return;
        String text = input.getText();
        int cursor = Math.max(0, Math.min(input.getCursorPosition(), text.length()));
        int safeStart = Math.max(0, Math.min(tokenStart, cursor));

        boolean isRoot = (safeStart == 0);
        String inserted = suggestion;
        String afterCursor = text.substring(cursor);
        if (isRoot && afterCursor.isEmpty() && !inserted.endsWith(" ")) {
            inserted = inserted + " ";
        }

        String nextText = text.substring(0, safeStart) + inserted + afterCursor;
        applyingSuggestion = true;
        try {
            input.setText(nextText);
            input.setCursorPosition(safeStart + inserted.length());
            onInputChanged(mc, input);
            suggestionsNavigated = true;
        } finally {
            applyingSuggestion = false;
        }
    }

    public static void drawSuggestions(Minecraft mc, GuiTextField input, int screenWidth, int screenHeight, int mouseX, int mouseY) {
        boxVisible = false;
        if (!isEnabled() || mc == null || input == null || suggestions.isEmpty()) return;

        FontRenderer fr = mc.fontRendererObj;
        String text = input.getText();
        int cursor = Math.max(0, Math.min(input.getCursorPosition(), text.length()));
        if (!text.substring(0, cursor).startsWith("/")) return;

        // 1. Inline 1.21 ghost text preview when cursor is at the end
        String activeSuggest = suggestions.get(selectedIndex);
        if (cursor == text.length() && activeSuggest.toLowerCase(Locale.ROOT).startsWith(currentToken.toLowerCase(Locale.ROOT))) {
            String suffix = activeSuggest.substring(currentToken.length());
            if (!suffix.isEmpty()) {
                int ghostX = 4 + fr.getStringWidth(text);
                int ghostY = screenHeight - 12;
                if (ghostX + fr.getStringWidth(suffix) < screenWidth - 6) {
                    fr.drawStringWithShadow(suffix, ghostX, ghostY, 0xFF64748B);
                }
            }
        }

        // 2. Floating 1.21-style dark popup box above chat bar & tabs
        int visibleCount = Math.min(MAX_VISIBLE, suggestions.size());
        int maxTextW = 60;
        for (int i = 0; i < visibleCount; i++) {
            int w = fr.getStringWidth(suggestions.get(scrollOffset + i));
            if (w > maxTextW) maxTextW = w;
        }

        int padX = 6;
        int extraBar = (suggestions.size() > MAX_VISIBLE) ? 5 : 0;
        boxW = Math.min(screenWidth - 8, maxTextW + padX * 2 + extraBar);
        boxH = visibleCount * 12 + 4;

        int safeStart = Math.max(0, Math.min(tokenStart, text.length()));
        int anchorX = 4 + fr.getStringWidth(text.substring(0, safeStart)) - 2;
        boxX = Math.max(2, Math.min(anchorX, screenWidth - boxW - 2));

        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        boolean hasBarAboveInput = mod != null && (mod.chatTabs.isEnabled() || mod.clickToCopy.isEnabled());
        int bottomEdge = screenHeight - (hasBarAboveInput ? 31 : 16);
        boxY = Math.max(4, bottomEdge - boxH);
        boxVisible = true;

        Gui.drawRect(boxX - 1, boxY - 1, boxX + boxW + 1, boxY + boxH + 1, 0xAA334155);
        Gui.drawRect(boxX, boxY, boxX + boxW, boxY + boxH, 0xE60B0F19);

        for (int i = 0; i < visibleCount; i++) {
            int idx = scrollOffset + i;
            String item = suggestions.get(idx);
            int rowY = boxY + 2 + i * 12;
            boolean isSelected = (idx == selectedIndex);
            boolean isHovered = RenderUtil.isHovered(mouseX, mouseY, boxX, rowY, boxW - extraBar, 12);

            if (isSelected) {
                Gui.drawRect(boxX + 1, rowY, boxX + boxW - 1 - extraBar, rowY + 12, 0x4438BDF8);
            } else if (isHovered) {
                Gui.drawRect(boxX + 1, rowY, boxX + boxW - 1 - extraBar, rowY + 12, 0x26FFFFFF);
            }

            int color = isSelected ? 0xFFFFFF55 : (isHovered ? 0xFFF1F5F9 : 0xFFCBD5E1);
            fr.drawStringWithShadow(item, boxX + padX - 1, rowY + 2, color);
        }

        // Scrollbar thumb when list > 10
        if (suggestions.size() > MAX_VISIBLE) {
            int trackX = boxX + boxW - 3;
            int trackH = boxH - 4;
            int thumbH = Math.max(8, trackH * MAX_VISIBLE / suggestions.size());
            int maxOffset = suggestions.size() - MAX_VISIBLE;
            int thumbY = boxY + 2 + (maxOffset > 0 ? (trackH - thumbH) * scrollOffset / maxOffset : 0);
            Gui.drawRect(trackX, boxY + 2, trackX + 2, boxY + boxH - 2, 0x33FFFFFF);
            Gui.drawRect(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xCC38BDF8);
        }
    }
}
