package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Adds subfolder browsing to the Resource Packs screen and prevents RAM spikes/crashes during pack reloads.
 */
public class PackOptimizerModule extends Module {
    public final Setting.BooleanSetting folderBrowser = addSetting(
        new Setting.BooleanSetting("folder_browser", "Hi\u1ec7n Th\u01b0 M\u1ee5c Pack", "Hi\u1ec3n th\u1ecb th\u01b0 m\u1ee5c con trong resourcepacks/ (t\u1ef1 nh\u01b0\u1eddng n\u1ebfu c\u00f3 ResourcePackOrganizer)", true));
    public final Setting.BooleanSetting fastPackSwitch = addSetting(
        new Setting.BooleanSetting("fast_switch", "\u0110\u1ed5i Pack Si\u00eau T\u1ed1c", "B\u1ecf qua kh\u1edfi \u0111\u1ed9ng l\u1ea1i OpenAL (~800ms) v\u00e0 n\u1ea1p s\u1eb5n font ti\u1ebfng Vi\u1ec7t khi \u0111\u1ed5i pack PvP", true));
    public final Setting.BooleanSetting antiOomReload = addSetting(
        new Setting.BooleanSetting("anti_oom", "Ch\u1ed1ng Tr\u00e0n RAM \u0110\u1ed5i Pack", "Thu nh\u1ecf icon l\u1edbn, d\u1ecdn texture th\u1eeba v\u00e0 ch\u1ed1ng crash khi reload pack", true));
    public final Setting.BooleanSetting ignorePackFormat = addSetting(
        new Setting.BooleanSetting("ignore_format", "B\u1ecf C\u1ea3nh B\u00e1o Phi\u00ean B\u1ea3n", "Duy\u1ec7t pack 1.21.11 / 26.x m\u00e0 kh\u00f4ng b\u1ecb ch\u1eb7n c\u1ea3nh b\u00e1o \u0111\u1ecf", true));

    public PackOptimizerModule() {
        super("pack_optimizer", "T\u1ed1i \u01b0u Resource Pack", "Duy\u1ec7t th\u01b0 m\u1ee5c pack + ch\u1ed1ng tr\u00e0n RAM / crash khi \u0111\u1ed5i pack.", Category.FPS_BOOST, true);
    }
}
