package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.client.CloudStatus;

public class FPSBoostModule extends Module {
    public final Setting.BooleanSetting disableEntityShadows = addSetting(
        new Setting.BooleanSetting("no_shadows", "T\u1eaft B\u00f3ng Th\u1ef1c Th\u1ec3", "T\u1eaft b\u00f3ng tr\u00f2n d\u01b0\u1edbi ch\u00e2n nh\u00e2n v\u1eadt & qu\u00e1i \u0111\u1ec3 t\u0103ng FPS", true));
    public final Setting.BooleanSetting fastClouds = addSetting(
        new Setting.BooleanSetting("fast_clouds", "T\u1eaft M\u00e2y Tr\u1eddi", "T\u1eaft render m\u00e2y \u0111\u1ec3 gi\u1ea3m t\u1ea3i GPU", true));
    public final Setting.BooleanSetting disableVSync = addSetting(
        new Setting.BooleanSetting("no_vsync", "T\u1eaft VSync (M\u1edf Kh\u00f3a FPS)", "G\u1ee1 gi\u1edbi h\u1ea1n FPS theo t\u1ea7n s\u1ed1 qu\u00e9t m\u00e0n h\u00ecnh", true));
    public final Setting.SliderSetting unfocusedFps = addSetting(
        new Setting.SliderSetting("unfocused_fps", "Gi\u1edbi H\u1ea1n FPS Khi \u1ea8n C\u1eeda S\u1ed5", "Gi\u1ea3m FPS khi Alt-Tab ra ngo\u00e0i \u0111\u1ec3 ti\u1ebft ki\u1ec7m m\u00e1y", 20.0, 5.0, 60.0, 5.0, " FPS"));

    public FPSBoostModule() {
        super("fps_boost", "T\u1ed1i \u01afu FPS C\u1ed1t L\u00f5i", "T\u1ed1i \u01b0u \u0111\u1ed3 h\u1ecda n\u1ec1n t\u1ea3ng + gi\u1ea3m FPS khi thu nh\u1ecf c\u1eeda s\u1ed5.", Category.FPS_BOOST, true);
    }

    @Override
    public void onEnable() {
        applySettings();
    }

    public void applySettings() {
        if (mc.options == null) return;
        if (disableEntityShadows.isEnabled()) {
            mc.options.entityShadows().set(false);
        }
        if (fastClouds.isEnabled()) {
            mc.options.cloudStatus().set(CloudStatus.OFF);
        }
        if (disableVSync.isEnabled()) {
            mc.options.enableVsync().set(false);
            if (mc.options.framerateLimit().get() < 260) {
                mc.options.framerateLimit().set(260);
            }
        }
    }
}
