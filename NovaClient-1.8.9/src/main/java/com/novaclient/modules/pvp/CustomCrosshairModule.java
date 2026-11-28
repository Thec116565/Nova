package com.novaclient.modules.pvp;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Replaces the vanilla crosshair with a crisp, customizable PvP crosshair.
 */
public class CustomCrosshairModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "Kiểu Tâm", "Hình dạng tâm ngắm", "Chữ Thập", "Chữ Thập", "Chấm Tròn", "Chữ T", "Vòng Tròn"));
    public final Setting.SliderSetting size = addSetting(
        new Setting.SliderSetting("size", "Độ Dài Cạnh", "Chiều dài cánh hoặc bán kính tâm", 5.0, 2.0, 14.0, 1.0, "px"));
    public final Setting.SliderSetting gap = addSetting(
        new Setting.SliderSetting("gap", "Khoảng Hở Giữa", "Khoảng cách giữa tâm và các cánh", 2.0, 0.0, 8.0, 1.0, "px"));
    public final Setting.SliderSetting thickness = addSetting(
        new Setting.SliderSetting("thickness", "Độ Dày Nét", "Độ dày đường kẻ tâm", 1.0, 1.0, 3.0, 1.0, "px"));
    public final Setting.BooleanSetting centerDot = addSetting(
        new Setting.BooleanSetting("dot", "Chấm Giữa Tâm", "Vẽ thêm 1 chấm nhỏ ngay chính giữa", false));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "Màu Tâm Ngắm", "Màu sắc ARGB của tâm ngắm", 0xFF00FF88));

    public CustomCrosshairModule() {
        super("custom_crosshair", "Tâm Ngắm Tùy Chỉnh", "Thay tâm mặc định bằng tâm PvP sắc nét (Chữ Thập/Chấm/Chữ T/Vòng Tròn).", Category.PVP, false);
    }

    @SubscribeEvent
    public void onRenderCrosshair(RenderGameOverlayEvent.Pre event) {
        if (!isEnabled() || event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) return;
        if (mc.gameSettings.thirdPersonView != 0) return;

        event.setCanceled(true);

        ScaledResolution sr = event.resolution;
        float cx = sr.getScaledWidth() * 0.5f;
        float cy = sr.getScaledHeight() * 0.5f;
        float len = size.getFloat();
        float g = gap.getFloat();
        float t = thickness.getFloat();
        float halfT = t * 0.5f;
        int col = color.getArgb();
        String s = style.getValue();

        if ("Chấm Tròn".equals(s) || "Dot".equals(s)) {
            float d = Math.max(2.0f, t + 1.0f);
            RenderUtil.drawSolidRect(cx - d * 0.5f, cy - d * 0.5f, cx + d * 0.5f, cy + d * 0.5f, col);
            return;
        }

        if ("Vòng Tròn".equals(s) || "Circle".equals(s)) {
            RenderUtil.drawCircleOutline(cx, cy, len, t, col);
            if (centerDot.isEnabled()) {
                RenderUtil.drawSolidRect(cx - 0.5f, cy - 0.5f, cx + 0.5f, cy + 0.5f, col);
            }
            return;
        }

        // Cross or T-Shape
        if (!"Chữ T".equals(s) && !"T-Shape".equals(s)) {
            RenderUtil.drawSolidRect(cx - halfT, cy - g - len, cx + halfT, cy - g, col); // top
        }
        RenderUtil.drawSolidRect(cx - halfT, cy + g, cx + halfT, cy + g + len, col);     // bottom
        RenderUtil.drawSolidRect(cx - g - len, cy - halfT, cx - g, cy + halfT, col);     // left
        RenderUtil.drawSolidRect(cx + g, cy - halfT, cx + g + len, cy + halfT, col);     // right

        if (centerDot.isEnabled()) {
            RenderUtil.drawSolidRect(cx - halfT, cy - halfT, cx + halfT, cy + halfT, col);
        }
    }
}
