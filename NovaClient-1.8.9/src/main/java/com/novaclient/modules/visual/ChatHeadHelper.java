package com.novaclient.modules.visual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Resolves online player skins from chat message prefixes and renders crisp 8x8
 * 2-layer Chat Heads (base face + 3D hat overlay) beside chat lines.
 */
public final class ChatHeadHelper {
    private static final Map<String, ResourceLocation> LINE_SKIN_CACHE = new LinkedHashMap<String, ResourceLocation>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            return size() > 120;
        }
    };
    private static long lastCacheClearMs = 0L;

    private ChatHeadHelper() {}

    public static ResourceLocation resolveSenderSkin(String formattedText) {
        if (formattedText == null || formattedText.isEmpty()) return null;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return null;
        NetHandlerPlayClient net = mc.getNetHandler();
        if (net == null) return null;

        long now = System.currentTimeMillis();
        if (now - lastCacheClearMs > 12000L) {
            LINE_SKIN_CACHE.clear();
            lastCacheClearMs = now;
        }

        String clean = StringUtils.stripControlCodes(formattedText).trim();
        if (clean.length() < 2) return null;
        String prefixKey = clean.length() > 44 ? clean.substring(0, 44) : clean;
        if (LINE_SKIN_CACHE.containsKey(prefixKey)) {
            return LINE_SKIN_CACHE.get(prefixKey);
        }

        Collection<NetworkPlayerInfo> infos = net.getPlayerInfoMap();
        if (infos == null || infos.isEmpty()) return null;

        // Only inspect sender header region (before ':' or '»' or '>' or first 36 chars)
        int sepIdx = clean.indexOf(':');
        if (sepIdx < 0 || sepIdx > 42) {
            int arrow = clean.indexOf('\u00bb');
            sepIdx = (arrow > 0 && arrow <= 42) ? arrow : Math.min(clean.length(), 36);
        }
        String header = clean.substring(0, sepIdx);

        ResourceLocation matchedSkin = null;
        int bestLen = 0;
        for (NetworkPlayerInfo info : infos) {
            if (info == null || info.getGameProfile() == null) continue;
            String name = info.getGameProfile().getName();
            if (name == null || name.length() < 3 || name.length() <= bestLen) continue;
            int idx = header.indexOf(name);
            if (idx >= 0) {
                boolean leftOk = idx == 0 || !isNameChar(header.charAt(idx - 1));
                int end = idx + name.length();
                boolean rightOk = end >= header.length() || !isNameChar(header.charAt(end));
                if (leftOk && rightOk && info.hasLocationSkin()) {
                    matchedSkin = info.getLocationSkin();
                    bestLen = name.length();
                }
            }
        }

        LINE_SKIN_CACHE.put(prefixKey, matchedSkin);
        return matchedSkin;
    }

    private static boolean isNameChar(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
    }

    public static void drawChatHead(ResourceLocation skin, int x, int y, int alpha) {
        if (skin == null || alpha <= 4) return;
        Minecraft mc = Minecraft.getMinecraft();
        float a = Math.max(0.05f, Math.min(1.0f, alpha / 255.0f));

        GlStateManager.pushMatrix();
        GlStateManager.enableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1.0f, 1.0f, 1.0f, a);

        mc.getTextureManager().bindTexture(skin);
        // Base face (u=8, v=8, 8x8 on 64x64)
        Gui.drawScaledCustomSizeModalRect(x, y, 8.0f, 8.0f, 8, 8, 8, 8, 64.0f, 64.0f);
        // Outer hat layer (u=40, v=8, 8x8 on 64x64)
        Gui.drawScaledCustomSizeModalRect(x, y, 40.0f, 8.0f, 8, 8, 8, 8, 64.0f, 64.0f);

        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.popMatrix();
    }
}
