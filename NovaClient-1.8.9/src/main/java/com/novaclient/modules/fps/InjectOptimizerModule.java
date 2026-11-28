package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Optimizes client stability and frame pacing when external agents or combat mods are injected.
 */
public class InjectOptimizerModule extends Module {
    public final Setting.BooleanSetting disableProfiler = addSetting(
        new Setting.BooleanSetting("no_profiler", "T\u1eaft Debug Profiler", "Gi\u1ea3m t\u1ea3i CPU khi game \u0111ang tick n\u1eb7ng", true));
    public final Setting.BooleanSetting isolateGlState = addSetting(
        new Setting.BooleanSetting("gl_hygiene", "C\u00f4 l\u1eadp OpenGL (Arsenic)", "Gi\u1eef m\u00e0u & blend s\u1ea1ch \u0111\u1ec3 ESP/Chams kh\u00f4ng b\u1ecb nh\u1ea5p nh\u00e1y", true));
    public final Setting.BooleanSetting throttleHudUpdates = addSetting(
        new Setting.BooleanSetting("hud_throttle", "Gi\u1ea3m t\u1ea1o r\u00e1c HUD", "H\u1ea1n ch\u1ebf gi\u1eadt lag khi c\u1eadp nh\u1eadt ch\u1eef m\u1ed7i khung h\u00ecnh", true));

    public InjectOptimizerModule() {
        super("inject_optimizer", "T\u1ed1i \u01b0u Ch\u1ea1y Chung Arsenic", "\u1ed4n \u0111\u1ecbnh FPS & OpenGL khi inject c\u00f9ng ArsenicClient.", Category.FPS_BOOST, true);
    }

    @Override
    public void onClientTick() {
        if (!isEnabled()) return;
        if (disableProfiler.isEnabled() && mc.mcProfiler != null && mc.mcProfiler.profilingEnabled) {
            mc.mcProfiler.profilingEnabled = false;
        }
    }
}
