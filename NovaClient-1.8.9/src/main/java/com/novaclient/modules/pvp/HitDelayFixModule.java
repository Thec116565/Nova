package com.novaclient.modules.pvp;

import com.novaclient.core.Category;
import com.novaclient.core.Module;

/**
 * Removes the 10-tick click penalty after missing a swing in 1.8.9 (HitDelayFix).
 */
public class HitDelayFixModule extends Module {
    public HitDelayFixModule() {
        super("hit_delay_fix", "B\u1ecf Tr\u1ec5 \u0110\u00e1nh H\u1ee5t (1.7)", "X\u00f3a \u0111\u1ed9 tr\u1ec5 10 tick khi \u0111\u00e1nh tr\u01b0\u1ee3t (T\u1eaft n\u1ebfu d\u00f9ng AutoClicker c\u1ee7a Arsenic).", Category.PVP, false);
    }
}
