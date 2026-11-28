package com.novaclient.modules.cosmetics;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class CapeCosmeticModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "M\u1eabu \u00c1o Cho\u00e0ng", "H\u1ecda ti\u1ebft \u00e1o cho\u00e0ng s\u00f3ng l\u1ee5a 3D (Wavey Capes)",
            "Long B\u00e0o H\u1ea3i Tri\u1ec1u",
            "Long B\u00e0o H\u1ea3i Tri\u1ec1u",
            "Tinh V\u00e2n V\u0169 Tr\u1ee5",
            "Anh \u0110\u00e0o Huy\u1ec1n V\u0169",
            "H\u00e0n B\u0103ng C\u1ef1c Quang",
            "Huy\u1ebft Nguy\u1ec7t T\u1eed Th\u1ea7n",
            "H\u1ed3 \u0110i\u1ec7p Tinh Linh",
            "Long B\u00e0o",
            "Huy Hi\u1ec7u Ki\u1ebfm",
            "\u00c1o Cho\u00e0ng L\u1eeda",
            "Ng\u00e2n H\u00e0",
            "Chuy\u1ec3n S\u1eafc",
            "C\u1edd Vua"));
    public final Setting.SliderSetting waveIntensity = addSetting(
        new Setting.SliderSetting("wave_intensity", "\u0110\u1ed9 S\u00f3ng V\u1ea3i (Wavey)", "Bi\u00ean \u0111\u1ed9 u\u1ed1n l\u01b0\u1ee3n 2 chi\u1ec1u ki\u1ec3u Wavey Capes", 1.15, 0.4, 2.0, 0.05, "x"));
    public final Setting.BooleanSetting chroma = addSetting(
        new Setting.BooleanSetting("chroma", "Chroma RGB", "M\u00e0u c\u1ea7u v\u1ed3ng", false));
    public final Setting.ColorSetting primaryColor = addSetting(
        new Setting.ColorSetting("primary", "M\u00e0u tr\u00ean", "M\u00e0u ch\u00ednh / tr\u00ean", 0xFF60A5FA));
    public final Setting.ColorSetting secondaryColor = addSetting(
        new Setting.ColorSetting("secondary", "M\u00e0u d\u01b0\u1edbi", "M\u00e0u ph\u1ee5 / d\u01b0\u1edbi", 0xFF1E1B4B));

    public CapeCosmeticModule() {
        super("cosmetic_cape", "\u00c1o Cho\u00e0ng S\u00f3ng 3D (Wavey Capes)", "12 m\u1eabu \u00e1o cho\u00e0ng v\u1eadt l\u00fd l\u01b0\u1edbi s\u00f3ng 2D m\u01b0\u1ee3t theo gi\u00f3 v\u00e0 v\u1eadn t\u1ed1c nh\u00e2n v\u1eadt.", Category.COSMETICS, false);
    }
}
