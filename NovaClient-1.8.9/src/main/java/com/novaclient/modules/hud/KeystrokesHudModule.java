package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import com.novaclient.core.Setting;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.KeyBinding;

/**
 * Clean Badlion-style Keystrokes HUD (WASD, LMB/RMB with CPS, Spacebar).
 */
public class KeystrokesHudModule extends HudModule {
    public final Setting.BooleanSetting showMouse = addSetting(
        new Setting.BooleanSetting("show_mouse", "Hiện Nút Chuột", "Hiển thị LMB & RMB kèm chỉ số CPS", true));
    public final Setting.BooleanSetting showSpace = addSetting(
        new Setting.BooleanSetting("show_space", "Hiện Phím Cách", "Hiển thị thanh phím nhảy (Space)", true));

    private static final int KEY_SIZE = 20;
    private static final int GAP = 2;

    public KeystrokesHudModule() {
        super("hud_keystrokes", "Phím Bấm (Keystrokes)", "Hiển thị trực tiếp WASD, nút chuột và phím nhảy.", Category.HUD, false, 0.01f, 0.25f);
    }

    @Override
    public int getBaseWidth() {
        return KEY_SIZE * 3 + GAP * 2;
    }

    @Override
    public int getBaseHeight() {
        int h = KEY_SIZE * 2 + GAP;
        if (showMouse.isEnabled()) h += GAP + 18;
        if (showSpace.isEnabled()) h += GAP + 12;
        return h;
    }

    @Override
    protected void render(ScaledResolution sr) {
        int step = KEY_SIZE + GAP;
        drawKey(mc.gameSettings.keyBindForward, "W", step, 0, KEY_SIZE, KEY_SIZE);
        drawKey(mc.gameSettings.keyBindLeft, "A", 0, step, KEY_SIZE, KEY_SIZE);
        drawKey(mc.gameSettings.keyBindBack, "S", step, step, KEY_SIZE, KEY_SIZE);
        drawKey(mc.gameSettings.keyBindRight, "D", step * 2, step, KEY_SIZE, KEY_SIZE);

        int nextY = step * 2;
        if (showMouse.isEnabled()) {
            int halfW = (getBaseWidth() - GAP) / 2;
            drawMouseKey(mc.gameSettings.keyBindAttack, "LMB", CPSHudModule.getLeftCps(), 0, nextY, halfW, 18);
            drawMouseKey(mc.gameSettings.keyBindUseItem, "RMB", CPSHudModule.getRightCps(), halfW + GAP, nextY, halfW, 18);
            nextY += 18 + GAP;
        }
        if (showSpace.isEnabled()) {
            drawSpaceKey(mc.gameSettings.keyBindJump, 0, nextY, getBaseWidth(), 12);
        }
    }

    private void drawKey(KeyBinding key, String label, int x, int y, int w, int h) {
        boolean pressed = key.isKeyDown();
        int bg = pressed ? 0xCCF0F4FF : (backgroundSetting.isEnabled() ? 0x880D1017 : 0x330D1017);
        int fg = pressed ? 0xFF11141C : getActiveTextColor();
        RenderUtil.drawRoundedRect(x, y, w, h, 3.0f, bg);
        RenderUtil.drawRoundedOutline(x, y, w, h, 3.0f, 1.0f, 0x33FFFFFF);
        int tw = mc.fontRendererObj.getStringWidth(label);
        mc.fontRendererObj.drawString(label, x + (w - tw) / 2, y + (h - mc.fontRendererObj.FONT_HEIGHT) / 2 + 1, fg, !pressed);
    }

    private void drawMouseKey(KeyBinding key, String label, int cps, int x, int y, int w, int h) {
        boolean pressed = key.isKeyDown();
        int bg = pressed ? 0xCCF0F4FF : (backgroundSetting.isEnabled() ? 0x880D1017 : 0x330D1017);
        int fg = pressed ? 0xFF11141C : getActiveTextColor();
        RenderUtil.drawRoundedRect(x, y, w, h, 3.0f, bg);
        RenderUtil.drawRoundedOutline(x, y, w, h, 3.0f, 1.0f, 0x33FFFFFF);

        String sub = cps + " CPS";
        int lw = mc.fontRendererObj.getStringWidth(label);
        mc.fontRendererObj.drawString(label, x + (w - lw) / 2, y + 2, fg, !pressed);
        int sw = mc.fontRendererObj.getStringWidth(sub);
        mc.fontRendererObj.drawString(sub, x + (w - sw) / 2, y + 10, pressed ? 0xFF333844 : 0xFFAAAAAA, !pressed);
    }

    private void drawSpaceKey(KeyBinding key, int x, int y, int w, int h) {
        boolean pressed = key.isKeyDown();
        int bg = pressed ? 0xCCF0F4FF : (backgroundSetting.isEnabled() ? 0x880D1017 : 0x330D1017);
        int lineCol = pressed ? 0xFF11141C : getActiveTextColor();
        RenderUtil.drawRoundedRect(x, y, w, h, 3.0f, bg);
        RenderUtil.drawRoundedOutline(x, y, w, h, 3.0f, 1.0f, 0x33FFFFFF);
        RenderUtil.drawRect(x + 12, y + h * 0.5f - 1, w - 24, 2, lineCol);
    }
}
