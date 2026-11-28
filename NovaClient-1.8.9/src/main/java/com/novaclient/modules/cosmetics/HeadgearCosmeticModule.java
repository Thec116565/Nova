package com.novaclient.modules.cosmetics;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class HeadgearCosmeticModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "M\u1eabu m\u0169 / ph\u1ee5 ki\u1ec7n", "Ch\u1ecdn m\u0169 ho\u1eb7c ph\u1ee5 ki\u1ec7n \u0111\u1ea7u 3D",
            "M\u0169 L\u01b0\u1ee1ng Long",
            "M\u0169 L\u01b0\u1ee1ng Long",
            "V\u01b0\u01a1ng Mi\u1ec7n Tinh V\u00e2n",
            "M\u1eb7t N\u1ea1 Anh \u0110\u00e0o",
            "V\u01b0\u01a1ng Mi\u1ec7n B\u0103ng V\u01b0\u01a1ng",
            "S\u1eebng Huy\u1ebft Nguy\u1ec7t",
            "Anten H\u1ed3 \u0110i\u1ec7p",
            "S\u1eebng Long V\u01b0\u01a1ng",
            "Tai H\u1ed3 Ly",
            "K\u00ednh Cyber",
            "M\u0169 La M\u00e3",
            "V\u01b0\u01a1ng Mi\u1ec7n",
            "B\u0103ng \u0110\u00f4",
            "Tai M\u00e8o",
            "S\u1eebng \u00c1c Qu\u1ef7",
            "M\u0169 Phi H\u00e0nh Gia"));
    public final Setting.SliderSetting scale = addSetting(
        new Setting.SliderSetting("scale", "K\u00edch th\u01b0\u1edbc", "T\u1ec9 l\u1ec7 ph\u1ee5 ki\u1ec7n", 1.0, 0.7, 1.4, 0.05, "x"));
    public final Setting.BooleanSetting chroma = addSetting(
        new Setting.BooleanSetting("chroma", "Chroma RGB", "\u0110\u1ed5i m\u00e0u c\u1ea7u v\u1ed3ng", false));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "M\u00e0u ch\u00ednh", "M\u00e0u m\u0169 / ph\u1ee5 ki\u1ec7n", 0xFFFACC15));

    public HeadgearCosmeticModule() {
        super("cosmetic_headgear", "M\u0169 & \u0110\u1ea7u (Headwear)", "15 m\u1eabu M\u0169 & V\u01b0\u01a1ng Mi\u1ec7n 3D: Tinh V\u00e2n, B\u0103ng V\u01b0\u01a1ng, Huy\u1ebft Nguy\u1ec7t, Anh \u0110\u00e0o, L\u01b0\u1ee1ng Long...", Category.COSMETICS, false);
    }
}
