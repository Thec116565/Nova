package com.novaclient.gui;

import com.novaclient.core.AccountStorage;
import com.novaclient.modules.ui.GuiScaleModule;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;

/**
 * Shared Lunar-style top-left account switcher pill rendered on MainMenu, Multiplayer, and Pause screens.
 */
public final class AccountPillButton {
    private static final int X = 8;
    private static final int Y = 7;
    private static final int H = 20;

    private AccountPillButton() {}

    private static int getAnchorX(Minecraft mc) {
        if (mc != null && mc.currentScreen != null) {
            float s = GuiScaleModule.getActiveScreenScale(mc.currentScreen);
            if (Math.abs(s - 1.0f) > 0.005f) {
                return Math.round(mc.currentScreen.width * 0.5f * (1.0f - 1.0f / s)) + X;
            }
        }
        return X;
    }

    private static int getAnchorY(Minecraft mc) {
        if (mc != null && mc.currentScreen != null) {
            float s = GuiScaleModule.getActiveScreenScale(mc.currentScreen);
            if (Math.abs(s - 1.0f) > 0.005f) {
                return Math.round(mc.currentScreen.height * 0.5f * (1.0f - 1.0f / s)) + Y;
            }
        }
        return Y;
    }

    public static int getWidth(FontRenderer font, Minecraft mc) {
        String name = (mc != null && mc.getSession() != null) ? mc.getSession().getUsername() : "NovaPlayer";
        int actionW = font.getStringWidth("\u0110\u1ed5i v");
        return Math.max(100, Math.min(188, font.getStringWidth(name) + actionW + 34));
    }

    public static int avatarColorFor(String name) {
        int[] palette = new int[] {
            0xFF0284C7, 0xFF0D9488, 0xFF2563EB, 0xFF7C3AED,
            0xFFD97706, 0xFFDB2777, 0xFF16A34A, 0xFFDC2626
        };
        int h = Math.abs((name == null ? "N" : name).hashCode());
        return palette[h % palette.length];
    }

    public static void drawAvatarBadge(FontRenderer font, String username, int x, int y, int size) {
        String clean = (username == null || username.isEmpty()) ? "N" : username;
        RenderUtil.drawRoundedRect(x, y, size, size, 3.0f, avatarColorFor(clean));
        String ch = clean.substring(0, 1).toUpperCase();
        font.drawStringWithShadow(ch, x + (size - font.getStringWidth(ch)) / 2, y + (size - 8) / 2, 0xFFFFFFFF);
    }

    public static void drawTopLeftPill(FontRenderer font, Minecraft mc, int mouseX, int mouseY) {
        String name = (mc != null && mc.getSession() != null) ? mc.getSession().getUsername() : "NovaPlayer";
        int ax = getAnchorX(mc);
        int ay = getAnchorY(mc);
        int w = getWidth(font, mc);
        boolean hovered = RenderUtil.isHovered(mouseX, mouseY, ax, ay, w, H);

        RenderUtil.drawRoundedRect(ax, ay, w, H, 5.0f, hovered ? 0xE6182234 : 0xCC0F1420);
        RenderUtil.drawRoundedOutline(ax, ay, w, H, 5.0f, 1.0f, hovered ? 0xFF38BDF8 : 0xFF28354D);
        drawAvatarBadge(font, name, ax + 4, ay + 3, 14);

        int actionW = font.getStringWidth("\u0110\u1ed5i v");
        String trimmed = font.trimStringToWidth(name, Math.max(24, w - actionW - 34));
        font.drawStringWithShadow(trimmed, ax + 22, ay + 6, 0xFFF8FAFC);
        int arrowW = font.getStringWidth("\u25be");
        int doiW = font.getStringWidth("\u0110\u1ed5i");
        font.drawStringWithShadow("\u00a7b\u25be", ax + w - arrowW - 6, ay + 6, 0xFF38BDF8);
        font.drawString("\u0110\u1ed5i", ax + w - arrowW - doiW - 9, ay + 6, hovered ? 0xFF7DD3FC : 0xFF94A3B8);
    }

    public static boolean handleTopLeftClick(Minecraft mc, GuiScreen parent, int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0 || mc == null) return false;
        int ax = getAnchorX(mc);
        int ay = getAnchorY(mc);
        int w = getWidth(mc.fontRendererObj, mc);
        if (RenderUtil.isHovered(mouseX, mouseY, ax, ay, w, H)) {
            mc.displayGuiScreen(new GuiAccountManager(parent));
            return true;
        }
        return false;
    }
}
