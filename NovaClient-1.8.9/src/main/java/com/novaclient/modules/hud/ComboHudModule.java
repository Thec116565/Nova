package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Tracks consecutive melee PvP hits landed without taking damage.
 */
public class ComboHudModule extends HudModule {
    private int combo;
    private long lastHitTimeMs;
    private int lastHurtTime;

    public ComboHudModule() {
        super("hud_combo", "Bộ Đếm Combo", "Hiển thị chuỗi đòn đánh trúng liên tiếp trong PvP.", Category.HUD, false, 0.01f, 0.21f);
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (!isEnabled() || mc.thePlayer == null || event.entityPlayer != mc.thePlayer) return;
        long now = System.currentTimeMillis();
        if (now - lastHitTimeMs > 3000L) {
            combo = 0;
        }
        combo++;
        lastHitTimeMs = now;
    }

    @Override
    public void onClientTick() {
        if (!isEnabled() || mc.thePlayer == null) return;
        if (mc.thePlayer.hurtTime > lastHurtTime && mc.thePlayer.hurtTime > 0) {
            combo = 0;
        }
        lastHurtTime = mc.thePlayer.hurtTime;
        if (combo > 0 && System.currentTimeMillis() - lastHitTimeMs > 3000L) {
            combo = 0;
        }
    }

    @Override
    public int getBaseWidth() {
        return 66;
    }

    @Override
    public int getBaseHeight() {
        return 16;
    }

    @Override
    protected void render(ScaledResolution sr) {
        String text = combo > 0 ? (combo + " Combo") : "No Combo";
        drawBoxedText(text, getBaseWidth(), getBaseHeight());
    }

    @Override
    protected void renderDummy(ScaledResolution sr) {
        drawBoxedText("4 Combo", getBaseWidth(), getBaseHeight());
    }
}
