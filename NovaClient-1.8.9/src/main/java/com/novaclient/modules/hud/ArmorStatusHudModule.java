package com.novaclient.modules.hud;

import com.novaclient.core.Category;
import com.novaclient.core.HudModule;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * Displays worn armor pieces, held item, and remaining durability.
 */
public class ArmorStatusHudModule extends HudModule {
    private static final ItemStack[] DUMMY_STACKS = new ItemStack[] {
        new ItemStack(Items.diamond_helmet),
        new ItemStack(Items.diamond_chestplate),
        new ItemStack(Items.diamond_leggings),
        new ItemStack(Items.diamond_boots)
    };

    public ArmorStatusHudModule() {
        super("hud_armor", "Độ Bền Giáp", "Hiển thị trang bị giáp đang mặc và độ bền còn lại.", Category.HUD, true, 0.99f, 0.85f);
    }

    @Override
    public int getBaseWidth() {
        return 54;
    }

    @Override
    public int getBaseHeight() {
        return 68;
    }

    @Override
    protected void render(ScaledResolution sr) {
        if (mc.thePlayer == null) return;
        ItemStack[] armor = mc.thePlayer.inventory.armorInventory;
        if (armor[0] == null && armor[1] == null && armor[2] == null && armor[3] == null) return;
        ItemStack[] ordered = new ItemStack[] { armor[3], armor[2], armor[1], armor[0] };
        drawArmorList(ordered, false);
    }

    @Override
    protected void renderDummy(ScaledResolution sr) {
        drawArmorList(DUMMY_STACKS, true);
    }

    private void drawArmorList(ItemStack[] stacks, boolean dummy) {
        boolean any = dummy;
        if (!dummy) {
            for (ItemStack s : stacks) {
                if (s != null) { any = true; break; }
            }
        }
        if (!any) return;

        if (backgroundSetting.isEnabled()) {
            RenderUtil.drawRoundedRect(0, 0, getBaseWidth(), getBaseHeight(), 3.0f, 0x880D1017);
            RenderUtil.drawRoundedOutline(0, 0, getBaseWidth(), getBaseHeight(), 3.0f, 1.0f, 0x33FFFFFF);
        }

        RenderHelper.enableGUIStandardItemLighting();
        int y = 2;
        for (ItemStack stack : stacks) {
            if (stack != null) {
                mc.getRenderItem().renderItemAndEffectIntoGUI(stack, 3, y);
                mc.getRenderItem().renderItemOverlayIntoGUI(mc.fontRendererObj, stack, 3, y, "");
                if (stack.isItemStackDamageable()) {
                    int rem = stack.getMaxDamage() - stack.getItemDamage();
                    float pct = (float) rem / Math.max(1, stack.getMaxDamage());
                    int col = pct > 0.5f ? 0xFF4ADE80 : (pct > 0.2f ? 0xFFFACC15 : 0xFFF87171);
                    mc.fontRendererObj.drawStringWithShadow(String.valueOf(rem), 22, y + 4, col);
                }
            }
            y += 16;
        }
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
    }
}
