package com.novaclient.modules.hud;

import com.novaclient.core.BadlionApiManager;
import com.novaclient.core.HudModule;
import com.novaclient.core.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;

public class CPSHudModule extends HudModule {
    public final Setting.BooleanSetting showRmb = addSetting(
        new Setting.BooleanSetting("show_rmb", "Hi\u1ec7n CPS Chu\u1ed9t Ph\u1ea3i", "Hi\u1ec3n th\u1ecb t\u1ed1c \u0111\u1ed9 nh\u1ea5p c\u1ea3 chu\u1ed9t tr\u00e1i & chu\u1ed9t ph\u1ea3i", true));

    private static final Deque<Long> leftClicks = new ArrayDeque<>();
    private static final Deque<Long> rightClicks = new ArrayDeque<>();
    private static boolean prevLmb = false;
    private static boolean prevRmb = false;

    public CPSHudModule() {
        super("hud_cps", "B\u1ed9 \u0110\u1ebfm CPS", "\u0110o s\u1ed1 l\u1ea7n nh\u1ea5p chu\u1ed9t tr\u00e1i & ph\u1ea3i m\u1ed7i gi\u00e2y.", true, 0.01f, 0.06f);
    }

    public static void sampleMouse() {
        if (mc.getWindow() == null || mc.gui.screen() != null) {
            prevLmb = false;
            prevRmb = false;
            return;
        }
        long handle = mc.getWindow().handle();
        boolean l = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        long now = System.currentTimeMillis();
        if (l && !prevLmb) leftClicks.addLast(now);
        if (r && !prevRmb) rightClicks.addLast(now);
        prevLmb = l;
        prevRmb = r;
    }

    public static int getLeftCps() {
        prune(leftClicks, System.currentTimeMillis());
        return leftClicks.size();
    }

    public static int getRightCps() {
        prune(rightClicks, System.currentTimeMillis());
        return rightClicks.size();
    }

    private static void prune(Deque<Long> d, long now) {
        while (!d.isEmpty() && now - d.peekFirst() > 1000L) d.removeFirst();
    }

    @Override public int getBaseWidth() { return showRmb.isEnabled() ? 78 : 56; }
    @Override public int getBaseHeight() { return 16; }

    @Override
    protected void render(GuiGraphicsExtractor g) {
        int l = getLeftCps();
        int r = getRightCps();
        int lCap = BadlionApiManager.getLeftCpsLimit();
        int rCap = BadlionApiManager.getRightCpsLimit();
        if (lCap > 0 && l > lCap) l = lCap;
        if (rCap > 0 && r > rCap) r = rCap;
        String text = showRmb.isEnabled() ? ("[" + l + " | " + r + " CPS]") : ("[" + l + " CPS]");
        drawBoxedText(g, text, getBaseWidth(), getBaseHeight());
    }
}
