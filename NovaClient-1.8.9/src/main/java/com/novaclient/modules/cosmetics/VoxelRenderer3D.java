package com.novaclient.modules.cosmetics;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

/**
 * Blockbench/Lunar-grade 3D shaded voxel, tapered beam, octahedron crystal,
 * and volumetric membrane primitives with directional face shading and precomputed trig tables.
 */
public final class VoxelRenderer3D {
    private static final float[] RING_COS = new float[37];
    private static final float[] RING_SIN = new float[37];

    static {
        for (int i = 0; i <= 36; i++) {
            double ang = Math.toRadians(i * 10.0);
            RING_COS[i] = (float) Math.cos(ang);
            RING_SIN[i] = (float) Math.sin(ang);
        }
    }

    private VoxelRenderer3D() {}

    public static void drawShadedBox(float cx, float cy, float cz, float w, float h, float d, int argb, float alpha) {
        float hx = w * 0.5f;
        float hy = h * 0.5f;
        float hz = d * 0.5f;
        drawShadedBoxBounds(cx - hx, cy - hy, cz - hz, cx + hx, cy + hy, cz + hz, argb, alpha);
    }

    public static void drawShadedBoxBounds(float x0, float y0, float z0, float x1, float y1, float z1, int argb, float alpha) {
        float r = ((argb >> 16) & 0xFF) / 255.0f;
        float g = ((argb >> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;

        float rt = Math.min(1.0f, r * 1.06f);
        float gt = Math.min(1.0f, g * 1.06f);
        float bt = Math.min(1.0f, b * 1.06f);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);

        // Top (+Y): bright specular highlight
        quad(wr, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, rt, gt, bt, alpha);
        // Bottom (-Y): deep shadow
        quad(wr, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.58f, g * 0.58f, b * 0.58f, alpha);
        // Front (+Z) & Back (-Z)
        quad(wr, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.92f, g * 0.92f, b * 0.92f, alpha);
        quad(wr, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.84f, g * 0.84f, b * 0.84f, alpha);
        // Right (+X) & Left (-X)
        quad(wr, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.77f, g * 0.77f, b * 0.77f, alpha);
        quad(wr, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.72f, g * 0.72f, b * 0.72f, alpha);

        tess.draw();
    }

    /**
     * Draws a 3D 6-sided tapered beam/feather/blade from base (x0,y0,z0) with size (h0,d0)
     * to tip (x1,y1,z1) with size (h1,d1) and smooth base-to-tip color gradient.
     */
    public static void drawTaperedBeamX(float x0, float y0, float z0, float h0, float d0,
                                        float x1, float y1, float z1, float h1, float d1,
                                        int baseArgb, int tipArgb, float alpha) {
        float r0 = ((baseArgb >> 16) & 0xFF) / 255.0f;
        float g0 = ((baseArgb >> 8) & 0xFF) / 255.0f;
        float b0 = (baseArgb & 0xFF) / 255.0f;

        float r1 = ((tipArgb >> 16) & 0xFF) / 255.0f;
        float g1 = ((tipArgb >> 8) & 0xFF) / 255.0f;
        float b1 = (tipArgb & 0xFF) / 255.0f;

        float hy0 = h0 * 0.5f, hz0 = d0 * 0.5f;
        float hy1 = h1 * 0.5f, hz1 = d1 * 0.5f;

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);

        // Top (+Y)
        gradQuad(wr,
            x0, y0 + hy0, z0 + hz0, x0, y0 + hy0, z0 - hz0,
            x1, y1 + hy1, z1 - hz1, x1, y1 + hy1, z1 + hz1,
            r0, g0, b0, r1, g1, b1, 1.0f, alpha);
        // Bottom (-Y)
        gradQuad(wr,
            x0, y0 - hy0, z0 - hz0, x0, y0 - hy0, z0 + hz0,
            x1, y1 - hy1, z1 + hz1, x1, y1 - hy1, z1 - hz1,
            r0, g0, b0, r1, g1, b1, 0.60f, alpha);
        // Front (+Z)
        gradQuad(wr,
            x0, y0 - hy0, z0 + hz0, x0, y0 + hy0, z0 + hz0,
            x1, y1 + hy1, z1 + hz1, x1, y1 - hy1, z1 + hz1,
            r0, g0, b0, r1, g1, b1, 0.91f, alpha);
        // Back (-Z)
        gradQuad(wr,
            x0, y0 + hy0, z0 - hz0, x0, y0 - hy0, z0 - hz0,
            x1, y1 - hy1, z1 - hz1, x1, y1 + hy1, z1 - hz1,
            r0, g0, b0, r1, g1, b1, 0.84f, alpha);
        // Base cap
        quad(wr,
            x0, y0 - hy0, z0 - hz0, x0, y0 - hy0, z0 + hz0,
            x0, y0 + hy0, z0 + hz0, x0, y0 + hy0, z0 - hz0,
            r0 * 0.74f, g0 * 0.74f, b0 * 0.74f, alpha);
        // Tip cap
        quad(wr,
            x1, y1 - hy1, z1 + hz1, x1, y1 - hy1, z1 - hz1,
            x1, y1 + hy1, z1 - hz1, x1, y1 + hy1, z1 + hz1,
            r1 * 0.78f, g1 * 0.78f, b1 * 0.78f, alpha);

        tess.draw();
    }

