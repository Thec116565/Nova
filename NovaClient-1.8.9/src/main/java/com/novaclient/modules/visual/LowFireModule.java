package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Lowers the first-person fire overlay for clearer PvP vision.
 */
public class LowFireModule extends Module {
    public final Setting.SliderSetting offset = addSetting(
        new Setting.SliderSetting("fire_offset", "Độ Hạ Lửa", "Mức hạ thấp ngọn lửa trên màn hình khi bị cháy", 0.35, 0.10, 0.65, 0.05, ""));

    public LowFireModule() {
        super("low_fire", "Hạ Thấp Lửa (Low Fire)", "Hạ thấp ngọn lửa góc nhìn thứ nhất để không che khuất tầm nhìn PvP.", Category.VISUAL, true);
    }
}
