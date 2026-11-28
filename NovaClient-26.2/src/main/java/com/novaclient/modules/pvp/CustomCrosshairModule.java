package com.novaclient.modules.pvp;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class CustomCrosshairModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "Ki\u1ec3u T\u00e2m", "H\u00ecnh d\u1ea1ng t\u00e2m ng\u1eafm", "Ch\u1eef Th\u1eadp", "Ch\u1eef Th\u1eadp", "Ch\u1ea5m Tr\u00f2n", "Ch\u1eef T"));
    public final Setting.SliderSetting size = addSetting(
        new Setting.SliderSetting("size", "\u0110\u1ed9 D\u00e0i C\u1ea1nh", "Chi\u1ec1u d\u00e0i m\u1ed7i c\u1ea1nh c\u1ee7a t\u00e2m", 5.0, 2.0, 12.0, 1.0, "px"));
    public final Setting.SliderSetting gap = addSetting(
        new Setting.SliderSetting("gap", "Kho\u1ea3ng H\u1edf Gi\u1eefa", "Kho\u1ea3ng tr\u1ed1ng ngay ch\u00ednh gi\u1eefa t\u00e2m", 2.0, 0.0, 8.0, 1.0, "px"));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "M\u00e0u T\u00e2m Ng\u1eafm", "M\u00e0u s\u1eafc ARGB c\u1ee7a t\u00e2m ng\u1eafm", 0xFF00FF88));

    public CustomCrosshairModule() {
        super("custom_crosshair", "T\u00e2m Ng\u1eafm T\u00f9y Ch\u1ec9nh", "T\u00e2m PvP s\u1eafc n\u00e9t (Ch\u1eef Th\u1eadp / Ch\u1ea5m Tr\u00f2n / Ch\u1eef T).", Category.PVP, false);
    }

    public void renderCrosshair(GuiGraphicsExtractor g, int w, int h) {
        int cx = w / 2;
        int cy = h / 2;
        int len = size.getInt();
        int gp = gap.getInt();
        int col = color.getArgb();
        String s = style.getValue();

        if ("Ch\u1ea5m Tr\u00f2n".equals(s) || "Dot".equals(s)) {
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, col);
            return;
        }
        if (!"Ch\u1eef T".equals(s) && !"T-Shape".equals(s)) {
            g.fill(cx, cy - gp - len, cx + 1, cy - gp, col);
        }
        g.fill(cx, cy + gp, cx + 1, cy + gp + len, col);
        g.fill(cx - gp - len, cy, cx - gp, cy + 1, col);
        g.fill(cx + gp, cy, cx + gp + len, cy + 1, col);
    }
}
