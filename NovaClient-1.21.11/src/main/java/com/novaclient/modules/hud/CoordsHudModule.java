package com.novaclient.modules.hud;

import com.novaclient.core.HudModule;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

public class CoordsHudModule extends HudModule {
    private static final String[] DIRS = {"N", "TN", "T", "TB", "B", "\u0110B", "\u0110", "\u0110N"};

    public CoordsHudModule() {
        super("hud_coords", "T\u1ecda \u0110\u1ed9 (XYZ)", "Hi\u1ec3n th\u1ecb t\u1ecda \u0111\u1ed9 X, Y, Z v\u00e0 h\u01b0\u1edbng nh\u00ecn hi\u1ec7n t\u1ea1i.", false, 0.01f, 0.45f);
    }

    @Override public int getBaseWidth() { return 104; }
    @Override public int getBaseHeight() { return 38; }

    @Override
    protected void render(GuiGraphics g) {
        if (mc.player == null) return;
        if (backgroundSetting.isEnabled()) {
            g.fill(0, 0, getBaseWidth(), getBaseHeight(), 0x880D1017);
            g.renderOutline(0, 0, getBaseWidth(), getBaseHeight(), 0x33FFFFFF);
        }
        int x = Mth.floor(mc.player.getX());
        int y = Mth.floor(mc.player.getY());
        int z = Mth.floor(mc.player.getZ());
        int dirIdx = Mth.floor((mc.player.getYRot() * 8.0 / 360.0) + 0.5) & 7;
        int col = getActiveTextColor();
        g.drawString(mc.font, "X: " + x, 5, 4, col, true);
        g.drawString(mc.font, "Y: " + y, 5, 14, col, true);
        g.drawString(mc.font, "Z: " + z, 5, 24, col, true);
        g.drawString(mc.font, "[" + DIRS[dirIdx] + "]", getBaseWidth() - 28, 14, 0xFF60A5FA, true);
    }
}
