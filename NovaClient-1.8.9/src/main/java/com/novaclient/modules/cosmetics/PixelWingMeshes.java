package com.novaclient.modules.cosmetics;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

import java.awt.Color;

/**
 * High-Craft 3D Extruded Pixel-Voxel Wing Engine for NovaClient 1.8.9.
 * Builds 66x58 multi-layered 3D pixel-art wing meshes (with per-pixel thickness,
 * 3D airfoil camber, neighbor face culling, and beveled edge lighting) divided into
 * 6 hierarchically chained kinematic bone segments compiled into GPU Display Lists.
 */
public final class PixelWingMeshes {

    public static final int W = 66;
    public static final int H = 58;
    public static final int NUM_SEGMENTS = 6;
    public static final int SEG_WIDTH = W / NUM_SEGMENTS; // 11 pixels per articulated bone segment
    public static final int PIVOT_Y = 28;                 // Shoulder attachment row
    public static final float PIXEL_SIZE = 0.0235f;       // ~1.55 blocks per wing span at 1.0x scale

    private static final int STYLE_COUNT = 13;
    private static final int[][] displayLists = new int[STYLE_COUNT][NUM_SEGMENTS];
    private static final boolean[] compiled = new boolean[STYLE_COUNT];
    private static final boolean[] blueprintReady = new boolean[STYLE_COUNT];
    private static final Object[] blueprintLocks = new Object[STYLE_COUNT];
    private static volatile boolean precomputeStarted = false;
    private static final int[][][] cachedRgb = new int[STYLE_COUNT][H][W];
    private static final float[][][] cachedThick = new float[STYLE_COUNT][H][W];
    private static final float[][][] cachedZOff = new float[STYLE_COUNT][H][W];

    static {
        for (int i = 0; i < STYLE_COUNT; i++) {
            blueprintLocks[i] = new Object();
        }
    }

    private PixelWingMeshes() {}

