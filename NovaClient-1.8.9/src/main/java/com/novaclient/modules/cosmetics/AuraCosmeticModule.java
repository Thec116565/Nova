package com.novaclient.modules.cosmetics;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class AuraCosmeticModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "Ki\u1ec3u Aura", "Ch\u1ecdn hi\u1ec7u \u1ee9ng h\u00e0o quang 3D quanh nh\u00e2n v\u1eadt",
            "Long V\u01b0\u01a1ng Ph\u00e1p Tr\u1eadn",
            "Long V\u01b0\u01a1ng Ph\u00e1p Tr\u1eadn",
            "Tinh V\u00e2n Xo\u1eafn \u1ed0c",
            "B\u0103ng C\u1ef1c Quang",
            "Huy\u1ebft Nguy\u1ec7t Tr\u1eadn",
            "V\u0169 \u0110i\u1ec7u H\u1ed3 \u0110i\u1ec7p",
            "Long Kh\u00ed",
            "Hoa Anh \u0110\u00e0o",
            "C\u1ea7u V\u1ed3ng",
            "\u0110\u1ea7u L\u00e2u",
            "S\u00f3ng N\u01b0\u1edbc",
            "\u0110\u00e1m M\u00e2y D\u01a1i",
            "B\u00f3ng T\u1ed1i",
            "L\u1ea5p L\u00e1nh"));
    public final Setting.SliderSetting spinSpeed = addSetting(
        new Setting.SliderSetting("speed", "T\u1ed1c \u0111\u1ed9 xoay", "T\u1ed1c \u0111\u1ed9 hi\u1ec7u \u1ee9ng", 1.0, 0.3, 2.5, 0.1, "x"));
    public final Setting.BooleanSetting chroma = addSetting(
        new Setting.BooleanSetting("chroma", "Chroma RGB", "\u0110\u1ed5i m\u00e0u c\u1ea7u v\u1ed3ng", false));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "M\u00e0u Aura", "M\u00e0u hi\u1ec7u \u1ee9ng", 0xFF60A5FA));

    public AuraCosmeticModule() {
        super("cosmetic_aura", "H\u00e0o Quang (Auras)", "13 m\u1eabu H\u00e0o Quang 3D: Tinh V\u00e2n, B\u0103ng C\u1ef1c Quang, V\u0169 \u0110i\u1ec7u H\u1ed3 \u0110i\u1ec7p, Long V\u01b0\u01a1ng Ph\u00e1p Tr\u1eadn...", Category.COSMETICS, false);
    }
}
