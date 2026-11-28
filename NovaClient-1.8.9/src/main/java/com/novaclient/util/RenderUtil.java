package com.novaclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

import java.awt.Color;

/**
 * Lightweight 2D rendering utilities for NovaClient HUD and GUIs.
 */
public final class RenderUtil {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final float[] COS_LUT = new float[25];
    private static final float[] SIN_LUT = new float[25];
    private static final float[] CIRCLE_COS = new float[30];
    private static final float[] CIRCLE_SIN = new float[30];

    static {
        for (int i = 0; i <= 24; i++) {
            double rad = Math.toRadians(i * 15);
            COS_LUT[i] = (float) Math.cos(rad);
            SIN_LUT[i] = (float) Math.sin(rad);
        }
        for (int i = 0; i < 30; i++) {
            double rad = Math.toRadians(i * 12);
            CIRCLE_COS[i] = (float) Math.cos(rad);
            CIRCLE_SIN[i] = (float) Math.sin(rad);
        }
    }

    private RenderUtil() {}

    public static int getChromaColor(long offsetMs) {
        float hue = ((System.currentTimeMillis() + offsetMs) % 4000L) / 4000.0f;
        return Color.HSBtoRGB(hue, 0.75f, 1.0f);
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static void drawRect(float x, float y, float width, float height, int color) {
        Gui.drawRect(Math.round(x), Math.round(y), Math.round(x + width), Math.round(y + height), color);
    }

    public static void drawRoundedRect(float x, float y, float width, float height, float radius, int color) {
        if (width <= 0 || height <= 0) return;
        float r = Math.min(radius, Math.min(width, height) * 0.5f);

        float a = ((color >> 24) & 0xFF) / 255.0f;
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;

        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(red, g, b, a);

        GL11.glBegin(GL11.GL_POLYGON);
        drawArcVertices(x + width - r, y + r, r, 0, 90);
        drawArcVertices(x + r, y + r, r, 90, 180);
        drawArcVertices(x + r, y + height - r, r, 180, 270);
        drawArcVertices(x + width - r, y + height - r, r, 270, 360);
        GL11.glEnd();

        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
    }

    public static void drawRoundedOutline(float x, float y, float width, float height, float radius, float lineWidth, int color) {
        if (width <= 0 || height <= 0) return;
        float r = Math.min(radius, Math.min(width, height) * 0.5f);

        float a = ((color >> 24) & 0xFF) / 255.0f;
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;

        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(red, g, b, a);
        GL11.glLineWidth(lineWidth);

        GL11.glBegin(GL11.GL_LINE_LOOP);
        drawArcVertices(x + width - r, y + r, r, 0, 90);
        drawArcVertices(x + r, y + r, r, 90, 180);
        drawArcVertices(x + r, y + height - r, r, 180, 270);
        drawArcVertices(x + width - r, y + height - r, r, 270, 360);
        GL11.glEnd();

        GL11.glLineWidth(1.0f);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static void drawArcVertices(float cx, float cy, float r, int startDeg, int endDeg) {
        int startIdx = startDeg / 15;
        int endIdx = endDeg / 15;
        for (int i = startIdx; i <= endIdx; i++) {
            GL11.glVertex2f(cx + COS_LUT[i] * r, cy - SIN_LUT[i] * r);
        }
    }

    public static void drawCircleOutline(float cx, float cy, float radius, float lineWidth, int color) {
        float a = ((color >> 24) & 0xFF) / 255.0f;
        float red = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;

        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(red, g, b, a);
        GL11.glLineWidth(lineWidth);

        GL11.glBegin(GL11.GL_LINE_LOOP);
        for (int i = 0; i < 30; i++) {
            GL11.glVertex2f(cx + CIRCLE_COS[i] * radius, cy + CIRCLE_SIN[i] * radius);
        }
        GL11.glEnd();

        GL11.glLineWidth(1.0f);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
    }

    public static void drawSolidRect(double left, double top, double right, double bottom, int color) {
        float a = ((color >> 24) & 0xFF) / 255.0f;
        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(r, g, b, a);

        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        wr.pos(left, bottom, 0.0).endVertex();
        wr.pos(right, bottom, 0.0).endVertex();
        wr.pos(right, top, 0.0).endVertex();
        wr.pos(left, top, 0.0).endVertex();
        tess.draw();

        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
    }

    public static void enableScissor(int x, int y, int width, int height) {
        ScaledResolution sr = new ScaledResolution(mc);
        int factor = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(
            x * factor,
            mc.displayHeight - (y + height) * factor,
            Math.max(0, width * factor),
            Math.max(0, height * factor)
        );
    }

    public static void disableScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    public static boolean isHovered(int mouseX, int mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}
