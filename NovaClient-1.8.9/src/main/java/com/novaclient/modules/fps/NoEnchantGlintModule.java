package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Disables double-pass enchantment glint rendering for major GPU savings in late-game PvP.
 */
public class NoEnchantGlintModule extends Module {
    public final Setting.BooleanSetting disableItems = addSetting(
        new Setting.BooleanSetting("items", "T\u1eaft \u00e1nh kim Item", "B\u1ecf hi\u1ec7u \u1ee9ng s\u00e1ng t\u00edm tr\u00ean v\u1eadt ph\u1ea9m", true));
    public final Setting.BooleanSetting disableArmor = addSetting(
        new Setting.BooleanSetting("armor", "T\u1eaft \u00e1nh kim Gi\u00e1p", "B\u1ecf hi\u1ec7u \u1ee9ng s\u00e1ng t\u00edm tr\u00ean gi\u00e1p \u0111ang m\u1eb7c", true));

    public NoEnchantGlintModule() {
        super("no_glint", "T\u1eaft \u00c1nh Kim Enchant", "Gi\u1ea3m t\u1ea3i GPU r\u00f5 r\u1ec7t khi c\u00f3 nhi\u1ec1u \u0111\u1ed3 ph\u00f9 ph\u00e9p.", Category.FPS_BOOST, false);
    }
}
