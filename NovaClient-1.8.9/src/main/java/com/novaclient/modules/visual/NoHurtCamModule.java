package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Removes or reduces the camera shake when taking damage.
 */
public class NoHurtCamModule extends Module {
    public final Setting.SliderSetting intensity = addSetting(
        new Setting.SliderSetting("shake_pct", "Cường Độ Rung", "0% = Tắt hoàn toàn rung màn hình, 100% = Mặc định", 0.0, 0.0, 100.0, 10.0, "%"));

    public NoHurtCamModule() {
        super("no_hurt_cam", "Tắt Rung Màn Hình (No HurtCam)", "Loại bỏ hoặc giảm rung giật camera khi bị đánh (thay thế HurtAnimationRemover).", Category.VISUAL, true);
    }
}
