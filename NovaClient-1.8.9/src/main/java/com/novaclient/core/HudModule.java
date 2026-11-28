package com.novaclient.core;

import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Base class for draggable HUD modules.
 */
public abstract class HudModule extends Module {
    private float xPct;
    private float yPct;
    private final float defaultXPct;
    private final float defaultYPct;

    protected final Setting.SliderSetting scaleSetting;
    protected final Setting.BooleanSetting backgroundSetting;
    protected final Setting.BooleanSetting chromaSetting;
    protected final Setting.ColorSetting colorSetting;

    protected HudModule(String id, String name, String description, Category category, boolean defaultEnabled, float defaultXPct, float defaultYPct) {
        super(id, name, description, category, defaultEnabled);
        this.xPct = defaultXPct;
        this.yPct = defaultYPct;
        this.defaultXPct = defaultXPct;
        this.defaultYPct = defaultYPct;

        this.scaleSetting = addSetting(new Setting.SliderSetting("scale", "T\u1ec9 l\u1ec7 (Scale)", "Ph\u00f3ng to / thu nh\u1ecf HUD", 1.0, 0.5, 2.0, 0.05, "x"));
        this.backgroundSetting = addSetting(new Setting.BooleanSetting("background", "N\u1ec1n t\u1ed1i", "Hi\u1ec3n th\u1ecb khung n\u1ec1n m\u1edd ph\u00eda sau", true));
        this.chromaSetting = addSetting(new Setting.BooleanSetting("chroma", "M\u00e0u Chroma RGB", "Ch\u1eef \u0111\u1ed5i m\u00e0u c\u1ea7u v\u1ed3ng", false));
        this.colorSetting = addSetting(new Setting.ColorSetting("color", "M\u00e0u ch\u1eef", "Ch\u1ecdn m\u00e0u ch\u1eef t\u00f9y ch\u1ec9nh", 0xFFFFFFFF));
    }

    public float getXPct() {
        return xPct;
    }

    public float getYPct() {
        return yPct;
    }

    public void setPositionPct(float xPct, float yPct) {
        this.xPct = Math.max(0.0f, Math.min(1.0f, xPct));
        this.yPct = Math.max(0.0f, Math.min(1.0f, yPct));
    }

    public void resetPosition() {
        this.xPct = defaultXPct;
        this.yPct = defaultYPct;
        this.scaleSetting.setValue(1.0);
    }

    public float getScale() {
        return scaleSetting.getFloat();
    }

    public int getScreenX(ScaledResolution sr) {
        int maxW = Math.max(1, sr.getScaledWidth() - getScaledWidth());
        return Math.round(xPct * maxW);
    }

    public int getScreenY(ScaledResolution sr) {
        int maxH = Math.max(1, sr.getScaledHeight() - getScaledHeight());
        return Math.round(yPct * maxH);
    }

    public void setScreenPosition(int x, int y, ScaledResolution sr) {
        int maxW = Math.max(1, sr.getScaledWidth() - getScaledWidth());
        int maxH = Math.max(1, sr.getScaledHeight() - getScaledHeight());
        setPositionPct((float) x / maxW, (float) y / maxH);
    }

    public int getScaledWidth() {
        return Math.max(10, Math.round(getBaseWidth() * getScale()));
    }

    public int getScaledHeight() {
        return Math.max(10, Math.round(getBaseHeight() * getScale()));
    }

    public abstract int getBaseWidth();

    public abstract int getBaseHeight();

    protected int getActiveTextColor() {
        if (chromaSetting.isEnabled()) {
            return RenderUtil.getChromaColor(0L);
        }
        return colorSetting.getArgb();
    }

    public final void draw(ScaledResolution sr, boolean dummyMode) {
        int x = getScreenX(sr);
        int y = getScreenY(sr);
        float scale = getScale();

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0.0f);
        GlStateManager.scale(scale, scale, 1.0f);
        if (dummyMode) {
            renderDummy(sr);
        } else {
            render(sr);
        }
        GlStateManager.popMatrix();
    }

    protected abstract void render(ScaledResolution sr);

    protected void renderDummy(ScaledResolution sr) {
        render(sr);
    }

    protected void drawBoxedText(String text, int width, int height) {
        if (backgroundSetting.isEnabled()) {
            RenderUtil.drawRoundedRect(0, 0, width, height, 3.0f, 0x880D1017);
            RenderUtil.drawRoundedOutline(0, 0, width, height, 3.0f, 1.0f, 0x33FFFFFF);
        }
        int tw = mc.fontRendererObj.getStringWidth(text);
        int tx = (width - tw) / 2;
        int ty = (height - mc.fontRendererObj.FONT_HEIGHT) / 2 + 1;
        mc.fontRendererObj.drawStringWithShadow(text, tx, ty, getActiveTextColor());
    }
}
