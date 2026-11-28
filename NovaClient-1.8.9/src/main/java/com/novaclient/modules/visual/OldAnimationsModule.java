package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;

/**
 * Restores classic Minecraft 1.7 combat visuals: block-hitting, bow/rod position, armor hurt tint, and swing while eating.
 */
public class OldAnimationsModule extends Module {
    public final Setting.BooleanSetting blockHit = addSetting(
        new Setting.BooleanSetting("block_hit", "Đỡ Kiếm Kiểu 1.7", "Hiển thị vung kiếm mượt khi vừa đỡ vừa đánh (Block-Hit)", true));
    public final Setting.BooleanSetting swingWhileUsing = addSetting(
        new Setting.BooleanSetting("use_swing", "Vung Tay Khi Ăn/Uống", "Cho phép vung tay giả lập 1.7 khi đang ăn, uống thuốc hoặc kéo cung", true));
    public final Setting.BooleanSetting armorDamageTint = addSetting(
        new Setting.BooleanSetting("armor_tint", "Nháy Đỏ Giáp Kiểu 1.7", "Làm giáp nháy đỏ khi người chơi nhận sát thương", true));
    public final Setting.BooleanSetting bowRodTransform = addSetting(
        new Setting.BooleanSetting("bow_rod", "Góc Cầm Cung & Cần Câu 1.7", "Khôi phục góc cầm cung và cần câu kinh điển của 1.7", true));

    public OldAnimationsModule() {
        super("old_animations", "Hoạt Ảnh 1.7 (1.7 Visuals)", "Khôi phục đỡ kiếm 1.7, góc cầm cung/cần câu và nháy đỏ giáp.", Category.VISUAL, true);
    }

    @Override
    public void onClientTick() {
        if (!isEnabled() || !swingWhileUsing.isEnabled() || mc.thePlayer == null || mc.gameSettings == null) return;
        if (mc.currentScreen == null && mc.thePlayer.isUsingItem() && mc.gameSettings.keyBindAttack.isKeyDown()) {
            triggerClientVisualSwing(mc.thePlayer);
        }
    }

    /**
     * Updates only client-side swing animation fields without sending extra C0A animation packets.
     */
    private static void triggerClientVisualSwing(EntityLivingBase entity) {
        if (!entity.isSwingInProgress || entity.swingProgressInt >= 3 || entity.swingProgressInt < 0) {
            entity.swingProgressInt = -1;
            entity.isSwingInProgress = true;
        }
    }

    public static void applyClassicRodOffset(boolean isRodOrBow) {
        if (isRodOrBow) {
            GlStateManager.translate(0.06f, -0.04f, -0.03f);
            GlStateManager.rotate(-4.0f, 0.0f, 1.0f, 0.0f);
        }
    }
}