    /**
     * Vertical tapered beam along Y axis (for swords, horns, crystal spires, crown spikes).
     */
    public static void drawTaperedBeamY(float x0, float y0, float z0, float w0, float d0,
                                        float x1, float y1, float z1, float w1, float d1,
                                        int baseArgb, int tipArgb, float alpha) {
        float r0 = ((baseArgb >> 16) & 0xFF) / 255.0f;
        float g0 = ((baseArgb >> 8) & 0xFF) / 255.0f;
        float b0 = (baseArgb & 0xFF) / 255.0f;

        float r1 = ((tipArgb >> 16) & 0xFF) / 255.0f;
        float g1 = ((tipArgb >> 8) & 0xFF) / 255.0f;
        float b1 = (tipArgb & 0xFF) / 255.0f;

        float hx0 = w0 * 0.5f, hz0 = d0 * 0.5f;
        float hx1 = w1 * 0.5f, hz1 = d1 * 0.5f;

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);

        // Front (+Z)
        gradQuad(wr,
            x0 - hx0, y0, z0 + hz0, x0 + hx0, y0, z0 + hz0,
            x1 + hx1, y1, z1 + hz1, x1 - hx1, y1, z1 + hz1,
            r0, g0, b0, r1, g1, b1, 0.92f, alpha);
        // Back (-Z)
        gradQuad(wr,
            x0 + hx0, y0, z0 - hz0, x0 - hx0, y0, z0 - hz0,
            x1 - hx1, y1, z1 - hz1, x1 + hx1, y1, z1 - hz1,
            r0, g0, b0, r1, g1, b1, 0.84f, alpha);
        // Right (+X)
        gradQuad(wr,
            x0 + hx0, y0, z0 + hz0, x0 + hx0, y0, z0 - hz0,
            x1 + hx1, y1, z1 - hz1, x1 + hx1, y1, z1 + hz1,
            r0, g0, b0, r1, g1, b1, 0.77f, alpha);
        // Left (-X)
        gradQuad(wr,
            x0 - hx0, y0, z0 - hz0, x0 - hx0, y0, z0 + hz0,
            x1 - hx1, y1, z1 + hz1, x1 - hx1, y1, z1 - hz1,
            r0, g0, b0, r1, g1, b1, 0.72f, alpha);

