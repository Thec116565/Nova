package com.novaclient.modules.pvp;

import com.novaclient.core.Category;
import com.novaclient.core.Module;

/**
 * Fixes the vanilla 1.8.9 1-tick mouse look interpolation delay during hit detection.
 */
public class MouseDelayFixModule extends Module {
    public MouseDelayFixModule() {
        super("mouse_delay_fix", "S\u1eeda Tr\u1ec5 Chu\u1ed9t (MouseDelayFix)", "Lo\u1ea1i b\u1ecf \u0111\u1ed9 tr\u1ec5 xoay g\u00f3c nh\u00ecn 1 tick c\u1ee7a 1.8.9 \u0111\u1ec3 aim & \u0111\u00e1nh chu\u1ea9n h\u01a1n.", Category.PVP, true);
    }
}
