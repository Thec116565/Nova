package com.novaclient.modules.cosmetics;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.visual.Layer3DSkin;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.util.MathHelper;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Lunar Client-grade 3D Articulated Voxel & Faceted Cosmetic Renderer.
 * Rendered natively inside RenderPlayer's LayerRenderer pipeline so all 3D items
 * lock to ModelPlayer bones (bipedHead / bipedBody) with frame-rate-independent
 * inertia across HandCam, Freelook, Sneak, silent rotations, and GUI previews.
 */
public class CosmeticRenderer {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static float fastSin(double val) {
        return MathHelper.sin((float) val);
    }

    private static float fastCos(double val) {
        return MathHelper.cos((float) val);
    }

    private static final long START_NANO = System.nanoTime();
    private static final FloatBuffer PROJ_BUF = GLAllocation.createDirectFloatBuffer(16);
    private static final Set<RenderPlayer> REGISTERED_RENDERERS = Collections.newSetFromMap(new IdentityHashMap<RenderPlayer, Boolean>());

    private static long lastFrameNano = System.nanoTime();
    private static float smoothSpeed = 0.0f;
    private static float smoothVertVel = 0.0f;
    private static float smoothYawVel = 0.0f;
    private static float lastBodyYaw = 0.0f;
    private static boolean hasPrevYaw = false;

    public static void ensureLayersRegistered() {
        if (REGISTERED_RENDERERS.size() >= 2) return;
        if (mc == null || mc.getRenderManager() == null) return;
        Map<String, RenderPlayer> skinMap = mc.getRenderManager().getSkinMap();
        if (skinMap == null || skinMap.isEmpty()) return;
        for (RenderPlayer rp : skinMap.values()) {
            if (rp != null && REGISTERED_RENDERERS.add(rp)) {
                rp.addLayer(new Layer3DSkin(rp));
                rp.addLayer(new NovaCosmeticLayer(rp));
            }
        }
    }

