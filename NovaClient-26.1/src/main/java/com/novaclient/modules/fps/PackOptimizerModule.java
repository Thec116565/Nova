package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class PackOptimizerModule extends Module {
    public final Setting.BooleanSetting folderBrowser = addSetting(
        new Setting.BooleanSetting("folder_browser", "Duy\u1ec7t Th\u01b0 M\u1ee5c Con", "Hi\u1ec3n th\u1ecb c\u00e1c th\u01b0 m\u1ee5c con trong resourcepacks/ \u0111\u1ec3 m\u1edf tr\u1ef1c ti\u1ebfp", true));
    public final Setting.BooleanSetting antiOomReload = addSetting(
        new Setting.BooleanSetting("anti_oom", "Ch\u1ed1ng Tr\u00e0n RAM Khi \u0110\u1ed5i Pack", "Thu nh\u1ecf icon pack n\u1eb7ng, d\u1ecdn RAM t\u1ef1 \u0111\u1ed9ng khi n\u1ea1p l\u1ea1i", true));
    public final Setting.BooleanSetting ignorePackFormat = addSetting(
        new Setting.BooleanSetting("ignore_format", "B\u1ecf C\u1ea3nh B\u00e1o Phi\u00ean B\u1ea3n Pack", "D\u00f9ng pack 1.8.9 / 26.x kh\u00f4ng b\u1ecb b\u00e1o \u0111\u1ecf kh\u00f4ng t\u01b0\u01a1ng th\u00edch", true));

    public PackOptimizerModule() {
        super("pack_optimizer", "Ph\u00e2n Th\u01b0 M\u1ee5c Pack & Ch\u1ed1ng Tr\u00e0n RAM", "Chia th\u01b0 m\u1ee5c Resource Pack g\u1ecdn g\u00e0ng + ch\u1ed1ng v\u0103ng/tr\u00e0n RAM khi \u0111\u1ed5i pack.", Category.FPS_BOOST, true);
    }
}
