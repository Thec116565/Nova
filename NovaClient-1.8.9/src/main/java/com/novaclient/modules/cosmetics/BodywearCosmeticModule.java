package com.novaclient.modules.cosmetics;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class BodywearCosmeticModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "Trang b\u1ecb l\u01b0ng", "Ch\u1ecdn v\u1eadt ph\u1ea9m \u0111eo sau l\u01b0ng 3D",
            "Th\u1ea7n Binh Long V\u01b0\u01a1ng",
            "Th\u1ea7n Binh Long V\u01b0\u01a1ng",
            "\u0110u\u00f4i Tinh V\u00e2n",
            "Song Ki\u1ebfm Anh \u0110\u00e0o",
            "\u0110\u1ea1i Ki\u1ebfm B\u0103ng Gi\u00e1",
            "Song \u0110ao Huy\u1ebft Nguy\u1ec7t",
            "Cung Tinh Linh",
            "\u0110u\u00f4i R\u1ed3ng 3D",
            "C\u1eedu V\u0129 3D",
            "L\u01b0\u1ee1i H\u00e1i T\u1eed Th\u1ea7n",
            "Th\u00e1nh Ki\u1ebfm",
            "\u0110\u1ed9ng C\u01a1 Mecha",
            "\u0110\u1ea1i Ki\u1ebfm",
            "Song Ki\u1ebfm",
            "Balo Du H\u00e0nh",
            "Khi\u00ean Chi\u1ebfn"));
    public final Setting.SliderSetting scale = addSetting(
        new Setting.SliderSetting("scale", "K\u00edch th\u01b0\u1edbc", "T\u1ec9 l\u1ec7 m\u00f4 h\u00ecnh 3D", 1.0, 0.7, 1.4, 0.05, "x"));
    public final Setting.BooleanSetting chroma = addSetting(
        new Setting.BooleanSetting("chroma", "Chroma RGB", "\u0110\u1ed5i m\u00e0u c\u1ea7u v\u1ed3ng", false));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "M\u00e0u ch\u00ednh", "M\u00e0u trang b\u1ecb", 0xFF60A5FA));

    public BodywearCosmeticModule() {
        super("cosmetic_bodywear", "Trang B\u1ecb L\u01b0ng (Bodywear)", "15 m\u1eabu Trang B\u1ecb L\u01b0ng 3D: \u0110u\u00f4i Tinh V\u00e2n, Katana Sakura, Ki\u1ebfm B\u0103ng, Cung Tinh Linh...", Category.COSMETICS, false);
    }
}
