package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Master FPS optimization toggles synced with Minecraft GameSettings.
 */
public class FPSBoostModule extends Module {
    public final Setting.BooleanSetting disableEntityShadows = addSetting(
        new Setting.BooleanSetting("no_shadows", "T\u1eaft b\u00f3ng Entity", "T\u0103ng FPS m\u1ea1nh \u1edf s\u1ea3nh \u0111\u00f4ng ng\u01b0\u1eddi", true));
    public final Setting.BooleanSetting fastClouds = addSetting(
        new Setting.BooleanSetting("fast_clouds", "T\u1eaft M\u00e2y", "B\u1ecf v\u1ebd m\u00e2y \u0111\u1ec3 gi\u1ea3m lag GPU", true));
    public final Setting.BooleanSetting disableVSync = addSetting(
        new Setting.BooleanSetting("no_vsync", "T\u1eaft VSync", "M\u1edf kh\u00f3a gi\u1edbi h\u1ea1n FPS t\u1ed1i \u0111a", true));
    public final Setting.BooleanSetting fastGraphics = addSetting(
        new Setting.BooleanSetting("fast_leaves", "\u0110\u1ed3 h\u1ecda Nhanh", "L\u00e1 c\u00e2y & h\u1ecda ti\u1ebft nhanh", false));

    public FPSBoostModule() {
        super("fps_boost", "T\u1ed1i \u01b0u FPS C\u01a1 B\u1ea3n", "T\u1eaft b\u00f3ng, t\u1eaft m\u00e2y, m\u1edf kh\u00f3a FPS cho m\u00e1y y\u1ebfu & PvP.", Category.FPS_BOOST, true);
    }

    @Override
    public void onEnable() {
        applySettings();
    }

    @Override
    public void onClientTick() {
        if (mc.gameSettings == null) return;
        if (disableEntityShadows.isEnabled() && mc.gameSettings.entityShadows) {
            mc.gameSettings.entityShadows = false;
        }
    }

    public void applySettings() {
        if (mc.gameSettings == null) return;
        if (disableEntityShadows.isEnabled()) {
            mc.gameSettings.entityShadows = false;
        }
        if (fastClouds.isEnabled()) {
            mc.gameSettings.clouds = 0;
        }
        if (disableVSync.isEnabled()) {
            mc.gameSettings.enableVsync = false;
            if (mc.gameSettings.limitFramerate < 260) {
                mc.gameSettings.limitFramerate = 260;
            }
        }
        if (fastGraphics.isEnabled()) {
            mc.gameSettings.fancyGraphics = false;
        }
    }
}
