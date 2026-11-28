package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Customizes the right-hand scoreboard sidebar (hide red numbers, background, scale).
 */
public class ScoreboardModule extends Module {
    public final Setting.BooleanSetting hideNumbers = addSetting(
        new Setting.BooleanSetting("hide_numbers", "Ẩn Số Đỏ", "Ẩn dãy số điểm màu đỏ bên phải bảng điểm", true));
    public final Setting.BooleanSetting hideBackground = addSetting(
        new Setting.BooleanSetting("hide_bg", "Nền Trong Suốt", "Ẩn khung nền đen sau bảng điểm", false));
    public final Setting.SliderSetting scale = addSetting(
        new Setting.SliderSetting("scale", "Tỉ Lệ Bảng Điểm", "Độ phóng to/thu nhỏ bảng điểm", 1.0, 0.6, 1.3, 0.05, "x"));

    public ScoreboardModule() {
        super("scoreboard", "Bảng Điểm (Scoreboard)", "Ẩn số đỏ, làm trong suốt nền hoặc thu nhỏ bảng điểm bên phải.", Category.VISUAL, true);
    }
}
