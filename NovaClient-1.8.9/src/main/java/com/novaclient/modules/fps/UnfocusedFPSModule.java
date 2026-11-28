package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Reduces CPU/GPU usage when Minecraft is minimized or alt-tabbed.
 */
public class UnfocusedFPSModule extends Module {
    public final Setting.SliderSetting fpsLimit = addSetting(
        new Setting.SliderSetting("unfocused_limit", "Gi\u1edbi h\u1ea1n FPS n\u1ec1n", "FPS t\u1ed1i \u0111a khi thu nh\u1ecf c\u1eeda s\u1ed5", 20.0, 5.0, 60.0, 5.0, " FPS"));

    public UnfocusedFPSModule() {
        super("unfocused_fps", "Gi\u1ea3m FPS Khi Alt-Tab", "T\u1ef1 gi\u1ea3m FPS khi ra ngo\u00e0i c\u1eeda s\u1ed5 \u0111\u1ec3 m\u00e1t m\u00e1y.", Category.FPS_BOOST, true);
    }
}
