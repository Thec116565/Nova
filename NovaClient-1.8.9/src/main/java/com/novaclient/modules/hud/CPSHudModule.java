package com.novaclient.modules.hud;

import com.novaclient.core.BadlionApiManager;
import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import com.novaclient.core.Setting;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Tracks real LMB and RMB clicks per second over a 1000ms sliding window.
 */
public class CPSHudModule extends HudModule {
    public final Setting.BooleanSetting showRmb = addSetting(
        new Setting.BooleanSetting("show_rmb", "Hiện CPS Chuột Phải", "Hiển thị tốc độ nhấp của cả chuột trái & phải", true));

    private static final Deque<Long> leftClicks = new ArrayDeque<>();
    private static final Deque<Long> rightClicks = new ArrayDeque<>();

    public CPSHudModule() {
        super("hud_cps", "Bộ Đếm CPS", "Hiển thị số lần nhấp chuột mỗi giây (LMB/RMB).", Category.HUD, true, 0.01f, 0.06f);
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (!event.buttonstate) return;
        long now = System.currentTimeMillis();
        if (event.button == 0) {
            leftClicks.addLast(now);
        } else if (event.button == 1) {
            rightClicks.addLast(now);
        }
    }

    public static int getLeftCps() {
        prune(leftClicks, System.currentTimeMillis());
        return leftClicks.size();
    }

    public static int getRightCps() {
        prune(rightClicks, System.currentTimeMillis());
        return rightClicks.size();
    }

    private static void prune(Deque<Long> deque, long now) {
        while (!deque.isEmpty() && now - deque.peekFirst() > 1000L) {
            deque.removeFirst();
        }
    }

    @Override
    public int getBaseWidth() {
        return showRmb.isEnabled() ? 78 : 56;
    }

    @Override
    public int getBaseHeight() {
        return 16;
    }

    @Override
    protected void render(ScaledResolution sr) {
        int l = getLeftCps();
        int r = getRightCps();
        int lCap = BadlionApiManager.getLeftCpsLimit();
        int rCap = BadlionApiManager.getRightCpsLimit();
        if (lCap > 0 && l > lCap) l = lCap;
        if (rCap > 0 && r > rCap) r = rCap;
        String text = showRmb.isEnabled() ? ("[" + l + " | " + r + " CPS]") : ("[" + l + " CPS]");
        drawBoxedText(text, getBaseWidth(), getBaseHeight());
    }
}
