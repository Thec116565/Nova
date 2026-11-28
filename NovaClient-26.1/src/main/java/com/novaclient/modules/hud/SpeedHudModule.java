package com.novaclient.modules.hud;

import com.novaclient.core.HudModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class SpeedHudModule extends HudModule {
    public SpeedHudModule() {
        super("hud_speed", "T\u1ed1c \u0110\u1ed9 (BPS)", "Hi\u1ec3n th\u1ecb t\u1ed1c \u0111\u1ed9 di chuy\u1ec3n ngang (kh\u1ed1i/gi\u00e2y).", false, 0.01f, 0.16f);
    }

    @Override public int getBaseWidth() { return 76; }
    @Override public int getBaseHeight() { return 16; }

    @Override
    protected void render(GuiGraphicsExtractor g) {
        if (mc.player == null) return;
        double dx = mc.player.getX() - mc.player.xo;
        double dz = mc.player.getZ() - mc.player.zo;
        double bps = Math.sqrt(dx * dx + dz * dz) * 20.0;
        drawBoxedText(g, String.format("[%.2f BPS]", bps), getBaseWidth(), getBaseHeight());
    }

    @Override
    protected void renderDummy(GuiGraphicsExtractor g) {
        drawBoxedText(g, "[5.61 BPS]", getBaseWidth(), getBaseHeight());
    }
}
