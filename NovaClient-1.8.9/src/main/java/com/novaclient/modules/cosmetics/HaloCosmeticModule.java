package com.novaclient.modules.cosmetics;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class HaloCosmeticModule extends Module {
    public final Setting.ModeSetting style = addSetting(
        new Setting.ModeSetting("style", "Ki\u1ec3u V\u00f2ng Th\u00e1nh", "H\u00ecnh d\u1ea1ng v\u00f2ng h\u00e0o quang",
            "V\u00f2ng \u0110\u01a1n", "V\u00f2ng \u0110\u01a1n", "V\u00f2ng K\u00e9p", "V\u00f2ng Sao"));
    public final Setting.BooleanSetting chroma = addSetting(
        new Setting.BooleanSetting("chroma", "Chroma RGB", "\u0110\u1ed5i m\u00e0u c\u1ea7u v\u1ed3ng", false));
    public final Setting.ColorSetting color = addSetting(
        new Setting.ColorSetting("color", "M\u00e0u V\u00f2ng", "M\u00e0u h\u00e0o quang", 0xFFFACC15));
    public final Setting.SliderSetting floatSpeed = addSetting(
        new Setting.SliderSetting("speed", "T\u1ed1c \u0111\u1ed9 xoay", "T\u1ed1c \u0111\u1ed9 l\u01a1 l\u1eedng & xoay", 1.0, 0.2, 2.5, 0.1, "x"));

    public HaloCosmeticModule() {
        super("cosmetic_halo", "V\u00f2ng Th\u00e1nh (Halo)", "V\u00f2ng h\u00e0o quang 3D l\u01a1 l\u1eedng tr\u00ean \u0111\u1ea7u.", Category.COSMETICS, false);
    }
}
