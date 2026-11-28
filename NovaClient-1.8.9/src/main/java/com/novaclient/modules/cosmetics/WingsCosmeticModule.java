package com.novaclient.modules.cosmetics;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class WingsCosmeticModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "Ki\u1ec3u c\u00e1nh", "Ch\u1ecdn m\u1eabu c\u00e1nh 3D \u0111a kh\u1edbp Lunar & Nova",
            "Thanh Long Chi D\u1ef1c",
            "Thanh Long Chi D\u1ef1c",
            "Tinh V\u00e2n Ng\u00e2n H\u00e0",
            "Anh \u0110\u00e0o Sakura",
            "H\u00e0n B\u0103ng \u0110\u1ebf V\u01b0\u01a1ng",
            "Huy\u1ebft Nguy\u1ec7t \u00c1c Ma",
            "H\u1ed3 \u0110i\u1ec7p Tinh Linh",
            "Th\u1ea7n Long",
            "Thi\u00ean Th\u1ea7n",
            "R\u1ed3ng L\u1eeda",
            "Pha L\u00ea",
            "\u00c1c Qu\u1ef7",
            "ZickZack",
            "Nguy\u00ean T\u1ed1"));
    public final Setting.SliderSetting scale = addSetting(
        new Setting.SliderSetting("scale", "K\u00edch th\u01b0\u1edbc", "\u0110\u1ed9 l\u1edbn s\u1ea3i c\u00e1nh", 1.0, 0.6, 1.6, 0.1, "x"));
    public final Setting.SliderSetting flapSpeed = addSetting(
        new Setting.SliderSetting("speed", "T\u1ed1c \u0111\u1ed9 v\u1ed7", "T\u1ed1c \u0111\u1ed9 chuy\u1ec3n \u0111\u1ed9ng c\u00e1nh", 1.0, 0.3, 2.5, 0.1, "x"));
    public final Setting.BooleanSetting chroma = addSetting(
        new Setting.BooleanSetting("chroma", "Chroma RGB", "M\u00e0u c\u1ea7u v\u1ed3ng \u0111\u1ed5i li\u00ean t\u1ee5c", false));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "M\u00e0u c\u00e1nh", "M\u00e0u ch\u1ee7 \u0111\u1ea1o c\u1ee7a c\u00e1nh", 0xFFFFFFFF));

    public WingsCosmeticModule() {
        super("cosmetic_wings", "C\u00e1nh 3D (Wings)", "13 m\u1eabu c\u00e1nh Voxel 3D 6 kh\u1edbp: Tinh V\u00e2n, Sakura, B\u0103ng V\u01b0\u01a1ng, Huy\u1ebft Nguy\u1ec7t, H\u1ed3 \u0110i\u1ec7p, Thanh Long...", Category.COSMETICS, true);
    }
}
