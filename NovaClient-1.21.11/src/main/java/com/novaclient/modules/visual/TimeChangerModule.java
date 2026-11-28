package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class TimeChangerModule extends Module {
    public final Setting.ModeSetting preset = addSetting(
        new Setting.ModeSetting("preset", "Khung Gi\u1edd", "Ch\u1ecdn th\u1eddi gian b\u1ea7u tr\u1eddi", "Ban Ng\u00e0y", "Ban Ng\u00e0y", "Bu\u1ed5i Tr\u01b0a", "Ho\u00e0ng H\u00f4n", "N\u1eeda \u0110\u00eam"));

    public TimeChangerModule() {
        super("time_changer", "\u0110\u1ed5i Th\u1eddi Gian (Time Changer)", "T\u00f9y ch\u1ec9nh th\u1eddi gian Ng\u00e0y / Tr\u01b0a / Ho\u00e0ng H\u00f4n / \u0110\u00eam ri\u00eang ph\u00eda Client.", Category.VISUAL, false);
    }

    public long getOverrideTime() {
        String p = preset.getValue();
        if ("Bu\u1ed5i Tr\u01b0a".equals(p) || "Noon".equals(p)) return 6000L;
        if ("Ho\u00e0ng H\u00f4n".equals(p) || "Sunset".equals(p)) return 12800L;
        if ("N\u1eeda \u0110\u00eam".equals(p) || "Midnight".equals(p)) return 18000L;
        return 1000L;
    }
}
