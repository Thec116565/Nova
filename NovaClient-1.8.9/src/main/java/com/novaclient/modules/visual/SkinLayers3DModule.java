package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

/**
 * Extrudes player outer skin layers (Hat, Jacket, Sleeves, Pants) into true 3D shaded voxels
 * with automatic 18m LOD culling so lobbies stay fast.
 */
public class SkinLayers3DModule extends Module {
    public final Setting.SliderSetting thickness = addSetting(
        new Setting.SliderSetting("thickness", "\u0110\u1ed9 N\u1ed5i Kh\u1ed1i 3D", "\u0110\u1ed9 d\u00e0y kh\u1ed1i Voxel c\u1ee7a m\u0169, \u00e1o kho\u00e1c v\u00e0 tay \u00e1o 3D", 1.15, 0.6, 1.8, 0.05, "x"));
    public final Setting.SliderSetting maxDistance = addSetting(
        new Setting.SliderSetting("max_distance", "Kho\u1ea3ng C\u00e1ch LOD (m)", "T\u1ef1 \u0111\u1ed9ng t\u1eaft 3D Skin cho ng\u01b0\u1eddi \u1edf xa \u0111\u1ec3 gi\u1eef FPS cao trong s\u1ea3nh", 18.0, 8.0, 36.0, 2.0, "m"));
    public final Setting.BooleanSetting renderSelf = addSetting(
        new Setting.BooleanSetting("self_only", "Ch\u1ec9 Nh\u00e2n V\u1eadt C\u1ee7a T\u00f4i", "B\u1eadt \u0111\u1ec3 ch\u1ec9 hi\u1ec7n 3D Skin tr\u00ean nh\u00e2n v\u1eadt b\u1ea3n th\u00e2n", false));

    public SkinLayers3DModule() {
        super(
            "skin_layers_3d",
            "L\u1edbp Skin N\u1ed5i 3D (3D Skin)",
            "Bi\u1ebfn l\u1edbp \u00e1o kho\u00e1c, m\u0169, tay \u00e1o v\u00e0 qu\u1ea7n ngo\u00e0i c\u1ee7a Skin th\u00e0nh kh\u1ed1i Voxel 3D c\u00f3 chi\u1ec1u s\u00e2u.",
            Category.VISUAL,
            true
        );
    }
}
