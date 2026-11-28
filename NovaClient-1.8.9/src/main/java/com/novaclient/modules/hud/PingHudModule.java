package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;

/**
 * Displays current server latency in milliseconds.
 */
public class PingHudModule extends HudModule {
    public PingHudModule() {
        super("hud_ping", "Hiển Thị Ping", "Hiển thị độ trễ mạng tới máy chủ theo ms.", Category.HUD, true, 0.01f, 0.11f);
    }

    @Override
    public int getBaseWidth() {
        return 62;
    }

    @Override
    public int getBaseHeight() {
        return 16;
    }

    @Override
    protected void render(ScaledResolution sr) {
        int ping = 0;
        if (mc.thePlayer != null && mc.getNetHandler() != null) {
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
            if (info != null) {
                ping = info.getResponseTime();
            }
        }
        drawBoxedText("[" + ping + " ms]", getBaseWidth(), getBaseHeight());
    }

    @Override
    protected void renderDummy(ScaledResolution sr) {
        drawBoxedText("[24 ms]", getBaseWidth(), getBaseHeight());
    }
}
