package com.novaclient.modules.pvp;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;

/**
 * Renders a color-coded countdown timer above primed TNT entities (BedWars/SkyWars helper).
 */
public class TntTimerModule extends Module {
    public final Setting.BooleanSetting showBackground = addSetting(
        new Setting.BooleanSetting("bg", "Khung Nền Đếm Ngược", "Vẽ nền mờ tối sau bộ đếm giây nổ TNT", true));

    public TntTimerModule() {
        super("tnt_timer", "Đếm Giây Nổ TNT", "Hiển thị thời gian nổ còn lại trên đầu TNT (hỗ trợ BedWars/SkyWars).", Category.PVP, true);
    }

    @SubscribeEvent
    public void onRenderWorld(RenderWorldLastEvent event) {
        if (!isEnabled() || mc.theWorld == null || mc.thePlayer == null) return;

        RenderManager rm = mc.getRenderManager();
        FontRenderer fr = mc.fontRendererObj;
        if (rm == null || fr == null || rm.options == null) return;

        for (Entity entity : mc.theWorld.loadedEntityList) {
            if (!(entity instanceof EntityTNTPrimed)) continue;
            EntityTNTPrimed tnt = (EntityTNTPrimed) entity;
            if (tnt.fuse <= 0) continue;
            if (mc.thePlayer.getDistanceSqToEntity(tnt) > 4096.0) continue;

            double x = tnt.lastTickPosX + (tnt.posX - tnt.lastTickPosX) * event.partialTicks - rm.viewerPosX;
            double y = tnt.lastTickPosY + (tnt.posY - tnt.lastTickPosY) * event.partialTicks - rm.viewerPosY + tnt.height + 0.55;
            double z = tnt.lastTickPosZ + (tnt.posZ - tnt.lastTickPosZ) * event.partialTicks - rm.viewerPosZ;

            float seconds = tnt.fuse / 20.0f;
            String text = String.format("%.2fs", seconds);
            int color = seconds > 2.5f ? 0xFF4ADE80 : (seconds > 1.0f ? 0xFFFACC15 : 0xFFF87171);

            GlStateManager.pushMatrix();
            GlStateManager.translate((float) x, (float) y, (float) z);
            GL11.glNormal3f(0.0f, 1.0f, 0.0f);
            GlStateManager.rotate(-rm.playerViewY, 0.0f, 1.0f, 0.0f);
            GlStateManager.rotate(rm.playerViewX, 1.0f, 0.0f, 0.0f);
            float scale = 0.026f;
            GlStateManager.scale(-scale, -scale, scale);

            GlStateManager.disableLighting();
            GlStateManager.depthMask(false);
            GlStateManager.disableDepth();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

            int halfW = fr.getStringWidth(text) / 2;
            if (showBackground.isEnabled()) {
                GlStateManager.disableTexture2D();
                Tessellator tess = Tessellator.getInstance();
                WorldRenderer wr = tess.getWorldRenderer();
                wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
                wr.pos(-halfW - 2, -1, 0.0).color(0.0f, 0.0f, 0.0f, 0.45f).endVertex();
                wr.pos(-halfW - 2, 9, 0.0).color(0.0f, 0.0f, 0.0f, 0.45f).endVertex();
                wr.pos(halfW + 2, 9, 0.0).color(0.0f, 0.0f, 0.0f, 0.45f).endVertex();
                wr.pos(halfW + 2, -1, 0.0).color(0.0f, 0.0f, 0.0f, 0.45f).endVertex();
                tess.draw();
                GlStateManager.enableTexture2D();
            }

            fr.drawStringWithShadow(text, -halfW, 0, color);

            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
            GlStateManager.popMatrix();
        }
    }
}
