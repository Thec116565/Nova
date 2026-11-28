package com.novaclient.gui;

import com.novaclient.core.ConfigManager;
import com.novaclient.core.HudModule;
import com.novaclient.core.ModuleManager;
import com.novaclient.core.Setting;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Mouse;

import java.io.IOException;

public class GuiHudEditor extends GuiScreen {
    private final GuiScreen parent;
    private HudModule dragging = null;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    public GuiHudEditor(GuiScreen parent) {
        this.parent = parent;
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    @Override
    public void onGuiClosed() {
        ConfigManager.save();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        ScaledResolution sr = new ScaledResolution(mc);

        if (dragging != null) {
            int newX = mouseX - dragOffsetX;
            int newY = mouseY - dragOffsetY;

            int centerX = sr.getScaledWidth() / 2;
            int centerY = sr.getScaledHeight() / 2;
            if (Math.abs((newX + dragging.getScaledWidth() / 2) - centerX) <= 5) {
                newX = centerX - dragging.getScaledWidth() / 2;
                RenderUtil.drawSolidRect(centerX - 0.5, 0, centerX + 0.5, sr.getScaledHeight(), 0xAA60A5FA);
            }
            if (Math.abs((newY + dragging.getScaledHeight() / 2) - centerY) <= 5) {
                newY = centerY - dragging.getScaledHeight() / 2;
                RenderUtil.drawSolidRect(0, centerY - 0.5, sr.getScaledWidth(), centerY + 0.5, 0xAA60A5FA);
            }
            dragging.setScreenPosition(newX, newY, sr);
        }

        for (HudModule hud : ModuleManager.getHudModules()) {
            if (!hud.isEnabled()) continue;
            int hx = hud.getScreenX(sr);
            int hy = hud.getScreenY(sr);
            int hw = hud.getScaledWidth();
            int hh = hud.getScaledHeight();

            hud.draw(sr, true);

            boolean hov = RenderUtil.isHovered(mouseX, mouseY, hx, hy, hw, hh);
            int outline = (dragging == hud) ? 0xFF22C55E : (hov ? 0xFF60A5FA : 0x66FFFFFF);
            RenderUtil.drawRoundedOutline(hx - 1, hy - 1, hw + 2, hh + 2, 2.0f, 1.0f, outline);
        }

        String tip = "K\u00e9o \u0111\u1ec3 di chuy\u1ec3n  |  L\u0103n chu\u1ed9t \u0111\u1ec3 thu ph\u00f3ng  |  Chu\u1ed9t ph\u1ea3i \u0111\u1ec3 b\u1eadt/t\u1eaft n\u1ec1n";
        fontRendererObj.drawStringWithShadow(tip, (width - fontRendererObj.getStringWidth(tip)) / 2, height - 42, 0xFFCBD5E1);

        int btnY = height - 28;
        drawActionButton("Quay l\u1ea1i Menu", width / 2 - 96, btnY, 90, 20, mouseX, mouseY, 0xFF2563EB);
        drawActionButton("\u0110\u1eb7t l\u1ea1i v\u1ecb tr\u00ed", width / 2 + 6, btnY, 90, 20, mouseX, mouseY, 0xFF334155);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawActionButton(String label, int x, int y, int w, int h, int mx, int my, int baseCol) {
        boolean hov = RenderUtil.isHovered(mx, my, x, y, w, h);
        RenderUtil.drawRoundedRect(x, y, w, h, 4.0f, hov ? 0xFF3B82F6 : baseCol);
        fontRendererObj.drawStringWithShadow(label, x + (w - fontRendererObj.getStringWidth(label)) / 2, y + 6, 0xFFFFFFFF);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        int btnY = height - 28;
        if (RenderUtil.isHovered(mouseX, mouseY, width / 2 - 96, btnY, 90, 20)) {
            mc.displayGuiScreen(parent);
            return;
        }
        if (RenderUtil.isHovered(mouseX, mouseY, width / 2 + 6, btnY, 90, 20)) {
            for (HudModule hud : ModuleManager.getHudModules()) hud.resetPosition();
            ConfigManager.save();
            return;
        }

        ScaledResolution sr = new ScaledResolution(mc);
        for (HudModule hud : ModuleManager.getHudModules()) {
            if (!hud.isEnabled()) continue;
            int hx = hud.getScreenX(sr);
            int hy = hud.getScreenY(sr);
            if (RenderUtil.isHovered(mouseX, mouseY, hx, hy, hud.getScaledWidth(), hud.getScaledHeight())) {
                if (mouseButton == 0) {
                    dragging = hud;
                    dragOffsetX = mouseX - hx;
                    dragOffsetY = mouseY - hy;
                } else if (mouseButton == 1) {
                    for (Setting<?> s : hud.getSettings()) {
                        if ("background".equals(s.getKey()) && s instanceof Setting.BooleanSetting) {
                            ((Setting.BooleanSetting) s).toggle();
                            ConfigManager.save();
                            break;
                        }
                    }
                }
                return;
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (dragging != null) { dragging = null; ConfigManager.save(); }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;

        ScaledResolution sr = new ScaledResolution(mc);
        int mx = Mouse.getEventX() * sr.getScaledWidth() / mc.displayWidth;
        int my = sr.getScaledHeight() - Mouse.getEventY() * sr.getScaledHeight() / mc.displayHeight - 1;

        for (HudModule hud : ModuleManager.getHudModules()) {
            if (!hud.isEnabled()) continue;
            if (RenderUtil.isHovered(mx, my, hud.getScreenX(sr), hud.getScreenY(sr), hud.getScaledWidth(), hud.getScaledHeight())) {
                for (Setting<?> s : hud.getSettings()) {
                    if ("scale".equals(s.getKey()) && s instanceof Setting.SliderSetting) {
                        Setting.SliderSetting sl = (Setting.SliderSetting) s;
                        sl.setValue(sl.getValue() + (wheel > 0 ? 0.05 : -0.05));
                        ConfigManager.save();
                        return;
                    }
                }
            }
        }
    }
}
