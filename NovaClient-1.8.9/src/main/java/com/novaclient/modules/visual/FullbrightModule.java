package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;

/**
 * Sets gamma to full brightness cleanly without lightmap reallocation.
 */
public class FullbrightModule extends Module {
    private float previousGamma = 1.0f;

    public FullbrightModule() {
        super("fullbright", "Nhìn Trong Tối (Fullbright)", "Tăng độ sáng tối đa để nhìn rõ trong hang tối mà không tốn hiệu năng.", Category.VISUAL, true);
    }

    @Override
    public void onEnable() {
        if (mc.gameSettings != null) {
            previousGamma = Math.min(1.0f, mc.gameSettings.gammaSetting);
            mc.gameSettings.gammaSetting = 10.0f;
        }
    }

    @Override
    public void onClientTick() {
        if (isEnabled() && mc.gameSettings != null && mc.gameSettings.gammaSetting < 10.0f) {
            mc.gameSettings.gammaSetting = 10.0f;
        }
    }

    @Override
    public void onDisable() {
        if (mc.gameSettings != null) {
            mc.gameSettings.gammaSetting = previousGamma;
        }
    }
}
