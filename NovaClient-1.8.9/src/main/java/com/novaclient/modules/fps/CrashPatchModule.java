package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Polyfrost CrashPatch inspired runtime crash interceptor: prevents mid-game crashes
 * from killing the JVM, safely disconnects the broken world, and opens GuiCrashRecovery.
 */
public class CrashPatchModule extends Module {
    public final Setting.BooleanSetting redactLogs = addSetting(
        new Setting.BooleanSetting("redact_logs", "\u1ea8n Danh Khi Copy Log", "T\u1ef1 \u0111\u1ed9ng che t\u00ean User Windows, Token, UUID v\u00e0 IP khi copy b\u00e1o c\u00e1o l\u1ed7i", true));

    public CrashPatchModule() {
        super(
            "crash_patch",
            "Ch\u1ed1ng V\u0103ng Game (CrashPatch)",
            "B\u1eaft l\u1ed7i crash gi\u1eefa tr\u1eadn, gi\u1eef c\u1eeda s\u1ed5 game kh\u00f4ng t\u1eaft v\u00e0 cho ph\u00e9p quay l\u1ea1i Ch\u01a1i M\u1ea1ng ngay.",
            Category.FPS_BOOST,
            true
        );
    }
}
