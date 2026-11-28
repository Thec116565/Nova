package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.pvp.ToggleSprintModule;
import net.minecraft.client.gui.ScaledResolution;

/**
 * Displays ToggleSprint / ToggleSneak status.
 */
public class ToggleSprintHudModule extends HudModule {
    public ToggleSprintHudModule() {
        super("hud_togglesprint", "Trạng Thái Chạy", "Hiển thị trạng thái Tự Động Chạy / Cúi Người trên HUD.", Category.HUD, true, 0.01f, 0.96f);
    }

    @Override
    public int getBaseWidth() {
        return 118;
    }

    @Override
    public int getBaseHeight() {
        return 16;
    }

    @Override
    protected void render(ScaledResolution sr) {
        ToggleSprintModule mod = ModuleManager.get(ToggleSprintModule.class);
        if (mod == null || !mod.isEnabled()) return;
        String status = mod.getDisplayText();
        if (status.isEmpty()) return;
        drawBoxedText(status, getBaseWidth(), getBaseHeight());
    }

    @Override
    protected void renderDummy(ScaledResolution sr) {
        drawBoxedText("[Đang Chạy (Tự Động)]", getBaseWidth(), getBaseHeight());
    }
}
