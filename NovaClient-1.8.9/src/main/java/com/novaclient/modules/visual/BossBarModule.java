package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;

/**
 * Hides the top-center Boss Bar (used by many servers for announcements) to declutter HUD and save draw calls.
 */
public class BossBarModule extends Module {
    public BossBarModule() {
        super("hide_bossbar", "Ẩn Thanh Boss (BossBar)", "Ẩn thanh thông báo Boss phía trên màn hình để gọn HUD và giảm draw calls.", Category.VISUAL, false);
    }
}
