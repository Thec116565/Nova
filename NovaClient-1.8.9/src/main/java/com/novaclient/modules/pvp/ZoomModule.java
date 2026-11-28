package com.novaclient.modules.pvp;

import com.novaclient.NovaClientMod;
import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Smooth OptiFine-style FOV zoom with automatic mouse sensitivity scaling.
 */
public class ZoomModule extends Module {
    public final Setting.SliderSetting targetFov = addSetting(
        new Setting.SliderSetting("zoom_fov", "Góc Nhìn Khi Thu Phóng", "Mức FOV mục tiêu khi giữ phím Zoom", 22.0, 10.0, 55.0, 2.0, ""));
    public final Setting.BooleanSetting smoothCamera = addSetting(
        new Setting.BooleanSetting("smooth_cam", "Camera Mượt (Cinematic)", "Làm mượt chuyển động chuột khi đang thu phóng", true));

    private boolean zooming = false;
    private float currentFactor = 1.0f;
    private boolean savedSmooth = false;
    private float savedSens = 0.5f;

    public ZoomModule() {
        super("zoom", "Thu Phóng (Zoom)", "Giữ phím C (chỉnh được trong Điều Khiển) để phóng to mượt kiểu OptiFine.", Category.PVP, true);
    }

    @Override
    public void onClientTick() {
        if (!isEnabled() || mc.gameSettings == null) {
            endZoom();
            return;
        }
        boolean held = mc.currentScreen == null && NovaClientMod.KEY_ZOOM.isKeyDown();
        if (held && !zooming) {
            zooming = true;
            savedSmooth = mc.gameSettings.smoothCamera;
            savedSens = mc.gameSettings.mouseSensitivity;
            if (smoothCamera.isEnabled()) {
                mc.gameSettings.smoothCamera = true;
            }
            mc.gameSettings.mouseSensitivity = savedSens * 0.45f;
        } else if (!held && zooming) {
            endZoom();
        }
    }

    @SubscribeEvent
    public void onFovUpdate(FOVUpdateEvent event) {
        if (!isEnabled()) return;
        float target = zooming ? (targetFov.getFloat() / Math.max(30.0f, mc.gameSettings.fovSetting)) : 1.0f;
        currentFactor += (target - currentFactor) * 0.32f;
        if (Math.abs(1.0f - currentFactor) > 0.005f) {
            event.newfov *= currentFactor;
        }
    }

    private void endZoom() {
        if (zooming && mc.gameSettings != null) {
            mc.gameSettings.smoothCamera = savedSmooth;
            mc.gameSettings.mouseSensitivity = savedSens;
        }
        zooming = false;
    }

    @Override
    public void onDisable() {
        endZoom();
        currentFactor = 1.0f;
    }
}
