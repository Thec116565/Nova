package com.novaclient.gui;

import com.novaclient.core.ConfigManager;
import com.novaclient.core.HudModule;
import com.novaclient.core.ModuleManager;
import com.novaclient.core.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class GuiHudEditor extends Screen {
    private final Screen parent;
    private HudModule dragging = null;
    private int dragOffX, dragOffY;

    public GuiHudEditor(Screen parent) {
        super(Component.literal("Tr\u00ecnh Ch\u1ec9nh HUD"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        ConfigManager.save();
        super.onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x55000000);

        if (dragging != null) {
            int nx = mouseX - dragOffX;
            int ny = mouseY - dragOffY;
            int cx = width / 2, cy = height / 2;
            if (Math.abs((nx + dragging.getScaledWidth() / 2) - cx) <= 5) {
                nx = cx - dragging.getScaledWidth() / 2;
                g.fill(cx, 0, cx + 1, height, 0xAA60A5FA);
            }
            if (Math.abs((ny + dragging.getScaledHeight() / 2) - cy) <= 5) {
                ny = cy - dragging.getScaledHeight() / 2;
                g.fill(0, cy, width, cy + 1, 0xAA60A5FA);
            }
            dragging.setScreenPosition(nx, ny, width, height);
        }

        for (HudModule hud : ModuleManager.getHudModules()) {
            if (!hud.isEnabled()) continue;
            int hx = hud.getScreenX(width), hy = hud.getScreenY(height);
            int hw = hud.getScaledWidth(), hh = hud.getScaledHeight();
            hud.draw(g, width, height, true);
            boolean hov = mouseX >= hx && mouseX <= hx + hw && mouseY >= hy && mouseY <= hy + hh;
            int outline = dragging == hud ? 0xFF22C55E : (hov ? 0xFF60A5FA : 0x66FFFFFF);
            g.outline(hx - 1, hy - 1, hw + 2, hh + 2, outline);
        }

        String tip = "K\u00e9o \u0111\u1ec3 di chuy\u1ec3n  |  L\u0103n chu\u1ed9t ph\u00f3ng to/nh\u1ecf  |  Chu\u1ed9t ph\u1ea3i b\u1eadt/t\u1eaft n\u1ec1n";
        g.text(font, tip, (width - font.width(tip)) / 2, height - 42, 0xFFCBD5E1, true);

        int btnY = height - 28;
        drawBtn(g, "Quay l\u1ea1i Mod", width / 2 - 96, btnY, 90, 20, mouseX, mouseY, 0xFF2563EB);
        drawBtn(g, "\u0110\u1eb7t l\u1ea1i v\u1ecb tr\u00ed", width / 2 + 6, btnY, 90, 20, mouseX, mouseY, 0xFF334155);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawBtn(GuiGraphicsExtractor g, String lbl, int x, int y, int w, int h, int mx, int my, int col) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        g.fill(x, y, x + w, y + h, hov ? 0xFF3B82F6 : col);
        g.text(font, lbl, x + (w - font.width(lbl)) / 2, y + 6, 0xFFFFFFFF, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int btnY = height - 28;
        if (mx >= width / 2 - 96 && mx <= width / 2 - 6 && my >= btnY && my <= btnY + 20) {
            minecraft.gui.setScreen(parent);
            return true;
        }
        if (mx >= width / 2 + 6 && mx <= width / 2 + 96 && my >= btnY && my <= btnY + 20) {
            for (HudModule hud : ModuleManager.getHudModules()) hud.resetPosition();
            ConfigManager.save();
            return true;
        }
        for (HudModule hud : ModuleManager.getHudModules()) {
            if (!hud.isEnabled()) continue;
            int hx = hud.getScreenX(width), hy = hud.getScreenY(height);
            int hw = hud.getScaledWidth(), hh = hud.getScaledHeight();
            if (mx >= hx && mx <= hx + hw && my >= hy && my <= hy + hh) {
                if (event.button() == 0) {
                    dragging = hud;
                    dragOffX = (int) mx - hx;
                    dragOffY = (int) my - hy;
                } else if (event.button() == 1) {
                    for (Setting<?> s : hud.getSettings()) {
                        if ("background".equals(s.getKey()) && s instanceof Setting.BooleanSetting bs) {
                            bs.toggle(); ConfigManager.save(); break;
                        }
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null) { dragging = null; ConfigManager.save(); }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        for (HudModule hud : ModuleManager.getHudModules()) {
            if (!hud.isEnabled()) continue;
            int hx = hud.getScreenX(width), hy = hud.getScreenY(height);
            if (mx >= hx && mx <= hx + hud.getScaledWidth() && my >= hy && my <= hy + hud.getScaledHeight()) {
                for (Setting<?> s : hud.getSettings()) {
                    if ("scale".equals(s.getKey()) && s instanceof Setting.SliderSetting sl) {
                        sl.setValue(sl.getValue() + (sy > 0 ? 0.05 : -0.05));
                        ConfigManager.save();
                        return true;
                    }
                }
            }
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }
}
