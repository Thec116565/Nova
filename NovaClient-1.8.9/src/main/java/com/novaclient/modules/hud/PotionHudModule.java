package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;

import java.util.Collection;

/**
 * Displays active potion effects with icon, amplifier, and remaining timer.
 */
public class PotionHudModule extends HudModule {
    private static final ResourceLocation INVENTORY_BG = new ResourceLocation("textures/gui/container/inventory.png");

    public PotionHudModule() {
        super("hud_potions", "Hiệu Ứng Thuốc", "Hiển thị các hiệu ứng thuốc đang có và thời gian còn lại.", Category.HUD, true, 0.01f, 0.65f);
    }

    @Override
    public int getBaseWidth() {
        return 118;
    }

    @Override
    public int getBaseHeight() {
        return 62;
    }

    @Override
    protected void render(ScaledResolution sr) {
        if (mc.thePlayer == null) return;
        Collection<PotionEffect> effects = mc.thePlayer.getActivePotionEffects();
        if (effects.isEmpty()) return;

        int rowH = 20;
        int totalH = Math.min(effects.size(), 5) * rowH;
        if (backgroundSetting.isEnabled()) {
            RenderUtil.drawRoundedRect(0, 0, getBaseWidth(), totalH, 3.0f, 0x880D1017);
            RenderUtil.drawRoundedOutline(0, 0, getBaseWidth(), totalH, 3.0f, 1.0f, 0x33FFFFFF);
        }

        int y = 2;
        int count = 0;
        for (PotionEffect effect : effects) {
            if (count++ >= 5) break;
            Potion potion = Potion.potionTypes[effect.getPotionID()];
            if (potion == null) continue;

            if (potion.hasStatusIcon()) {
                int idx = potion.getStatusIconIndex();
                GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
                mc.getTextureManager().bindTexture(INVENTORY_BG);
                mc.ingameGUI.drawTexturedModalRect(3, y, (idx % 8) * 18, 198 + (idx / 8) * 18, 18, 18);
            }

            String title = I18n.format(potion.getName());
            if (effect.getAmplifier() > 0 && effect.getAmplifier() < 5) {
                title += " " + toRoman(effect.getAmplifier() + 1);
            }
            String duration = Potion.getDurationString(effect);

            mc.fontRendererObj.drawStringWithShadow(title, 24, y + 1, getActiveTextColor());
            mc.fontRendererObj.drawStringWithShadow(duration, 24, y + 10, effect.getDuration() < 200 ? 0xFFF87171 : 0xFFCBD5E1);
            y += rowH;
        }
    }

    @Override
    protected void renderDummy(ScaledResolution sr) {
        if (backgroundSetting.isEnabled()) {
            RenderUtil.drawRoundedRect(0, 0, getBaseWidth(), 40, 3.0f, 0x880D1017);
            RenderUtil.drawRoundedOutline(0, 0, getBaseWidth(), 40, 3.0f, 1.0f, 0x33FFFFFF);
        }
        mc.fontRendererObj.drawStringWithShadow("Speed II", 6, 3, getActiveTextColor());
        mc.fontRendererObj.drawStringWithShadow("01:24", 6, 12, 0xFFCBD5E1);
        mc.fontRendererObj.drawStringWithShadow("Strength I", 6, 22, getActiveTextColor());
        mc.fontRendererObj.drawStringWithShadow("02:45", 6, 31, 0xFFCBD5E1);
    }

    private static String toRoman(int n) {
        switch (n) {
            case 2: return "II";
            case 3: return "III";
            case 4: return "IV";
            case 5: return "V";
            default: return String.valueOf(n);
        }
    }
}
