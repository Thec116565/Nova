package com.novaclient.modules.hud;

import com.novaclient.core.HudModule;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.pvp.ToggleSprintModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class ToggleSprintHudModule extends HudModule {
    public ToggleSprintHudModule() {
        super("hud_togglesprint", "Tr\u1ea1ng Th\u00e1i Ch\u1ea1y", "Hi\u1ec3n th\u1ecb tr\u1ea1ng th\u00e1i T\u1ef1 \u0110\u1ed9ng Ch\u1ea1y / C\u00fai tr\u00ean HUD.", true, 0.01f, 0.96f);
    }

    @Override public int getBaseWidth() { return 118; }
    @Override public int getBaseHeight() { return 16; }

    @Override
    protected void render(GuiGraphicsExtractor g) {
        ToggleSprintModule mod = ModuleManager.get(ToggleSprintModule.class);
        if (mod == null || !mod.isEnabled()) return;
        String text = mod.getDisplayText();
        if (!text.isEmpty()) drawBoxedText(g, text, getBaseWidth(), getBaseHeight());
    }

    @Override
    protected void renderDummy(GuiGraphicsExtractor g) {
        drawBoxedText(g, "[\u0110ang Ch\u1ea1y (T\u1ef1 \u0110\u1ed9ng)]", getBaseWidth(), getBaseHeight());
    }
}
