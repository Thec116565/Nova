package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Client-side sky time override.
 */
public class TimeChangerModule extends Module {
    public final Setting.ModeSetting preset = addSetting(
        new Setting.ModeSetting("preset", "Khung Giờ", "Chọn thời gian hiển thị trên bầu trời", "Ban Ngày", "Ban Ngày", "Buổi Trưa", "Hoàng Hôn", "Nửa Đêm", "Tùy Chỉnh"));
    public final Setting.SliderSetting customTime = addSetting(
        new Setting.SliderSetting("custom_time", "Số Tick Tùy Chỉnh", "Áp dụng khi chọn Tùy Chỉnh (0 - 24000)", 6000.0, 0.0, 24000.0, 500.0, ""));

    public TimeChangerModule() {
        super("time_changer", "Đổi Thời Gian (Time Changer)", "Tùy chỉnh thời gian Ngày / Hoàng Hôn / Đêm riêng phía Client.", Category.VISUAL, false);
    }

    public long getOverrideTime() {
        String p = preset.getValue();
        if ("Ban Ngày".equals(p) || "Day".equals(p)) return 1000L;
        if ("Buổi Trưa".equals(p) || "Noon".equals(p)) return 6000L;
        if ("Hoàng Hôn".equals(p) || "Sunset".equals(p)) return 12800L;
        if ("Nửa Đêm".equals(p) || "Midnight".equals(p)) return 18000L;
        return (long) customTime.getInt();
    }
}
