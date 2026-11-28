package com.novaclient.modules.hud;

import com.novaclient.core.HudModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;

public class PingHudModule extends HudModule {
    public PingHudModule() {
        super("hud_ping", "Hi\u1ec3n Th\u1ecb Ping", "Hi\u1ec3n th\u1ecb \u0111\u1ed9 tr\u1ec5 m\u1ea1ng t\u1edbi m\u00e1y ch\u1ee7 theo ms.", true, 0.01f, 0.11f);
    }

    @Override public int getBaseWidth() { return 62; }
    @Override public int getBaseHeight() { return 16; }

    @Override
    protected void render(GuiGraphicsExtractor g) {
        int ping = 0;
        if (mc.player != null && mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) ping = info.getLatency();
        }
        drawBoxedText(g, "[" + ping + " ms]", getBaseWidth(), getBaseHeight());
    }

    @Override
    protected void renderDummy(GuiGraphicsExtractor g) {
        drawBoxedText(g, "[24 ms]", getBaseWidth(), getBaseHeight());
    }
}
