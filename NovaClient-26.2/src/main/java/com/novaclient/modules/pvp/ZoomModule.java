package com.novaclient.modules.pvp;

import com.novaclient.NovaClientMod;
import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class ZoomModule extends Module {
    public final Setting.SliderSetting targetFov = addSetting(
        new Setting.SliderSetting("zoom_fov", "G\u00f3c Nh\u00ecn Khi Thu Ph\u00f3ng", "M\u1ee9c FOV m\u1ee5c ti\u00eau khi gi\u1eef ph\u00edm Zoom", 22.0, 10.0, 55.0, 2.0, ""));

    private boolean zooming = false;
    private float factor = 1.0f;
    private double savedSens = 0.5;
    private boolean savedSmooth = false;

    public ZoomModule() {
        super("zoom", "Thu Ph\u00f3ng (Zoom)", "Gi\u1eef ph\u00edm C \u0111\u1ec3 ph\u00f3ng to m\u01b0\u1ee3t ki\u1ec3u OptiFine.", Category.PVP, true);
    }

    @Override
    public void onClientTick() {
        if (!isEnabled() || mc.options == null || NovaClientMod.KEY_ZOOM == null) {
            endZoom();
            return;
        }
        boolean held = mc.gui.screen() == null && NovaClientMod.KEY_ZOOM.isDown();
        if (held && !zooming) {
            zooming = true;
            savedSmooth = mc.options.smoothCamera;
            savedSens = mc.options.sensitivity().get();
            mc.options.smoothCamera = true;
            mc.options.sensitivity().set(savedSens * 0.45);
        } else if (!held && zooming) {
            endZoom();
        }
    }

    public float adjustFov(float vanillaFov) {
        if (!isEnabled() || mc.options == null) return vanillaFov;
        float target = zooming ? (targetFov.getFloat() / Math.max(30.0f, mc.options.fov().get())) : 1.0f;
        factor += (target - factor) * 0.30f;
        return Math.abs(1.0f - factor) > 0.004f ? vanillaFov * factor : vanillaFov;
    }

    private void endZoom() {
        if (zooming && mc.options != null) {
            mc.options.smoothCamera = savedSmooth;
            mc.options.sensitivity().set(savedSens);
        }
        zooming = false;
    }

    @Override
    public void onDisable() {
        endZoom();
        factor = 1.0f;
    }
}