    private static boolean isPerspectiveWorldPass() {
        PROJ_BUF.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJ_BUF);
        return Math.abs(PROJ_BUF.get(15)) < 1.0e-4f;
    }

    private static final class NovaCosmeticLayer implements LayerRenderer<AbstractClientPlayer> {
        private final RenderPlayer renderPlayer;

        NovaCosmeticLayer(RenderPlayer renderPlayer) {
            this.renderPlayer = renderPlayer;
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
            if (player == null || player != mc.thePlayer || player.isInvisible()) return;

            WingsCosmeticModule wings = ModuleManager.get(WingsCosmeticModule.class);
            CapeCosmeticModule cape = ModuleManager.get(CapeCosmeticModule.class);
            BodywearCosmeticModule bodywear = ModuleManager.get(BodywearCosmeticModule.class);
            HeadgearCosmeticModule headgear = ModuleManager.get(HeadgearCosmeticModule.class);
            PetCosmeticModule pet = ModuleManager.get(PetCosmeticModule.class);
            AuraCosmeticModule aura = ModuleManager.get(AuraCosmeticModule.class);
            HaloCosmeticModule halo = ModuleManager.get(HaloCosmeticModule.class);

            boolean hasAuraOrPet = (aura != null && aura.isEnabled()) || (pet != null && pet.isEnabled());
            boolean hasBody = (cape != null && cape.isEnabled())
                || (wings != null && wings.isEnabled())
                || (bodywear != null && bodywear.isEnabled());
            boolean hasHead = (headgear != null && headgear.isEnabled())
                || (halo != null && halo.isEnabled());
            if (!hasAuraOrPet && !hasBody && !hasHead) return;

            long nowNano = System.nanoTime();
            double time = (nowNano - START_NANO) * 1.0e-9;

            // Update motion & turn inertia once per world frame (FPS-normalized, never polluted by GUI/shadow passes)
            if (isPerspectiveWorldPass() && (nowNano - lastFrameNano) >= 400_000L) {
                float dt = (float) Math.min(0.1, Math.max(0.0005, (nowNano - lastFrameNano) * 1.0e-9));
                lastFrameNano = nowNano;

                float bodyYaw = interpolateAngle(player.prevRenderYawOffset, player.renderYawOffset, partialTicks);
                if (!hasPrevYaw) {
                    lastBodyYaw = bodyYaw;
                    hasPrevYaw = true;
                }

                double dx = player.posX - player.prevPosX;
                double dy = player.posY - player.prevPosY;
                double dz = player.posZ - player.prevPosZ;
                float targetSpeed = (float) Math.min(1.8, Math.sqrt(dx * dx + dz * dz) * 4.8);
                float targetVert = (float) Math.max(-1.2, Math.min(1.2, dy * 3.5));

                float yawDiff = wrapDegrees(bodyYaw - lastBodyYaw);
                lastBodyYaw = bodyYaw;
                float yawRate = yawDiff / Math.max(dt * 20.0f, 0.1f);
                float clampedYawVel = Math.max(-45.0f, Math.min(45.0f, yawRate));

                float speedAlpha = 1.0f - (float) Math.exp(-dt * 14.0f);
                float yawAlpha = 1.0f - (float) Math.exp(-dt * 12.0f);
                smoothSpeed += (targetSpeed - smoothSpeed) * speedAlpha;
                smoothVertVel += (targetVert - smoothVertVel) * speedAlpha;
                smoothYawVel += (clampedYawVel - smoothYawVel) * yawAlpha;
            }

            boolean wasTex = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            boolean wasLight = GL11.glIsEnabled(GL11.GL_LIGHTING);
            boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            boolean wasCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.disableCull();

            boolean sneaking = player.isSneaking();
            float petSneakY = sneaking ? -0.18f : 0.0f;

            // Ground-aligned aura & upright shoulder pet inside RenderPlayer's bodyYaw frame
            if (hasAuraOrPet) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.0f, 1.5078125f, 0.0f);
                GlStateManager.rotate(180.0f, 1.0f, 0.0f, 0.0f);
                if (aura != null && aura.isEnabled()) {
                    renderAura(aura, 0.0f, time);
                }
                if (pet != null && pet.isEnabled()) {
                    renderPet(pet, petSneakY, time);
                }
                GlStateManager.popMatrix();
            }

            // Spine-locked cosmetics anchored cleanly to ModelPlayer.bipedBody (exact HandCam / sneak / turn match)
            if (hasBody) {
                GlStateManager.pushMatrix();
                if (sneaking) {
                    GlStateManager.translate(0.0f, 0.2f, 0.0f);
                }
                renderPlayer.getMainModel().bipedBody.postRender(0.0625f);
                GlStateManager.rotate(180.0f, 1.0f, 0.0f, 0.0f);
                GlStateManager.translate(0.0f, -1.50f, 0.0f);
                if (cape != null && cape.isEnabled()) {
                    renderCape(cape, smoothSpeed, smoothVertVel, smoothYawVel, sneaking, time);
                }
                if (wings != null && wings.isEnabled()) {
                    renderWings(wings, smoothSpeed, smoothVertVel, smoothYawVel, sneaking, player.isSprinting(), time);
                }
                if (bodywear != null && bodywear.isEnabled()) {
                    renderBodywear(bodywear, smoothSpeed, smoothVertVel, smoothYawVel, time);
                }
                GlStateManager.popMatrix();
            }

            // Head-locked cosmetics anchored cleanly to ModelPlayer.bipedHead (follows pitch/yaw smoothly in HandCam & rotations)
            if (hasHead) {
                GlStateManager.pushMatrix();
                if (sneaking) {
                    GlStateManager.translate(0.0f, 0.2f, 0.0f);
                }
                renderPlayer.getMainModel().bipedHead.postRender(0.0625f);
                GlStateManager.rotate(180.0f, 1.0f, 0.0f, 0.0f);
                if (headgear != null && headgear.isEnabled()) {
                    renderHeadgear(headgear, smoothSpeed, time);
                }
                if (halo != null && halo.isEnabled()) {
                    renderHalo(halo, time);
                }
                GlStateManager.popMatrix();
            }

            GL11.glPopAttrib();

            // Strictly synchronize GlStateManager's Java cache with restored OpenGL state
            if (wasTex) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
            if (wasLight) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
            if (wasBlend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
            if (wasCull) GlStateManager.enableCull(); else GlStateManager.disableCull();
            GlStateManager.depthMask(true);
            GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        }

        @Override
        public boolean shouldCombineTextures() {
            return false;
        }
    }

    private static void renderWings(WingsCosmeticModule mod, float moveSpeed, float vertVel, float yawVel, boolean sneaking, boolean sprinting, double time) {
        String style = mod.style.getValue();
        float scale = mod.scale.getFloat();
        double freq = 2.85 * mod.flapSpeed.getValue() * (1.0f + moveSpeed * 0.42f);
        float phase = (float) (time * freq);
        float flapAmp = 1.0f + moveSpeed * 0.48f + Math.abs(vertVel) * 0.25f;

        PixelWingMeshes.renderWingPair(
            style,
            scale,
            phase,
            flapAmp,
            moveSpeed,
            vertVel,
            yawVel,
            sneaking,
            sprinting,
            mod.chroma.isEnabled(),
            mod.color.getArgb()
        );
    }

    private static void renderCape(CapeCosmeticModule mod, float moveSpeed, float vertVel, float yawVel, boolean sneaking, double time) {
        int top = mod.chroma.isEnabled() ? RenderUtil.getChromaColor(0L) : mod.primaryColor.getArgb();
        int bot = mod.chroma.isEnabled() ? RenderUtil.getChromaColor(1600L) : mod.secondaryColor.getArgb();
        String style = mod.style.getValue();
        float waveMul = mod.waveIntensity.getFloat();

        // Preset signature colors for new Lunar Store Cloaks when not using Chroma
        if (!mod.chroma.isEnabled()) {
            if ("Tinh V\u00e2n V\u0169 Tr\u1ee5".equals(style)) {
                top = 0xFF2E1065; bot = 0xFF0EA5E9;
            } else if ("Anh \u0110\u00e0o Huy\u1ec1n V\u0169".equals(style)) {
                top = 0xFF831843; bot = 0xFFF9A8D4;
            } else if ("H\u00e0n B\u0103ng C\u1ef1c Quang".equals(style)) {
                top = 0xFF082F49; bot = 0xFF38BDF8;
            } else if ("Huy\u1ebft Nguy\u1ec7t T\u1eed Th\u1ea7n".equals(style)) {
                top = 0xFF09090B; bot = 0xFFDC2626;
            } else if ("H\u1ed3 \u0110i\u1ec7p Tinh Linh".equals(style)) {
                top = 0xFF0F766E; bot = 0xFFC084FC;
            }
        }

        float baseLift = 7.0f + moveSpeed * 35.0f + Math.max(0.0f, -vertVel * 24.0f) + (sneaking ? 16.0f : 0.0f);
        float swayX = -yawVel * 0.36f + fastSin(time * 2.4) * (1.8f + moveSpeed * 2.6f) * waveMul;

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0f, 1.38f, -0.135f);
        GlStateManager.rotate(baseLift, 1.0f, 0.0f, 0.0f);
        GlStateManager.rotate(swayX, 0.0f, 0.0f, 1.0f);

        // Golden shoulder clasps (or Imperial Dragon Pauldrons / Jade Clasp)
        if ("Long B\u00e0o H\u1ea3i Tri\u1ec1u".equals(style)) {
            VoxelRenderer3D.drawShadedBox(0.0f, -0.02f, -0.025f, 0.095f, 0.095f, 0.045f, 0xFFF4B41A, 0.99f);
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, -0.02f, -0.042f, 0.036f, 0.036f, 0.025f, 0xFF76F7FF, 0xFFE8F9FD, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.21f, 0.01f, -0.01f, 0.11f, 0.042f, 0.065f, 0xFFF4B41A, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.21f, 0.01f, -0.01f, 0.11f, 0.042f, 0.065f, 0xFFF4B41A, 0.99f);
        } else if ("Long B\u00e0o".equals(style) || "Huy\u1ebft Nguy\u1ec7t T\u1eed Th\u1ea7n".equals(style)) {
            int hornCol = "Huy\u1ebft Nguy\u1ec7t T\u1eed Th\u1ea7n".equals(style) ? 0xFFEF4444 : 0xFFFACC15;
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawShadedBox(side * 0.23f, 0.02f, -0.01f, 0.11f, 0.055f, 0.085f, 0xFF18181B, 0.99f);
                VoxelRenderer3D.drawTaperedBeamX(side * 0.25f, 0.04f, -0.01f, 0.045f, 0.045f,
                    side * 0.36f, 0.11f, -0.03f, 0.012f, 0.012f, hornCol, 0xFFFFFFFF, 0.99f);
            }
        } else {
            VoxelRenderer3D.drawShadedBox(-0.22f, 0.01f, -0.01f, 0.085f, 0.042f, 0.06f, 0xFFFACC15, 0.98f);
            VoxelRenderer3D.drawShadedBox(0.22f, 0.01f, -0.01f, 0.085f, 0.042f, 0.06f, 0xFFFACC15, 0.98f);
        }

        int segments = 12;
        int clothCols = 4; // 2D Wavey Capes grid (4 horizontal columns x 12 vertical rows)
        float halfW = 0.29f;
        float totalH = 0.98f;
        float segH = totalH / segments;
        double waveSpeed = time * (4.3 + moveSpeed * 3.8);

        float prevY = 0.0f;
        float prevZ = -0.01f;
        float prevShiftX = 0.0f;

        for (int s = 1; s <= segments; s++) {
            float t0 = (s - 1) / (float) segments;
            float t1 = s / (float) segments;
            float curY = -s * segH;

            // Traveling 2D WaveyCapes cloth wave that grows in amplitude toward the bottom hem
            float waveAmp0 = (0.018f + moveSpeed * 0.030f) * waveMul * (t0 * t0 * 1.48f);
            float waveAmp1 = (0.018f + moveSpeed * 0.030f) * waveMul * (t1 * t1 * 1.48f);
            float curZ = -0.01f - t1 * 0.035f + fastSin(waveSpeed - s * 0.54) * waveAmp1;
            float curShiftX = fastCos(waveSpeed * 0.72 - s * 0.42) * (waveAmp1 * 0.38f) - yawVel * 0.0019f * s;

            float w0 = halfW * (1.0f + t0 * 0.06f);
            float w1 = halfW * (1.0f + t1 * 0.06f);

            if ("Long B\u00e0o H\u1ea3i Tri\u1ec1u".equals(style) || "Anh \u0110\u00e0o Huy\u1ec1n V\u0169".equals(style)) {
                boolean isSakura = "Anh \u0110\u00e0o Huy\u1ec1n V\u0169".equals(style);
                int cBase = isSakura ? 0xFF831843 : 0xFF0B4F6C;
                int cDeep = isSakura ? 0xFF500724 : 0xFF07364B;
                int cMid = isSakura ? 0xFFF472B6 : 0xFF19A7CE;
                int cGold = 0xFFF4B41A;

                if (s <= 10) {
                    int clothCol = VoxelRenderer3D.lerpColor(cBase, cDeep, t1);
                    for (int c = 0; c < clothCols; c++) {
                        float u0 = -1.0f + (c * 2.0f / clothCols);
                        float u1 = -1.0f + ((c + 1) * 2.0f / clothCols);
                        float rippleZ00 = prevZ + fastSin(waveSpeed * 1.15 - (s - 1) * 0.5 + u0 * 1.3) * waveAmp0 * 0.42f - yawVel * 0.0005f * u0 * (s - 1);
                        float rippleZ01 = prevZ + fastSin(waveSpeed * 1.15 - (s - 1) * 0.5 + u1 * 1.3) * waveAmp0 * 0.42f - yawVel * 0.0005f * u1 * (s - 1);
                        float rippleZ11 = curZ + fastSin(waveSpeed * 1.15 - s * 0.5 + u1 * 1.3) * waveAmp1 * 0.42f - yawVel * 0.0005f * u1 * s;
                        float rippleZ10 = curZ + fastSin(waveSpeed * 1.15 - s * 0.5 + u0 * 1.3) * waveAmp1 * 0.42f - yawVel * 0.0005f * u0 * s;
                        VoxelRenderer3D.drawMembraneQuad3D(
                            prevShiftX + w0 * u0, prevY, rippleZ00,
                            prevShiftX + w0 * u1, prevY, rippleZ01,
                            curShiftX + w1 * u1, curY, rippleZ11,
                            curShiftX + w1 * u0, curY, rippleZ10,
                            0.015f, clothCol, clothCol, 0.98f
                        );
                    }
                } else {
                    for (int side = -1; side <= 1; side += 2) {
                        float innerX0 = prevShiftX + side * 0.035f;
                        float outerX0 = prevShiftX + side * w0;
                        float innerX1 = curShiftX + side * 0.075f;
                        float outerX1 = curShiftX + side * (w1 * 0.94f);
                        VoxelRenderer3D.drawMembraneQuad3D(
                            innerX0, prevY, prevZ,
                            outerX0, prevY, prevZ,
                            outerX1, curY, curZ,
                            innerX1, curY, curZ,
                            0.015f, cBase, cMid, 0.98f
                        );
                    }
                }
                VoxelRenderer3D.drawTaperedBeamY(prevShiftX - w0, prevY, prevZ, 0.028f, 0.034f,
                    curShiftX - w1, curY, curZ, 0.028f, 0.034f, cGold, cGold, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(prevShiftX + w0, prevY, prevZ, 0.028f, 0.034f,
                    curShiftX + w1, curY, curZ, 0.028f, 0.034f, cGold, cGold, 0.99f);
            } else if ("C\u1edd Vua".equals(style)) {
                for (int c = 0; c < clothCols; c++) {
                    float u0 = -1.0f + (c * 2.0f / clothCols);
                    float u1 = -1.0f + ((c + 1) * 2.0f / clothCols);
                    int cell = (((s - 1) / 2 + c) % 2 == 0) ? top : bot;
                    VoxelRenderer3D.drawMembraneQuad3D(
                        prevShiftX + w0 * u0, prevY, prevZ,
                        prevShiftX + w0 * u1, prevY, prevZ,
                        curShiftX + w1 * u1, curY, curZ,
                        curShiftX + w1 * u0, curY, curZ,
                        0.014f, cell, VoxelRenderer3D.shade(cell, 0.92f), 0.97f
                    );
                }
            } else {
                int c0 = VoxelRenderer3D.lerpColor(top, bot, t0);
                int c1 = VoxelRenderer3D.lerpColor(top, bot, t1);
                // True 2D Wavey Capes mesh across 4 columns with torsional yaw twist & billowing edges
                for (int c = 0; c < clothCols; c++) {
                    float u0 = -1.0f + (c * 2.0f / clothCols);
                    float u1 = -1.0f + ((c + 1) * 2.0f / clothCols);
                    float rz00 = prevZ + fastSin(waveSpeed * 1.15 - (s - 1) * 0.5 + u0 * 1.4) * waveAmp0 * 0.45f - yawVel * 0.0005f * u0 * (s - 1);
                    float rz01 = prevZ + fastSin(waveSpeed * 1.15 - (s - 1) * 0.5 + u1 * 1.4) * waveAmp0 * 0.45f - yawVel * 0.0005f * u1 * (s - 1);
                    float rz11 = curZ + fastSin(waveSpeed * 1.15 - s * 0.5 + u1 * 1.4) * waveAmp1 * 0.45f - yawVel * 0.0005f * u1 * s;
                    float rz10 = curZ + fastSin(waveSpeed * 1.15 - s * 0.5 + u0 * 1.4) * waveAmp1 * 0.45f - yawVel * 0.0005f * u0 * s;
                    VoxelRenderer3D.drawMembraneQuad3D(
                        prevShiftX + w0 * u0, prevY, rz00,
                        prevShiftX + w0 * u1, prevY, rz01,
                        curShiftX + w1 * u1, curY, rz11,
                        curShiftX + w1 * u0, curY, rz10,
                        0.014f, c0, c1, 0.97f
                    );
                }
                int trimCol = ("H\u1ed3 \u0110i\u1ec7p Tinh Linh".equals(style) || "Tinh V\u00e2n V\u0169 Tr\u1ee5".equals(style))
                    ? 0xFFFACC15 : VoxelRenderer3D.shade(c0, 1.25f);
                VoxelRenderer3D.drawTaperedBeamY(prevShiftX - w0, prevY, prevZ, 0.025f, 0.032f,
                    curShiftX - w1, curY, curZ, 0.025f, 0.032f, trimCol, trimCol, 0.98f);
                VoxelRenderer3D.drawTaperedBeamY(prevShiftX + w0, prevY, prevZ, 0.025f, 0.032f,
                    curShiftX + w1, curY, curZ, 0.025f, 0.032f, trimCol, trimCol, 0.98f);
            }

            // Attached 3D emblems that ride the cloth wave
            float midY = (prevY + curY) * 0.5f;
            float midZ = (prevZ + curZ) * 0.5f - 0.022f;
            float midX = (prevShiftX + curShiftX) * 0.5f;

            if ("Long B\u00e0o H\u1ea3i Tri\u1ec1u".equals(style)) {
                int cGold = 0xFFF4B41A;
                int cCyan = 0xFF19A7CE;
                int cEmissive = 0xFF76F7FF;
                int cCloud = 0xFFE8F9FD;
                // Double Golden Dragon Embroidery (Song Long Phi Thiên) on cape_mid (s = 3..7)
                if (s >= 3 && s <= 7) {
                    for (int side = -1; side <= 1; side += 2) {
                        float dx = midX + side * (0.11f + fastSin(s * 0.9) * 0.035f);
                        VoxelRenderer3D.drawShadedBox(dx, midY, midZ, 0.048f, segH * 0.95f, 0.024f, cGold, 0.99f);
                    }
                    if (s == 5) {
                        // Central glowing Dragon Pearl between the two dragons
                        VoxelRenderer3D.drawOctahedronCrystal(midX, midY, midZ - 0.01f, 0.038f, 0.038f, 0.024f, cEmissive, cCloud, 0.99f);
                    }
                } else if (s == 9 || s == 10) {
                    // Tidal Wave Embroidery (Sóng Thủy Ba) near the lower border
                    for (int w = -2; w <= 2; w++) {
                        float wx = midX + w * 0.105f;
                        int wCol = (s == 9) ? cCyan : cCloud;
                        VoxelRenderer3D.drawTaperedBeamY(wx, midY - 0.02f, midZ, 0.075f, 0.024f,
                            wx + 0.02f, midY + 0.035f, midZ - 0.005f, 0.022f, 0.022f, wCol, cGold, 0.98f);
                    }
                }
            } else if ("Long B\u00e0o".equals(style)) {
                // Imperial Dragon Crest riding the cloth wave (segments 3..9) + Dragon-Fang Hem at bottom
                if (s == 3) {
                    // Dragon Horned Crown emblem on upper back
                    VoxelRenderer3D.drawOctahedronCrystal(midX, midY, midZ - 0.01f, 0.045f, 0.045f, 0.025f, 0xFFEF4444, 0xFFFFEE88, 0.99f);
                    VoxelRenderer3D.drawTaperedBeamX(midX - 0.02f, midY, midZ, 0.035f, 0.025f, midX - 0.14f, midY + 0.07f, midZ, 0.012f, 0.012f, 0xFFFACC15, 0xFFFFF7AE, 0.99f);
                    VoxelRenderer3D.drawTaperedBeamX(midX + 0.02f, midY, midZ, 0.035f, 0.025f, midX + 0.14f, midY + 0.07f, midZ, 0.012f, 0.012f, 0xFFFACC15, 0xFFFFF7AE, 0.99f);
                } else if (s >= 4 && s <= 8) {
                    // Coiling Golden Spine Emblem along cloak center
                    float spineW = (s == 5 || s == 6) ? 0.15f : 0.075f;
                    VoxelRenderer3D.drawShadedBox(midX, midY, midZ, spineW, segH * 0.92f, 0.024f, 0xFFFACC15, 0.99f);
                    VoxelRenderer3D.drawShadedBox(midX, midY, midZ - 0.008f, 0.042f, segH * 0.98f, 0.026f, 0xFFDC2626, 0.99f);
                } else if (s == segments) {
                    // Imperial Dragon-Fang Tattered Hem
                    for (int f = -3; f <= 3; f++) {
                        float fangLen = (f % 2 == 0) ? 0.12f : 0.075f;
                        int fangCol = (f % 2 == 0) ? 0xFFFACC15 : top;
                        VoxelRenderer3D.drawTaperedBeamY(
                            curShiftX + f * 0.082f, curY, curZ - 0.012f, 0.064f, 0.024f,
                            curShiftX + f * 0.084f, curY - fangLen, curZ - 0.022f, 0.010f, 0.010f,
                            fangCol, 0xFFFFF7AE, 0.96f
                        );
                    }
                }
            } else if ("Huy Hi\u1ec7u Ki\u1ebfm".equals(style)) {
                if (s >= 3 && s <= 8) {
                    float bladeW = (s == 3) ? 0.025f : 0.058f;
                    VoxelRenderer3D.drawShadedBox(midX, midY, midZ, bladeW, segH * 1.05f, 0.024f, 0xFFF1F5F9, 0.99f);
                } else if (s == 9) {
                    VoxelRenderer3D.drawShadedBox(midX, midY, midZ, 0.22f, 0.052f, 0.032f, 0xFFFACC15, 0.99f);
                    VoxelRenderer3D.drawOctahedronCrystal(midX, midY, midZ - 0.015f, 0.032f, 0.032f, 0.025f, 0xFF38BDF8, 0xFFFFFFFF, 0.99f);
                } else if (s == 10 || s == 11) {
                    VoxelRenderer3D.drawShadedBox(midX, midY, midZ, 0.048f, segH * 1.05f, 0.026f, 0xFF78350F, 0.99f);
                }
            } else if ("Tinh V\u00e2n V\u0169 Tr\u1ee5".equals(style)) {
                if (s == 4 || s == 7 || s == 10) {
                    float sx = midX + ((s == 7) ? 0.0f : (s == 4 ? -0.11f : 0.11f));
                    float pulse = 0.034f + fastSin(time * 5.0 + s) * 0.009f;
                    VoxelRenderer3D.drawOctahedronCrystal(sx, midY, midZ - 0.01f, pulse, pulse * 1.35f, 0.022f, 0xFF76F7FF, 0xFFFFFFFF, 0.98f);
                }
            } else if ("Anh \u0110\u00e0o Huy\u1ec1n V\u0169".equals(style) && s == 5) {
                // Golden Sakura Blossom Crest in center of cloak
                for (int p = 0; p < 5; p++) {
                    double ang = Math.toRadians(p * 72.0);
                    VoxelRenderer3D.drawShadedBox(midX + fastCos(ang) * 0.065f, midY + fastSin(ang) * 0.065f, midZ,
                        0.045f, 0.045f, 0.024f, 0xFFFBCFE8, 0.99f);
                }
                VoxelRenderer3D.drawOctahedronCrystal(midX, midY, midZ - 0.012f, 0.032f, 0.032f, 0.024f, 0xFFFACC15, 0xFFFFFFFF, 0.99f);
            } else if ("H\u00e0n B\u0103ng C\u1ef1c Quang".equals(style)) {
                if (s == 5) {
                    VoxelRenderer3D.drawOctahedronCrystal(midX, midY, midZ - 0.012f, 0.075f, 0.11f, 0.026f, 0xFF7DD3FC, 0xFFFFFFFF, 0.99f);
                } else if (s == segments) {
                    for (int ic = -3; ic <= 3; ic++) {
                        float iLen = (ic % 2 == 0) ? 0.14f : 0.085f;
                        VoxelRenderer3D.drawTaperedBeamY(
                            curShiftX + ic * 0.082f, curY, curZ - 0.012f, 0.052f, 0.026f,
                            curShiftX + ic * 0.082f, curY - iLen, curZ - 0.020f, 0.008f, 0.008f,
                            0xFF7DD3FC, 0xFFFFFFFF, 0.97f
                        );
                    }
                }
            } else if ("Huy\u1ebft Nguy\u1ec7t T\u1eed Th\u1ea7n".equals(style)) {
                if (s == 5) {
                    VoxelRenderer3D.drawOctahedronCrystal(midX, midY, midZ - 0.012f, 0.085f, 0.085f, 0.026f, 0xFFEF4444, 0xFFFFCDD2, 0.99f);
                } else if (s == segments) {
                    for (int f = -3; f <= 3; f++) {
                        float fangLen = (f % 2 == 0) ? 0.13f : 0.07f;
                        VoxelRenderer3D.drawTaperedBeamY(
                            curShiftX + f * 0.082f, curY, curZ - 0.012f, 0.062f, 0.024f,
                            curShiftX + f * 0.084f, curY - fangLen, curZ - 0.022f, 0.009f, 0.009f,
                            0xFF7F1D1D, 0xFFEF4444, 0.97f
                        );
                    }
                }
            } else if ("H\u1ed3 \u0110i\u1ec7p Tinh Linh".equals(style) && (s == 4 || s == 7)) {
                for (int side = -1; side <= 1; side += 2) {
                    VoxelRenderer3D.drawOctahedronCrystal(midX + side * 0.10f, midY, midZ - 0.01f, 0.045f, 0.065f, 0.022f, 0xFF5EEAD4, 0xFFFEF08A, 0.98f);
                }
            } else if ("Ng\u00e2n H\u00e0".equals(style) && (s == 3 || s == 6 || s == 9 || s == 11)) {
                float sx = midX + ((s % 2 == 0) ? 0.12f : -0.11f);
                float pulse = 0.026f + fastSin(time * 4.5 + s) * 0.008f;
                VoxelRenderer3D.drawOctahedronCrystal(sx, midY, midZ, pulse, pulse * 1.3f, 0.018f, 0xFFFACC15, 0xFFFFFFFF, 0.96f);
            } else if ("\u00c1o Cho\u00e0ng L\u1eeda".equals(style) && s == segments) {
                for (int f = -3; f <= 3; f++) {
                    float fh = 0.14f + fastSin(time * 8.0 + f * 1.4) * 0.06f + (3 - Math.abs(f)) * 0.04f;
                    VoxelRenderer3D.drawTaperedBeamY(
                        curShiftX + f * 0.082f, curY, curZ - 0.018f, 0.068f, 0.028f,
                        curShiftX + f * 0.078f, curY + fh, curZ - 0.028f, 0.012f, 0.012f,
                        0xFFFACC15, bot, 0.94f
                    );
                }
            }

            prevY = curY;
            prevZ = curZ;
            prevShiftX = curShiftX;
        }
        GlStateManager.popMatrix();
    }

    private static void renderBodywear(BodywearCosmeticModule mod, float moveSpeed, float vertVel, float yawVel, double time) {
        int col = mod.chroma.isEnabled() ? RenderUtil.getChromaColor(0L) : mod.color.getArgb();
        int dark = VoxelRenderer3D.shade(col, 0.52f);
        int light = VoxelRenderer3D.shade(col, 1.22f);
        float s = mod.scale.getFloat();
        String style = mod.style.getValue();
        float bounce = (float) Math.abs(fastSin(time * 6.5)) * moveSpeed * 0.035f;

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0f, 1.06f + bounce, -0.175f);
        GlStateManager.scale(s, s, s);

        if ("Th\u1ea7n Binh Long V\u01b0\u01a1ng".equals(style)) {
            // 4. TRANG BỊ LƯNG: Thần Binh Long Vương (Long Thương 45° + Khiên Tròn Lý/Trần + 3 Tua Vải Đỏ)
            // Pushed back to safe Z (-0.05f relative to -0.175f = -0.225f -> +3.6 to +6.0 units behind torso, zero armor clipping!)
            int cJadeDark = 0xFF0B4F6C;
            int cCyanMid = 0xFF19A7CE;
            int cEmissive = 0xFF76F7FF;
            int cGold = 0xFFF4B41A;
            int cGoldDark = 0xFF9A6300;
            int cRed = 0xFFD92B2B;

            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, 0.02f, -0.05f);

            // A. Long Thương (Dragon Halberd) mounted diagonally at 45°
            GlStateManager.pushMatrix();
            GlStateManager.rotate(42.0f, 0.0f, 0.0f, 1.0f);
            // Red-lacquered & gold-banded shaft
            VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.44f, -0.025f, 0.046f, 0.046f, 0.0f, -0.66f, -0.025f, 0.040f, 0.040f, cRed, 0xFF881313, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.18f, -0.025f, 0.056f, 0.045f, 0.056f, cGold, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, -0.22f, -0.025f, 0.056f, 0.045f, 0.056f, cGold, 0.99f);
            VoxelRenderer3D.drawTaperedBeamY(0.0f, -0.66f, -0.025f, 0.052f, 0.052f, 0.0f, -0.78f, -0.025f, 0.012f, 0.012f, cGold, cEmissive, 0.99f);
            // Golden Dragon-Head Collar at top of shaft
            VoxelRenderer3D.drawShadedBox(0.0f, 0.46f, -0.025f, 0.11f, 0.09f, 0.075f, cGold, 0.99f);
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.46f, -0.055f, 0.036f, 0.036f, 0.028f, cEmissive, 0xFFFFFFFF, 0.99f);
            // Wavy Emissive Jade-Cyan Dragon-Flame Spear Blade (#19A7CE -> #76F7FF)
            VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.50f, -0.025f, 0.11f, 0.036f, -0.045f, 0.66f, -0.025f, 0.095f, 0.032f, cJadeDark, cCyanMid, 0.99f);
            VoxelRenderer3D.drawTaperedBeamY(-0.045f, 0.65f, -0.025f, 0.095f, 0.032f, 0.042f, 0.80f, -0.025f, 0.065f, 0.026f, cCyanMid, cEmissive, 0.99f);
            VoxelRenderer3D.drawTaperedBeamY(0.042f, 0.79f, -0.025f, 0.065f, 0.026f, -0.01f, 0.95f, -0.025f, 0.010f, 0.010f, cEmissive, 0xFFFFFFFF, 0.99f);
            // Side crescent halberd wing-hooks
            VoxelRenderer3D.drawTaperedBeamX(-0.04f, 0.55f, -0.025f, 0.045f, 0.028f, -0.15f, 0.63f, -0.025f, 0.012f, 0.012f, cGold, cEmissive, 0.99f);
            VoxelRenderer3D.drawTaperedBeamX(0.04f, 0.55f, -0.025f, 0.045f, 0.028f, 0.14f, 0.50f, -0.025f, 0.012f, 0.012f, cGold, cEmissive, 0.99f);
            // Fluttering Red Silk Spear Ribbon (un-rotated to hang vertically and sway with walk)
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, 0.44f, -0.025f);
            GlStateManager.rotate(-42.0f + fastSin(time * 5.2) * (6.0f + moveSpeed * 12.0f), 0.0f, 0.0f, 1.0f);
            VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, 0.055f, 0.022f, -0.05f, -0.22f, -0.02f, 0.042f, 0.018f, cRed, cGold, 0.96f);
            VoxelRenderer3D.drawTaperedBeamY(-0.05f, -0.22f, -0.02f, 0.042f, 0.018f, -0.09f, -0.40f, -0.04f, 0.012f, 0.012f, cGold, cRed, 0.94f);
            GlStateManager.popMatrix();
            GlStateManager.popMatrix();

            // B. Khiên Tròn Long Vương (Round Jade-Gold Dragon Shield mounted over the spear crossing)
            VoxelRenderer3D.drawShadedBox(0.0f, 0.02f, -0.065f, 0.44f, 0.44f, 0.048f, cGold, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.02f, -0.075f, 0.36f, 0.36f, 0.052f, cJadeDark, 0.99f);
            // Coiled Lý/Trần Dynasty Golden Dragon Relief & Glowing Jade Boss in the shield center
            VoxelRenderer3D.drawRing3D(0.13f, 0.022f, cGold, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.09f, -0.105f, 0.14f, 0.055f, 0.025f, cGold, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.07f, 0.0f, -0.105f, 0.055f, 0.14f, 0.025f, cGold, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.07f, -0.04f, -0.105f, 0.055f, 0.12f, 0.025f, cGold, 0.99f);
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.02f, -0.115f, 0.052f, 0.052f, 0.035f, cEmissive, 0xFFFFFFFF, 0.99f);

            // C. 3 Articulated Cinnabar-Red & Gold Silk Tassels hanging beneath the shield (tassel_left, tassel_mid, tassel_right)
            for (int t = -1; t <= 1; t++) {
                float tx = t * 0.12f;
                float ty = -0.20f;
                float tSwing = fastSin(time * 5.6 + t * 0.9) * (4.5f + moveSpeed * 14.0f) - yawVel * 0.22f;
                float tPitch = moveSpeed * 18.0f + fastCos(time * 4.8 + t) * 3.5f;
                GlStateManager.pushMatrix();
                GlStateManager.translate(tx, ty, -0.068f);
                GlStateManager.rotate(tSwing, 0.0f, 0.0f, 1.0f);
                GlStateManager.rotate(tPitch, 1.0f, 0.0f, 0.0f);
                float tLen = (t == 0) ? 0.30f : 0.24f;
                VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.048f, 0.032f, 0.032f, cGold, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, -0.01f, 0.0f, 0.042f, 0.022f,
                    0.0f, -tLen * 0.6f, -0.01f, 0.036f, 0.018f, cRed, cRed, 0.98f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, -tLen * 0.6f, -0.01f, 0.036f, 0.018f,
                    0.0f, -tLen, -0.02f, 0.014f, 0.012f, cRed, cGold, 0.97f);
                GlStateManager.popMatrix();
            }

            GlStateManager.popMatrix();
        } else if ("\u0110u\u00f4i R\u1ed3ng 3D".equals(style)) {
            // 1. 3 Dorsal Dragon Spine Fins along the upper back between the shoulder blades
            for (int d = 0; d < 3; d++) {
                float dy = 0.22f - d * 0.14f;
                float finScale = 1.0f - d * 0.12f;
                VoxelRenderer3D.drawShadedBox(0.0f, dy, 0.025f, 0.085f * finScale, 0.085f * finScale, 0.055f, 0xFF18181B, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, dy, 0.015f, 0.048f * finScale, 0.055f,
                    0.0f, dy + 0.07f * finScale, -0.075f * finScale, 0.014f, 0.018f, 0xFFFACC15, col, 0.99f);
            }

            // 2. 10-Vertebrae Hierarchical Kinematic 3D Dragon Tail anchored at the lower spine/tailbone
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, -0.34f, 0.035f);
            int numVertebrae = 10;
            float baseLen = 0.105f;

            for (int v = 0; v < numVertebrae; v++) {
                float t = v / (float) (numVertebrae - 1);
                // S-curve vertical posture: sweeps down & back on segments 0..4, then curls upward on segments 5..9
                float restPitch = (v == 0) ? -34.0f : (v <= 4 ? -7.5f : 11.5f);
                float wavePitch = fastCos(time * 3.1 - v * 0.45) * (1.8f + t * 2.8f)
                        + moveSpeed * fastSin(time * 7.5 - v * 0.5) * 3.5f
                        - vertVel * 3.0f;
                float waveYaw = fastSin(time * 3.6 - v * 0.52) * (3.8f + t * 7.5f)
                        - yawVel * (0.14f + t * 0.12f);
                float waveRoll = fastSin(time * 3.6 - v * 0.52) * (2.2f * t);

                GlStateManager.rotate(waveYaw, 0.0f, 1.0f, 0.0f);
                GlStateManager.rotate(restPitch + wavePitch, 1.0f, 0.0f, 0.0f);
                GlStateManager.rotate(waveRoll, 0.0f, 0.0f, 1.0f);

                float segLen = baseLen * (1.0f - t * 0.28f);
                float w0 = 0.155f * (1.0f - t * 0.68f);
                float w1 = 0.155f * (1.0f - Math.min(1.0f, (v + 1.0f) / (numVertebrae - 1)) * 0.68f);

                // Armored obsidian-crimson dragon vertebra body extending along -Z
                int bodyCol0 = (v % 2 == 0) ? 0xFF18181B : dark;
                int bodyCol1 = (v % 2 == 0) ? dark : col;
                VoxelRenderer3D.drawTaperedBeamY(
                    0.0f, 0.0f, 0.0f, w0, w0 * 0.92f,
                    0.0f, 0.0f, -segLen * 1.05f, w1, w1 * 0.92f,
                    bodyCol0, bodyCol1, 0.99f
                );

                // Golden ribbed underbelly scale plate
                VoxelRenderer3D.drawShadedBox(0.0f, -w0 * 0.46f, -segLen * 0.5f, w0 * 0.82f, w0 * 0.22f, segLen * 0.88f, 0xFFFACC15, 0.99f);

                // Dorsal dragon spine fin on top of each vertebra
                float finH = (0.085f - t * 0.042f);
                VoxelRenderer3D.drawTaperedBeamY(
                    0.0f, w0 * 0.42f, -segLen * 0.35f, w0 * 0.34f, segLen * 0.55f,
                    0.0f, w0 * 0.42f + finH, -segLen * 0.85f, 0.010f, 0.016f,
                    0xFFFACC15, light, 0.99f
                );

                // Advance coordinate frame to the end of vertebra v
                GlStateManager.translate(0.0f, 0.0f, -segLen);

                // At the final vertebra: 3-Pronged Imperial Dragon Tail Spear & Flame Tuft
                if (v == numVertebrae - 1) {
                    VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, 0.065f, 0.055f,
                        0.0f, 0.02f, -0.20f, 0.010f, 0.010f, col, 0xFFFFEE88, 0.99f);
                    for (int side = -1; side <= 1; side += 2) {
                        VoxelRenderer3D.drawTaperedBeamY(side * 0.02f, 0.0f, 0.0f, 0.042f, 0.032f,
                            side * 0.11f, 0.04f, -0.14f, 0.008f, 0.008f, 0xFFFACC15, light, 0.98f);
                    }
                }
            }
            GlStateManager.popMatrix();
        } else if ("C\u1eedu V\u0129 3D".equals(style)) {
            // Nine-Tailed Kitsune Fox Spirit: 7 Lush 5-Segment Articulated 3D Fox Tails in a radial fan + 2 Fox-Fire Orbs
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, -0.32f, 0.03f);
            int numTails = 7;
            for (int tIdx = 0; tIdx < numTails; tIdx++) {
                float norm = (tIdx - (numTails - 1) * 0.5f) / ((numTails - 1) * 0.5f); // -1.0 .. +1.0
                float fanYaw = norm * 52.0f;
                float fanPitch = -18.0f + (1.0f - Math.abs(norm)) * 22.0f;

                GlStateManager.pushMatrix();
                GlStateManager.rotate(fanYaw - yawVel * 0.18f, 0.0f, 1.0f, 0.0f);
                GlStateManager.rotate(fanPitch, 1.0f, 0.0f, 0.0f);

                int tailSegs = 5;
                float segLen = 0.135f;
                for (int sIdx = 0; sIdx < tailSegs; sIdx++) {
                    float st = sIdx / (float) (tailSegs - 1);
                    float waveY = fastSin(time * 3.8 - sIdx * 0.55 + tIdx * 0.7) * (3.5f + st * 6.5f);
                    float waveP = (sIdx <= 1 ? -6.0f : 11.0f) + fastCos(time * 3.2 - sIdx * 0.45 + tIdx * 0.5) * 3.2f;
                    GlStateManager.rotate(waveY, 0.0f, 1.0f, 0.0f);
                    GlStateManager.rotate(waveP, 1.0f, 0.0f, 0.0f);

                    // Fluffy profile: swells thick in the middle (sIdx 1..2), tapers to a fine pearl-white tip (sIdx 4)
                    float r0 = (sIdx == 0) ? 0.095f : (sIdx == 1 ? 0.145f : (sIdx == 2 ? 0.155f : (sIdx == 3 ? 0.115f : 0.065f)));
                    float r1 = (sIdx == 0) ? 0.145f : (sIdx == 1 ? 0.155f : (sIdx == 2 ? 0.115f : (sIdx == 3 ? 0.065f : 0.014f)));
                    int c0 = (sIdx >= 3) ? (sIdx == 4 ? 0xFFFFFFFF : light) : (sIdx == 0 ? dark : col);
                    int c1 = (sIdx >= 2) ? (sIdx >= 3 ? 0xFFFFFFFF : light) : col;

                    VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, r0, r0, 0.0f, 0.0f, -segLen * 1.06f, r1, r1, c0, c1, 0.98f);
                    GlStateManager.translate(0.0f, 0.0f, -segLen);
                }
                GlStateManager.popMatrix();
            }
            // 2 Floating Kitsune Fox-Fire Spirit Orbs hovering beside the tails
            for (int side = -1; side <= 1; side += 2) {
                float fy = 0.25f + fastSin(time * 4.2 + side) * 0.08f;
                float fx = side * (0.42f + fastCos(time * 3.1 + side) * 0.04f);
                VoxelRenderer3D.drawOctahedronCrystal(fx, fy, -0.22f, 0.045f, 0.065f, 0.045f, 0xFF38BDF8, 0xFFFFFFFF, 0.92f);
            }
            GlStateManager.popMatrix();
        } else if ("L\u01b0\u1ee1i H\u00e1i T\u1eed Th\u1ea7n".equals(style)) {
            // 3D Grim Reaper War Scythe with Curved Crescent Blood-Steel Blade, Skull Collar & Swinging Soul Chains
            GlStateManager.pushMatrix();
            GlStateManager.rotate(32.0f, 0.0f, 0.0f, 1.0f);
            // Long obsidian-iron shaft
            VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.56f, -0.035f, 0.048f, 0.048f, 0.0f, -0.68f, -0.035f, 0.038f, 0.038f, 0xFF18181B, 0xFF09090B, 0.99f);
            // Golden/Crimson grip rings & Skull Boss at top of shaft
            VoxelRenderer3D.drawShadedBox(0.0f, 0.46f, -0.035f, 0.095f, 0.095f, 0.085f, 0xFF1E293B, 0.99f);
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.46f, -0.065f, 0.045f, 0.045f, 0.035f, col, 0xFFFFFFFF, 0.99f);
            // 3-Segment Curved Crescent Scythe Blade sweeping outward from top
            VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.48f, -0.035f, 0.11f, 0.038f, 0.32f, 0.45f, -0.035f, 0.095f, 0.032f, dark, col, 0.99f);
            VoxelRenderer3D.drawTaperedBeamX(0.30f, 0.45f, -0.035f, 0.095f, 0.032f, 0.58f, 0.32f, -0.035f, 0.055f, 0.024f, col, light, 0.99f);
            VoxelRenderer3D.drawTaperedBeamX(0.56f, 0.32f, -0.035f, 0.055f, 0.024f, 0.72f, 0.14f, -0.035f, 0.010f, 0.010f, light, 0xFFFFFFFF, 0.99f);
            // Rear spike counterweight
            VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.47f, -0.035f, 0.07f, 0.035f, -0.16f, 0.51f, -0.035f, 0.012f, 0.012f, 0xFF18181B, col, 0.99f);
            // Dangling swinging Soul Chain at bottom pommel
            float swing = fastSin(time * 4.5) * 14.0f;
            GlStateManager.translate(0.0f, -0.68f, -0.035f);
            GlStateManager.rotate(swing - 32.0f, 0.0f, 0.0f, 1.0f);
            for (int c = 0; c < 3; c++) {
                VoxelRenderer3D.drawShadedBox(0.0f, -c * 0.055f, 0.0f, 0.024f, 0.042f, 0.024f, 0xFF64748B, 0.95f);
            }
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, -0.19f, 0.0f, 0.038f, 0.055f, 0.038f, col, 0xFFFFFFFF, 0.96f);
            GlStateManager.popMatrix();
        } else if ("Th\u00e1nh Ki\u1ebfm".equals(style)) {
            // Levitating 3D Seraphim Winged Excalibur Greatsword + 2 Floating Holy Aegis Blades
            float hover = fastSin(time * 3.4) * 0.045f;
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, 0.04f + hover, -0.04f);
            drawDetailedSword(0.14f, 1.02f, 0xFFFACC15, 0xFFFFF7AE, 0xFFB45309);
            for (int side = -1; side <= 1; side += 2) {
                float wingPulse = fastSin(time * 4.2 + side) * 0.025f;
                VoxelRenderer3D.drawTaperedBeamY(side * 0.22f, 0.26f + wingPulse, -0.02f, 0.065f, 0.035f,
                    side * 0.28f, -0.22f + wingPulse, -0.02f, 0.014f, 0.014f, 0xFFFACC15, 0xFFFFFFFF, 0.96f);
            }
            GlStateManager.popMatrix();
        } else if ("\u0110\u1ed9ng C\u01a1 Mecha".equals(style)) {
            // 3D Valhalla Cyber Mecha Quantum Reactor Core + Twin Angled Plasma Jet Thrusters
            float coreSpin = (float) ((time * 180.0) % 360.0);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.04f, -0.05f, 0.28f, 0.34f, 0.12f, 0xFF0F172A, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.04f, -0.05f, 0.31f, 0.12f, 0.13f, 0xFFFACC15, 0.99f);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, 0.04f, -0.125f);
            GlStateManager.rotate(coreSpin, 0.0f, 0.0f, 1.0f);
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.0f, 0.0f, 0.075f, 0.075f, 0.045f, col, 0xFFFFFFFF, 0.99f);
            GlStateManager.popMatrix();
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.20f, 0.04f, -0.06f);
                GlStateManager.rotate(-side * 16.0f, 0.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.11f, 0.28f, 0.11f, 0xFF1E293B, 0.99f);
                VoxelRenderer3D.drawShadedBox(0.0f, 0.10f, 0.0f, 0.12f, 0.045f, 0.12f, 0xFFFACC15, 0.99f);
                float thrust = 0.18f + fastSin(time * 18.0 + side) * 0.05f + moveSpeed * 0.12f;
                VoxelRenderer3D.drawTaperedBeamY(0.0f, -0.14f, 0.0f, 0.085f, 0.085f,
                    0.0f, -0.14f - thrust, 0.0f, 0.012f, 0.012f, col, 0xFFFFFFFF, 0.92f);
                GlStateManager.popMatrix();
            }
        } else if ("Balo Du H\u00e0nh".equals(style)) {
            // Lunar Adventurer Backpack: Main leather pack + top roll + stitched flap + side pouches + gold buckle
            VoxelRenderer3D.drawShadedBox(0.0f, -0.02f, -0.08f, 0.42f, 0.48f, 0.20f, 0xFF78350F, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.16f, -0.09f, 0.44f, 0.16f, 0.22f, 0xFF92400E, 0.99f);
            // Sleeping bag roll strapped on top
            VoxelRenderer3D.drawShadedBox(0.0f, 0.28f, -0.07f, 0.46f, 0.11f, 0.12f, col, 0.98f);
            VoxelRenderer3D.drawShadedBox(-0.14f, 0.28f, -0.07f, 0.035f, 0.125f, 0.135f, 0xFF451A03, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.14f, 0.28f, -0.07f, 0.035f, 0.125f, 0.135f, 0xFF451A03, 0.99f);
            // Front pocket & golden buckle
            VoxelRenderer3D.drawShadedBox(0.0f, -0.09f, -0.19f, 0.28f, 0.22f, 0.05f, 0xFF92400E, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.07f, -0.205f, 0.10f, 0.09f, 0.04f, 0xFFFACC15, 0.99f);
            // Side pockets
            VoxelRenderer3D.drawShadedBox(-0.24f, -0.08f, -0.08f, 0.07f, 0.24f, 0.14f, col, 0.98f);
            VoxelRenderer3D.drawShadedBox(0.24f, -0.08f, -0.08f, 0.07f, 0.24f, 0.14f, col, 0.98f);
        } else if ("Khi\u00ean Chi\u1ebfn".equals(style)) {
            // Medieval Heater Shield with beveled rim, rivets, and central crystal boss
            VoxelRenderer3D.drawShadedBox(0.0f, 0.04f, -0.04f, 0.52f, 0.50f, 0.055f, 0xFF1E293B, 0.99f);
            VoxelRenderer3D.drawTaperedBeamY(0.0f, -0.21f, -0.04f, 0.52f, 0.055f, 0.0f, -0.44f, -0.04f, 0.12f, 0.045f, 0xFF1E293B, 0xFF0F172A, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.04f, -0.05f, 0.40f, 0.40f, 0.065f, col, 0.99f);
            VoxelRenderer3D.drawTaperedBeamY(0.0f, -0.16f, -0.05f, 0.40f, 0.065f, 0.0f, -0.36f, -0.05f, 0.08f, 0.055f, col, dark, 0.99f);
            // Golden cross & center gem
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, -0.06f, 0.07f, 0.48f, 0.07f, 0xFFFACC15, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.05f, -0.06f, 0.34f, 0.07f, 0.07f, 0xFFFACC15, 0.99f);
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.05f, -0.085f, 0.07f, 0.07f, 0.045f, light, 0xFFFFFFFF, 0.99f);
        } else if ("\u0110u\u00f4i Tinh V\u00e2n".equals(style)) {
            // Lunar Store Galaxy Tail: 8-segment cosmic stardust tail + orbiting golden astrolabe rings
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, -0.32f, 0.03f);
            for (int v = 0; v < 8; v++) {
                float t = v / 7.0f;
                float yaw = fastSin(time * 3.8 - v * 0.55) * (4.2f + t * 8.0f) - yawVel * 0.15f;
                float pitch = (v == 0 ? -28.0f : (v <= 3 ? -6.0f : 12.0f)) + fastCos(time * 3.0 - v * 0.45) * 2.5f;
                GlStateManager.rotate(yaw, 0.0f, 1.0f, 0.0f);
                GlStateManager.rotate(pitch, 1.0f, 0.0f, 0.0f);
                float w0 = 0.14f * (1.0f - t * 0.65f);
                float w1 = 0.14f * (1.0f - Math.min(1.0f, (v + 1) / 7.0f) * 0.65f);
                int c0 = VoxelRenderer3D.lerpColor(0xFF3B0764, 0xFF38BDF8, t);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, w0, w0, 0.0f, 0.0f, -0.115f, w1, w1, c0, 0xFFC084FC, 0.96f);
                if (v == 3 || v == 6) {
                    VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, -0.05f, w0 * 1.45f, w0 * 1.45f, 0.022f, 0xFFFACC15, 0.98f);
                }
                GlStateManager.translate(0.0f, 0.0f, -0.11f);
                if (v == 7) {
                    VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.0f, -0.05f, 0.055f, 0.055f, 0.075f, 0xFF76F7FF, 0xFFFFFFFF, 0.99f);
                }
            }
            GlStateManager.popMatrix();
        } else if ("Song Ki\u1ebfm Anh \u0110\u00e0o".equals(style)) {
            // Lunar Store Cyberpunk Sakura Katanas: Crossed crimson-pink katanas with golden tsuba & swaying tassels
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(side * 38.0f, 0.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.30f, -0.04f - side * 0.01f, 0.058f, 0.036f,
                    0.02f * side, -0.62f, -0.04f - side * 0.01f, 0.032f, 0.026f, 0xFF831843, 0xFFF472B6, 0.99f);
                VoxelRenderer3D.drawShadedBox(0.0f, 0.32f, -0.04f - side * 0.01f, 0.13f, 0.028f, 0.095f, 0xFFFACC15, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.34f, -0.04f - side * 0.01f, 0.048f, 0.038f,
                    0.0f, 0.56f, -0.04f - side * 0.01f, 0.042f, 0.034f, 0xFF18181B, 0xFFFBCFE8, 0.99f);
                VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.59f, -0.04f - side * 0.01f, 0.035f, 0.035f, 0.035f, 0xFFF9A8D4, 0xFFFFFFFF, 0.99f);
                GlStateManager.popMatrix();
            }
        } else if ("\u0110\u1ea1i Ki\u1ebfm B\u0103ng Gi\u00e1".equals(style)) {
            // Faceted Glacier Ice Greatsword + 4 Floating Cryo Shards
            GlStateManager.pushMatrix();
            GlStateManager.rotate(36.0f, 0.0f, 0.0f, 1.0f);
            drawDetailedSword(0.155f, 1.08f, 0xFF38BDF8, 0xFFE0F2FE, 0xFF0369A1);
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawOctahedronCrystal(side * 0.22f, 0.12f + fastSin(time * 4.5 + side) * 0.03f, -0.04f,
                    0.042f, 0.085f, 0.032f, 0xFF7DD3FC, 0xFFFFFFFF, 0.96f);
            }
            GlStateManager.popMatrix();
        } else if ("Song \u0110ao Huy\u1ebft Nguy\u1ec7t".equals(style)) {
            // Twin Crossed Blood Moon Crescent Blades
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(side * 40.0f, 0.0f, 0.0f, 1.0f);
                drawDetailedSword(0.095f, 0.92f, 0xFFEF4444, 0xFFFCA5A5, 0xFF450A0A);
                GlStateManager.popMatrix();
            }
        } else if ("Cung Tinh Linh".equals(style)) {
            // Sylvan Fairy Elven Crystal Bow & Glowing Bowstring
            GlStateManager.pushMatrix();
            GlStateManager.rotate(-34.0f, 0.0f, 0.0f, 1.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, -0.05f, 0.065f, 0.18f, 0.055f, 0xFFFACC15, 0.99f);
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.0f, -0.08f, 0.045f, 0.055f, 0.035f, 0xFF2DD4BF, 0xFFFFFFFF, 0.99f);
            for (int dir = -1; dir <= 1; dir += 2) {
                VoxelRenderer3D.drawTaperedBeamY(0.0f, dir * 0.08f, -0.05f, 0.055f, 0.045f,
                    0.16f, dir * 0.36f, -0.05f, 0.035f, 0.035f, 0xFF0F766E, 0xFF5EEAD4, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(0.16f, dir * 0.35f, -0.05f, 0.035f, 0.035f,
                    0.26f, dir * 0.54f, -0.05f, 0.012f, 0.012f, 0xFFFACC15, 0xFFFEF08A, 0.99f);
            }
            // Glowing energy bowstring
            VoxelRenderer3D.drawTaperedBeamY(0.25f, 0.53f, -0.05f, 0.012f, 0.012f,
                0.25f, -0.53f, -0.05f, 0.012f, 0.012f, 0xFF76F7FF, 0xFFC084FC, 0.92f);
            GlStateManager.popMatrix();
        } else if ("Song Ki\u1ebfm".equals(style)) {
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(side * 36.0f, 0.0f, 0.0f, 1.0f);
                drawDetailedSword(0.075f, 0.82f, col, light, dark);
                GlStateManager.popMatrix();
            }
        } else { // Đại Kiếm (Lunar Greatsword)
            GlStateManager.rotate(40.0f, 0.0f, 0.0f, 1.0f);
            drawDetailedSword(0.135f, 1.04f, col, light, dark);
        }
        GlStateManager.popMatrix();
    }

    private static void drawDetailedSword(float bladeW, float bladeLen, int col, int light, int dark) {
        // Tapered steel outer blade + sharp point
        VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.34f, -0.035f, bladeW, 0.042f, 0.0f, -bladeLen * 0.42f, -0.035f, bladeW * 0.78f, 0.036f, 0xFFF8FAFC, 0xFFCBD5E1, 0.99f);
        VoxelRenderer3D.drawTaperedBeamY(0.0f, -bladeLen * 0.42f, -0.035f, bladeW * 0.78f, 0.036f, 0.0f, -bladeLen * 0.68f, -0.035f, 0.010f, 0.012f, 0xFFCBD5E1, 0xFFFFFFFF, 0.99f);
        // Glowing energy fuller core
        VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.32f, -0.038f, bladeW * 0.42f, 0.052f, 0.0f, -bladeLen * 0.50f, -0.038f, 0.008f, 0.025f, light, col, 0.98f);
        // Winged golden crossguard + center crystal
        VoxelRenderer3D.drawShadedBox(0.0f, 0.36f, -0.035f, bladeW * 2.5f, 0.06f, 0.068f, 0xFFFACC15, 0.99f);
        VoxelRenderer3D.drawTaperedBeamX(-bladeW * 1.1f, 0.36f, -0.035f, 0.055f, 0.058f, -bladeW * 1.9f, 0.41f, -0.035f, 0.02f, 0.025f, 0xFFFACC15, 0xFFEAB308, 0.99f);
        VoxelRenderer3D.drawTaperedBeamX(bladeW * 1.1f, 0.36f, -0.035f, 0.055f, 0.058f, bladeW * 1.9f, 0.41f, -0.035f, 0.02f, 0.025f, 0xFFFACC15, 0xFFEAB308, 0.99f);
        VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.36f, -0.055f, 0.045f, 0.045f, 0.035f, col, 0xFFFFFFFF, 0.99f);
        // Wrapped leather hilt & gemmed pommel
        VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.39f, -0.035f, 0.056f, 0.052f, 0.0f, 0.60f, -0.035f, 0.046f, 0.044f, dark, 0xFF1E293B, 0.99f);
        VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.65f, -0.035f, 0.055f, 0.055f, 0.055f, 0xFFFACC15, light, 0.99f);
    }

    private static void renderHeadgear(HeadgearCosmeticModule mod, float moveSpeed, double time) {
        int col = mod.chroma.isEnabled() ? RenderUtil.getChromaColor(0L) : mod.color.getArgb();
        int dark = VoxelRenderer3D.shade(col, 0.58f);
        int light = VoxelRenderer3D.shade(col, 1.24f);
        float scale = mod.scale.getFloat();
        String style = mod.style.getValue();

        GlStateManager.pushMatrix();
        GlStateManager.scale(scale, scale, scale);

        if ("M\u0169 L\u01b0\u1ee1ng Long".equals(style)) {
            // 1. MŨ & ĐẦU: Mũ Lưỡng Long (Eastern Imperial Dragon Crown Helmet)
            // Palette: #0B4F6C (Base Shadow), #19A7CE (Cyan Midtone), #76F7FF (Emissive Pearl), #F4B41A (Gold Trim)
            int cJadeDark = 0xFF0B4F6C;
            int cCyanMid = 0xFF19A7CE;
            int cEmissive = 0xFF76F7FF;
            int cGold = 0xFFF4B41A;
            int cGoldDark = 0xFF9A6300;

            GlStateManager.translate(0.0f, 0.34f, 0.0f);

            // A. helmet_base (9x9x9 equivalent = 0.565f width/depth, covering Hat layer without clipping)
            VoxelRenderer3D.drawShadedBox(0.0f, 0.06f, 0.0f, 0.565f, 0.24f, 0.565f, cJadeDark, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.14f, 0.0f, 0.52f, 0.12f, 0.52f, cCyanMid, 0.99f);
            // Golden Imperial Brow Band & Side Cheek Scales
            VoxelRenderer3D.drawShadedBox(0.0f, -0.03f, 0.0f, 0.58f, 0.065f, 0.58f, cGold, 0.99f);
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawTaperedBeamY(side * 0.285f, -0.03f, 0.12f, 0.045f, 0.14f,
                    side * 0.265f, -0.18f, 0.16f, 0.025f, 0.06f, cJadeDark, cGold, 0.99f);
            }

            // B. dragon_crest (Sculpted Eastern Dragon Head on forehead holding Emissive #76F7FF Dragon Pearl)
            VoxelRenderer3D.drawShadedBox(0.0f, 0.04f, 0.295f, 0.22f, 0.15f, 0.10f, cCyanMid, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.01f, 0.355f, 0.15f, 0.09f, 0.08f, cJadeDark, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.065f, 0.075f, 0.342f, 0.042f, 0.035f, 0.022f, cGold, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.065f, 0.075f, 0.342f, 0.042f, 0.035f, 0.022f, cGold, 0.99f);
            float pearlPulse = fastSin(time * 4.5) * 0.012f;
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, -0.02f + pearlPulse, 0.395f, 0.042f, 0.042f, 0.042f, cEmissive, 0xFFFFFFFF, 0.99f);

            // C. horn_left & horn_right (2-Branched Eastern Deer-Style Golden Antlers)
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawTaperedBeamY(side * 0.18f, 0.16f, 0.08f, 0.075f, 0.075f,
                    side * 0.26f, 0.32f, -0.06f, 0.052f, 0.052f, cGoldDark, cGold, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.26f, 0.31f, -0.06f, 0.052f, 0.052f,
                    side * 0.22f, 0.48f, -0.18f, 0.014f, 0.014f, cGold, 0xFFFFF7AE, 0.99f);
                // Secondary forward-upward antler branch
                VoxelRenderer3D.drawTaperedBeamY(side * 0.22f, 0.24f, 0.01f, 0.042f, 0.042f,
                    side * 0.16f, 0.39f, 0.06f, 0.012f, 0.012f, cGold, 0xFFFFFFFF, 0.99f);
            }

            // D. whisker_left & whisker_right (2-Segment Flowing Golden Dragon Whiskers on both cheeks)
            // Idle wave: fastSin(time * 4.2) * 4°, Walk/Sprint pitch back: 15° -> 35°
            float whiskerWave = fastSin(time * 4.2) * 4.5f;
            float speedBack = Math.min(35.0f, moveSpeed * 28.0f);
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.12f, -0.01f, 0.33f);
                GlStateManager.rotate(-speedBack + whiskerWave, 1.0f, 0.0f, 0.0f);
                GlStateManager.rotate(side * (12.0f + whiskerWave * 0.6f), 0.0f, 0.0f, 1.0f);
                // Whisker segment 1
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, 0.032f, 0.032f,
                    side * 0.08f, -0.16f, -0.04f, 0.022f, 0.022f, cGold, cGold, 0.99f);
                // Whisker segment 2
                GlStateManager.translate(side * 0.08f, -0.16f, -0.04f);
                GlStateManager.rotate(whiskerWave * 1.4f, 0.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, 0.022f, 0.022f,
                    side * 0.06f, -0.18f, -0.06f, 0.008f, 0.008f, cGold, 0xFFFFF7AE, 0.98f);
                GlStateManager.popMatrix();
            }

            // E. mane_back (2-Segment Jade-and-Gold Dragon Mane cascading down the back of the head/neck)
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, 0.08f, -0.26f);
            GlStateManager.rotate(12.0f + speedBack + whiskerWave * 0.8f, 1.0f, 0.0f, 0.0f);
            for (int m = -2; m <= 2; m++) {
                int mCol0 = (m % 2 == 0) ? cGold : cCyanMid;
                int mCol1 = (m % 2 == 0) ? 0xFFFFF7AE : cEmissive;
                VoxelRenderer3D.drawTaperedBeamY(m * 0.09f, 0.0f, 0.0f, 0.075f, 0.048f,
                    m * 0.095f, -0.16f, -0.06f, 0.055f, 0.036f, mCol0, mCol1, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(m * 0.095f, -0.15f, -0.06f, 0.055f, 0.036f,
                    m * 0.10f, -0.32f, -0.13f, 0.016f, 0.016f, mCol1, cGold, 0.98f);
            }
            GlStateManager.popMatrix();
        } else if ("S\u1eebng Long V\u01b0\u01a1ng".equals(style)) {
            // Imperial Dragon Emperor Diadem + Floating Long Châu Pearl + 5-Segment Branched 3D Dragon Antler-Horns
            GlStateManager.translate(0.0f, 0.47f, 0.04f);

            // 1. Forehead Imperial Golden Diadem & Floating Dragon Pearl (Long Châu)
            VoxelRenderer3D.drawShadedBox(0.0f, -0.02f, 0.215f, 0.34f, 0.055f, 0.042f, 0xFF18181B, 0.99f);
            VoxelRenderer3D.drawTaperedBeamY(0.0f, -0.02f, 0.225f, 0.12f, 0.045f, 0.0f, 0.075f, 0.235f, 0.024f, 0.024f, 0xFFFACC15, 0xFFFFF7AE, 0.99f);
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawTaperedBeamX(side * 0.05f, -0.015f, 0.222f, 0.045f, 0.042f,
                    side * 0.22f, 0.035f, 0.195f, 0.016f, 0.018f, 0xFFFACC15, col, 0.99f);
            }
            float pearlBob = fastSin(time * 4.2) * 0.015f;
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.095f + pearlBob, 0.242f, 0.036f, 0.046f, 0.036f, col, 0xFFFFF7AE, 0.99f);

            // 2. Pair of 5-Segment Branched 3D Dragon Horns with Golden Cuffs & Secondary Antler Tines
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.175f, 0.01f, 0.04f);

                // Golden temple socket cuff
                VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.115f, 0.065f, 0.115f, 0xFFFACC15, 0.99f);

                // Seg 1: Sweeping outward & up from temple
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.01f, 0.0f, 0.10f, 0.10f,
                    side * 0.075f, 0.11f, -0.045f, 0.082f, 0.082f, 0xFF18181B, dark, 0.99f);
                // Seg 2: Curving further back & outward + Mid golden ring
                VoxelRenderer3D.drawTaperedBeamY(side * 0.075f, 0.10f, -0.045f, 0.082f, 0.082f,
                    side * 0.145f, 0.21f, -0.135f, 0.066f, 0.066f, dark, col, 0.99f);
                VoxelRenderer3D.drawShadedBox(side * 0.145f, 0.21f, -0.135f, 0.082f, 0.032f, 0.082f, 0xFFFACC15, 0.99f);

                // Branching Antler Tine 1 (jutting upward from mid-horn)
                VoxelRenderer3D.drawTaperedBeamY(side * 0.105f, 0.15f, -0.085f, 0.048f, 0.048f,
                    side * 0.075f, 0.28f, -0.055f, 0.012f, 0.012f, 0xFFFACC15, 0xFFFFF7AE, 0.99f);

                // Seg 3: Rising majestically upward & slightly inward
                VoxelRenderer3D.drawTaperedBeamY(side * 0.145f, 0.205f, -0.135f, 0.066f, 0.066f,
                    side * 0.175f, 0.34f, -0.21f, 0.046f, 0.046f, col, light, 0.99f);

                // Branching Antler Tine 2 (sweeping outer-back spike)
                VoxelRenderer3D.drawTaperedBeamY(side * 0.16f, 0.27f, -0.17f, 0.040f, 0.040f,
                    side * 0.245f, 0.34f, -0.22f, 0.010f, 0.010f, 0xFFFACC15, light, 0.99f);

                // Seg 4 & 5: S-curved Imperial Golden Crown Apex Tip
                VoxelRenderer3D.drawTaperedBeamY(side * 0.175f, 0.335f, -0.21f, 0.046f, 0.046f,
                    side * 0.145f, 0.45f, -0.23f, 0.026f, 0.026f, light, 0xFFFACC15, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.145f, 0.445f, -0.23f, 0.026f, 0.026f,
                    side * 0.115f, 0.54f, -0.19f, 0.008f, 0.008f, 0xFFFACC15, 0xFFFFFFFF, 0.99f);

                GlStateManager.popMatrix();
            }
        } else if ("Tai H\u1ed3 Ly".equals(style)) {
            // 3D Kitsune Fox Spirit Ears (Tall Fluffy Fox Ears + Gold Ear Cuffs + Side Japanese Kitsune Mask)
            GlStateManager.translate(0.0f, 0.49f, 0.02f);
            float twitchL = (float) Math.pow(Math.max(0.0, fastSin(time * 2.5)), 8.0) * 14.0f;
            float twitchR = (float) Math.pow(Math.max(0.0, fastCos(time * 2.1)), 10.0) * 12.0f;
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.17f, 0.0f, 0.0f);
                GlStateManager.rotate(side * (-12.0f - (side == 1 ? twitchR : twitchL)), 0.0f, 0.0f, 1.0f);
                // Tall tapered fox ear outer fur (Sakura Pink / Crimson -> Pearl White base)
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, 0.16f, 0.095f, 0.0f, 0.28f, -0.02f, 0.024f, 0.028f, 0xFFFFF5F8, col, 0.99f);
                // Inner ear fluff
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.01f, 0.026f, 0.095f, 0.045f, 0.0f, 0.22f, 0.01f, 0.014f, 0.018f, 0xFFFBCFE8, 0xFFF472B6, 0.99f);
                // Golden Kitsune ear-ring & bell charm on right ear
                if (side == 1) {
                    VoxelRenderer3D.drawShadedBox(0.055f, 0.08f, 0.01f, 0.042f, 0.022f, 0.042f, 0xFFFACC15, 0.99f);
                    VoxelRenderer3D.drawOctahedronCrystal(0.068f, 0.045f, 0.01f, 0.022f, 0.026f, 0.022f, 0xFFEF4444, 0xFFFACC15, 0.99f);
                }
                GlStateManager.popMatrix();
            }
            // Tilted Japanese Kitsune Fox Mask resting on the left temple
            GlStateManager.pushMatrix();
            GlStateManager.translate(-0.255f, -0.14f, 0.08f);
            GlStateManager.rotate(18.0f, 0.0f, 0.0f, 1.0f);
            GlStateManager.rotate(-82.0f, 0.0f, 1.0f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.20f, 0.20f, 0.045f, 0xFFFFF8FA, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, -0.03f, 0.03f, 0.09f, 0.08f, 0.05f, 0xFFFFF8FA, 0.99f); // Fox snout
            VoxelRenderer3D.drawTaperedBeamY(-0.065f, 0.09f, 0.0f, 0.065f, 0.035f, -0.08f, 0.19f, 0.0f, 0.016f, 0.016f, 0xFFFFF8FA, 0xFFEF4444, 0.99f);
            VoxelRenderer3D.drawTaperedBeamY(0.065f, 0.09f, 0.0f, 0.065f, 0.035f, 0.08f, 0.19f, 0.0f, 0.016f, 0.016f, 0xFFFFF8FA, 0xFFEF4444, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.048f, 0.02f, 0.025f, 0.042f, 0.022f, 0.015f, 0xFFEF4444, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.048f, 0.02f, 0.025f, 0.042f, 0.022f, 0.015f, 0xFFEF4444, 0.99f);
            GlStateManager.popMatrix();
        } else if ("K\u00ednh Cyber".equals(style)) {
            // 3D Valhalla Cyber Mecha Holographic HUD Visor & Valkyrie Winged Headset
            GlStateManager.translate(0.0f, 0.28f, 0.0f);
            // Translucent glowing holographic visor across eyes
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.268f, 0.52f, 0.115f, 0.028f, col, 0.68f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.058f, 0.268f, 0.54f, 0.022f, 0.035f, 0xFFFACC15, 0.99f);
            // Side Valkyrie Mecha Ear-Comms & Angled Cyber Fin Antennas
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawShadedBox(side * 0.268f, 0.01f, 0.04f, 0.045f, 0.16f, 0.22f, 0xFF0F172A, 0.99f);
                VoxelRenderer3D.drawOctahedronCrystal(side * 0.292f, 0.01f, 0.04f, 0.022f, 0.055f, 0.055f, col, 0xFFFFFFFF, 0.98f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.27f, 0.08f, 0.02f, 0.035f, 0.065f,
                    side * 0.31f, 0.30f, -0.14f, 0.012f, 0.022f, 0xFFFACC15, col, 0.99f);
            }
        } else if ("M\u0169 La M\u00e3".equals(style)) {
            // Lunar Spartan Helmet: Golden crown band, brow guard, cheek plates, & curved horsehair plume
            GlStateManager.translate(0.0f, 0.48f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.04f, 0.0f, 0.55f, 0.14f, 0.55f, col, 0.98f);
            VoxelRenderer3D.drawShadedBox(0.0f, -0.05f, 0.275f, 0.055f, 0.12f, 0.035f, dark, 0.98f); // Nose guard
            // Spine comb & curved multi-segment red horsehair crest
            VoxelRenderer3D.drawShadedBox(0.0f, 0.13f, -0.02f, 0.06f, 0.07f, 0.52f, dark, 0.99f);
            for (int c = 0; c < 7; c++) {
                float z = 0.22f - c * 0.085f;
                float archY = 0.22f + fastSin((c / 6.0) * Math.PI) * 0.09f;
                int plumeCol = (c % 2 == 0) ? 0xFFDC2626 : 0xFFEF4444;
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.14f, z, 0.075f, 0.085f, 0.0f, archY, z - 0.02f, 0.095f, 0.08f, 0xFF991B1B, plumeCol, 0.98f);
            }
        } else if ("V\u01b0\u01a1ng Mi\u1ec7n".equals(style)) {
            // 8-Point Royal Golden Crown with alternating 3D faceted jewels
            GlStateManager.translate(0.0f, 0.51f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.025f, 0.245f, 0.50f, 0.07f, 0.045f, col, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.025f, -0.245f, 0.50f, 0.07f, 0.045f, col, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.245f, 0.025f, 0.0f, 0.045f, 0.07f, 0.50f, col, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.245f, 0.025f, 0.0f, 0.045f, 0.07f, 0.50f, col, 0.99f);
            int[] gems = new int[] { 0xFFEF4444, 0xFF38BDF8, 0xFF10B981, 0xFFA855F7 };
            for (int i = 0; i < 4; i++) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(i * 90.0f, 0.0f, 1.0f, 0.0f);
                // Center spire & corner spire
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.06f, 0.245f, 0.09f, 0.045f, 0.0f, 0.18f, 0.245f, 0.02f, 0.02f, col, light, 0.99f);
                VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.08f, 0.265f, 0.032f, 0.042f, 0.022f, gems[i], 0xFFFFFFFF, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(0.18f, 0.06f, 0.245f, 0.07f, 0.04f, 0.18f, 0.14f, 0.245f, 0.018f, 0.018f, col, light, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(-0.18f, 0.06f, 0.245f, 0.07f, 0.04f, -0.18f, 0.14f, 0.245f, 0.018f, 0.018f, col, light, 0.99f);
                GlStateManager.popMatrix();
            }
        } else if ("V\u01b0\u01a1ng Mi\u1ec7n Tinh V\u00e2n".equals(style)) {
            // Nebula Starlight Diadem + 3 Orbiting Star Crystals
            GlStateManager.translate(0.0f, 0.50f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.02f, 0.25f, 0.50f, 0.055f, 0.04f, 0xFFFACC15, 0.99f);
            for (int i = -1; i <= 1; i++) {
                float bob = fastSin(time * 4.2 + i) * 0.02f;
                float h = (i == 0) ? 0.16f : 0.10f;
                int cGem = (i == 0) ? 0xFF76F7FF : 0xFFC084FC;
                VoxelRenderer3D.drawOctahedronCrystal(i * 0.15f, h + bob, 0.25f, 0.042f, 0.068f, 0.032f, cGem, 0xFFFFFFFF, 0.99f);
            }
        } else if ("M\u1eb7t N\u1ea1 Anh \u0110\u00e0o".equals(style)) {
            // Sakura Blossom Wreath Crown + Golden Kanzashi Hairpin
            GlStateManager.translate(0.0f, 0.49f, 0.0f);
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(i * 45.0);
                float fx = fastCos(ang) * 0.26f;
                float fz = fastSin(ang) * 0.26f;
                int fCol = (i % 2 == 0) ? 0xFFF472B6 : 0xFFFBCFE8;
                VoxelRenderer3D.drawShadedBox(fx, 0.03f, fz, 0.095f, 0.065f, 0.095f, fCol, 0.99f);
                VoxelRenderer3D.drawOctahedronCrystal(fx * 1.06f, 0.045f, fz * 1.06f, 0.022f, 0.022f, 0.022f, 0xFFFACC15, 0xFFFFFFFF, 0.99f);
            }
            VoxelRenderer3D.drawTaperedBeamX(0.18f, 0.06f, -0.05f, 0.024f, 0.024f, 0.38f, 0.14f, -0.12f, 0.008f, 0.008f, 0xFFFACC15, 0xFFFFF7AE, 0.99f);
        } else if ("V\u01b0\u01a1ng Mi\u1ec7n B\u0103ng V\u01b0\u01a1ng".equals(style)) {
            // Ice King 5-Spire Glacier Frost Crown
            GlStateManager.translate(0.0f, 0.50f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.02f, 0.0f, 0.53f, 0.06f, 0.53f, 0xFFE2E8F0, 0.98f);
            for (int i = -2; i <= 2; i++) {
                float spireH = 0.26f - Math.abs(i) * 0.045f;
                VoxelRenderer3D.drawTaperedBeamY(i * 0.105f, 0.04f, 0.255f, 0.068f, 0.048f,
                    i * 0.115f, spireH, 0.27f, 0.010f, 0.010f, 0xFF0284C7, 0xFFF0F9FF, 0.98f);
            }
        } else if ("S\u1eebng Huy\u1ebft Nguy\u1ec7t".equals(style)) {
            // Obsidian-Crimson Archfiend Horns cradling a floating Blood Moon Crescent
            GlStateManager.translate(0.0f, 0.48f, 0.04f);
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawTaperedBeamY(side * 0.18f, 0.0f, 0.0f, 0.095f, 0.095f,
                    side * 0.24f, 0.18f, -0.05f, 0.062f, 0.062f, 0xFF18181B, 0xFF991B1B, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.24f, 0.17f, -0.05f, 0.062f, 0.062f,
                    side * 0.13f, 0.36f, -0.02f, 0.012f, 0.012f, 0xFFDC2626, 0xFFFF4D6D, 0.99f);
            }
            float pulse = fastSin(time * 4.0) * 0.018f;
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.28f + pulse, 0.02f, 0.055f, 0.075f, 0.032f, 0xFFEF4444, 0xFFFFFFFF, 0.99f);
        } else if ("Anten H\u1ed3 \u0110i\u1ec7p".equals(style)) {
            // Butterfly Fairy Tiara + 2 Delicate Bioluminescent Antennae
            GlStateManager.translate(0.0f, 0.49f, 0.04f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.01f, 0.22f, 0.42f, 0.042f, 0.035f, 0xFFFACC15, 0.99f);
            float sway = fastSin(time * 5.0) * 0.025f;
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawTaperedBeamY(side * 0.09f, 0.03f, 0.21f, 0.024f, 0.024f,
                    side * 0.18f + sway, 0.25f, 0.15f, 0.010f, 0.010f, 0xFF14B8A6, 0xFFC084FC, 0.99f);
                VoxelRenderer3D.drawOctahedronCrystal(side * 0.18f + sway, 0.27f, 0.15f, 0.028f, 0.028f, 0.028f, 0xFF5EEAD4, 0xFFFEF08A, 0.99f);
            }
        } else if ("Tai M\u00e8o".equals(style)) {
            GlStateManager.translate(0.0f, 0.50f, 0.02f);
            float twitch = (float) Math.pow(Math.max(0.0, fastSin(time * 2.2)), 8.0) * 12.0f;
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.165f, 0.0f, 0.0f);
                GlStateManager.rotate(side * (-8.0f - (side == 1 ? twitch : 0.0f)), 0.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, 0.15f, 0.08f, 0.0f, 0.19f, 0.0f, 0.03f, 0.035f, col, dark, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.01f, 0.022f, 0.09f, 0.045f, 0.0f, 0.15f, 0.015f, 0.018f, 0.02f, 0xFFF472B6, 0xFFFBCFE8, 0.99f);
                GlStateManager.popMatrix();
            }
        } else if ("S\u1eebng \u00c1c Qu\u1ef7".equals(style)) {
            // 3-segment curved demon horns
            GlStateManager.translate(0.0f, 0.47f, 0.06f);
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.17f, 0.0f, 0.0f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, 0.095f, 0.095f, side * 0.06f, 0.13f, -0.03f, 0.068f, 0.068f, dark, col, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.06f, 0.12f, -0.03f, 0.068f, 0.068f, side * 0.10f, 0.24f, -0.09f, 0.042f, 0.042f, col, light, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.10f, 0.23f, -0.09f, 0.042f, 0.042f, side * 0.07f, 0.34f, -0.04f, 0.010f, 0.010f, light, 0xFFFFFFFF, 0.99f);
                GlStateManager.popMatrix();
            }
        } else if ("M\u0169 Phi H\u00e0nh Gia".equals(style)) {
            GlStateManager.translate(0.0f, 0.25f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.58f, 0.56f, 0.58f, 0xFFF8FAFC, 0.38f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.02f, 0.295f, 0.46f, 0.34f, 0.025f, 0xFF38BDF8, 0.52f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.27f, 0.0f, 0.60f, 0.06f, 0.60f, col, 0.96f);
            VoxelRenderer3D.drawShadedBox(0.0f, -0.26f, 0.0f, 0.60f, 0.06f, 0.60f, col, 0.96f);
        } else { // Băng Đô (Ninja Bandana with wind-fluttering ribbon tails)
            GlStateManager.translate(0.0f, 0.35f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.256f, 0.525f, 0.10f, 0.032f, col, 0.98f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, -0.256f, 0.525f, 0.10f, 0.032f, col, 0.98f);
            VoxelRenderer3D.drawShadedBox(0.256f, 0.0f, 0.0f, 0.032f, 0.10f, 0.525f, col, 0.98f);
            VoxelRenderer3D.drawShadedBox(-0.256f, 0.0f, 0.0f, 0.032f, 0.10f, 0.525f, col, 0.98f);
            // Knot + 2 multi-segment fluttering ribbon tails
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, -0.28f, 0.09f, 0.09f, 0.05f, dark, 0.99f);
            for (int side = -1; side <= 1; side += 2) {
                float w1 = fastSin(time * 6.0 + side) * (0.04f + moveSpeed * 0.04f);
                float w2 = fastSin(time * 6.0 - 0.9 + side) * (0.07f + moveSpeed * 0.06f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.035f, -0.02f, -0.28f, 0.065f, 0.022f,
                    side * 0.07f + w1, -0.17f, -0.34f - moveSpeed * 0.06f, 0.055f, 0.018f, col, light, 0.96f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.07f + w1, -0.17f, -0.34f - moveSpeed * 0.06f, 0.055f, 0.018f,
                    side * 0.11f + w2, -0.34f, -0.42f - moveSpeed * 0.12f, 0.022f, 0.012f, light, dark, 0.94f);
            }
        }
        GlStateManager.popMatrix();
    }

    private static void renderPet(PetCosmeticModule mod, float sneakY, double time) {
        int col = mod.chroma.isEnabled() ? RenderUtil.getChromaColor(0L) : mod.color.getArgb();
        int dark = VoxelRenderer3D.shade(col, 0.58f);
        int light = VoxelRenderer3D.shade(col, 1.22f);
        float s = mod.scale.getFloat();
        String style = mod.style.getValue();

        float bob = fastSin(time * 3.1) * 0.075f;
        float swayX = fastCos(time * 1.7) * 0.04f;
        float bankZ = fastSin(time * 1.7) * 6.5f;

        GlStateManager.pushMatrix();
        GlStateManager.translate(-0.64f + swayX, 1.46f + sneakY + bob, -0.08f);
        GlStateManager.scale(s, s, s);
        GlStateManager.rotate(fastSin(time * 1.6) * 12.0f, 0.0f, 1.0f, 0.0f);
        GlStateManager.rotate(bankZ, 0.0f, 0.0f, 1.0f);

        if ("Ti\u1ec3u Thanh Long".equals(style)) {
            // 3. THÚ CƯNG: Tiểu Thanh Long (Eastern Azure Dragon Pet riding on Fluffy Clouds)
            // Palette: #0B4F6C, #19A7CE, #76F7FF, #F4B41A, #E8F9FD / #9AC8CD
            int cJadeDark = 0xFF0B4F6C;
            int cCyanMid = 0xFF19A7CE;
            int cEmissive = 0xFF76F7FF;
            int cGold = 0xFFF4B41A;
            int cCloud = 0xFFE8F9FD;
            int cCloudSh = 0xFF9AC8CD;

            // Periodic eye blink every 3.6 seconds (closed for 0.15s)
            boolean blinking = ((time % 3.6) > 3.45);
            float jawOpen = (float) Math.pow(Math.max(0.0, fastSin(time * 2.2)), 4.0) * 14.0f;

            // A. cloud_base (Multi-puff white & ice-jade clouds floating beneath the dragon)
            float cloudBob = fastSin(time * 3.2) * 0.02f;
            VoxelRenderer3D.drawShadedBox(0.0f, -0.11f + cloudBob, 0.08f, 0.22f, 0.085f, 0.22f, cCloud, 0.94f);
            VoxelRenderer3D.drawShadedBox(-0.08f, -0.13f + cloudBob, 0.02f, 0.16f, 0.065f, 0.16f, cCloudSh, 0.92f);
            VoxelRenderer3D.drawShadedBox(0.07f, -0.12f - cloudBob, -0.18f, 0.18f, 0.075f, 0.18f, cCloud, 0.94f);
            VoxelRenderer3D.drawShadedBox(-0.05f, -0.14f - cloudBob, -0.26f, 0.14f, 0.06f, 0.14f, cCloudSh, 0.90f);

            // B. Head, Snout, Golden Deer Antlers, Golden Mane & Flowing Whiskers
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, 0.08f, 0.16f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.02f, 0.0f, 0.16f, 0.13f, 0.16f, cCyanMid, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.085f, 0.01f, 0.17f, 0.035f, 0.13f, cJadeDark, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.005f, 0.115f, 0.115f, 0.07f, 0.105f, cCyanMid, 0.99f);
            // Eyes (blink every 3.6s)
            int eyeCol = blinking ? cJadeDark : cGold;
            float eyeH = blinking ? 0.010f : 0.036f;
            VoxelRenderer3D.drawShadedBox(-0.06f, 0.035f, 0.08f, 0.038f, eyeH, 0.022f, eyeCol, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.06f, 0.035f, 0.08f, 0.038f, eyeH, 0.022f, eyeCol, 0.99f);
            // Golden Mane around back of head + Deer Antlers + Flowing Whiskers
            for (int side = -1; side <= 1; side += 2) {
                float wWave = fastSin(time * 6.0 + side) * 0.04f;
                // Long flowing golden whisker
                VoxelRenderer3D.drawTaperedBeamX(side * 0.055f, -0.005f, 0.145f, 0.020f, 0.020f,
                    side * (0.17f + wWave), -0.06f, 0.07f, 0.006f, 0.006f, cGold, 0xFFFFF7AE, 0.99f);
                // 2-Branched Golden Deer Antlers
                VoxelRenderer3D.drawTaperedBeamY(side * 0.052f, 0.08f, -0.02f, 0.042f, 0.042f,
                    side * 0.09f, 0.20f, -0.10f, 0.024f, 0.024f, 0xFF9A6300, cGold, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.09f, 0.19f, -0.10f, 0.024f, 0.024f,
                    side * 0.075f, 0.28f, -0.16f, 0.008f, 0.008f, cGold, 0xFFFFF7AE, 0.99f);
                // Golden head mane tufts
                VoxelRenderer3D.drawTaperedBeamX(side * 0.075f, 0.02f, -0.04f, 0.045f, 0.045f,
                    side * 0.145f, 0.05f, -0.11f, 0.012f, 0.012f, cGold, 0xFFFFF7AE, 0.99f);
            }
            // Lower jaw
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, -0.032f, 0.06f);
            GlStateManager.rotate(jawOpen, 1.0f, 0.0f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.045f, 0.095f, 0.032f, 0.095f, cJadeDark, 0.99f);
            GlStateManager.popMatrix();
            GlStateManager.popMatrix();

            // C. 7-Segment Undulating S-Curve Serpentine Body, 4 Clawed Legs, Golden Dorsal Mane & Tail Tuft
            float prevX = 0.0f, prevY = 0.03f, prevZ = 0.09f;
            int bodySegs = 7;
            for (int seg = 1; seg <= bodySegs; seg++) {
                float t = seg / (float) bodySegs;
                float curZ = 0.09f - seg * 0.072f;
                float curX = fastSin(time * 5.2 - seg * 0.72) * (0.024f + t * 0.065f);
                float curY = 0.03f + fastCos(time * 4.4 - seg * 0.65) * (0.022f + t * 0.038f);
                float w0 = 0.145f * (1.0f - (seg - 1) / (float) bodySegs * 0.68f);
                float w1 = 0.145f * (1.0f - t * 0.68f);

                int c0 = (seg % 2 == 0) ? cCyanMid : cJadeDark;
                int c1 = (seg % 2 == 0) ? cJadeDark : cCyanMid;
                VoxelRenderer3D.drawTaperedBeamY(prevX, prevY, prevZ, w0, w0 * 0.92f, curX, curY, curZ, w1, w1 * 0.92f, c0, c1, 0.99f);

                float mx = (prevX + curX) * 0.5f;
                float my = (prevY + curY) * 0.5f;
                float mz = (prevZ + curZ) * 0.5f;
                // Golden underbelly scales (#F4B41A) & Dorsal Golden Mane Fin
                VoxelRenderer3D.drawShadedBox(mx, my - w0 * 0.44f, mz, w0 * 0.76f, w0 * 0.18f, 0.058f, cGold, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(mx, my + w0 * 0.42f, mz, w0 * 0.32f, 0.042f,
                    mx, my + w0 * 0.42f + 0.055f * (1.0f - t * 0.35f), mz - 0.025f, 0.010f, 0.012f, cGold, 0xFFFFF7AE, 0.99f);

                // 4 Clawed Eastern Dragon Legs on segments 2 (front legs) and 5 (hind legs)
                if (seg == 2 || seg == 5) {
                    for (int side = -1; side <= 1; side += 2) {
                        VoxelRenderer3D.drawTaperedBeamY(mx + side * w0 * 0.48f, my - 0.02f, mz, 0.042f, 0.042f,
                            mx + side * (w0 * 0.48f + 0.045f), my - 0.095f, mz + 0.015f, 0.024f, 0.024f, cJadeDark, cGold, 0.99f);
                    }
                }
                // Flowing Golden Tail Mane Tuft at final segment
                if (seg == bodySegs) {
                    VoxelRenderer3D.drawTaperedBeamY(curX, curY, curZ, 0.055f, 0.055f,
                        curX * 1.3f, curY + 0.04f, curZ - 0.11f, 0.012f, 0.012f, cGold, 0xFFFFF7AE, 0.99f);
                }
                prevX = curX;
                prevY = curY;
                prevZ = curZ;
            }
        } else if ("H\u1ed3 Ly Con".equals(style)) {
            // 3D Floating Baby Kitsune Fox Spirit Companion with 3 Wagging Tails & Twitching Fox Ears
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.16f, 0.14f, 0.22f, 0xFFFFF5F8, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.08f, 0.13f, 0.15f, 0.14f, 0.14f, 0xFFFFF5F8, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.05f, 0.22f, 0.09f, 0.07f, 0.08f, 0xFFFFF5F8, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.045f, 0.09f, 0.205f, 0.032f, 0.032f, 0.015f, col, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.045f, 0.09f, 0.205f, 0.032f, 0.032f, 0.015f, col, 0.99f);
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawTaperedBeamY(side * 0.055f, 0.15f, 0.12f, 0.055f, 0.04f,
                    side * 0.08f, 0.26f, 0.11f, 0.012f, 0.012f, 0xFFFFF5F8, col, 0.99f);
            }
            for (int t = -1; t <= 1; t++) {
                float wag = fastSin(time * 5.8 + t * 0.9) * 0.055f;
                VoxelRenderer3D.drawTaperedBeamY(t * 0.04f, 0.02f, -0.10f, 0.075f, 0.075f,
                    t * 0.12f + wag, 0.08f, -0.32f, 0.022f, 0.022f, col, 0xFFFFFFFF, 0.98f);
            }
        } else if ("Ti\u1ec3u Thi\u00ean Th\u1ea7n".equals(style)) {
            // 3D Winged Seraphim Spirit Cherub with Mini Golden Halo & 4 Feathered Wings
            float wingFlap = fastSin(time * 10.5) * 32.0f;
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.06f, 0.0f, 0.11f, 0.13f, 0.11f, 0xFFFFFBEB, 0xFFFACC15, 0.98f);
            VoxelRenderer3D.drawRing3D(0.11f, 0.018f, 0xFFFACC15, 0.96f);
            for (int side = -1; side <= 1; side += 2) {
                for (int tier = 0; tier < 2; tier++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(side * 0.07f, 0.08f - tier * 0.06f, -0.02f);
                    GlStateManager.rotate(side * (wingFlap - tier * 14.0f), 0.0f, 0.0f, 1.0f);
                    VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.0f, 0.0f, 0.04f, 0.09f,
                        side * (0.24f - tier * 0.05f), 0.06f, -0.03f, 0.012f, 0.03f, 0xFFFFFFFF, 0xFFFACC15, 0.96f);
                    GlStateManager.popMatrix();
                }
            }
        } else if ("C\u00e1o Ng\u00e2n H\u00e0".equals(style)) {
            // Lunar Store Galaxy Fox: Starlight indigo fox with 3 glowing cyan-violet nebula tails
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.16f, 0.14f, 0.22f, 0xFF2E1065, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.08f, 0.13f, 0.15f, 0.14f, 0.14f, 0xFF4C1D95, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.05f, 0.22f, 0.085f, 0.065f, 0.08f, 0xFF7C3AED, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.045f, 0.09f, 0.205f, 0.034f, 0.032f, 0.016f, 0xFF76F7FF, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.045f, 0.09f, 0.205f, 0.034f, 0.032f, 0.016f, 0xFF76F7FF, 0.99f);
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawTaperedBeamY(side * 0.055f, 0.15f, 0.12f, 0.055f, 0.04f,
                    side * 0.085f, 0.27f, 0.10f, 0.012f, 0.012f, 0xFF4C1D95, 0xFF76F7FF, 0.99f);
            }
            for (int t = -1; t <= 1; t++) {
                float wag = fastSin(time * 5.8 + t * 0.9) * 0.055f;
                VoxelRenderer3D.drawTaperedBeamY(t * 0.04f, 0.02f, -0.10f, 0.075f, 0.075f,
                    t * 0.13f + wag, 0.09f, -0.34f, 0.020f, 0.020f, 0xFF7C3AED, 0xFF76F7FF, 0.98f);
            }
        } else if ("Tinh Linh Sakura".equals(style)) {
            // Floating Cherry Blossom Mochi Spirit wearing a 5-petal Sakura Flower Hat
            VoxelRenderer3D.drawShadedBox(0.0f, 0.05f, 0.0f, 0.22f, 0.20f, 0.22f, 0xFFFFF1F2, 0.97f);
            VoxelRenderer3D.drawShadedBox(-0.05f, 0.06f, 0.112f, 0.032f, 0.036f, 0.015f, 0xFF831843, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.05f, 0.06f, 0.112f, 0.032f, 0.036f, 0.015f, 0xFF831843, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.075f, 0.03f, 0.112f, 0.034f, 0.018f, 0.012f, 0xFFF472B6, 0.95f);
            VoxelRenderer3D.drawShadedBox(0.075f, 0.03f, 0.112f, 0.034f, 0.018f, 0.012f, 0xFFF472B6, 0.95f);
            for (int p = 0; p < 5; p++) {
                double ang = Math.toRadians(p * 72.0 + time * 40.0);
                VoxelRenderer3D.drawShadedBox(fastCos(ang) * 0.09f, 0.165f, fastSin(ang) * 0.09f,
                    0.075f, 0.026f, 0.075f, 0xFFF472B6, 0.99f);
            }
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.185f, 0.0f, 0.028f, 0.028f, 0.028f, 0xFFFACC15, 0xFFFFFFFF, 0.99f);
        } else if ("B\u0103ng Long Con".equals(style)) {
            // Frost Wyvern Companion with faceted glacier crystal wings
            float flap = fastSin(time * 9.5) * 34.0f;
            VoxelRenderer3D.drawShadedBox(0.0f, 0.04f, 0.12f, 0.15f, 0.12f, 0.16f, 0xFF0284C7, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.05f, 0.06f, 0.195f, 0.034f, 0.032f, 0.018f, 0xFFF0F9FF, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.05f, 0.06f, 0.195f, 0.034f, 0.032f, 0.018f, 0xFFF0F9FF, 0.99f);
            VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.02f, 0.04f, 0.13f, 0.13f,
                fastSin(time * 5.2) * 0.06f, -0.02f, -0.32f, 0.022f, 0.022f, 0xFF0369A1, 0xFF7DD3FC, 0.98f);
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.075f, 0.06f, 0.04f);
                GlStateManager.rotate(side * flap, 0.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.0f, 0.0f, 0.035f, 0.12f, side * 0.26f, 0.05f, -0.03f, 0.012f, 0.045f, 0xFF38BDF8, 0xFFF0F9FF, 0.96f);
                GlStateManager.popMatrix();
            }
        } else if ("D\u01a1i Huy\u1ebft Nguy\u1ec7t".equals(style)) {
            // Blood Moon Vampire Bat Companion
            float flap = fastSin(time * 12.5) * 38.0f;
            VoxelRenderer3D.drawShadedBox(0.0f, 0.04f, 0.0f, 0.14f, 0.14f, 0.16f, 0xFF18181B, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.04f, 0.05f, 0.082f, 0.032f, 0.028f, 0.015f, 0xFFEF4444, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.04f, 0.05f, 0.082f, 0.032f, 0.028f, 0.015f, 0xFFEF4444, 0.99f);
            for (int side = -1; side <= 1; side += 2) {
                VoxelRenderer3D.drawTaperedBeamY(side * 0.045f, 0.11f, 0.03f, 0.04f, 0.03f, side * 0.065f, 0.21f, 0.02f, 0.010f, 0.010f, 0xFF18181B, 0xFFEF4444, 0.99f);
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.07f, 0.05f, 0.0f);
                GlStateManager.rotate(side * flap, 0.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.0f, 0.0f, 0.025f, 0.14f, side * 0.26f, 0.04f, -0.02f, 0.010f, 0.06f, 0xFF7F1D1D, 0xFFEF4444, 0.97f);
                GlStateManager.popMatrix();
            }
        } else if ("B\u01b0\u1edbm Tinh Linh".equals(style)) {
            // Monarch Fairy 4-Wing Bioluminescent Butterfly Pet
            float flap = fastSin(time * 14.0) * 42.0f;
            VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.08f, 0.10f, 0.045f, 0.045f, 0.0f, -0.04f, -0.12f, 0.025f, 0.025f, 0xFFFACC15, 0xFF0F766E, 0.99f);
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(side * flap, 0.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.05f, 0.04f, 0.022f, 0.16f, side * 0.25f, 0.08f, 0.02f, 0.012f, 0.11f, 0xFF2DD4BF, 0xFFC084FC, 0.96f);
                VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.01f, -0.06f, 0.018f, 0.11f, side * 0.17f, -0.02f, -0.09f, 0.010f, 0.065f, 0xFF38BDF8, 0xFFFEF08A, 0.95f);
                GlStateManager.popMatrix();
            }
        } else if ("H\u1ed3n Ma".equals(style)) {
            // Floating Soul Phantom with glowing eyes, halo ring, & waving bottom wisps
            VoxelRenderer3D.drawShadedBox(0.0f, 0.08f, 0.0f, 0.25f, 0.26f, 0.25f, 0xFFF8FAFC, 0.92f);
            VoxelRenderer3D.drawShadedBox(-0.055f, 0.09f, 0.128f, 0.048f, 0.058f, 0.02f, 0xFF0F172A, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.055f, 0.09f, 0.128f, 0.048f, 0.058f, 0.02f, 0xFF0F172A, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.055f, 0.09f, 0.134f, 0.022f, 0.022f, 0.015f, col, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.055f, 0.09f, 0.134f, 0.022f, 0.022f, 0.015f, col, 0.99f);
            for (int t = -1; t <= 1; t++) {
                float w = fastSin(time * 5.5 + t * 1.2) * 0.035f;
                VoxelRenderer3D.drawTaperedBeamY(t * 0.075f, -0.05f, 0.0f, 0.065f, 0.065f,
                    t * 0.08f + w, -0.19f, -0.03f, 0.018f, 0.018f, 0xFFF8FAFC, col, 0.85f);
            }
        } else if ("Drone Cyber".equals(style)) {
            float spin = (float) ((time * 540.0) % 360.0);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.22f, 0.15f, 0.24f, 0xFF1E293B, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.125f, 0.14f, 0.065f, 0.022f, col, 0.99f);
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, -0.10f, 0.0f, 0.04f, 0.04f, 0.04f, light, 0xFFFFFFFF, 0.95f);
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(sx * 0.15f, 0.08f, sz * 0.15f);
                    GlStateManager.rotate(spin * sx, 0.0f, 1.0f, 0.0f);
                    VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.16f, 0.012f, 0.026f, light, 0.92f);
                    VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.026f, 0.012f, 0.16f, light, 0.92f);
                    GlStateManager.popMatrix();
                }
            }
        } else if ("Kh\u1ed1i Companion".equals(style)) {
            // Lunar Cute Mini-Astronaut Pet (matches Image 4 "Pets" Astronaut!)
            float swing = fastSin(time * 4.2) * 22.0f;
            // Helmet & dark glass visor
            VoxelRenderer3D.drawShadedBox(0.0f, 0.14f, 0.0f, 0.22f, 0.20f, 0.22f, 0xFFF8FAFC, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.14f, 0.105f, 0.16f, 0.12f, 0.025f, 0xFF1E293B, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.04f, 0.15f, 0.118f, 0.03f, 0.03f, 0.015f, col, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.04f, 0.15f, 0.118f, 0.03f, 0.03f, 0.015f, col, 0.99f);
            // Suit torso & oxygen pack
            VoxelRenderer3D.drawShadedBox(0.0f, -0.02f, 0.0f, 0.16f, 0.15f, 0.12f, 0xFFF8FAFC, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, -0.01f, -0.08f, 0.13f, 0.13f, 0.06f, col, 0.99f);
            // Swinging arms & legs
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.11f, 0.03f, 0.0f);
                GlStateManager.rotate(side * swing, 1.0f, 0.0f, 0.0f);
                VoxelRenderer3D.drawShadedBox(0.0f, -0.05f, 0.0f, 0.055f, 0.12f, 0.055f, col, 0.99f);
                GlStateManager.popMatrix();

                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.045f, -0.10f, 0.0f);
                GlStateManager.rotate(-side * swing, 1.0f, 0.0f, 0.0f);
                VoxelRenderer3D.drawShadedBox(0.0f, -0.05f, 0.0f, 0.06f, 0.11f, 0.06f, 0xFFE2E8F0, 0.99f);
                GlStateManager.popMatrix();
            }
        } else { // Rồng Con (Articulated 7-Segment Serpentine Shenron / Winged Dragon Companion)
            float wingFlap = fastSin(time * 9.2) * 34.0f;
            float wingTipFlap = fastSin(time * 9.2 - 0.7) * 24.0f;
            float jawOpen = (float) Math.pow(Math.max(0.0, fastSin(time * 2.4)), 4.0) * 18.0f;

            // 1. Sculpted Horned Dragon Head + Moving Lower Jaw + Flowing Whiskers + Branched Golden Horns
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, 0.08f, 0.16f);
            // Upper skull & brow ridges
            VoxelRenderer3D.drawShadedBox(0.0f, 0.02f, 0.0f, 0.155f, 0.125f, 0.155f, col, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.085f, 0.02f, 0.165f, 0.032f, 0.12f, dark, 0.99f);
            // Upper snout & nostrils
            VoxelRenderer3D.drawShadedBox(0.0f, 0.005f, 0.11f, 0.11f, 0.068f, 0.10f, light, 0.99f);
            VoxelRenderer3D.drawShadedBox(-0.028f, 0.042f, 0.145f, 0.022f, 0.018f, 0.022f, dark, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.028f, 0.042f, 0.145f, 0.022f, 0.018f, 0.022f, dark, 0.99f);
            // Glowing golden dragon eyes
            VoxelRenderer3D.drawShadedBox(-0.058f, 0.035f, 0.078f, 0.038f, 0.034f, 0.022f, 0xFFFACC15, 0.99f);
            VoxelRenderer3D.drawShadedBox(0.058f, 0.035f, 0.078f, 0.038f, 0.034f, 0.022f, 0xFFFACC15, 0.99f);
            // Flowing golden dragon whiskers (Râu Rồng)
            for (int side = -1; side <= 1; side += 2) {
                float wWave = fastSin(time * 6.2 + side) * 0.035f;
                VoxelRenderer3D.drawTaperedBeamX(side * 0.052f, -0.005f, 0.14f, 0.018f, 0.018f,
                    side * (0.14f + wWave), -0.05f, 0.08f, 0.006f, 0.006f, 0xFFFACC15, 0xFFFFF7AE, 0.98f);
                // 2-segment branched golden dragon horns + cheek spikes
                VoxelRenderer3D.drawTaperedBeamY(side * 0.052f, 0.08f, -0.02f, 0.042f, 0.042f,
                    side * 0.085f, 0.18f, -0.09f, 0.026f, 0.026f, 0xFFFACC15, 0xFFEAB308, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(side * 0.085f, 0.175f, -0.09f, 0.026f, 0.026f,
                    side * 0.07f, 0.27f, -0.15f, 0.008f, 0.008f, 0xFFEAB308, 0xFFFFFFFF, 0.99f);
                VoxelRenderer3D.drawTaperedBeamX(side * 0.075f, 0.0f, -0.02f, 0.028f, 0.028f,
                    side * 0.135f, 0.02f, -0.08f, 0.008f, 0.008f, 0xFFFACC15, 0xFFFFFFFF, 0.99f);
            }
            // Articulated lower jaw & periodic dragon breath ember
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, -0.032f, 0.06f);
            GlStateManager.rotate(jawOpen, 1.0f, 0.0f, 0.0f);
            VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.045f, 0.092f, 0.032f, 0.095f, dark, 0.99f);
            GlStateManager.popMatrix();

            // Orbiting Long Châu Dragon Pearl in front of the Baby Dragon
            float pearlPulse = fastSin(time * 5.0) * 0.02f;
            VoxelRenderer3D.drawOctahedronCrystal(0.0f, -0.02f + pearlPulse, 0.27f, 0.032f, 0.032f, 0.032f, 0xFFFACC15, 0xFFFFFFFF, 0.96f);
            GlStateManager.popMatrix();

            // 2. 2-Joint Articulated Webbed Dragon Wings on shoulder segment
            for (int side = -1; side <= 1; side += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(side * 0.085f, 0.055f, 0.03f);
                GlStateManager.rotate(side * wingFlap, 0.0f, 0.0f, 1.0f);
                // Inner wing bone & membrane
                VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.0f, 0.0f, 0.032f, 0.032f, side * 0.18f, 0.05f, -0.02f, 0.024f, 0.024f, 0xFF18181B, 0xFFFACC15, 0.99f);
                VoxelRenderer3D.drawMembraneQuad3D(
                    0.0f, 0.0f, 0.0f,
                    side * 0.18f, 0.05f, -0.02f,
                    side * 0.15f, -0.09f, -0.08f,
                    0.0f, -0.06f, -0.10f,
                    0.010f, col, dark, 0.92f
                );
                // Outer wing hand joint & golden claw
                GlStateManager.translate(side * 0.18f, 0.05f, -0.02f);
                GlStateManager.rotate(side * wingTipFlap, 0.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawTaperedBeamY(0.0f, 0.0f, 0.0f, 0.022f, 0.022f, side * 0.03f, 0.07f, 0.01f, 0.006f, 0.006f, 0xFFFACC15, 0xFFFFFFFF, 0.99f);
                VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.0f, 0.0f, 0.024f, 0.024f, side * 0.18f, -0.03f, -0.03f, 0.008f, 0.008f, 0xFFFACC15, light, 0.99f);
                VoxelRenderer3D.drawMembraneQuad3D(
                    0.0f, 0.0f, 0.0f,
                    side * 0.18f, -0.03f, -0.03f,
                    side * 0.08f, -0.12f, -0.07f,
                    -side * 0.03f, -0.14f, -0.06f,
                    0.009f, light, dark, 0.90f
                );
                GlStateManager.popMatrix();
            }

            // 3. 7-Segment Undulating Serpentine Dragon Body & Tail with Dorsal Spine Fins
            float prevX = 0.0f, prevY = 0.02f, prevZ = 0.09f;
            int bodySegs = 7;
            for (int seg = 1; seg <= bodySegs; seg++) {
                float t = seg / (float) bodySegs;
                float curZ = 0.09f - seg * 0.068f;
                float curX = fastSin(time * 5.4 - seg * 0.65) * (0.018f + t * 0.055f);
                float curY = 0.02f - t * 0.04f + fastCos(time * 4.6 - seg * 0.55) * (0.014f + t * 0.032f);
                float w0 = 0.155f * (1.0f - (seg - 1) / (float) bodySegs * 0.72f);
                float w1 = 0.155f * (1.0f - t * 0.72f);

                int c0 = (seg % 2 == 0) ? col : dark;
                int c1 = (seg % 2 == 0) ? dark : col;
                VoxelRenderer3D.drawTaperedBeamY(prevX, prevY, prevZ, w0, w0 * 0.9f, curX, curY, curZ, w1, w1 * 0.9f, c0, c1, 0.99f);
                // Golden underbelly & dorsal spine fin
                float mx = (prevX + curX) * 0.5f;
                float my = (prevY + curY) * 0.5f;
                float mz = (prevZ + curZ) * 0.5f;
                VoxelRenderer3D.drawShadedBox(mx, my - w0 * 0.42f, mz, w0 * 0.75f, w0 * 0.18f, 0.055f, 0xFFFACC15, 0.99f);
                VoxelRenderer3D.drawTaperedBeamY(mx, my + w0 * 0.40f, mz, w0 * 0.28f, 0.038f,
                    mx, my + w0 * 0.40f + 0.048f * (1.0f - t * 0.4f), mz - 0.025f, 0.008f, 0.010f, 0xFFFACC15, 0xFFFFF7AE, 0.99f);

                if (seg == bodySegs) {
                    VoxelRenderer3D.drawOctahedronCrystal(curX, curY, curZ - 0.035f, 0.036f, 0.036f, 0.055f, 0xFFFACC15, light, 0.99f);
                }
                prevX = curX;
                prevY = curY;
                prevZ = curZ;
            }
        }
        GlStateManager.popMatrix();
    }

    private static void renderAura(AuraCosmeticModule mod, float sneakY, double time) {
        String style = mod.style.getValue();
        int col = mod.chroma.isEnabled() ? RenderUtil.getChromaColor(0L) : mod.color.getArgb();
        int light = VoxelRenderer3D.shade(col, 1.25f);
        float spin = (float) ((time * 95.0 * mod.spinSpeed.getValue()) % 360.0);

        GlStateManager.pushMatrix();
        if ("Long V\u01b0\u01a1ng Ph\u00e1p Tr\u1eadn".equals(style)) {
            // 5. HÀO QUANG: Long Vương Pháp Trận (Dragon Tide Magic Array - 3 Concentric Layers)
            // outer_ring: 0->360° in 8s (45 deg/s); inner_wave: 0->-360° in 6s (-60 deg/s); floating_particles: scale pulse 0.95->1.05
            int cJadeDark = 0xFF0B4F6C;
            int cCyanMid = 0xFF19A7CE;
            int cEmissive = 0xFF76F7FF;
            int cGold = 0xFFF4B41A;
            int cCloud = 0xFFE8F9FD;
            int cCloudSh = 0xFF9AC8CD;

            float outerRot = (float) ((time * 45.0 * mod.spinSpeed.getValue()) % 360.0);
            float innerRot = (float) (-(time * 60.0 * mod.spinSpeed.getValue()) % 360.0);
            float pulseScale = 1.0f + fastSin(time * 4.5) * 0.05f;

            GlStateManager.translate(0.0f, 0.05f + sneakY, 0.0f);

            // Layer 1: outer_ring (Golden Eastern Rune Circle + 8 Sculpted Fluffy White Cloud Clusters)
            GlStateManager.pushMatrix();
            GlStateManager.rotate(outerRot, 0.0f, 1.0f, 0.0f);
            VoxelRenderer3D.drawRing3D(0.84f, 0.038f, cGold, 0.88f);
            VoxelRenderer3D.drawRing3D(0.74f, 0.022f, cCyanMid, 0.78f);
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(i * 45.0);
                float cx = fastCos(ang) * 0.84f;
                float cz = fastSin(ang) * 0.84f;
                float cloudLift = fastSin(time * 3.0 + i) * 0.025f;
                // Fluffy white cloud cluster around perimeter
                VoxelRenderer3D.drawShadedBox(cx, 0.03f + cloudLift, cz, 0.16f, 0.065f, 0.16f, cCloud, 0.92f);
                VoxelRenderer3D.drawShadedBox(cx * 0.94f, 0.015f + cloudLift, cz * 0.94f, 0.12f, 0.05f, 0.12f, cCloudSh, 0.88f);
                // Golden Eastern Rune Pillar Marker between clouds
                double runeAng = Math.toRadians(i * 45.0 + 22.5);
                VoxelRenderer3D.drawShadedBox(fastCos(runeAng) * 0.79f, 0.012f, fastSin(runeAng) * 0.79f,
                    0.075f, 0.018f, 0.075f, cGold, 0.94f);
            }
            GlStateManager.popMatrix();

            // Layer 2: inner_wave (Counter-Rotating Tidal Vortex + Central Golden Dragon Seal + 4 Leaping 3D Ocean Wave Crests)
            GlStateManager.pushMatrix();
            GlStateManager.rotate(innerRot, 0.0f, 1.0f, 0.0f);
            VoxelRenderer3D.drawRing3D(0.58f, 0.055f, cJadeDark, 0.84f);
            VoxelRenderer3D.drawRing3D(0.42f, 0.042f, cGold, 0.90f);
            VoxelRenderer3D.drawRing3D(0.24f, 0.032f, cEmissive, 0.86f);
            // 4 Leaping 3D Curved Tidal Wave Crests (matching Video 00:00-00:08!)
            for (int w = 0; w < 4; w++) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(w * 90.0f, 0.0f, 1.0f, 0.0f);
                float waveH = 0.28f + fastSin(time * 4.8 + w * 1.57) * 0.06f;
                // Curved 3-stage wave crest rising from the ring and curling inward with white foam tip
                VoxelRenderer3D.drawTaperedBeamY(0.60f, 0.0f, 0.0f, 0.12f, 0.16f,
                    0.64f, waveH * 0.55f, 0.10f, 0.085f, 0.12f, cJadeDark, cCyanMid, 0.88f);
                VoxelRenderer3D.drawTaperedBeamY(0.64f, waveH * 0.52f, 0.10f, 0.085f, 0.12f,
                    0.54f, waveH, 0.22f, 0.052f, 0.075f, cCyanMid, cEmissive, 0.92f);
                VoxelRenderer3D.drawTaperedBeamY(0.54f, waveH * 0.96f, 0.22f, 0.055f, 0.075f,
                    0.44f, waveH * 0.84f, 0.28f, 0.022f, 0.028f, cCloud, 0xFFFFFFFF, 0.95f);
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();

            // Layer 3: floating_particles (Pulsing Emissive Water Pearls & Sea-Foam Voxels rising around the array)
            GlStateManager.pushMatrix();
            GlStateManager.scale(pulseScale, pulseScale, pulseScale);
            for (int p = 0; p < 10; p++) {
                double ang = Math.toRadians(p * 36.0 + outerRot * 1.3);
                float pr = 0.50f + (p % 3) * 0.14f;
                float px = fastCos(ang) * pr;
                float pz = fastSin(ang) * pr;
                float py = 0.08f + (float) (((time * 0.45 + p * 0.11) % 0.65));
                int pCol = (p % 2 == 0) ? cEmissive : cGold;
                VoxelRenderer3D.drawOctahedronCrystal(px, py, pz, 0.028f, 0.036f, 0.028f, pCol, cCloud, 0.92f);
            }
            GlStateManager.popMatrix();
        } else if ("Long Kh\u00ed".equals(style)) {
            // 24-Segment Coiling 3D Shenron Spirit Dragon Helix Aura + Ground Dragon Seal Ring
            GlStateManager.translate(0.0f, 0.06f + sneakY, 0.0f);

            // Ground Imperial Dragon Seal Ring
            GlStateManager.pushMatrix();
            GlStateManager.rotate(-spin * 0.6f, 0.0f, 1.0f, 0.0f);
            VoxelRenderer3D.drawRing3D(0.72f, 0.036f, 0xFFFACC15, 0.72f);
            VoxelRenderer3D.drawRing3D(0.56f, 0.024f, col, 0.65f);
            GlStateManager.popMatrix();

            // Coiling 24-segment 3D Spirit Dragon spiraling around the player
            int numSegs = 24;
            double baseAngle = Math.toRadians(spin * 1.8f);
            float radius = 0.66f;
            float prevX = 0.0f, prevY = 0.0f, prevZ = 0.0f;

            for (int i = 0; i < numSegs; i++) {
                float t = i / (float) (numSegs - 1);
                double ang = baseAngle - i * 0.26;
                float waveR = radius + fastSin(time * 4.2 - i * 0.4) * 0.055f;
                float cx = fastCos(ang) * waveR;
                float cz = fastSin(ang) * waveR;
                // Smooth vertical oscillation along a 1.35-block helix around the torso
                float cy = 0.25f + (1.0f - t) * 1.15f + fastSin(time * 3.0 - i * 0.35) * 0.14f;

                if (i == 0) {
                    // Sculpted Spirit Dragon Head facing along the helix tangent
                    float tangentYaw = (float) Math.toDegrees(-ang) + 15.0f;
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(cx, cy, cz);
                    GlStateManager.rotate(tangentYaw, 0.0f, 1.0f, 0.0f);
                    VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.15f, 0.13f, 0.16f, col, 0.96f);
                    VoxelRenderer3D.drawShadedBox(0.0f, -0.01f, 0.11f, 0.10f, 0.07f, 0.09f, light, 0.96f);
                    VoxelRenderer3D.drawShadedBox(-0.055f, 0.025f, 0.07f, 0.035f, 0.035f, 0.02f, 0xFFFACC15, 0.99f);
                    VoxelRenderer3D.drawShadedBox(0.055f, 0.025f, 0.07f, 0.035f, 0.035f, 0.02f, 0xFFFACC15, 0.99f);
                    // Golden Dragon Horns & Whiskers on Spirit Dragon Head
                    for (int side = -1; side <= 1; side += 2) {
                        VoxelRenderer3D.drawTaperedBeamY(side * 0.048f, 0.06f, -0.02f, 0.036f, 0.036f,
                            side * 0.08f, 0.19f, -0.10f, 0.010f, 0.010f, 0xFFFACC15, 0xFFFFFFFF, 0.98f);
                        VoxelRenderer3D.drawTaperedBeamX(side * 0.05f, -0.02f, 0.14f, 0.016f, 0.016f,
                            side * 0.15f, -0.06f, 0.07f, 0.006f, 0.006f, 0xFFFACC15, 0xFFFFF7AE, 0.95f);
                    }
                    GlStateManager.popMatrix();
                } else {
                    float w0 = 0.135f * (1.0f - (i - 1) / (float) numSegs * 0.72f);
                    float w1 = 0.135f * (1.0f - t * 0.72f);
                    int segCol0 = (i % 2 == 0) ? col : VoxelRenderer3D.shade(col, 0.72f);
                    int segCol1 = (i % 2 == 0) ? light : col;
                    VoxelRenderer3D.drawTaperedBeamY(prevX, prevY, prevZ, w0, w0, cx, cy, cz, w1, w1, segCol0, segCol1, 0.88f - t * 0.25f);
                    // Golden dorsal fin on every 2nd segment
                    if (i % 2 == 0 && i < numSegs - 2) {
                        VoxelRenderer3D.drawTaperedBeamY(cx, cy + w1 * 0.45f, cz, 0.028f, 0.028f,
                            cx * 1.08f, cy + w1 * 0.45f + 0.07f * (1.0f - t * 0.5f), cz * 1.08f, 0.008f, 0.008f,
                            0xFFFACC15, 0xFFFFFFFF, 0.92f);
                    }
                }
                prevX = cx;
                prevY = cy;
                prevZ = cz;
            }
        } else if ("Hoa Anh \u0110\u00e0o".equals(style)) {
            // Swirling 3D Sakura Petals + 4 Orbiting Kitsune Fox-Fire Spirit Lantern Orbs
            GlStateManager.translate(0.0f, 0.95f + sneakY, 0.0f);
            GlStateManager.rotate(spin, 0.0f, 1.0f, 0.0f);
            for (int i = 0; i < 12; i++) {
                double ang = Math.toRadians(i * 30.0);
                float fallY = 0.65f - (float) (((time * 0.48 + i * 0.12) % 1.35));
                float r = 0.56f + fastSin(time * 2.5 + i) * 0.10f;
                float px = fastCos(ang) * r;
                float pz = fastSin(ang) * r;
                GlStateManager.pushMatrix();
                GlStateManager.translate(px, fallY, pz);
                GlStateManager.rotate((float) (time * 140.0 + i * 45.0), 1.0f, 1.0f, 0.0f);
                VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.055f, 0.014f, 0.038f, (i % 2 == 0) ? 0xFFF9A8D4 : 0xFFFBCFE8, 0.92f);
                GlStateManager.popMatrix();
            }
            for (int f = 0; f < 4; f++) {
                double ang = Math.toRadians(f * 90.0 - spin * 1.6);
                float fx = fastCos(ang) * 0.68f;
                float fz = fastSin(ang) * 0.68f;
                float fy = fastSin(time * 3.4 + f * 1.57) * 0.24f;
                VoxelRenderer3D.drawOctahedronCrystal(fx, fy, fz, 0.052f, 0.078f, 0.052f, col, 0xFFFFFFFF, 0.90f);
            }
        } else if ("Tinh V\u00e2n Xo\u1eafn \u1ed0c".equals(style)) {
            // Spiral Multiverse Galaxy Aura: Dual spiral starlight arms + 2 ringed mini-planets
            GlStateManager.translate(0.0f, 0.12f + sneakY, 0.0f);
            GlStateManager.pushMatrix();
            GlStateManager.rotate(spin * 0.75f, 0.0f, 1.0f, 0.0f);
            VoxelRenderer3D.drawRing3D(0.76f, 0.028f, 0xFF7C3AED, 0.78f);
            for (int i = 0; i < 16; i++) {
                float r = 0.28f + (i % 8) * 0.075f;
                double ang = Math.toRadians((i >= 8 ? 180.0 : 0.0) + (i % 8) * 28.0);
                float sx = fastCos(ang) * r;
                float sz = fastSin(ang) * r;
                float sy = 0.05f + (i % 8) * 0.09f + fastSin(time * 3.5 + i) * 0.04f;
                int sCol = (i % 2 == 0) ? 0xFF76F7FF : 0xFFC084FC;
                VoxelRenderer3D.drawOctahedronCrystal(sx, sy, sz, 0.032f, 0.042f, 0.032f, sCol, 0xFFFFFFFF, 0.92f);
            }
            for (int p = -1; p <= 1; p += 2) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(p * 0.68f, 0.75f + fastSin(time * 2.8 + p) * 0.12f, 0.0f);
                VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.11f, 0.11f, 0.11f, p == 1 ? 0xFF38BDF8 : 0xFFA855F7, 0.96f);
                GlStateManager.rotate(24.0f, 1.0f, 0.0f, 1.0f);
                VoxelRenderer3D.drawRing3D(0.11f, 0.016f, 0xFFFACC15, 0.92f);
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();
        } else if ("B\u0103ng C\u1ef1c Quang".equals(style)) {
            // Lunar Store Ice Dragon Frost Vortex: Ground cryo rune ring + 8 rising 3D glacier crystal spires
            GlStateManager.translate(0.0f, 0.05f + sneakY, 0.0f);
            GlStateManager.rotate(spin * 0.65f, 0.0f, 1.0f, 0.0f);
            VoxelRenderer3D.drawRing3D(0.74f, 0.038f, 0xFF38BDF8, 0.84f);
            VoxelRenderer3D.drawRing3D(0.52f, 0.025f, 0xFFE0F2FE, 0.80f);
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(i * 45.0);
                float rx = fastCos(ang) * 0.70f;
                float rz = fastSin(ang) * 0.70f;
                float h = 0.32f + fastSin(time * 4.0 + i) * 0.10f;
                VoxelRenderer3D.drawTaperedBeamY(rx, 0.0f, rz, 0.095f, 0.095f,
                    rx * 1.06f, h, rz * 1.06f, 0.012f, 0.012f, 0xFF0284C7, 0xFFF0F9FF, 0.92f);
            }
        } else if ("Huy\u1ebft Nguy\u1ec7t Tr\u1eadn".equals(style)) {
            // Blood Moon Ritual Array: Dual crimson rings + 8 rising blood-obsidian soul crystals
            GlStateManager.translate(0.0f, 0.06f + sneakY, 0.0f);
            GlStateManager.rotate(-spin * 0.8f, 0.0f, 1.0f, 0.0f);
            VoxelRenderer3D.drawRing3D(0.76f, 0.036f, 0xFFDC2626, 0.86f);
            VoxelRenderer3D.drawRing3D(0.48f, 0.026f, 0xFF18181B, 0.90f);
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(i * 45.0);
                float cy = 0.14f + (float) (((time * 0.55 + i * 0.14) % 1.15));
                VoxelRenderer3D.drawOctahedronCrystal(fastCos(ang) * 0.66f, cy, fastSin(ang) * 0.66f,
                    0.048f, 0.085f, 0.048f, 0xFFEF4444, 0xFF18181B, 0.90f);
            }
        } else if ("V\u0169 \u0110i\u1ec7u H\u1ed3 \u0110i\u1ec7p".equals(style)) {
            // Lunar Store Butterfly Aura: 6 articulated 3D flapping butterflies spiraling around the player
            GlStateManager.translate(0.0f, 0.90f + sneakY, 0.0f);
            GlStateManager.rotate(spin * 0.9f, 0.0f, 1.0f, 0.0f);
            for (int i = 0; i < 6; i++) {
                double ang = Math.toRadians(i * 60.0);
                float by = fastSin(time * 3.2 + i * 1.1) * 0.42f;
                float flap = fastSin(time * 15.0 + i) * 38.0f;
                GlStateManager.pushMatrix();
                GlStateManager.translate(fastCos(ang) * 0.68f, by, fastSin(ang) * 0.68f);
                GlStateManager.rotate((float) (-i * 60.0), 0.0f, 1.0f, 0.0f);
                int wCol = (i % 2 == 0) ? 0xFF2DD4BF : 0xFFC084FC;
                for (int side = -1; side <= 1; side += 2) {
                    GlStateManager.pushMatrix();
                    GlStateManager.rotate(side * flap, 0.0f, 0.0f, 1.0f);
                    VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.0f, 0.0f, 0.015f, 0.095f, side * 0.13f, 0.03f, 0.0f, 0.008f, 0.055f, wCol, 0xFFFEF08A, 0.94f);
                    GlStateManager.popMatrix();
                }
                GlStateManager.popMatrix();
            }
        } else if ("\u0110\u1ea7u L\u00e2u".equals(style)) {
            // Lunar Skulls Aura: 4 sculpted 3D skulls (cranium + chattering jaw + glowing eye sockets + soul flame)
            GlStateManager.translate(0.0f, 1.05f + sneakY, 0.0f);
            GlStateManager.rotate(spin, 0.0f, 1.0f, 0.0f);
            for (int i = 0; i < 4; i++) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(i * 90.0f, 0.0f, 1.0f, 0.0f);
                float bob = fastSin(time * 3.2 + i * 1.57) * 0.15f;
                float jaw = (float) Math.abs(fastSin(time * 4.5 + i)) * 0.025f;
                GlStateManager.translate(0.70f, bob, 0.0f);
                GlStateManager.rotate(-25.0f, 0.0f, 1.0f, 0.0f);
                VoxelRenderer3D.drawShadedBox(0.0f, 0.02f, 0.0f, 0.16f, 0.14f, 0.16f, 0xFF1E293B, 0.97f);
                VoxelRenderer3D.drawShadedBox(0.0f, -0.06f - jaw, 0.02f, 0.11f, 0.045f, 0.11f, 0xFF0F172A, 0.97f);
                VoxelRenderer3D.drawShadedBox(-0.04f, 0.02f, 0.083f, 0.042f, 0.042f, 0.015f, col, 0.99f);
                VoxelRenderer3D.drawShadedBox(0.04f, 0.02f, 0.083f, 0.042f, 0.042f, 0.015f, col, 0.99f);
                VoxelRenderer3D.drawOctahedronCrystal(0.0f, 0.13f, -0.02f, 0.04f, 0.06f, 0.04f, col, 0xFFFFFFFF, 0.78f);
                GlStateManager.popMatrix();
            }
        } else if ("S\u00f3ng N\u01b0\u1edbc".equals(style)) {
            // Lunar Water Aura: Dual vortex rings + 12 leaping tapered wave crests & foam droplets
            GlStateManager.translate(0.0f, 0.06f, 0.0f);
            GlStateManager.pushMatrix();
            GlStateManager.rotate(spin, 0.0f, 1.0f, 0.0f);
            VoxelRenderer3D.drawRing3D(0.66f, 0.06f, 0xFF0284C7, 0.76f);
            VoxelRenderer3D.drawRing3D(0.52f, 0.045f, 0xFF38BDF8, 0.70f);
            for (int i = 0; i < 12; i++) {
                double ang = Math.toRadians(i * 30.0);
                float h = 0.22f + fastSin(time * 5.5 + i * 0.8) * 0.11f;
                float rx = fastCos(ang) * 0.59f;
                float rz = fastSin(ang) * 0.59f;
                VoxelRenderer3D.drawTaperedBeamY(rx, 0.0f, rz, 0.11f, 0.11f,
                    rx * 1.06f, h, rz * 1.06f, 0.025f, 0.025f, 0xFF0284C7, 0xFFE0F2FE, 0.78f);
            }
            GlStateManager.popMatrix();
        } else if ("\u0110\u00e1m M\u00e2y D\u01a1i".equals(style)) {
            // Lunar Bat Cloud: 6 articulated 3D bats with ears & 2-joint wings
            GlStateManager.translate(0.0f, 1.12f + sneakY, 0.0f);
            GlStateManager.rotate(spin, 0.0f, 1.0f, 0.0f);
            for (int i = 0; i < 6; i++) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(i * 60.0f, 0.0f, 1.0f, 0.0f);
                float bob = fastSin(time * 4.4 + i * 1.7) * 0.28f;
                float flap = fastSin(time * 13.5 + i) * 34.0f;
                GlStateManager.translate(0.76f, bob, 0.0f);
                VoxelRenderer3D.drawShadedBox(0.0f, 0.0f, 0.0f, 0.075f, 0.075f, 0.095f, 0xFF18181B, 0.98f);
                VoxelRenderer3D.drawTaperedBeamY(-0.025f, 0.04f, 0.03f, 0.025f, 0.02f, -0.035f, 0.09f, 0.03f, 0.006f, 0.006f, 0xFF18181B, col, 0.98f);
                VoxelRenderer3D.drawTaperedBeamY(0.025f, 0.04f, 0.03f, 0.025f, 0.02f, 0.035f, 0.09f, 0.03f, 0.006f, 0.006f, 0xFF18181B, col, 0.98f);
                for (int side = -1; side <= 1; side += 2) {
                    GlStateManager.pushMatrix();
                    GlStateManager.rotate(side * flap, 0.0f, 0.0f, 1.0f);
                    VoxelRenderer3D.drawTaperedBeamX(0.0f, 0.0f, 0.0f, 0.018f, 0.075f, side * 0.14f, 0.02f, -0.01f, 0.008f, 0.045f, 0xFF09090B, col, 0.96f);
                    GlStateManager.popMatrix();
                }
                GlStateManager.popMatrix();
            }
        } else if ("B\u00f3ng T\u1ed1i".equals(style)) {
            // Lunar Darkness Aura: Rising & rotating obsidian crystals & shadow pillars
            GlStateManager.translate(0.0f, 0.45f, 0.0f);
            GlStateManager.rotate(spin, 0.0f, 1.0f, 0.0f);
            for (int i = 0; i < 10; i++) {
                double ang = Math.toRadians(i * 36.0);
                float y = ((float) ((time * 0.65 + i * 0.15) % 1.35)) - 0.35f;
                float cx = fastCos(ang) * 0.58f;
                float cz = fastSin(ang) * 0.58f;
                int c0 = (i % 2 == 0) ? 0xFF09090B : col;
                VoxelRenderer3D.drawOctahedronCrystal(cx, y, cz, 0.085f, 0.13f, 0.085f, c0, 0xFF09090B, 0.86f);
            }
        } else if ("L\u1ea5p L\u00e1nh".equals(style)) {
            // Lunar Sparkle Aura: Orbiting 3D 8-facet diamond stars
            GlStateManager.translate(0.0f, 0.95f + sneakY, 0.0f);
            GlStateManager.rotate(spin, 0.0f, 1.0f, 0.0f);
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(i * 45.0);
                float y = fastSin(time * 3.2 + i * 0.9) * 0.48f;
                float cx = fastCos(ang) * 0.64f;
                float cz = fastSin(ang) * 0.64f;
                float pulse = 0.065f + fastSin(time * 6.0 + i) * 0.02f;
                VoxelRenderer3D.drawOctahedronCrystal(cx, y, cz, pulse, pulse * 1.45f, pulse, col, 0xFFFFFFFF, 0.92f);
            }
        } else { // Cầu Vồng (Gyroscopic 3D Rainbow Ribbons)
            GlStateManager.translate(0.0f, 0.95f + sneakY, 0.0f);
            for (int i = 0; i < 3; i++) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(spin + i * 60.0f, 0.0f, 1.0f, 0.0f);
                GlStateManager.rotate(26.0f + i * 24.0f, 1.0f, 0.0f, 0.0f);
                int rcol = mod.chroma.isEnabled() ? RenderUtil.getChromaColor(i * 900L) : (i == 1 ? light : col);
                VoxelRenderer3D.drawRing3D(0.65f, 0.034f, rcol, 0.82f);
                GlStateManager.popMatrix();
            }
        }
        GlStateManager.popMatrix();
    }

    private static void renderHalo(HaloCosmeticModule mod, double time) {
        int col = mod.chroma.isEnabled() ? RenderUtil.getChromaColor(0L) : mod.color.getArgb();
        int light = VoxelRenderer3D.shade(col, 1.25f);
        float bob = fastSin(time * 2.8 * mod.floatSpeed.getValue()) * 0.038f;
        float spin = (float) ((time * 75.0 * mod.floatSpeed.getValue()) % 360.0);

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0f, 0.65f + bob, 0.0f);
        GlStateManager.rotate(spin, 0.0f, 1.0f, 0.0f);
        VoxelRenderer3D.drawRing3D(0.28f, 0.035f, col, 0.94f);
        if ("V\u00f2ng K\u00e9p".equals(mod.style.getValue())) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0f, 0.042f, 0.0f);
            GlStateManager.rotate(16.0f, 1.0f, 0.0f, 0.0f);
            VoxelRenderer3D.drawRing3D(0.21f, 0.024f, light, 0.88f);
            GlStateManager.popMatrix();
        } else if ("V\u00f2ng Sao".equals(mod.style.getValue())) {
            for (int i = 0; i < 4; i++) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(i * 90.0f, 0.0f, 1.0f, 0.0f);
                VoxelRenderer3D.drawOctahedronCrystal(0.285f, 0.01f, 0.0f, 0.032f, 0.055f, 0.032f, light, 0xFFFFFFFF, 0.96f);
                GlStateManager.popMatrix();
            }
        }
        GlStateManager.popMatrix();
    }

    private static float interpolateAngle(float prev, float cur, float pt) {
        return prev + pt * wrapDegrees(cur - prev);
    }

    private static float wrapDegrees(float deg) {
        float d = deg % 360.0f;
        if (d >= 180.0f) d -= 360.0f;
        if (d < -180.0f) d += 360.0f;
        return d;
    }
}
