package com.novaclient.modules.hud;

import com.novaclient.core.HudModule;
import com.novaclient.core.PerformanceStats;
import com.novaclient.core.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class FPSHudModule extends HudModule {
    public final Setting.BooleanSetting showMin = addSetting(
        new Setting.BooleanSetting("show_min", "Hi\u1ec7n FPS Th\u1ea5p Nh\u1ea5t", "Hi\u1ec3n th\u1ecb th\u00eam FPS th\u1ea5p nh\u1ea5t trong 10 gi\u00e2y qua", false));

    public FPSHudModule() {
        super("hud_fps", "Hi\u1ec3n Th\u1ecb FPS", "Hi\u1ec3n th\u1ecb t\u1ed1c \u0111\u1ed9 khung h\u00ecnh theo th\u1eddi gian th\u1ef1c.", true, 0.01f, 0.01f);
    }

    @Override public int getBaseWidth() { return showMin.isEnabled() ? 98 : 62; }
    @Override public int getBaseHeight() { return 16; }

    @Override
    protected void render(GuiGraphicsExtractor g) {
        int fps = mc.getFps();
        PerformanceStats.recordFps(fps);
        String text = showMin.isEnabled()
            ? ("[" + fps + " FPS | Min " + PerformanceStats.getMinFps(fps) + "]")
            : ("[" + fps + " FPS]");
        drawBoxedText(g, text, getBaseWidth(), getBaseHeight());
    }
}