        tess.draw();
    }

    /**
     * Draws an 8-faceted 3D octahedron diamond crystal centered at (cx,cy,cz).
     */
    public static void drawOctahedronCrystal(float cx, float cy, float cz, float rx, float ry, float rz,
                                             int midArgb, int tipArgb, float alpha) {
        float rm = ((midArgb >> 16) & 0xFF) / 255.0f;
        float gm = ((midArgb >> 8) & 0xFF) / 255.0f;
        float bm = (midArgb & 0xFF) / 255.0f;

        float rt = ((tipArgb >> 16) & 0xFF) / 255.0f;
        float gt = ((tipArgb >> 8) & 0xFF) / 255.0f;
        float bt = (tipArgb & 0xFF) / 255.0f;

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);

        // Top pyramid (+Y)
        tri(wr, cx, cy + ry, cz, cx - rx, cy, cz + rz, cx + rx, cy, cz + rz, rt, gt, bt, rm * 0.95f, gm * 0.95f, bm * 0.95f, alpha);
        tri(wr, cx, cy + ry, cz, cx + rx, cy, cz + rz, cx + rx, cy, cz - rz, rt, gt, bt, rm * 0.80f, gm * 0.80f, bm * 0.80f, alpha);
        tri(wr, cx, cy + ry, cz, cx + rx, cy, cz - rz, cx - rx, cy, cz - rz, rt, gt, bt, rm * 0.86f, gm * 0.86f, bm * 0.86f, alpha);
        tri(wr, cx, cy + ry, cz, cx - rx, cy, cz - rz, cx - rx, cy, cz + rz, rt, gt, bt, rm * 0.74f, gm * 0.74f, bm * 0.74f, alpha);

        // Bottom pyramid (-Y)
        tri(wr, cx, cy - ry, cz, cx + rx, cy, cz + rz, cx - rx, cy, cz + rz, rt * 0.68f, gt * 0.68f, bt * 0.68f, rm * 0.88f, gm * 0.88f, bm * 0.88f, alpha);
        tri(wr, cx, cy - ry, cz, cx + rx, cy, cz - rz, cx + rx, cy, cz + rz, rt * 0.65f, gt * 0.65f, bt * 0.65f, rm * 0.74f, gm * 0.74f, bm * 0.74f, alpha);
        tri(wr, cx, cy - ry, cz, cx - rx, cy, cz - rz, cx + rx, cy, cz - rz, rt * 0.68f, gt * 0.68f, bt * 0.68f, rm * 0.80f, gm * 0.80f, bm * 0.80f, alpha);
        tri(wr, cx, cy - ry, cz, cx - rx, cy, cz + rz, cx - rx, cy, cz - rz, rt * 0.62f, gt * 0.62f, bt * 0.62f, rm * 0.70f, gm * 0.70f, bm * 0.70f, alpha);

        tess.draw();
    }

    /**
     * Draws a double-sided 3D membrane/cloth quad with subtle depth thickness between two bones/edges.
     */
    public static void drawMembraneQuad3D(float x1, float y1, float z1, float x2, float y2, float z2,
                                          float x3, float y3, float z3, float x4, float y4, float z4,
                                          float halfThick, int topArgb, int botArgb, float alpha) {
        float r1 = ((topArgb >> 16) & 0xFF) / 255.0f;
        float g1 = ((topArgb >> 8) & 0xFF) / 255.0f;
        float b1 = (topArgb & 0xFF) / 255.0f;
        float r2 = ((botArgb >> 16) & 0xFF) / 255.0f;
        float g2 = ((botArgb >> 8) & 0xFF) / 255.0f;
        float b2 = (botArgb & 0xFF) / 255.0f;

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);

        // Front side (+Z offset)
        wr.pos(x1, y1, z1 + halfThick).color(r1 * 0.94f, g1 * 0.94f, b1 * 0.94f, alpha).endVertex();
        wr.pos(x2, y2, z2 + halfThick).color(r1 * 0.94f, g1 * 0.94f, b1 * 0.94f, alpha).endVertex();
        wr.pos(x3, y3, z3 + halfThick).color(r2 * 0.86f, g2 * 0.86f, b2 * 0.86f, alpha).endVertex();
        wr.pos(x4, y4, z4 + halfThick).color(r2 * 0.86f, g2 * 0.86f, b2 * 0.86f, alpha).endVertex();

        // Back side (-Z offset)
        wr.pos(x2, y2, z2 - halfThick).color(r1 * 0.82f, g1 * 0.82f, b1 * 0.82f, alpha).endVertex();
        wr.pos(x1, y1, z1 - halfThick).color(r1 * 0.82f, g1 * 0.82f, b1 * 0.82f, alpha).endVertex();
        wr.pos(x4, y4, z4 - halfThick).color(r2 * 0.74f, g2 * 0.74f, b2 * 0.74f, alpha).endVertex();
        wr.pos(x3, y3, z3 - halfThick).color(r2 * 0.74f, g2 * 0.74f, b2 * 0.74f, alpha).endVertex();

        tess.draw();
    }

    public static void drawGradientQuad(float x1, float y1, float z1, float x2, float y2, float z2,
                                        float x3, float y3, float z3, float x4, float y4, float z4,
                                        int topArgb, int botArgb, float alpha) {
        drawMembraneQuad3D(x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, 0.008f, topArgb, botArgb, alpha);
    }

    public static void drawRing3D(float radius, float thickness, int argb, float alpha) {
        float r = ((argb >> 16) & 0xFF) / 255.0f;
        float g = ((argb >> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;
        float inner = Math.max(0.01f, radius - thickness);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUAD_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i <= 36; i++) {
            float cos = RING_COS[i];
            float sin = RING_SIN[i];
            wr.pos(cos * inner, 0.0, sin * inner).color(r * 0.85f, g * 0.85f, b * 0.85f, alpha).endVertex();
            wr.pos(cos * radius, 0.0, sin * radius).color(r, g, b, alpha).endVertex();
        }
        tess.draw();
    }

    private static void quad(WorldRenderer wr, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4,
                             float r, float g, float b, float a) {
        wr.pos(x1, y1, z1).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x3, y3, z3).color(r, g, b, a).endVertex();
        wr.pos(x4, y4, z4).color(r, g, b, a).endVertex();
    }

    private static void gradQuad(WorldRenderer wr, float x1, float y1, float z1, float x2, float y2, float z2,
                                 float x3, float y3, float z3, float x4, float y4, float z4,
                                 float r0, float g0, float b0, float r1, float g1, float b1,
                                 float shade, float a) {
        wr.pos(x1, y1, z1).color(r0 * shade, g0 * shade, b0 * shade, a).endVertex();
        wr.pos(x2, y2, z2).color(r0 * shade, g0 * shade, b0 * shade, a).endVertex();
        wr.pos(x3, y3, z3).color(r1 * shade, g1 * shade, b1 * shade, a).endVertex();
        wr.pos(x4, y4, z4).color(r1 * shade, g1 * shade, b1 * shade, a).endVertex();
    }

    private static void tri(WorldRenderer wr, float x1, float y1, float z1, float x2, float y2, float z2,
                            float x3, float y3, float z3,
                            float r1, float g1, float b1, float r2, float g2, float b2, float a) {
        wr.pos(x1, y1, z1).color(r1, g1, b1, a).endVertex();
        wr.pos(x2, y2, z2).color(r2, g2, b2, a).endVertex();
        wr.pos(x3, y3, z3).color(r2, g2, b2, a).endVertex();
    }

    public static int shade(int argb, float factor) {
        int a = (argb >> 24) & 0xFF;
        int r = Math.max(0, Math.min(255, Math.round(((argb >> 16) & 0xFF) * factor)));
        int g = Math.max(0, Math.min(255, Math.round(((argb >> 8) & 0xFF) * factor)));
        int b = Math.max(0, Math.min(255, Math.round((argb & 0xFF) * factor)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int lerpColor(int c1, int c2, float t) {
        float cl = Math.max(0.0f, Math.min(1.0f, t));
        int a = (c1 >> 24) & 0xFF;
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int r = Math.round(r1 + (r2 - r1) * cl);
        int g = Math.round(g1 + (g2 - g1) * cl);
        int b = Math.round(b1 + (b2 - b1) * cl);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
