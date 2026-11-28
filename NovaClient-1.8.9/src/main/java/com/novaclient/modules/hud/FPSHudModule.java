package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import com.novaclient.core.PerformanceStats;
import com.novaclient.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/**
 * Displays real-time FPS with optional rolling average and minimum FPS.
 */
public class FPSHudModule extends HudModule {
    public final Setting.BooleanSetting showMin = addSetting(
        new Setting.BooleanSetting("show_min", "Hiện FPS Thấp Nhất", "Hiển thị FPS thấp nhất trong 10 giây gần nhất", false));

    public final Setting.BooleanSetting showAverage = addSetting(
        new Setting.BooleanSetting("show_average", "Hi\u1ec7n FPS Trung b\u00ecnh", "Hi\u1ec3n th\u1ecb FPS trung b\u00ecnh trong c\u1eeda s\u1ed5 t\u1ed1i \u0111a 60 gi\u00e2y", false));

    private int cachedFps = -1;
    private int cachedMin = -1;
    private int cachedAverage = -1;
    private boolean cachedShowMin = false;
    private boolean cachedShowAverage = false;
    private int cachedWidth = 62;
    private String cachedText = "[0 FPS]";

    public FPSHudModule() {
        super("hud_fps", "Hiển thị FPS", "Hiển thị tốc độ khung hình theo thời gian thực.", Category.HUD, true, 0.01f, 0.01f);
    }

    @Override
    public int getBaseWidth() {
        return cachedWidth;
    }

    @Override
    public int getBaseHeight() {
        return 16;
    }

    @Override
    protected void render(ScaledResolution sr) {
        int fps = Minecraft.getDebugFPS();
        PerformanceStats.recordFps(fps);
        int min = PerformanceStats.getMinFps(fps);
        int average = PerformanceStats.getAverageFps(fps);
        boolean minFlag = showMin.isEnabled();
        boolean averageFlag = showAverage.isEnabled();

        if (fps != cachedFps || min != cachedMin || average != cachedAverage
                || minFlag != cachedShowMin || averageFlag != cachedShowAverage) {
            cachedFps = fps;
            cachedMin = min;
            cachedAverage = average;
            cachedShowMin = minFlag;
            cachedShowAverage = averageFlag;

            StringBuilder text = new StringBuilder(40).append('[').append(fps).append(" FPS");
            if (averageFlag) text.append(" | 60s Avg ").append(average);
            if (minFlag) text.append(" | Min ").append(min);
            cachedText = text.append(']').toString();
            cachedWidth = Math.max(62, Minecraft.getMinecraft().fontRendererObj.getStringWidth(cachedText) + 10);
        }
        drawBoxedText(cachedText, getBaseWidth(), getBaseHeight());
    }
}