    /**
     * Warm up CPU wing voxel blueprints in background at client startup so
     * GPU display-list compilation never causes a render-thread frame hitch.
     */
    public static void precomputeAllBlueprintsAsync() {
        if (precomputeStarted) return;
        precomputeStarted = true;
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                int[] order = new int[] {7, 8, 9, 10, 11, 12, 6, 0, 1, 2, 3, 4, 5};
                for (int idx : order) {
                    ensureBlueprintReady(idx);
                }
            }
        }, "NovaClient-WingBlueprintBuilder");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY + 1);
        worker.start();
    }

    private static void ensureBlueprintReady(int styleIdx) {
        if (blueprintReady[styleIdx]) return;
        synchronized (blueprintLocks[styleIdx]) {
            if (!blueprintReady[styleIdx]) {
                buildStyleBlueprint(styleIdx, cachedRgb[styleIdx], cachedThick[styleIdx], cachedZOff[styleIdx]);
                blueprintReady[styleIdx] = true;
            }
        }
    }

    public static int getStyleIndex(String style) {
        if ("H\u1ed3 \u0110i\u1ec7p Tinh Linh".equals(style)) return 12;
        if ("Huy\u1ebft Nguy\u1ec7t \u00c1c Ma".equals(style)) return 11;
        if ("H\u00e0n B\u0103ng \u0110\u1ebf V\u01b0\u01a1ng".equals(style)) return 10;
        if ("Anh \u0110\u00e0o Sakura".equals(style)) return 9;
        if ("Tinh V\u00e2n Ng\u00e2n H\u00e0".equals(style)) return 8;
        if ("Thanh Long Chi D\u1ef1c".equals(style)) return 7;
        if ("Th\u1ea7n Long".equals(style)) return 6;
        if ("Pha L\u00ea".equals(style) || "B\u0103ng Gi\u00e1".equals(style)) return 1;
        if ("\u00c1c Qu\u1ef7".equals(style)) return 2;
        if ("R\u1ed3ng L\u1eeda".equals(style) || "R\u1ed3ng H\u1eafc \u00c1m".equals(style)) return 3;
        if ("Nguy\u00ean T\u1ed1".equals(style) || "Ph\u01b0\u1ee3ng Ho\u00e0ng".equals(style)) return 4;
        if ("ZickZack".equals(style) || "Thi\u00ean H\u00e0".equals(style)) return 5;
        return 0; // "Thiên Thần" (Angel Wings 2025 Pink/White)
    }

    public static int[][] getPreviewGrid(String style) {
        int idx = getStyleIndex(style);
        ensureCompiled(idx);
        return cachedRgb[idx];
    }

    /**
     * Render both left and right 6-segment articulated 3D pixel-voxel wings.
     * Assumes caller is already in body-aligned space (y=0 at feet, +Y up, -Z behind back).
     */
    public static void renderWingPair(
            String style,
            float scale,
            float animPhase,
            float flapAmp,
            float motionSpeed,
            float verticalVel,
            float bodyYawVel,
            boolean isSneaking,
            boolean isSprinting,
            boolean chroma,
            int customColor
    ) {
        int styleIdx = getStyleIndex(style);
        ensureCompiled(styleIdx);

        boolean useDefaultPalette = !chroma && ((customColor & 0x00FFFFFF) == 0x00FFFFFF);
        float tintR = 1.0f, tintG = 1.0f, tintB = 1.0f;
        if (chroma) {
            float hue = (System.currentTimeMillis() % 4500L) / 4500.0f;
            int rgb = Color.HSBtoRGB(hue, 0.65f, 1.0f);
            tintR = ((rgb >> 16) & 0xFF) / 255.0f;
            tintG = ((rgb >> 8) & 0xFF) / 255.0f;
            tintB = (rgb & 0xFF) / 255.0f;
        } else if (!useDefaultPalette) {
            tintR = ((customColor >> 16) & 0xFF) / 255.0f;
            tintG = ((customColor >> 8) & 0xFF) / 255.0f;
            tintB = (customColor & 0xFF) / 255.0f;
        }

        // Dynamic speed & aerodynamic fold factors
        float speedNorm = Math.min(1.0f, motionSpeed * 1.6f);
        float sprintFold = isSprinting ? 9.0f : 0.0f;
        float jumpSpread = verticalVel > 0.05f ? -7.0f : (verticalVel < -0.08f ? -11.0f : 0.0f);

        // Compute per-segment travelling wave angles for 6 chained bone segments
        float[] segYaw = new float[NUM_SEGMENTS];
        float[] segRoll = new float[NUM_SEGMENTS];
        float[] segPitch = new float[NUM_SEGMENTS];

        boolean isDragonSkeleton = (styleIdx == 3 || styleIdx == 6 || styleIdx == 11);
        boolean isFeathered = (styleIdx == 0 || styleIdx == 4 || styleIdx == 7 || styleIdx == 8 || styleIdx == 9 || styleIdx == 12);
        boolean isButterfly = (styleIdx == 12);

        // Periodic dramatic wing-fold pulse for Dragon Skeleton & Blood Moon Archfiend
        float foldCycle = (styleIdx == 3)
                ? (float) Math.pow(Math.max(0.0, Math.sin(animPhase * 0.42f)), 3.0)
                : ((styleIdx == 6 || styleIdx == 11) ? (float) Math.pow(Math.max(0.0, Math.sin(animPhase * 0.36f)), 4.0) * 0.65f : 0.0f);

        for (int s = 0; s < NUM_SEGMENTS; s++) {
            float lag = isButterfly ? (s * 0.24f) : (s * 0.42f);
            float p = (isButterfly ? animPhase * 1.45f : animPhase) - lag;
            float sinP = (float) Math.sin(p);
            float cosP = (float) Math.cos(p);

            if (s == 0) {
                // Root shoulder hinge (+yaw sweeps wing backward toward -Z behind player)
                float baseSweep = 20.0f + speedNorm * 13.0f + sprintFold + jumpSpread + (isSneaking ? 5.0f : 0.0f);
                float rootFlap = sinP * (14.5f * flapAmp) + (cosP * 2.5f * flapAmp);
                segYaw[0] = baseSweep + rootFlap + foldCycle * 16.0f;
                segRoll[0] = 3.0f + cosP * (5.5f * flapAmp) - verticalVel * 11.0f;
                segPitch[0] = 4.0f + sinP * (3.2f * flapAmp) + speedNorm * 6.0f;
            } else {
                // Progressive whip wave along outer segments 1..5
                float whipWeight = isFeathered ? (0.82f + s * 0.22f) : (0.72f + s * 0.25f);
                // Natural 3D arch curvature: inner segments curve back (+yaw), outer tip flares outward (-yaw)
                float restArch = (s <= 2) ? 4.2f : (s == 3 ? 1.0f : -3.8f);
                float foldCurl = foldCycle * (10.5f * s * 0.42f);
                segYaw[s] = restArch + sinP * (6.8f * flapAmp * whipWeight) + foldCurl;
                segRoll[s] = cosP * (3.4f * flapAmp * whipWeight) + (isFeathered ? 1.0f : -0.6f);
                segPitch[s] = cosP * (2.2f * flapAmp);
            }
        }

        GlStateManager.pushMatrix();
        // Anchor at upper back / shoulder blades (y=1.24 is shoulder height, z=-0.145 is back surface)
        GlStateManager.translate(0.0f, 1.24f, -0.145f);
        GlStateManager.scale(scale, scale, scale);

        for (int side = -1; side <= 1; side += 2) {
            float turnBank = Math.max(-10.0f, Math.min(10.0f, side * bodyYawVel * 0.26f));

            GlStateManager.pushMatrix();
            // Mirror X for left (-1) vs right (+1) wing so both operate in positive +X local coordinates
            GlStateManager.scale(side, 1.0f, 1.0f);
            GlStateManager.translate(0.065f, 0.0f, 0.0f);

            for (int s = 0; s < NUM_SEGMENTS; s++) {
                float yaw = segYaw[s] + (s == 0 ? turnBank : 0.0f);
                float roll = segRoll[s];
                float pitch = segPitch[s];

                // Apply hierarchical bone joint rotations (+yaw rotates +X toward -Z behind back)
                GlStateManager.rotate(yaw, 0.0f, 1.0f, 0.0f);
                GlStateManager.rotate(roll, 0.0f, 0.0f, 1.0f);
                GlStateManager.rotate(pitch, 1.0f, 0.0f, 0.0f);

                if (useDefaultPalette) {
                    int listId = displayLists[styleIdx][s];
                    if (listId > 0) {
                        GL11.glCallList(listId);
                    }
                } else {
                    emitSegmentQuads(
                            cachedRgb[styleIdx],
                            cachedThick[styleIdx],
                            cachedZOff[styleIdx],
                            s,
                            tintR,
                            tintG,
                            tintB
                    );
                }

                // Advance local coordinate origin to the outer hinge of segment s
                GlStateManager.translate(SEG_WIDTH * PIXEL_SIZE, 0.0f, 0.0f);
            }

            // Extra live floating 3D voxels for Phoenix (4), Thần Long (6), Nebula (8), Sakura (9), Ice King (10), Blood Moon (11), Butterfly (12)
            if (styleIdx == 4 || styleIdx == 6) {
                renderFloatingWingVoxels(animPhase, 0xFFFFEE66, 0xFFFF6618, true);
            } else if (styleIdx == 8) {
                renderFloatingWingVoxels(animPhase, 0xFF76F7FF, 0xFFC084FC, true);
            } else if (styleIdx == 9) {
                renderFloatingWingVoxels(animPhase, 0xFFFBCFE8, 0xFFF472B6, false);
            } else if (styleIdx == 10) {
                renderFloatingWingVoxels(animPhase, 0xFFE0F2FE, 0xFF38BDF8, false);
            } else if (styleIdx == 11) {
                renderFloatingWingVoxels(animPhase, 0xFFEF4444, 0xFF7F1D1D, true);
            } else if (styleIdx == 12) {
                renderFloatingWingVoxels(animPhase, 0xFF5EEAD4, 0xFFFEF08A, true);
            }

            GlStateManager.popMatrix();
        }

        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.popMatrix();
    }

    private static void renderFloatingWingVoxels(float phase, int colA, int colB, boolean rising) {
        for (int i = 0; i < 5; i++) {
            float p = phase * 1.3f + i * 1.35f;
            float prog = (p % 3.14159f) / 3.14159f;
            float ex = -0.36f + i * 0.085f + (float) Math.sin(p * 2.0f) * 0.03f;
            float ey = rising ? (0.04f + prog * 0.28f) : (0.24f - prog * 0.30f);
            float ez = (float) Math.cos(p * 1.7f) * 0.04f;
            float sz = 0.018f * (1.0f - prog * 0.62f);
            int col = (i % 2 == 0) ? colA : colB;
            VoxelRenderer3D.drawShadedBox(ex, ey, ez, sz * 2.0f, sz * 2.0f, sz * 2.0f, col, 1.0f - prog * 0.45f);
        }
    }

    private static void ensureCompiled(int styleIdx) {
        if (compiled[styleIdx]) return;
        ensureBlueprintReady(styleIdx);
        compiled[styleIdx] = true;

        for (int s = 0; s < NUM_SEGMENTS; s++) {
            int listId = GL11.glGenLists(1);
            displayLists[styleIdx][s] = listId;
            GL11.glNewList(listId, GL11.GL_COMPILE);
            emitSegmentQuads(cachedRgb[styleIdx], cachedThick[styleIdx], cachedZOff[styleIdx], s, 1.0f, 1.0f, 1.0f);
            GL11.glEndList();
        }
    }

    private static void emitSegmentQuads(
            int[][] rgbGrid,
            float[][] thickGrid,
            float[][] zOffGrid,
            int segIdx,
            float tintR,
            float tintG,
            float tintB
    ) {
        int xStart = segIdx * SEG_WIDTH;
        int xEnd = Math.min(W, (segIdx + 1) * SEG_WIDTH);
        // Include 1-pixel hinge overlap on segments > 0 so joints never show a gap when bent
        int xBegin = (segIdx > 0) ? (xStart - 1) : xStart;

        GL11.glBegin(GL11.GL_QUADS);
        for (int y = 0; y < H; y++) {
            // Subtle vertical 3D airfoil camber so wing has organic 3D curve from top to bottom
            float vNorm = (float) y / (float) H;
            float camberZ = -(float) Math.sin(vNorm * Math.PI) * (0.65f * PIXEL_SIZE);

            // In world space, +Y is UP, while blueprint row y=0 is TOP and y=H-1 is BOTTOM
            float yTop = (PIVOT_Y - y) * PIXEL_SIZE;
            float yBot = (PIVOT_Y - (y + 1.0f)) * PIXEL_SIZE;

            for (int x = xBegin; x < xEnd; x++) {
                int rgb = rgbGrid[y][x];
                if (rgb == 0) continue;

                float halfThick = Math.max(0.55f, thickGrid[y][x] * 0.5f) * PIXEL_SIZE;
                float zCenter = -zOffGrid[y][x] * PIXEL_SIZE + camberZ;
                float zBack = zCenter - halfThick;  // -Z (towards camera viewing player's back)
                float zFront = zCenter + halfThick; // +Z (towards player's torso)

                float x0 = (x - xStart) * PIXEL_SIZE;
                float x1 = (x - xStart + 1.0f) * PIXEL_SIZE;

                int r = (int) (((rgb >> 16) & 0xFF) * tintR);
                int g = (int) (((rgb >> 8) & 0xFF) * tintG);
                int b = (int) ((rgb & 0xFF) * tintB);

                // 1. Back face (-Z) & Front face (+Z)
                setColorScaled(r, g, b, 1.03f);
                GL11.glVertex3f(x0, yTop, zBack);
                GL11.glVertex3f(x1, yTop, zBack);
                GL11.glVertex3f(x1, yBot, zBack);
                GL11.glVertex3f(x0, yBot, zBack);

                setColorScaled(r, g, b, 0.90f);
                GL11.glVertex3f(x0, yBot, zFront);
                GL11.glVertex3f(x1, yBot, zFront);
                GL11.glVertex3f(x1, yTop, zFront);
                GL11.glVertex3f(x0, yTop, zFront);

                // 2. Top edge (+Y, row y-1): emit if neighbor (x, y-1) is empty or thinner
                if (y == 0 || rgbGrid[y - 1][x] == 0 || thickGrid[y - 1][x] < thickGrid[y][x] - 0.1f) {
                    setColorScaled(r, g, b, 1.14f);
                    GL11.glVertex3f(x0, yTop, zFront);
                    GL11.glVertex3f(x1, yTop, zFront);
                    GL11.glVertex3f(x1, yTop, zBack);
                    GL11.glVertex3f(x0, yTop, zBack);
                }

                // 3. Bottom edge (-Y, row y+1): emit if neighbor (x, y+1) is empty or thinner
                if (y == H - 1 || rgbGrid[y + 1][x] == 0 || thickGrid[y + 1][x] < thickGrid[y][x] - 0.1f) {
                    setColorScaled(r, g, b, 0.72f);
                    GL11.glVertex3f(x0, yBot, zBack);
                    GL11.glVertex3f(x1, yBot, zBack);
                    GL11.glVertex3f(x1, yBot, zFront);
                    GL11.glVertex3f(x0, yBot, zFront);
                }

                // 4. Inner X edge (x-1): emit if neighbor (x-1, y) is empty or thinner
                if (x == 0 || rgbGrid[y][x - 1] == 0 || thickGrid[y][x - 1] < thickGrid[y][x] - 0.1f) {
                    setColorScaled(r, g, b, 0.86f);
                    GL11.glVertex3f(x0, yTop, zFront);
                    GL11.glVertex3f(x0, yTop, zBack);
                    GL11.glVertex3f(x0, yBot, zBack);
                    GL11.glVertex3f(x0, yBot, zFront);
                }

                // 5. Outer X edge (x+1): emit if neighbor (x+1, y) is empty or thinner
                if (x == W - 1 || rgbGrid[y][x + 1] == 0 || thickGrid[y][x + 1] < thickGrid[y][x] - 0.1f) {
                    setColorScaled(r, g, b, 0.80f);
                    GL11.glVertex3f(x1, yTop, zBack);
                    GL11.glVertex3f(x1, yTop, zFront);
                    GL11.glVertex3f(x1, yBot, zFront);
                    GL11.glVertex3f(x1, yBot, zBack);
                }
            }
        }
        GL11.glEnd();
    }

    private static void setColorScaled(int r, int g, int b, float mul) {
        float rf = Math.min(1.0f, (r / 255.0f) * mul);
        float gf = Math.min(1.0f, (g / 255.0f) * mul);
        float bf = Math.min(1.0f, (b / 255.0f) * mul);
        GL11.glColor4f(rf, gf, bf, 1.0f);
    }

    private static int packRgb(int r, int g, int b) {
        return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    // =========================================================================
    // Procedural Pixel-Art Blueprints (Exact matches to user screenshots/video)
    // =========================================================================

    private static void buildStyleBlueprint(int styleIdx, int[][] rgb, float[][] thick, float[][] zOff) {
        switch (styleIdx) {
            case 0:
                buildAngel2025(rgb, thick, zOff);
                break;
            case 1:
                buildIceDragonGoldenClaws(rgb, thick, zOff);
                break;
            case 2:
                buildDemonBatWings(rgb, thick, zOff);
                break;
            case 3:
                buildRedDragonSkeleton(rgb, thick, zOff);
                break;
            case 4:
                buildPhoenixFlameWings(rgb, thick, zOff);
                break;
            case 5:
                buildValhallaGoldMechaWings(rgb, thick, zOff);
                break;
            case 6:
                buildThanLongEmperorWings(rgb, thick, zOff);
                break;
            case 7:
                buildThanhLongSilkCloudWings(rgb, thick, zOff);
                break;
            case 8:
                buildNebulaGalaxyWings(rgb, thick, zOff);
                break;
            case 9:
                buildSakuraCherryTreeWings(rgb, thick, zOff);
                break;
            case 10:
                buildIceKingFrostBladeWings(rgb, thick, zOff);
                break;
            case 11:
                buildBloodMoonArchfiendWings(rgb, thick, zOff);
                break;
            case 12:
                buildButterflyFairyWings(rgb, thick, zOff);
                break;
            default:
                buildAngel2025(rgb, thick, zOff);
                break;
        }
    }

    /**
     * Style 7: Thanh Long Chi Dực (Eastern Azure Dragon Silk & Cloud Wings).
     * Exact hue-shifted palette: #0B4F6C (Base Shadow), #19A7CE (Cyan Midtone),
     * #76F7FF (Emissive Highlight), #F4B41A / #9A6300 (Gold Trim), #E8F9FD / #9AC8CD (Clouds).
     */
    private static void buildThanhLongSilkCloudWings(int[][] rgb, float[][] thick, float[][] zOff) {
        int cShadow = packRgb(0x0B, 0x4F, 0x6C);
        int cMid = packRgb(0x19, 0xA7, 0xCE);
        int cCyanHi = packRgb(0x45, 0xD1, 0xED);
        int cEmissive = packRgb(0x76, 0xF7, 0xFF);
        int cGold = packRgb(0xF4, 0xB4, 0x1A);
        int cGoldHi = packRgb(0xFF, 0xE2, 0x7A);
        int cGoldSh = packRgb(0x9A, 0x63, 0x00);
        int cCloud = packRgb(0xE8, 0xF9, 0xFD);
        int cCloudSh = packRgb(0x9A, 0xC8, 0xCD);

        // Sweeping golden silk spine arch + inner trailing silk ribbon streamer (matching Video 00:00-00:08)
        float[][] spine0 = bezier(2, 31, 10, 17, 23, 14);
        float[][] spine1 = bezier(23, 14, 37, 15, 51, 8);
        float[][] spineTip = bezier(51, 8, 58, 5, 64, 3);
        float[][] finRib1 = bezier(13, 21, 14, 31, 10, 39);
        float[][] finRib2 = bezier(24, 15, 27, 27, 25, 36);
        float[][] finRib3 = bezier(39, 14, 44, 23, 47, 31);
        // Flowing silk ribbon streamer hanging below inner arch
        float[][] silkRibbon = bezier(10, 29, 8, 43, 19, 55);

        float[][][] silkPolys = {
            {{3, 30}, {10, 18}, {23, 14}, {26, 26}, {25, 35}, {18, 33}, {10, 38}},
            {{23, 14}, {39, 14}, {46, 30}, {38, 29}, {31, 33}, {25, 35}, {26, 26}},
            {{39, 14}, {51, 8}, {63, 4}, {59, 14}, {62, 17}, {54, 24}, {46, 30}}
        };
        int[] silkGrad = {cShadow, cMid, cCyanHi, cEmissive};
        float[][][] ribs = {spine0, spine1, spineTip, finRib1, finRib2, finRib3};
        float[] dt = new float[2];

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean inSilk = false;
                for (int p = 0; p < silkPolys.length; p++) {
                    if (pointInPoly(x, y, silkPolys[p])) {
                        inSilk = true;
                        break;
                    }
                }
                if (inSilk) {
                    float dMin = 999.0f;
                    for (int r = 0; r < ribs.length; r++) {
                        distToCurve(x, y, ribs[r], dt);
                        if (dt[0] < dMin) dMin = dt[0];
                    }
                    float dither = ((x * 23 + y * 17) & 3) * 0.45f;
                    int idx = Math.min(silkGrad.length - 1, Math.max(0, (int) ((dMin + dither) / 1.9f)));
                    rgb[y][x] = silkGrad[idx];
                    thick[y][x] = 1.15f;
                    zOff[y][x] = 0.0f;
                }

                // Trailing silk ribbon streamer with golden edge tip
                distToCurve(x, y, silkRibbon, dt);
                float ribRad = 2.4f * (1.0f - dt[1] * 0.35f);
                if (dt[0] <= ribRad) {
                    if (dt[1] > 0.72f || dt[0] > ribRad - 0.65f) {
                        rgb[y][x] = (dt[0] < ribRad * 0.45f) ? cGoldHi : cGold;
                    } else {
                        rgb[y][x] = (dt[0] < ribRad * 0.45f) ? cEmissive : cMid;
                    }
                    thick[y][x] = 1.35f;
                    zOff[y][x] = -0.15f;
                }

                // Golden silk-spine & fin-ribs
                float[] ribRads = {2.3f, 2.2f, 2.0f, 1.4f, 1.5f, 1.5f};
                for (int r = 0; r < ribs.length; r++) {
                    distToCurve(x, y, ribs[r], dt);
                    float rad = ribRads[r] * (1.0f - (r == 2 ? dt[1] * 0.55f : 0.0f));
                    if (dt[0] <= rad) {
                        rgb[y][x] = (dt[0] > rad - 0.7f) ? cGoldSh : ((dt[0] < rad * 0.42f) ? cGoldHi : cGold);
                        thick[y][x] = (r <= 2) ? 2.4f : 1.85f;
                        zOff[y][x] = 0.22f;
                    }
                }
            }
        }

        // 3D Sculpted Cloud Swirl Clusters (#E8F9FD / #9AC8CD) around shoulder, mid-joint, and outer tip
        int[][] cloudCenters = {
            {7, 29, 4}, {11, 31, 3}, {4, 31, 3},
            {23, 14, 3}, {27, 15, 2},
            {49, 26, 4}, {54, 25, 3}, {45, 27, 3}
        };
        for (int c = 0; c < cloudCenters.length; c++) {
            int cx = cloudCenters[c][0], cy = cloudCenters[c][1], cr = cloudCenters[c][2];
            for (int y = Math.max(0, cy - cr - 1); y <= Math.min(H - 1, cy + cr + 1); y++) {
                for (int x = Math.max(0, cx - cr - 1); x <= Math.min(W - 1, cx + cr + 1); x++) {
                    float dxC = x - cx, dyC = y - cy;
                    float d = (float) Math.sqrt(dxC * dxC + dyC * dyC);
                    if (d <= cr + 0.35f) {
                        rgb[y][x] = (y > cy + cr * 0.35f || d > cr - 0.55f) ? cCloudSh : cCloud;
                        thick[y][x] = 2.65f;
                        zOff[y][x] = 0.38f;
                    }
                }
            }
        }
    }

    /**
     * Style 6: Thần Long (Imperial Obsidian-Gold-Crimson Dragon Emperor Wings).
     * Features dual upper golden dragon horns, obsidian-gold scaled bone ribs,
     * ruby-set cuff collars, and a 6-stop dragon-fire & ink-storm tattered membrane.
     */
    private static void buildThanLongEmperorWings(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] arm0 = bezier(2, 31, 9, 23, 15, 15);
        float[][] arm1 = bezier(15, 15, 25, 11, 36, 12);
        float[][] arm2 = bezier(36, 12, 46, 13, 55, 20);
        float[][] rib0 = bezier(6, 28, 5, 34, 6, 40);
        float[][] rib1 = bezier(15, 15, 16, 30, 14, 44);
        float[][] rib2 = bezier(36, 12, 26, 26, 19, 38);
        float[][] rib3 = bezier(36, 12, 42, 27, 46, 40);

        // Dual sweeping Imperial Golden Dragon Horns at apex + outer/lower talons
        float[][] clawTop1 = bezier(15, 14, 19, 6, 28, 1);
        float[][] clawTop2 = bezier(36, 11, 41, 5, 49, 2);
        float[][] clawOuter = bezier(55, 20, 62, 23, 65, 33);
        float[][] clawRib0 = bezier(6, 40, 5, 43, 3, 46);
        float[][] clawRib1 = bezier(14, 44, 15, 50, 18, 56);
        float[][] clawRib2 = bezier(19, 38, 17, 45, 19, 52);
        float[][] clawRib3 = bezier(46, 40, 50, 46, 48, 54);

        float[][][] memPolys = {
            {{3, 30}, {9, 23}, {15, 15}, {16, 29}, {14, 42}, {12, 39}, {10, 41}, {8, 37}, {6, 39}},
            {{15, 15}, {25, 12}, {36, 12}, {26, 26}, {19, 37}, {17, 34}, {16, 29}},
            {{36, 12}, {42, 27}, {46, 39}, {42, 36}, {39, 38}, {35, 34}, {31, 38}, {27, 34}, {23, 37}, {19, 37}, {26, 26}},
            {{36, 12}, {46, 13}, {55, 20}, {51, 24}, {54, 28}, {50, 30}, {53, 34}, {48, 36}, {46, 39}, {42, 27}}
        };
        int[] memColors = {
            packRgb(24, 6, 10),
            packRgb(64, 10, 18),
            packRgb(122, 18, 26),
            packRgb(188, 36, 28),
            packRgb(238, 102, 26),
            packRgb(255, 212, 78)
        };
        int[] boneColors = {packRgb(16, 12, 18), packRgb(36, 26, 34), packRgb(186, 138, 48)};
        int[] clawColors = {packRgb(154, 108, 28), packRgb(232, 186, 68), packRgb(255, 242, 158)};
        int[] cuffColors = {packRgb(128, 18, 28), packRgb(242, 196, 64)};

        float[] dt = new float[2];
        float[][][] bones = {arm0, arm1, arm2, rib0, rib1, rib2, rib3};
        float[] boneRads = {2.4f, 2.2f, 2.1f, 1.6f, 1.85f, 1.85f, 1.85f};

        float[][][] claws = {clawTop1, clawTop2, clawOuter, clawRib0, clawRib1, clawRib2, clawRib3};
        float[] clawR0 = {3.2f, 2.6f, 3.2f, 1.7f, 2.5f, 2.4f, 2.6f};
        float[] clawR1 = {0.8f, 0.7f, 0.8f, 0.6f, 0.7f, 0.7f, 0.7f};

        int[][] cuffs = {{15, 15, 3}, {36, 12, 3}, {55, 20, 3}, {14, 44, 2}, {19, 38, 2}, {46, 40, 3}, {6, 40, 2}};

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean inMem = false;
                for (int p = 0; p < memPolys.length; p++) {
                    if (pointInPoly(x, y, memPolys[p])) {
                        inMem = true;
                        break;
                    }
                }
                if (inMem) {
                    float dMin = 999.0f;
                    for (int b = 0; b < bones.length; b++) {
                        distToCurve(x, y, bones[b], dt);
                        if (dt[0] < dMin) dMin = dt[0];
                    }
                    float dither = ((x * 37 + y * 13) & 3) * 0.45f;
                    int idx = Math.min(memColors.length - 1, Math.max(0, (int) ((dMin + dither) / 1.55f)));
                    rgb[y][x] = memColors[idx];
                    thick[y][x] = 1.05f;
                    zOff[y][x] = 0.0f;
                }

                for (int b = 0; b < bones.length; b++) {
                    distToCurve(x, y, bones[b], dt);
                    float rad = boneRads[b];
                    if (dt[0] <= rad) {
                        rgb[y][x] = (dt[0] > rad - 0.75f) ? boneColors[0] : (((x + y) % 3 == 0) ? boneColors[2] : boneColors[1]);
                        thick[y][x] = 2.35f;
                        zOff[y][x] = 0.20f;
                    }
                }

                for (int c = 0; c < claws.length; c++) {
                    distToCurve(x, y, claws[c], dt);
                    float rad = clawR0[c] * (1.0f - dt[1]) + clawR1[c] * dt[1];
                    if (dt[0] <= rad) {
                        rgb[y][x] = (dt[0] > rad - 0.7f) ? clawColors[0] : ((dt[1] > 0.52f || dt[0] < rad * 0.45f) ? clawColors[2] : clawColors[1]);
                        thick[y][x] = 2.65f;
                        zOff[y][x] = 0.30f;
                    }
                }

                for (int c = 0; c < cuffs.length; c++) {
                    float dxC = x - cuffs[c][0], dyC = y - cuffs[c][1];
                    float d = (float) Math.sqrt(dxC * dxC + dyC * dyC);
                    float crad = cuffs[c][2] + 0.45f;
                    if (d <= crad) {
                        rgb[y][x] = (d > crad - 0.8f) ? cuffColors[1] : cuffColors[0];
                        thick[y][x] = 2.85f;
                        zOff[y][x] = 0.35f;
                    }
                }
            }
        }
    }

    /**
     * Style 0: Angel Wings 2025 (Pink / Pearl White) - Matches Screenshot 1 & Video 00:00-00:13.
     */
    private static void buildAngel2025(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] bodyPoly = {
            {1, 28}, {6, 25}, {13, 21}, {18, 11}, {24, 2}, {27, 8}, {31, 15},
            {38, 20}, {49, 14}, {60, 5}, {57, 15}, {63, 14}, {57, 23},
            {61, 24}, {53, 32}, {56, 34}, {45, 41}, {36, 45}, {26, 49},
            {16, 55}, {11, 50}, {6, 43}, {2, 35}
        };
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (pointInPoly(x, y, bodyPoly)) {
                    int band = (x * 2 + y * 3) % 7;
                    if (band < 2) {
                        rgb[y][x] = packRgb(255, 246, 250);
                    } else if (band < 5) {
                        rgb[y][x] = packRgb(245, 220, 231);
                    } else {
                        rgb[y][x] = packRgb(226, 190, 206);
                    }
                    thick[y][x] = 1.15f;
                    zOff[y][x] = 0.0f;
                }
            }
        }

        float[][][] primaries = {
            bezier(14, 22, 18, 10, 24, 1),
            bezier(17, 24, 23, 12, 29, 5),
            bezier(20, 26, 28, 16, 34, 10),
            bezier(23, 28, 37, 19, 49, 9),
            bezier(24, 30, 43, 20, 61, 4),
            bezier(24, 32, 46, 24, 64, 12),
            bezier(23, 34, 45, 29, 63, 20),
            bezier(21, 36, 43, 34, 59, 28),
            bezier(19, 38, 39, 38, 54, 35),
            bezier(16, 39, 34, 42, 47, 42),
            bezier(13, 40, 28, 46, 38, 47),
            bezier(10, 40, 21, 48, 28, 52),
            bezier(7, 39, 15, 49, 18, 56),
            bezier(4, 37, 9, 47, 12, 54)
        };
        float[][][] secondaries = {
            bezier(10, 25, 16, 15, 21, 7),
            bezier(12, 27, 23, 19, 34, 14),
            bezier(13, 29, 28, 23, 45, 16),
            bezier(13, 31, 30, 27, 48, 22),
            bezier(12, 33, 29, 31, 45, 29),
            bezier(10, 35, 26, 35, 40, 35),
            bezier(8, 36, 21, 39, 32, 41),
            bezier(6, 36, 15, 43, 21, 48)
        };
        float[][][] coverts = {
            bezier(1, 26, 7, 23, 15, 21),
            bezier(1, 28, 9, 26, 18, 25),
            bezier(1, 31, 10, 30, 19, 29),
            bezier(2, 33, 9, 34, 17, 34),
            bezier(3, 35, 8, 39, 13, 43)
        };

        paintFeathers(rgb, thick, zOff, primaries, 3.0f, 1.2f, 1.20f, 0.0f,
                packRgb(255, 248, 252), packRgb(247, 222, 233), packRgb(226, 188, 205), packRgb(204, 158, 178));
        paintFeathers(rgb, thick, zOff, secondaries, 3.1f, 1.3f, 1.65f, 0.35f,
                packRgb(255, 252, 254), packRgb(249, 228, 238), packRgb(222, 182, 200), packRgb(198, 152, 173));
        paintFeathers(rgb, thick, zOff, coverts, 3.2f, 1.45f, 2.15f, 0.70f,
                packRgb(255, 253, 255), packRgb(244, 216, 229), packRgb(216, 174, 193), packRgb(190, 144, 166));
    }

    private static void paintFeathers(
            int[][] rgb, float[][] thick, float[][] zOff,
            float[][][] curves, float r0, float r1, float layerThick, float layerZ,
            int cHi, int cMid, int cSh, int cEdge
    ) {
        float[] dt = new float[2];
        for (int idx = 0; idx < curves.length; idx++) {
            float[][] c = curves[idx];
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    distToCurve(x, y, c, dt);
                    float d = dt[0];
                    float t = dt[1];
                    float rad = r0 * (1.0f - t * 0.60f) + r1 * (t * 0.60f);
                    if (d <= rad) {
                        if (d < rad * 0.35f) {
                            rgb[y][x] = cHi;
                        } else if (d < rad * 0.70f) {
                            rgb[y][x] = (((x + y + idx) & 1) == 0) ? cMid : cHi;
                        } else {
                            rgb[y][x] = (t < 0.80f) ? cSh : cEdge;
                        }
                        thick[y][x] = layerThick;
                        zOff[y][x] = layerZ;
                    }
                }
            }
        }
    }

    /**
     * Style 1: Blue Ice Dragon Wings with Golden Claws - Matches Screenshot 2.
     */
    private static void buildIceDragonGoldenClaws(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] arm0 = bezier(2, 31, 9, 24, 15, 16);
        float[][] arm1 = bezier(15, 16, 25, 12, 36, 13);
        float[][] arm2 = bezier(36, 13, 45, 14, 54, 21);
        float[][] rib0 = bezier(6, 28, 5, 34, 6, 39);
        float[][] rib1 = bezier(15, 16, 16, 30, 14, 43);
        float[][] rib2 = bezier(36, 13, 26, 26, 19, 36);
        float[][] rib3 = bezier(36, 13, 42, 27, 46, 39);

        float[][] clawTop = bezier(15, 15, 19, 7, 27, 2);
        float[][] clawOuter = bezier(54, 21, 61, 24, 64, 33);
        float[][] clawRib0 = bezier(6, 39, 5, 42, 3, 45);
        float[][] clawRib1 = bezier(14, 43, 15, 49, 18, 55);
        float[][] clawRib2 = bezier(19, 36, 17, 43, 19, 50);
        float[][] clawRib3 = bezier(46, 39, 50, 45, 48, 53);

        float[][][] memPolys = {
            {{3, 30}, {9, 23}, {15, 16}, {16, 29}, {14, 41}, {12, 38}, {10, 40}, {8, 36}, {6, 38}},
            {{15, 16}, {25, 13}, {36, 13}, {26, 26}, {19, 36}, {17, 33}, {16, 29}},
            {{36, 13}, {42, 27}, {46, 38}, {42, 35}, {39, 37}, {35, 33}, {31, 37}, {27, 33}, {23, 36}, {19, 36}, {26, 26}},
            {{36, 13}, {45, 14}, {54, 21}, {50, 24}, {53, 28}, {49, 30}, {52, 34}, {48, 35}, {46, 38}, {42, 27}}
        };
        int[] memColors = {
            packRgb(10, 44, 96),
            packRgb(18, 92, 188),
            packRgb(34, 148, 242),
            packRgb(72, 196, 255),
            packRgb(125, 228, 255)
        };
        int[] boneColors = {packRgb(7, 26, 38), packRgb(14, 62, 86), packRgb(24, 96, 128)};
        int[] clawColors = {packRgb(148, 108, 42), packRgb(218, 178, 96), packRgb(248, 222, 144)};
        int[] cuffColors = {packRgb(8, 38, 52), packRgb(32, 118, 152)};

        float[] dt = new float[2];
        float[][][] bones = {arm0, arm1, arm2, rib0, rib1, rib2, rib3};
        float[] boneRads = {2.3f, 2.1f, 2.0f, 1.6f, 1.8f, 1.8f, 1.8f};

        float[][][] claws = {clawTop, clawOuter, clawRib0, clawRib1, clawRib2, clawRib3};
        float[] clawR0 = {3.1f, 3.1f, 1.7f, 2.4f, 2.3f, 2.5f};
        float[] clawR1 = {0.8f, 0.8f, 0.6f, 0.7f, 0.7f, 0.7f};

        int[][] cuffs = {{15, 16, 3}, {36, 13, 3}, {54, 21, 3}, {14, 43, 2}, {19, 36, 2}, {46, 39, 3}, {6, 39, 2}};

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean inMem = false;
                for (int p = 0; p < memPolys.length; p++) {
                    if (pointInPoly(x, y, memPolys[p])) {
                        inMem = true;
                        break;
                    }
                }
                if (inMem) {
                    float dMin = 999.0f;
                    for (int b = 0; b < bones.length; b++) {
                        distToCurve(x, y, bones[b], dt);
                        if (dt[0] < dMin) dMin = dt[0];
                    }
                    float dither = ((x * 37 + y * 13) & 3) * 0.45f;
                    int idx = Math.min(memColors.length - 1, Math.max(0, (int) ((dMin + dither) / 1.85f)));
                    rgb[y][x] = memColors[idx];
                    thick[y][x] = 1.0f;
                    zOff[y][x] = 0.0f;
                }

                for (int b = 0; b < bones.length; b++) {
                    distToCurve(x, y, bones[b], dt);
                    float rad = boneRads[b];
                    if (dt[0] <= rad) {
                        rgb[y][x] = (dt[0] > rad - 0.75f) ? boneColors[0] : (((x + y) % 3 == 0) ? boneColors[2] : boneColors[1]);
                        thick[y][x] = 2.2f;
                        zOff[y][x] = 0.15f;
                    }
                }

                for (int c = 0; c < claws.length; c++) {
                    distToCurve(x, y, claws[c], dt);
                    float rad = clawR0[c] * (1.0f - dt[1]) + clawR1[c] * dt[1];
                    if (dt[0] <= rad) {
                        rgb[y][x] = (dt[0] > rad - 0.7f) ? clawColors[0] : ((dt[1] > 0.55f || dt[0] < rad * 0.45f) ? clawColors[2] : clawColors[1]);
                        thick[y][x] = 2.5f;
                        zOff[y][x] = 0.25f;
                    }
                }

                for (int c = 0; c < cuffs.length; c++) {
                    float dxC = x - cuffs[c][0], dyC = y - cuffs[c][1];
                    float d = (float) Math.sqrt(dxC * dxC + dyC * dyC);
                    float crad = cuffs[c][2] + 0.4f;
                    if (d <= crad) {
                        rgb[y][x] = (d > crad - 0.75f) ? cuffColors[0] : cuffColors[1];
                        thick[y][x] = 2.7f;
                        zOff[y][x] = 0.30f;
                    }
                }
            }
        }
    }

    /**
     * Style 2: Demon Wings (Crimson / Black Bat Wings) - Matches Video 00:14-00:22.
     */
    private static void buildDemonBatWings(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] arm0 = bezier(1, 28, 11, 16, 23, 8);
        float[][] arm1 = bezier(23, 8, 42, 8, 63, 14);
        float[][] spike = bezier(23, 8, 25, 3, 28, 1);
        float[][] rib1 = bezier(23, 8, 18, 28, 14, 49);
        float[][] rib2 = bezier(23, 8, 29, 27, 33, 47);
        float[][] rib3 = bezier(39, 8, 45, 24, 50, 41);

        float[][][] memPolys = {
            {{2, 28}, {11, 16}, {23, 8}, {18, 28}, {14, 48}, {9, 41}, {4, 38}},
            {{23, 8}, {29, 27}, {33, 46}, {26, 40}, {20, 41}, {14, 48}, {18, 28}},
            {{23, 8}, {39, 8}, {45, 24}, {50, 40}, {43, 36}, {37, 38}, {33, 46}, {29, 27}},
            {{39, 8}, {52, 10}, {63, 14}, {57, 23}, {54, 30}, {50, 40}, {45, 24}}
        };
        int[] memColors = {
            packRgb(38, 4, 8),
            packRgb(74, 7, 15),
            packRgb(118, 11, 23),
            packRgb(166, 16, 32),
            packRgb(214, 24, 44)
        };
        float[][][] bones = {arm0, arm1, spike, rib1, rib2, rib3};
        float[] boneRads = {2.3f, 2.1f, 1.7f, 1.6f, 1.6f, 1.6f};
        float[] dt = new float[2];

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean inMem = false;
                for (int p = 0; p < memPolys.length; p++) {
                    if (pointInPoly(x, y, memPolys[p])) {
                        inMem = true;
                        break;
                    }
                }
                if (inMem) {
                    float dMin = 999.0f;
                    for (int b = 0; b < bones.length; b++) {
                        distToCurve(x, y, bones[b], dt);
                        if (dt[0] < dMin) dMin = dt[0];
                    }
                    float dither = ((x * 29 + y * 17) & 3) * 0.5f;
                    int idx = Math.min(memColors.length - 1, Math.max(0, (int) ((dMin + dither) / 1.9f)));
                    rgb[y][x] = memColors[idx];
                    thick[y][x] = 1.0f;
                    zOff[y][x] = 0.0f;
                }

                for (int b = 0; b < bones.length; b++) {
                    distToCurve(x, y, bones[b], dt);
                    float rad = boneRads[b] * (1.0f - dt[1] * 0.35f);
                    if (dt[0] <= rad) {
                        rgb[y][x] = (dt[0] > rad * 0.55f) ? packRgb(14, 5, 7) : (((x + y) % 2 == 0) ? packRgb(72, 18, 26) : packRgb(38, 10, 14));
                        thick[y][x] = 2.25f;
                        zOff[y][x] = 0.20f;
                    }
                }
            }
        }
    }

    /**
     * Style 3: 3D Red Dragon Skeleton Wings - Matches Video 00:26-00:36.
     */
    private static void buildRedDragonSkeleton(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] boneBridge = bezier(1, 27, 18, 20, 42, 23);
        float[][] scythe1 = bezier(14, 6, 22, 26, 13, 53);
        float[][] scythe2 = bezier(29, 3, 38, 27, 28, 55);
        float[][] scythe3 = bezier(45, 9, 56, 29, 44, 52);
        float[][] outerHorn = bezier(46, 14, 57, 22, 63, 38);

        float[][][] memPolys = {
            {{2, 27}, {15, 11}, {20, 27}, {14, 50}, {7, 42}, {3, 35}},
            {{16, 12}, {30, 8}, {35, 28}, {28, 52}, {21, 45}, {14, 50}, {20, 27}},
            {{30, 8}, {46, 13}, {52, 29}, {44, 49}, {36, 44}, {28, 52}, {35, 28}},
            {{46, 13}, {56, 22}, {62, 36}, {53, 39}, {44, 49}, {52, 29}}
        };
        int[] memColors = {
            packRgb(52, 8, 16),
            packRgb(86, 14, 26),
            packRgb(124, 22, 38),
            packRgb(158, 32, 50)
        };
        float[][][] bones = {boneBridge, scythe1, scythe2, scythe3, outerHorn};
        float[] boneMidRads = {2.4f, 2.7f, 2.9f, 2.8f, 2.3f};
        float[] dt = new float[2];

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean inMem = false;
                for (int p = 0; p < memPolys.length; p++) {
                    if (pointInPoly(x, y, memPolys[p])) {
                        inMem = true;
                        break;
                    }
                }
                if (inMem) {
                    float dMin = 999.0f;
                    for (int b = 1; b <= 3; b++) {
                        distToCurve(x, y, bones[b], dt);
                        if (dt[0] < dMin) dMin = dt[0];
                    }
                    float dither = ((x * 23 + y * 19) & 3) * 0.45f;
                    int idx = Math.min(memColors.length - 1, Math.max(0, (int) ((dMin + dither) / 2.1f)));
                    rgb[y][x] = memColors[idx];
                    thick[y][x] = 1.05f;
                    zOff[y][x] = 0.0f;
                }

                for (int b = 0; b < bones.length; b++) {
                    distToCurve(x, y, bones[b], dt);
                    float taper = 1.0f - 0.55f * Math.abs(dt[1] - 0.45f) * 1.6f;
                    float rad = Math.max(0.8f, boneMidRads[b] * taper);
                    if (dt[0] <= rad) {
                        if (dt[0] > rad - 0.75f) {
                            rgb[y][x] = packRgb(72, 12, 20);
                        } else if (dt[0] < rad * 0.42f) {
                            rgb[y][x] = packRgb(232, 68, 86);
                        } else {
                            rgb[y][x] = packRgb(172, 34, 50);
                        }
                        thick[y][x] = 2.65f;
                        zOff[y][x] = 0.45f * (float) Math.sin(dt[1] * Math.PI);
                    }
                }
            }
        }
    }

    /**
     * Style 4: Phoenix Flame Wings - Matches Video 00:39.
     */
    private static void buildPhoenixFlameWings(int[][] rgb, float[][] thick, float[][] zOff) {
        buildAngel2025(rgb, thick, zOff);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int c = rgb[y][x];
                if (c != 0) {
                    int r = (c >> 16) & 0xFF;
                    int g = (c >> 8) & 0xFF;
                    int b = c & 0xFF;
                    float lum = (r + g + b) / 3.0f;
                    float ridge = (lum - 195.0f) / 60.0f;
                    float dxP = (x - 8) * 0.82f, dyP = (y - 29) * 1.08f;
                    float dist = (float) Math.sqrt(dxP * dxP + dyP * dyP) - ridge * 4.5f + ((x * 19 + y * 31) & 3) * 0.9f;
                    if (dist < 13.0f) {
                        rgb[y][x] = packRgb(255, 245, 135);
                    } else if (dist < 22.0f) {
                        rgb[y][x] = packRgb(255, 192, 46);
                    } else if (dist < 31.0f) {
                        rgb[y][x] = packRgb(246, 112, 24);
                    } else if (dist < 40.0f) {
                        rgb[y][x] = packRgb(212, 38, 18);
                    } else {
                        rgb[y][x] = packRgb(138, 14, 14);
                    }
                }
            }
        }
        int[][] embers = {{19, 2}, {32, 4}, {47, 6}, {59, 3}, {64, 10}, {63, 25}, {56, 39}, {44, 47}, {27, 54}};
        for (int i = 0; i < embers.length; i++) {
            int ex = embers[i][0];
            int ey = embers[i][1];
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (Math.abs(dx) + Math.abs(dy) <= 1 && ex + dx >= 0 && ex + dx < W && ey + dy >= 0 && ey + dy < H) {
                        rgb[ey + dy][ex + dx] = (dx == 0 && dy == 0) ? packRgb(255, 238, 110) : packRgb(255, 128, 24);
                        thick[ey + dy][ex + dx] = 1.6f;
                    }
                }
            }
        }
    }

    /**
     * Style 5: Valhalla Golden Mecha / Cosmic Crystal Blade Wings - Matches Video 00:41-00:48.
     */
    private static void buildValhallaGoldMechaWings(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] arch1 = bezier(2, 29, 14, 15, 32, 5);
        float[][] arch2 = bezier(32, 5, 48, 11, 63, 18);
        float[][] hornTop = bezier(30, 6, 35, 2, 42, 1);
        float[][] guard = bezier(3, 30, 10, 39, 15, 50);

        float[][][] blades = {
            bezier(11, 24, 15, 38, 19, 54),
            bezier(18, 19, 24, 36, 29, 52),
            bezier(26, 14, 34, 32, 40, 49),
            bezier(35, 12, 44, 28, 50, 44),
            bezier(44, 14, 52, 25, 58, 38),
            bezier(52, 17, 58, 24, 63, 31)
        };
        float[] dt = new float[2];

        for (int idx = 0; idx < blades.length; idx++) {
            float[][] b = blades[idx];
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    distToCurve(x, y, b, dt);
                    float rad = 3.2f * (1.0f - dt[1] * 0.58f) + 0.9f * (dt[1] * 0.58f);
                    if (dt[0] <= rad) {
                        if (dt[0] < rad * 0.36f) {
                            rgb[y][x] = packRgb(180, 248, 255);
                        } else if (dt[0] < rad * 0.68f) {
                            rgb[y][x] = (((x + y + idx) & 1) == 0) ? packRgb(58, 188, 248) : packRgb(138, 96, 250);
                        } else {
                            rgb[y][x] = packRgb(38, 52, 148);
                        }
                        thick[y][x] = 1.45f;
                        zOff[y][x] = -0.15f;
                    }
                }
            }
        }

        float[][][] frames = {arch1, arch2, hornTop, guard};
        float[] frameRads = {3.2f, 2.9f, 2.2f, 2.5f};
        for (int f = 0; f < frames.length; f++) {
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    distToCurve(x, y, frames[f], dt);
                    float rad = frameRads[f];
                    if (dt[0] <= rad) {
                        if (dt[0] > rad - 0.8f) {
                            rgb[y][x] = packRgb(132, 88, 22);
                        } else if (dt[0] < rad * 0.44f) {
                            rgb[y][x] = packRgb(255, 240, 150);
                        } else {
                            rgb[y][x] = packRgb(232, 182, 64);
                        }
                        thick[y][x] = 2.65f;
                        zOff[y][x] = 0.35f;
                    }
                }
            }
        }
    }

    /**
     * Style 8: Tinh Vân Ngân Hà (Lunar Store Nebula / Multiverse Galaxy Wings).
     * Golden celestial astrolabe arch + 5 cosmic nebula feather-blades + glowing starlight core voxels.
     */
    private static void buildNebulaGalaxyWings(int[][] rgb, float[][] thick, float[][] zOff) {
        buildAngel2025(rgb, thick, zOff);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (rgb[y][x] == 0) continue;
                float nx = x / (float) W;
                float ny = y / (float) H;
                float swirl = (float) Math.sin(nx * 9.5f - ny * 6.8f) * 0.5f + 0.5f;
                int hash = (x * 73 + y * 137) & 31;
                if (hash == 0) {
                    rgb[y][x] = packRgb(255, 255, 255);
                    thick[y][x] = 2.15f;
                } else if (hash == 5) {
                    rgb[y][x] = packRgb(118, 247, 255);
                    thick[y][x] = 1.95f;
                } else if (ny < 0.24f || thick[y][x] > 2.25f) {
                    rgb[y][x] = (swirl > 0.55f) ? packRgb(250, 204, 21) : packRgb(168, 85, 247);
                } else if (swirl > 0.68f) {
                    rgb[y][x] = packRgb(56, 189, 248);
                } else if (swirl > 0.38f) {
                    rgb[y][x] = packRgb(124, 58, 237);
                } else {
                    rgb[y][x] = packRgb(30, 12, 68);
                }
            }
        }
        // Celestial golden astrolabe ring on shoulder joint
        float[] dt = new float[2];
        float[][] astroRing = bezier(4, 22, 16, 14, 24, 26);
        for (int y = 8; y < 36; y++) {
            for (int x = 2; x < 28; x++) {
                distToCurve(x, y, astroRing, dt);
                if (dt[0] <= 1.8f) {
                    rgb[y][x] = dt[0] < 0.8f ? packRgb(255, 247, 174) : packRgb(244, 180, 26);
                    thick[y][x] = 2.8f;
                    zOff[y][x] = 0.42f;
                }
            }
        }
    }

    /**
     * Style 9: Anh Đào Sakura (Lunar Store Japanese Cherry Tree Blossom Wings).
     * Sculpted dark cherry-wood bonsai branches + 3D clusters of blooming pink/white Sakura blossoms.
     */
    private static void buildSakuraCherryTreeWings(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] trunk = bezier(1, 30, 14, 18, 32, 9);
        float[][] outerBranch = bezier(32, 9, 48, 8, 63, 4);
        float[][] midBranch = bezier(18, 20, 34, 24, 54, 22);
        float[][] lowBranch = bezier(11, 25, 24, 36, 40, 44);
        float[][][] branches = {trunk, outerBranch, midBranch, lowBranch};
        float[] branchRads = {2.7f, 2.1f, 1.9f, 1.7f};
        float[] dt = new float[2];

        // Lush blossom canopy cloud clusters along the boughs
        int[][] canopyCenters = {
            {14, 17, 9}, {24, 13, 10}, {36, 10, 11}, {48, 9, 10}, {58, 7, 7},
            {22, 25, 9}, {34, 24, 10}, {46, 22, 9}, {19, 35, 8}, {31, 39, 9}, {41, 44, 7}
        };
        for (int c = 0; c < canopyCenters.length; c++) {
            int cx = canopyCenters[c][0], cy = canopyCenters[c][1], cr = canopyCenters[c][2];
            for (int y = Math.max(0, cy - cr); y <= Math.min(H - 1, cy + cr); y++) {
                for (int x = Math.max(0, cx - cr); x <= Math.min(W - 1, cx + cr); x++) {
                    float dx = (x - cx) * 0.92f, dy = (y - cy) * 1.12f;
                    float d = (float) Math.sqrt(dx * dx + dy * dy) + ((x * 19 + y * 37) & 3) * 0.55f;
                    if (d <= cr) {
                        int pat = (x * 11 + y * 23) & 7;
                        if (pat == 0) {
                            rgb[y][x] = packRgb(250, 204, 21); // Golden stamen
                            thick[y][x] = 2.1f;
                        } else if (d < cr * 0.42f) {
                            rgb[y][x] = packRgb(255, 241, 246);
                            thick[y][x] = 1.95f;
                        } else if (d < cr * 0.76f) {
                            rgb[y][x] = packRgb(249, 168, 212);
                            thick[y][x] = 1.70f;
                        } else {
                            rgb[y][x] = packRgb(219, 39, 119);
                            thick[y][x] = 1.40f;
                        }
                        zOff[y][x] = 0.18f * (1.0f - d / cr);
                    }
                }
            }
        }

        // Sculpted 3D Cherry-Wood Branches weaving through the blossoms
        for (int b = 0; b < branches.length; b++) {
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    distToCurve(x, y, branches[b], dt);
                    float rad = branchRads[b] * (1.0f - dt[1] * 0.35f);
                    if (dt[0] <= rad) {
                        rgb[y][x] = dt[0] < rad * 0.45f ? packRgb(109, 58, 44) : packRgb(62, 31, 24);
                        thick[y][x] = 2.75f;
                        zOff[y][x] = 0.38f;
                    }
                }
            }
        }
    }

    /**
     * Style 10: Hàn Băng Đế Vương (Lunar Store Ice King / Ice Blade Wings).
     * Silver-platinum frost armor frame + 6 razor-sharp faceted glacier crystal blades.
     */
    private static void buildIceKingFrostBladeWings(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] topSpine = bezier(2, 28, 18, 12, 42, 4);
        float[][] outerTip = bezier(42, 4, 54, 6, 65, 2);
        float[][][] iceBlades = {
            bezier(10, 24, 12, 39, 14, 55),
            bezier(18, 19, 22, 37, 25, 53),
            bezier(27, 13, 33, 33, 38, 49),
            bezier(36, 9, 44, 27, 50, 43),
            bezier(45, 7, 53, 21, 59, 35),
            bezier(53, 6, 59, 16, 64, 24)
        };
        float[] dt = new float[2];

        for (int idx = 0; idx < iceBlades.length; idx++) {
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    distToCurve(x, y, iceBlades[idx], dt);
                    float rad = 3.8f * (1.0f - dt[1] * 0.72f) + 0.65f;
                    if (dt[0] <= rad) {
                        if (dt[0] < rad * 0.32f) {
                            rgb[y][x] = packRgb(240, 249, 255);
                            thick[y][x] = 2.25f;
                        } else if (dt[0] < rad * 0.68f) {
                            rgb[y][x] = packRgb(56, 189, 248);
                            thick[y][x] = 1.75f;
                        } else {
                            rgb[y][x] = packRgb(3, 105, 161);
                            thick[y][x] = 1.35f;
                        }
                        zOff[y][x] = -0.10f;
                    }
                }
            }
        }

        float[][][] silverFrames = {topSpine, outerTip};
        for (int f = 0; f < silverFrames.length; f++) {
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    distToCurve(x, y, silverFrames[f], dt);
                    float rad = (f == 0) ? 3.2f : 2.5f;
                    if (dt[0] <= rad) {
                        rgb[y][x] = dt[0] < rad * 0.45f ? packRgb(248, 250, 252) : (dt[0] < rad * 0.78f ? packRgb(148, 163, 184) : packRgb(14, 116, 144));
                        thick[y][x] = 2.85f;
                        zOff[y][x] = 0.40f;
                    }
                }
            }
        }
    }

    /**
     * Style 11: Huyết Nguyệt Ác Ma (Lunar Store Blood Moon / Archfiend Demon Wings).
     * Charred obsidian bone arch + molten crimson blood-vein claws & jagged bat-scythe membranes.
     */
    private static void buildBloodMoonArchfiendWings(int[][] rgb, float[][] thick, float[][] zOff) {
        buildDemonBatWings(rgb, thick, zOff);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int c = rgb[y][x];
                if (c == 0) continue;
                if (thick[y][x] >= 2.2f) {
                    // Obsidian bone with glowing crimson magma core
                    boolean magmaCore = ((x + y) % 5 == 0);
                    rgb[y][x] = magmaCore ? packRgb(255, 56, 92) : packRgb(24, 24, 29);
                    thick[y][x] = 2.85f;
                } else {
                    float pulse = (float) Math.sin(x * 0.35f + y * 0.22f);
                    if (pulse > 0.62f) {
                        rgb[y][x] = packRgb(239, 68, 68);
                    } else if (pulse > 0.0f) {
                        rgb[y][x] = packRgb(127, 29, 29);
                    } else {
                        rgb[y][x] = packRgb(42, 10, 18);
                    }
                }
            }
        }
    }

    /**
     * Style 12: Hồ Điệp Tinh Linh (Lunar Store Butterfly / Monarch Fairy Wings).
     * Classic 4-lobed Swallowtail Butterfly silhouette with velvet-gold vein lattice & iridescent stained-glass cells.
     */
    private static void buildButterflyFairyWings(int[][] rgb, float[][] thick, float[][] zOff) {
        float[][] forewingPoly = {
            {2, 28}, {12, 12}, {30, 3}, {52, 2}, {64, 8}, {61, 20}, {48, 28}, {28, 30}, {8, 30}
        };
        float[][] hindwingPoly = {
            {4, 30}, {28, 30}, {44, 35}, {39, 46}, {32, 56}, {26, 48}, {15, 49}, {7, 41}
        };
        float[][][] veins = {
            bezier(3, 28, 26, 12, 62, 8),
            bezier(6, 28, 28, 20, 56, 19),
            bezier(6, 29, 24, 27, 46, 27),
            bezier(5, 31, 22, 36, 39, 44),
            bezier(5, 31, 18, 42, 31, 55)
        };
        float[] dt = new float[2];

        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean inFore = pointInPoly(x, y, forewingPoly);
                boolean inHind = pointInPoly(x, y, hindwingPoly);
                if (!inFore && !inHind) continue;

                // Check outer velvet border
                boolean nearEdge = !pointInPoly(x + 2, y, forewingPoly) && !pointInPoly(x + 2, y, hindwingPoly)
                    || !pointInPoly(x, y - 2, forewingPoly) && !pointInPoly(x, y - 2, hindwingPoly)
                    || !pointInPoly(x, y + 2, forewingPoly) && !pointInPoly(x, y + 2, hindwingPoly);

                float minVein = 999.0f;
                for (int v = 0; v < veins.length; v++) {
                    distToCurve(x, y, veins[v], dt);
                    if (dt[0] < minVein) minVein = dt[0];
                }

                if (nearEdge) {
                    boolean spot = ((x * 13 + y * 7) % 9 == 0);
                    rgb[y][x] = spot ? packRgb(254, 240, 138) : packRgb(15, 23, 42);
                    thick[y][x] = 2.25f;
                    zOff[y][x] = 0.22f;
                } else if (minVein <= 1.35f) {
                    rgb[y][x] = minVein < 0.65f ? packRgb(250, 204, 21) : packRgb(17, 24, 39);
                    thick[y][x] = 2.35f;
                    zOff[y][x] = 0.25f;
                } else {
                    float grad = (x / (float) W) * 0.65f + (y / (float) H) * 0.35f;
                    if (grad < 0.34f) {
                        rgb[y][x] = packRgb(45, 212, 191); // Emerald-Turquoise inner glow
                    } else if (grad < 0.62f) {
                        rgb[y][x] = packRgb(56, 189, 248); // Sky Cyan midwing
                    } else {
                        rgb[y][x] = packRgb(192, 132, 252); // Iridescent Violet wingtip
                    }
                    thick[y][x] = 1.45f;
                    zOff[y][x] = 0.05f;
                }
            }
        }
    }

    // =========================================================================
    // Geometry & Curve Helpers
    // =========================================================================

    private static float[][] bezier(float x0, float y0, float x1, float y1, float x2, float y2) {
        int steps = 20;
        float[][] pts = new float[steps + 1][2];
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float mt = 1.0f - t;
            pts[i][0] = mt * mt * x0 + 2.0f * mt * t * x1 + t * t * x2;
            pts[i][1] = mt * mt * y0 + 2.0f * mt * t * y1 + t * t * y2;
        }
        return pts;
    }

    private static void distToCurve(float px, float py, float[][] pts, float[] outDistAndT) {
        float bestDSq = 1e12f;
        float bestT = 0.0f;
        int n = pts.length - 1;
        for (int i = 0; i < n; i++) {
            float x1 = pts[i][0], y1 = pts[i][1];
            float x2 = pts[i + 1][0], y2 = pts[i + 1][1];
            float dx = x2 - x1, dy = y2 - y1;
            float lenSq = dx * dx + dy * dy;
            float lt = 0.0f;
            if (lenSq > 1e-6f) {
                lt = ((px - x1) * dx + (py - y1) * dy) / lenSq;
                if (lt < 0.0f) lt = 0.0f;
                else if (lt > 1.0f) lt = 1.0f;
            }
            float rx = px - (x1 + lt * dx), ry = py - (y1 + lt * dy);
            float dSq = rx * rx + ry * ry;
            if (dSq < bestDSq) {
                bestDSq = dSq;
                bestT = (i + lt) / (float) n;
            }
        }
        outDistAndT[0] = (float) Math.sqrt(bestDSq);
        outDistAndT[1] = bestT;
    }

    private static boolean pointInPoly(float x, float y, float[][] poly) {
        boolean inside = false;
        int n = poly.length;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            float xi = poly[i][0], yi = poly[i][1];
            float xj = poly[j][0], yj = poly[j][1];
            if (((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi + 1e-6f) + xi)) {
                inside = !inside;
            }
        }
        return inside;
    }
}
