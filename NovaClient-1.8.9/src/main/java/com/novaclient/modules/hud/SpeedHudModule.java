package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import net.minecraft.client.gui.ScaledResolution;

/**
 * Displays horizontal movement speed in blocks/sec.
 */
public class SpeedHudModule extends HudModule {
    public SpeedHudModule() {
        super("hud_speed", "Tốc Độ (BPS)", "Hiển thị tốc độ di chuyển thực tế (khối/giây).", Category.HUD, false, 0.01f, 0.16f);
    }

    @Override
    public int getBaseWidth() {
        return 76;
    }

    @Override
    public int getBaseHeight() {
        return 16;
    }

    @Override
    protected void render(ScaledResolution sr) {
        if (mc.thePlayer == null) return;
        double dx = mc.thePlayer.posX - mc.thePlayer.lastTickPosX;
        double dz = mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ;
        double bps = Math.sqrt(dx * dx + dz * dz) * 20.0;
        String formatted = String.format("%.2f BPS", bps);
        drawBoxedText("[" + formatted + "]", getBaseWidth(), getBaseHeight());
    }

    @Override
    protected void renderDummy(ScaledResolution sr) {
        drawBoxedText("[5.61 BPS]", getBaseWidth(), getBaseHeight());
    }
}
