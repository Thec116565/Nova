package com.novaclient.modules.hud;

import com.novaclient.core.BadlionApiManager;
import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import com.novaclient.core.Setting;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

/**
 * Displays player X/Y/Z coordinates, facing direction, and optional biome.
 */
public class CoordsHudModule extends HudModule {
    public final Setting.BooleanSetting showBiome = addSetting(
        new Setting.BooleanSetting("show_biome", "Hiện Quần Xã", "Hiển thị tên quần xã (Biome) đang đứng", false));

    private static final String[] DIRS = {"N", "TN", "T", "TB", "B", "ĐB", "Đ", "ĐN"};

    public CoordsHudModule() {
        super("hud_coords", "Tọa Độ (XYZ)", "Hiển thị tọa độ X, Y, Z, hướng nhìn và quần xã.", Category.HUD, false, 0.01f, 0.45f);
    }

    @Override
    public int getBaseWidth() {
        return 106;
    }

    private boolean canShowBiome() {
        return showBiome.isEnabled() && !BadlionApiManager.isBiomeLocked();
    }

    @Override
    public int getBaseHeight() {
        return canShowBiome() ? 48 : 38;
    }

    @Override
    protected void render(ScaledResolution sr) {
        if (mc.thePlayer == null) return;
        int w = getBaseWidth();
        int h = getBaseHeight();
        if (backgroundSetting.isEnabled()) {
            RenderUtil.drawRoundedRect(0, 0, w, h, 3.0f, 0x880D1017);
            RenderUtil.drawRoundedOutline(0, 0, w, h, 3.0f, 1.0f, 0x33FFFFFF);
        }

        int x = MathHelper.floor_double(mc.thePlayer.posX);
        int y = MathHelper.floor_double(mc.thePlayer.posY);
        int z = MathHelper.floor_double(mc.thePlayer.posZ);
        int dirIdx = MathHelper.floor_double((mc.thePlayer.rotationYaw * 8.0 / 360.0) + 0.5) & 7;
        int col = getActiveTextColor();

        mc.fontRendererObj.drawStringWithShadow("X: " + x, 5, 4, col);
        mc.fontRendererObj.drawStringWithShadow("Y: " + y, 5, 14, col);
        mc.fontRendererObj.drawStringWithShadow("Z: " + z, 5, 24, col);
        mc.fontRendererObj.drawStringWithShadow("[" + DIRS[dirIdx] + "]", w - 28, 14, 0xFF60A5FA);

        if (canShowBiome() && mc.theWorld != null) {
            BlockPos pos = new BlockPos(x, y, z);
            String biome = mc.theWorld.getBiomeGenForCoords(pos).biomeName;
            mc.fontRendererObj.drawStringWithShadow(biome, 5, 34, 0xFFCBD5E1);
        }
    }
}
