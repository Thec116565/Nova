package com.novaclient.modules.hud;

import com.novaclient.core.HudModule;
import com.novaclient.core.Setting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class KeystrokesHudModule extends HudModule {
    public final Setting.BooleanSetting showMouse = addSetting(
        new Setting.BooleanSetting("show_mouse", "Hi\u1ec7n N\u00fat Chu\u1ed9t", "Hi\u1ec3n th\u1ecb n\u00fat chu\u1ed9t tr\u00e1i/ph\u1ea3i k\u00e8m CPS", true));
    public final Setting.BooleanSetting showSpace = addSetting(
        new Setting.BooleanSetting("show_space", "Hi\u1ec7n Ph\u00edm C\u00e1ch", "Hi\u1ec3n th\u1ecb thanh ph\u00edm nh\u1ea3y Space", true));

    private static final int KEY_SIZE = 20;
    private static final int GAP = 2;

    public KeystrokesHudModule() {
        super("hud_keystrokes", "Ph\u00edm B\u1ea5m (Keystrokes)", "Hi\u1ec3n th\u1ecb tr\u1ef1c ti\u1ebfp WASD, n\u00fat chu\u1ed9t v\u00e0 ph\u00edm Space.", false, 0.01f, 0.25f);
    }

    @Override public int getBaseWidth() { return KEY_SIZE * 3 + GAP * 2; }
    @Override public int getBaseHeight() {
        int h = KEY_SIZE * 2 + GAP;
        if (showMouse.isEnabled()) h += GAP + 18;
        if (showSpace.isEnabled()) h += GAP + 12;
        return h;
    }

    @Override
    protected void render(GuiGraphicsExtractor g) {
        int step = KEY_SIZE + GAP;
        drawKey(g, mc.options.keyUp, "W", step, 0, KEY_SIZE, KEY_SIZE);
        drawKey(g, mc.options.keyLeft, "A", 0, step, KEY_SIZE, KEY_SIZE);
        drawKey(g, mc.options.keyDown, "S", step, step, KEY_SIZE, KEY_SIZE);
        drawKey(g, mc.options.keyRight, "D", step * 2, step, KEY_SIZE, KEY_SIZE);

        int nextY = step * 2;
        if (showMouse.isEnabled()) {
            int halfW = (getBaseWidth() - GAP) / 2;
            drawMouseKey(g, mc.options.keyAttack, "LMB", CPSHudModule.getLeftCps(), 0, nextY, halfW, 18);
            drawMouseKey(g, mc.options.keyUse, "RMB", CPSHudModule.getRightCps(), halfW + GAP, nextY, halfW, 18);
            nextY += 18 + GAP;
        }
        if (showSpace.isEnabled()) {
            boolean pressed = mc.options.keyJump.isDown();
            int bg = pressed ? 0xCCF0F4FF : 0x880D1017;
            int fg = pressed ? 0xFF11141C : getActiveTextColor();
            g.fill(0, nextY, getBaseWidth(), nextY + 12, bg);
            g.outline(0, nextY, getBaseWidth(), 12, 0x33FFFFFF);
            g.fill(12, nextY + 5, getBaseWidth() - 12, nextY + 7, fg);
        }
    }

    private void drawKey(GuiGraphicsExtractor g, KeyMapping key, String label, int x, int y, int w, int h) {
        boolean pressed = key.isDown();
        int bg = pressed ? 0xCCF0F4FF : 0x880D1017;
        int fg = pressed ? 0xFF11141C : getActiveTextColor();
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, 0x33FFFFFF);
        int tw = mc.font.width(label);
        g.text(mc.font, label, x + (w - tw) / 2, y + (h - mc.font.lineHeight) / 2 + 1, fg, !pressed);
    }

    private void drawMouseKey(GuiGraphicsExtractor g, KeyMapping key, String label, int cps, int x, int y, int w, int h) {
        boolean pressed = key.isDown();
        int bg = pressed ? 0xCCF0F4FF : 0x880D1017;
        int fg = pressed ? 0xFF11141C : getActiveTextColor();
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, 0x33FFFFFF);
        String sub = cps + " CPS";
        g.text(mc.font, label, x + (w - mc.font.width(label)) / 2, y + 2, fg, !pressed);
        g.text(mc.font, sub, x + (w - mc.font.width(sub)) / 2, y + 10, pressed ? 0xFF333844 : 0xFFAAAAAA, !pressed);
    }
}
