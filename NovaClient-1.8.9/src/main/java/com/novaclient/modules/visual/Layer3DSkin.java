package com.novaclient.modules.visual;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.cosmetics.VoxelRenderer3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.IntBuffer;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Compiled DisplayList 3D Voxel Skin Layer renderer attached directly to ModelPlayer bones.
 * Isolates OpenGL state via glPushAttrib so Arsenic ESP/Chams and shaders never flicker.
 */
public class Layer3DSkin implements LayerRenderer<AbstractClientPlayer> {
    private static final float PX = 0.0625f;

    private static final class CompiledSkinLists {
        final int baseListId; // 6 consecutive display lists: 0=Hat, 1=Jacket, 2=RightArm, 3=LeftArm, 4=RightLeg, 5=LeftLeg
        final boolean has64x64;

        CompiledSkinLists(int baseListId, boolean has64x64) {
            this.baseListId = baseListId;
            this.has64x64 = has64x64;
        }

        void release() {
            if (baseListId > 0) {
                GLAllocation.deleteDisplayLists(baseListId, 6);
            }
        }
    }

    private static final Map<String, CompiledSkinLists> SKIN_CACHE = new LinkedHashMap<String, CompiledSkinLists>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CompiledSkinLists> eldest) {
            if (size() > 48) {
                eldest.getValue().release();
                return true;
            }
            return false;
        }
    };

    private final RenderPlayer renderPlayer;
    private final boolean slimArms;

    public Layer3DSkin(RenderPlayer renderPlayer) {
        this.renderPlayer = renderPlayer;
        boolean slim = false;
        try {
            ModelPlayer mp = renderPlayer.getMainModel();
            // Detect slim (3px) vs classic (4px) model
            slim = mp != null && mp.bipedLeftArm != null && !mp.bipedLeftArm.cubeList.isEmpty()
                && (mp.bipedLeftArm.cubeList.get(0).posX2 - mp.bipedLeftArm.cubeList.get(0).posX1) < 3.5f;
        } catch (Throwable ignored) {}
        this.slimArms = slim;
    }

    @Override
    public void doRenderLayer(
        AbstractClientPlayer player,
        float limbSwing,
        float limbSwingAmount,
        float partialTicks,
        float ageInTicks,
        float netHeadYaw,
        float headPitch,
        float scale
    ) {
        if (player == null || player.isInvisible()) return;
        SkinLayers3DModule mod = ModuleManager.get(SkinLayers3DModule.class);
        if (mod == null || !mod.isEnabled()) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        if (mod.renderSelf.isEnabled() && player != mc.thePlayer) return;

        if (player != mc.thePlayer) {
            double maxDist = mod.maxDistance.getValue();
            if (mc.thePlayer.getDistanceSqToEntity(player) > maxDist * maxDist) {
                return;
            }
        }

        ResourceLocation skin = player.getLocationSkin();
        if (skin == null) return;

        float thick = mod.thickness.getFloat();
        String cacheKey = skin.toString() + "|" + (slimArms ? "slim" : "wide") + "|" + Math.round(thick * 20.0f);
        CompiledSkinLists lists = SKIN_CACHE.get(cacheKey);
        if (lists == null) {
            lists = compileSkinVoxelLists(mc, skin, slimArms, thick);
            if (lists == null) return;
            SKIN_CACHE.put(cacheKey, lists);
        }

        ModelPlayer mp = renderPlayer.getMainModel();
        if (mp == null) return;

        boolean wasTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean wasLight = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean wasCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GlStateManager.enableCull();

            if (player.isSneaking()) {
                GlStateManager.translate(0.0f, 0.2f, 0.0f);
            }

            // 0: Hat on bipedHead
            if (mp.bipedHead != null && !mp.bipedHead.isHidden && mp.bipedHead.showModel && !mp.bipedHeadwear.isHidden) {
                GlStateManager.pushMatrix();
                mp.bipedHead.postRender(scale);
                GL11.glCallList(lists.baseListId);
                GlStateManager.popMatrix();
            }

            if (lists.has64x64) {
                // 1: Jacket on bipedBody
                if (mp.bipedBody != null && mp.bipedBody.showModel && !mp.bipedBodyWear.isHidden) {
                    GlStateManager.pushMatrix();
                    mp.bipedBody.postRender(scale);
                    GL11.glCallList(lists.baseListId + 1);
                    GlStateManager.popMatrix();
                }
                // 2: Right Sleeve
                if (mp.bipedRightArm != null && mp.bipedRightArm.showModel && !mp.bipedRightArmwear.isHidden) {
                    GlStateManager.pushMatrix();
                    mp.bipedRightArm.postRender(scale);
                    GL11.glCallList(lists.baseListId + 2);
                    GlStateManager.popMatrix();
                }
                // 3: Left Sleeve
                if (mp.bipedLeftArm != null && mp.bipedLeftArm.showModel && !mp.bipedLeftArmwear.isHidden) {
                    GlStateManager.pushMatrix();
                    mp.bipedLeftArm.postRender(scale);
                    GL11.glCallList(lists.baseListId + 3);
                    GlStateManager.popMatrix();
                }
                // 4: Right Pants
                if (mp.bipedRightLeg != null && mp.bipedRightLeg.showModel && !mp.bipedRightLegwear.isHidden) {
                    GlStateManager.pushMatrix();
                    mp.bipedRightLeg.postRender(scale);
                    GL11.glCallList(lists.baseListId + 4);
                    GlStateManager.popMatrix();
                }
                // 5: Left Pants
                if (mp.bipedLeftLeg != null && mp.bipedLeftLeg.showModel && !mp.bipedLeftLegwear.isHidden) {
                    GlStateManager.pushMatrix();
                    mp.bipedLeftLeg.postRender(scale);
                    GL11.glCallList(lists.baseListId + 5);
                    GlStateManager.popMatrix();
                }
            }
        } finally {
            GlStateManager.popMatrix();
            GL11.glPopAttrib();
            if (wasTex) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
            if (wasLight) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
            if (wasBlend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
            if (wasCull) GlStateManager.enableCull(); else GlStateManager.disableCull();
            GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    private static CompiledSkinLists compileSkinVoxelLists(Minecraft mc, ResourceLocation skin, boolean slim, float thickScale) {
        try {
            mc.getTextureManager().bindTexture(skin);
            int texW = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int texH = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (texW < 64 || (texH != 64 && texH != 32)) {
                return null;
            }
            int scale = texW / 64;
            if (scale < 1 || scale > 4) {
                return null; // Skip HD >256x skins to keep DisplayLists ultra-lean
            }

            IntBuffer pixelBuf = BufferUtils.createIntBuffer(texW * texH);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixelBuf);
            int[] rgba = new int[texW * texH];
            pixelBuf.get(rgba);

            int baseList = GLAllocation.generateDisplayLists(6);
            float ext = 0.032f * thickScale;

            // 0: Hat (8x8x8, pivot at (-4, -8, -4), UV offset (32, 0))
            GL11.glNewList(baseList, GL11.GL_COMPILE);
            emitCuboidShellVoxels(rgba, texW, scale, 32, 0, 8, 8, 8, -4.0f, -8.0f, -4.0f, ext * 1.25f);
            GL11.glEndList();

            boolean has64 = (texH == texW);
            int armW = slim ? 3 : 4;

            // 1: Jacket (8x12x4, pivot (-4, 0, -2), UV (16, 32))
            GL11.glNewList(baseList + 1, GL11.GL_COMPILE);
            if (has64) emitCuboidShellVoxels(rgba, texW, scale, 16, 32, 8, 12, 4, -4.0f, 0.0f, -2.0f, ext);
            GL11.glEndList();

            // 2: Right Sleeve (armW x 12 x 4, pivot (slim ? -2 : -3, -2, -2), UV (40, 32))
            GL11.glNewList(baseList + 2, GL11.GL_COMPILE);
            if (has64) emitCuboidShellVoxels(rgba, texW, scale, 40, 32, armW, 12, 4, slim ? -2.0f : -3.0f, -2.0f, -2.0f, ext);
            GL11.glEndList();

            // 3: Left Sleeve (armW x 12 x 4, pivot (-1, -2, -2), UV (48, 48))
            GL11.glNewList(baseList + 3, GL11.GL_COMPILE);
            if (has64) emitCuboidShellVoxels(rgba, texW, scale, 48, 48, armW, 12, 4, -1.0f, -2.0f, -2.0f, ext);
            GL11.glEndList();

            // 4: Right Pants (4x12x4, pivot (-2, 0, -2), UV (0, 32))
            GL11.glNewList(baseList + 4, GL11.GL_COMPILE);
            if (has64) emitCuboidShellVoxels(rgba, texW, scale, 0, 32, 4, 12, 4, -2.0f, 0.0f, -2.0f, ext);
            GL11.glEndList();

            // 5: Left Pants (4x12x4, pivot (-2, 0, -2), UV (0, 48))
            GL11.glNewList(baseList + 5, GL11.GL_COMPILE);
            if (has64) emitCuboidShellVoxels(rgba, texW, scale, 0, 48, 4, 12, 4, -2.0f, 0.0f, -2.0f, ext);
            GL11.glEndList();

            return new CompiledSkinLists(baseList, has64);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int sampleSkinArgb(int[] rgba, int texW, int scale, int u64, int v64) {
        int px = u64 * scale;
        int py = v64 * scale;
        if (px < 0 || py < 0 || px >= texW || (py * texW + px) >= rgba.length) return 0;
        // GL_RGBA little-endian int: 0xAABBGGRR -> convert to 0xAARRGGBB
        int abgr = rgba[py * texW + px];
        int a = (abgr >>> 24) & 0xFF;
        if (a < 28) return 0;
        int b = (abgr >>> 16) & 0xFF;
        int g = (abgr >>> 8) & 0xFF;
        int r = abgr & 0xFF;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static void emitVoxelBounds(float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0f;
        VoxelRenderer3D.drawShadedBoxBounds(x0, y0, z0, x1, y1, z1, argb, a);
    }

    private static void emitCuboidShellVoxels(
        int[] rgba,
        int texW,
        int scale,
        int uOff,
        int vOff,
        int w,
        int h,
        int d,
        float orgX,
        float orgY,
        float orgZ,
        float extrude
    ) {
        // Front face: UV (uOff + d, vOff + d), size w x h
        for (int ix = 0; ix < w; ix++) {
            for (int iy = 0; iy < h; iy++) {
                int argb = sampleSkinArgb(rgba, texW, scale, uOff + d + ix, vOff + d + iy);
                if (argb != 0) {
                    emitVoxelBounds(
                        (orgX + ix) * PX,
                        (orgY + iy) * PX,
                        orgZ * PX - extrude,
                        (orgX + ix + 1.0f) * PX,
                        (orgY + iy + 1.0f) * PX,
                        orgZ * PX - 0.002f,
                        argb
                    );
                }
            }
        }
        // Back face: UV (uOff + d + w + d, vOff + d), size w x h
        for (int ix = 0; ix < w; ix++) {
            for (int iy = 0; iy < h; iy++) {
                int argb = sampleSkinArgb(rgba, texW, scale, uOff + d + w + d + (w - 1 - ix), vOff + d + iy);
                if (argb != 0) {
                    emitVoxelBounds(
                        (orgX + ix) * PX,
                        (orgY + iy) * PX,
                        (orgZ + d) * PX + 0.002f,
                        (orgX + ix + 1.0f) * PX,
                        (orgY + iy + 1.0f) * PX,
                        (orgZ + d) * PX + extrude,
                        argb
                    );
                }
            }
        }
        // Right side (-X in model space): UV (uOff, vOff + d), size d x h
        for (int iz = 0; iz < d; iz++) {
            for (int iy = 0; iy < h; iy++) {
                int argb = sampleSkinArgb(rgba, texW, scale, uOff + (d - 1 - iz), vOff + d + iy);
                if (argb != 0) {
                    emitVoxelBounds(
                        orgX * PX - extrude,
                        (orgY + iy) * PX,
                        (orgZ + iz) * PX,
                        orgX * PX - 0.002f,
                        (orgY + iy + 1.0f) * PX,
                        (orgZ + iz + 1.0f) * PX,
                        argb
                    );
                }
            }
        }
        // Left side (+X in model space): UV (uOff + d + w, vOff + d), size d x h
        for (int iz = 0; iz < d; iz++) {
            for (int iy = 0; iy < h; iy++) {
                int argb = sampleSkinArgb(rgba, texW, scale, uOff + d + w + iz, vOff + d + iy);
                if (argb != 0) {
                    emitVoxelBounds(
                        (orgX + w) * PX + 0.002f,
                        (orgY + iy) * PX,
                        (orgZ + iz) * PX,
                        (orgX + w) * PX + extrude,
                        (orgY + iy + 1.0f) * PX,
                        (orgZ + iz + 1.0f) * PX,
                        argb
                    );
                }
            }
        }
        // Top face (-Y in model space): UV (uOff + d, vOff), size w x d
        for (int ix = 0; ix < w; ix++) {
            for (int iz = 0; iz < d; iz++) {
                int argb = sampleSkinArgb(rgba, texW, scale, uOff + d + ix, vOff + (d - 1 - iz));
                if (argb != 0) {
                    emitVoxelBounds(
                        (orgX + ix) * PX,
                        orgY * PX - extrude,
                        (orgZ + iz) * PX,
                        (orgX + ix + 1.0f) * PX,
                        orgY * PX - 0.002f,
                        (orgZ + iz + 1.0f) * PX,
                        argb
                    );
                }
            }
        }
    }

    @Override
    public boolean shouldCombineTextures() {
        return false;
    }
}
