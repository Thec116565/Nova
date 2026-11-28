package com.novaclient.modules.cosmetics;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class PetCosmeticModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "Th\u00fa c\u01b0ng bay", "B\u1ea1n \u0111\u1ed3ng h\u00e0nh l\u01a1 l\u1eedng b\u00ean vai",
            "Ti\u1ec3u Thanh Long",
            "Ti\u1ec3u Thanh Long",
            "C\u00e1o Ng\u00e2n H\u00e0",
            "Tinh Linh Sakura",
            "B\u0103ng Long Con",
            "D\u01a1i Huy\u1ebft Nguy\u1ec7t",
            "B\u01b0\u1edbm Tinh Linh",
            "R\u1ed3ng Con",
            "H\u1ed3 Ly Con",
            "Ti\u1ec3u Thi\u00ean Th\u1ea7n",
            "H\u1ed3n Ma",
            "Drone Cyber",
            "Kh\u1ed1i Companion"));
    public final Setting.SliderSetting scale = addSetting(
        new Setting.SliderSetting("scale", "K\u00edch th\u01b0\u1edbc", "K\u00edch th\u01b0\u1edbc th\u00fa c\u01b0ng", 1.0, 0.7, 1.4, 0.05, "x"));
    public final Setting.BooleanSetting chroma = addSetting(
        new Setting.BooleanSetting("chroma", "Chroma RGB", "\u0110\u1ed5i m\u00e0u c\u1ea7u v\u1ed3ng", false));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "M\u00e0u ch\u00ednh", "M\u00e0u th\u00fa c\u01b0ng", 0xFFF87171));

    public PetCosmeticModule() {
        super("cosmetic_pet", "Th\u00fa C\u01b0ng (Pets)", "12 m\u1eabu Th\u00fa C\u01b0ng 3D: C\u00e1o Ng\u00e2n H\u00e0, B\u0103ng Long, B\u01b0\u1edbm Tinh Linh, Ti\u1ec3u Thanh Long...", Category.COSMETICS, false);
    }
}
