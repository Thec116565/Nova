package com.novaclient.core;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.awt.Color;

public abstract class HudModule extends Module {
    private float xPct;
    private float yPct;
    private final float defaultXPct;
    private final float defaultYPct;

    protected final Setting.SliderSetting scaleSetting;
    protected final Setting.BooleanSetting backgroundSetting;
    protected final Setting.BooleanSetting chromaSetting;
    protected final Setting.ColorSetting colorSetting;

    protected HudModule(String id, String name, String description, boolean defaultEnabled, float defaultXPct, float defaultYPct) {
        super(id, name, description, Category.HUD, defaultEnabled);
        this.xPct = defaultXPct;
        this.yPct = defaultYPct;
        this.defaultXPct = defaultXPct;
        this.defaultYPct = defaultYPct;

        this.scaleSetting = addSetting(new Setting.SliderSetting("scale", "T\u1ec9 l\u1ec7 (Scale)", "Ph\u00f3ng to / thu nh\u1ecf HUD", 1.0, 0.5, 2.0, 0.05, "x"));
        this.backgroundSetting = addSetting(new Setting.BooleanSetting("background", "N\u1ec1n t\u1ed1i", "Hi\u1ec3n th\u1ecb khung n\u1ec1n m\u1edd ph\u00eda sau", true));
        this.chromaSetting = addSetting(new Setting.BooleanSetting("chroma", "M\u00e0u Chroma RGB", "Ch\u1eef \u0111\u1ed5i m\u00e0u c\u1ea7u v\u1ed3ng \u0111\u1ed9ng", false));
        this.colorSetting = addSetting(new Setting.ColorSetting("color", "M\u00e0u ch\u1eef", "Ch\u1ecdn m\u00e0u ch\u1eef t\u00f9y ch\u1ec9nh", 0xFFFFFFFF));
    }

    public float getXPct() { return xPct; }
    public float getYPct() { return yPct; }

    public void setPositionPct(float xPct, float yPct) {
        this.xPct = Math.max(0.0f, Math.min(1.0f, xPct));
        this.yPct = Math.max(0.0f, Math.min(1.0f, yPct));
    }

    public void resetPosition() {
        this.xPct = defaultXPct;
        this.yPct = defaultYPct;
        this.scaleSetting.setValue(1.0);
    }

    public float getScale() { return scaleSetting.getFloat(); }
    public int getScaledWidth() { return Math.max(10, Math.round(getBaseWidth() * getScale())); }
    public int getScaledHeight() { return Math.max(10, Math.round(getBaseHeight() * getScale())); }

    public int getScreenX(int screenW) {
        int maxW = Math.max(1, screenW - getScaledWidth());
        return Math.round(xPct * maxW);
    }

    public int getScreenY(int screenH) {
        int maxH = Math.max(1, screenH - getScaledHeight());
        return Math.round(yPct * maxH);
    }

    public void setScreenPosition(int x, int y, int screenW, int screenH) {
        int maxW = Math.max(1, screenW - getScaledWidth());
        int maxH = Math.max(1, screenH - getScaledHeight());
        setPositionPct((float) x / maxW, (float) y / maxH);
    }

    public abstract int getBaseWidth();
    public abstract int getBaseHeight();

    protected int getActiveTextColor() {
        if (chromaSetting.isEnabled()) {
            float hue = (System.currentTimeMillis() % 4000L) / 4000.0f;
            return Color.HSBtoRGB(hue, 0.75f, 1.0f);
        }
        return colorSetting.getArgb();
    }

    public final void draw(GuiGraphicsExtractor g, int screenW, int screenH, boolean dummyMode) {
        int x = getScreenX(screenW);
        int y = getScreenY(screenH);
        float scale = getScale();
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        if (dummyMode) renderDummy(g);
        else render(g);
        g.pose().popMatrix();
    }

    protected abstract void render(GuiGraphicsExtractor g);
    protected void renderDummy(GuiGraphicsExtractor g) { render(g); }

    protected void drawBoxedText(GuiGraphicsExtractor g, String text, int w, int h) {
        if (backgroundSetting.isEnabled()) {
            g.fill(0, 0, w, h, 0x880D1017);
            g.outline(0, 0, w, h, 0x33FFFFFF);
        }
        int tw = mc.font.width(text);
        g.text(mc.font, text, (w - tw) / 2, (h - mc.font.lineHeight) / 2 + 1, getActiveTextColor(), true);
    }
}
