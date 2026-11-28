package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import com.novaclient.util.RenderUtil;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;

/**
 * Customizes the outline and optional fill of the targeted block.
 */
public class BlockOverlayModule extends Module {
    public final Setting.BooleanSetting chroma = addSetting(
        new Setting.BooleanSetting("chroma", "Màu Chroma RGB", "Hiệu ứng đổi màu cầu vồng động cho viền & nền khối", false));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "Màu Viền Khối", "Màu sắc của khung chọn khối", 0xFF60A5FA));
    public final Setting.SliderSetting lineWidth = addSetting(
        new Setting.SliderSetting("line_width", "Độ Dày Viền", "Độ dày đường viền quanh khối đang trỏ", 2.0, 1.0, 5.0, 0.5, "px"));
    public final Setting.BooleanSetting fill = addSetting(
        new Setting.BooleanSetting("fill", "Tô Màu Nền Mờ", "Phủ màu mờ nhẹ lên bề mặt khối đang trỏ", true));

    public BlockOverlayModule() {
        super("block_overlay", "Viền Khối Tùy Chỉnh", "Tô viền màu sắc nét và phủ nền mờ cho khối đang nhắm tới.", Category.VISUAL, false);
    }

    @SubscribeEvent
    public void onDrawHighlight(DrawBlockHighlightEvent event) {
        if (!isEnabled() || event.target == null || event.target.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return;
        if (mc.theWorld == null) return;

        EntityPlayer player = event.player;
        BlockPos pos = event.target.getBlockPos();
        Block block = mc.theWorld.getBlockState(pos).getBlock();
        if (block.getMaterial() == Material.air) return;

        event.setCanceled(true);
        block.setBlockBoundsBasedOnState(mc.theWorld, pos);

        double dx = player.lastTickPosX + (player.posX - player.lastTickPosX) * event.partialTicks;
        double dy = player.lastTickPosY + (player.posY - player.lastTickPosY) * event.partialTicks;
        double dz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * event.partialTicks;

        AxisAlignedBB box = block.getSelectedBoundingBox(mc.theWorld, pos)
            .expand(0.002, 0.002, 0.002)
            .offset(-dx, -dy, -dz);

        int argb = chroma.isEnabled() ? RenderUtil.getChromaColor(0L) : color.getArgb();
        float r = ((argb >> 16) & 0xFF) / 255.0f;
        float g = ((argb >> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;

        GlStateManager.pushMatrix();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);

        if (fill.isEnabled()) {
            drawFilledBox(box, r, g, b, 0.20f);
        }

        GL11.glLineWidth(lineWidth.getFloat());
        GlStateManager.color(r, g, b, 0.85f);
        RenderGlobal.drawSelectionBoundingBox(box);
        GL11.glLineWidth(1.0f);

        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.popMatrix();
    }

    private static void drawFilledBox(AxisAlignedBB b, float r, float g, float bl, float a) {
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        GlStateManager.color(r, g, bl, a);
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        // Bottom
        wr.pos(b.minX, b.minY, b.minZ).endVertex();
        wr.pos(b.maxX, b.minY, b.minZ).endVertex();
        wr.pos(b.maxX, b.minY, b.maxZ).endVertex();
        wr.pos(b.minX, b.minY, b.maxZ).endVertex();
        // Top
        wr.pos(b.minX, b.maxY, b.minZ).endVertex();
        wr.pos(b.minX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.minZ).endVertex();
        // North
        wr.pos(b.minX, b.minY, b.minZ).endVertex();
        wr.pos(b.minX, b.maxY, b.minZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.minZ).endVertex();
        wr.pos(b.maxX, b.minY, b.minZ).endVertex();
        // South
        wr.pos(b.minX, b.minY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.minY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.minX, b.maxY, b.maxZ).endVertex();
        // West
        wr.pos(b.minX, b.minY, b.minZ).endVertex();
        wr.pos(b.minX, b.minY, b.maxZ).endVertex();
        wr.pos(b.minX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.minX, b.maxY, b.minZ).endVertex();
        // East
        wr.pos(b.maxX, b.minY, b.minZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.minZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.minY, b.maxZ).endVertex();
        tess.draw();
    }
}
