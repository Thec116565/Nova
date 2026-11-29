package com.novaclient.modules.ui;

import com.novaclient.core.ModuleManager;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;

/**
 * Applies independent OpenGL scaling to the bottom Hotbar/Status Bars (without MixinGuiIngame so OptiFine M5
 * remains safe, and bracketed strictly around vanilla hotbar draw calls so injected HUDs never inherit the matrix)
 * and to GuiContainer / scalable Menu screens.
 */
public class GuiScaleHandler {
    private static boolean armedForHotbar = false;
    private static float armedHotbarScale = 1.0f;
    private static double armedCx = 0.0;
    private static double armedCy = 0.0;

    private static boolean hotbarMatrixPushed = false;
    private static RenderGameOverlayEvent.ElementType pushedElementType = null;

    private boolean inScaledContainerDraw = false;

    private static boolean isStatusBarOverlay(RenderGameOverlayEvent.ElementType type) {
        return type == RenderGameOverlayEvent.ElementType.HEALTH
            || type == RenderGameOverlayEvent.ElementType.ARMOR
            || type == RenderGameOverlayEvent.ElementType.FOOD
            || type == RenderGameOverlayEvent.ElementType.EXPERIENCE
            || type == RenderGameOverlayEvent.ElementType.AIR
            || type == RenderGameOverlayEvent.ElementType.HEALTHMOUNT
            || type == RenderGameOverlayEvent.ElementType.JUMPBAR;
    }

    private static void pushOverlayScale(double cx, double cy, float scale, RenderGameOverlayEvent.ElementType type) {
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, cy, 0.0);
        GlStateManager.scale(scale, scale, 1.0);
        GlStateManager.translate(-cx, -cy, 0.0);
        hotbarMatrixPushed = true;
        pushedElementType = type;
    }

    private static void popOverlayScale() {
        if (!hotbarMatrixPushed) {
            return;
        }
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
        hotbarMatrixPushed = false;
        pushedElementType = null;
    }

    public static void onHotbarDrawBegin() {
        if (!armedForHotbar || hotbarMatrixPushed) {
            return;
        }
        armedForHotbar = false;
        pushOverlayScale(armedCx, armedCy, armedHotbarScale, RenderGameOverlayEvent.ElementType.HOTBAR);
    }

    public static void onHotbarDrawEnd() {
        if (hotbarMatrixPushed && pushedElementType == RenderGameOverlayEvent.ElementType.HOTBAR) {
            popOverlayScale();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (hotbarMatrixPushed) {
            popOverlayScale();
        }
        armedForHotbar = false;

        GuiScaleModule mod = ModuleManager.get(GuiScaleModule.class);
        if (mod == null || !mod.isEnabled()) {
            return;
        }
        float scale = mod.getHotbarScale();
        if (Math.abs(scale - 1.0f) <= 0.005f) {
            return;
        }

        double cx = event.resolution.getScaledWidth_double() * 0.5;
        double cy = event.resolution.getScaledHeight_double();

        if (event.type == RenderGameOverlayEvent.ElementType.HOTBAR) {
            // Defer push until Gui.drawTexturedModalRect(182x22) runs so Arsenic HEAD/RETURN hooks stay unscaled
            armedCx = cx;
            armedCy = cy;
            armedHotbarScale = scale;
            armedForHotbar = true;
        } else if (mod.scaleStatusBars.isEnabled() && isStatusBarOverlay(event.type)) {
            pushOverlayScale(cx, cy, scale, event.type);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public void onOverlayPost(RenderGameOverlayEvent.Post event) {
        armedForHotbar = false;
        if (hotbarMatrixPushed && (pushedElementType == null || event.type == pushedElementType || event.type == RenderGameOverlayEvent.ElementType.ALL)) {
            popOverlayScale();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onDrawScreenPre(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (inScaledContainerDraw || event.gui == null) {
            return;
        }
        float scale = GuiScaleModule.getActiveScreenScale(event.gui);
        if (Math.abs(scale - 1.0f) <= 0.005f) {
            return;
        }

        event.setCanceled(true);
        float cx = event.gui.width * 0.5f;
        float cy = event.gui.height * 0.5f;
        int rmx = Math.round(cx + (event.mouseX - cx) / scale);
        int rmy = Math.round(cy + (event.mouseY - cy) / scale);

        if (scale < 1.0f) {
            event.gui.drawDefaultBackground();
        }

        inScaledContainerDraw = true;
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, cy, 0.0f);
        GlStateManager.scale(scale, scale, 1.0f);
        GlStateManager.translate(-cx, -cy, 0.0f);
        try {
            event.gui.drawScreen(rmx, rmy, event.renderPartialTicks);
        } finally {
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.popMatrix();
            GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
            inScaledContainerDraw = false;
        }
    }

    /**
     * Calculates the vertical pixel offset for Forge's Action Bar (recordPlaying overlay)
     * so it cleanly clears scaled status bars (health, armor, exp) without overlapping.
     */
    public static int getRecordOverlayYShift() {
        GuiScaleModule mod = ModuleManager.get(GuiScaleModule.class);
        if (mod == null || !mod.isEnabled() || !mod.scaleStatusBars.isEnabled()) {
            return 0;
        }
        float scale = mod.getHotbarScale();
        if (scale <= 1.0f) {
            return 0;
        }
        return Math.round(68.0f * (scale - 1.0f));
    }
}
