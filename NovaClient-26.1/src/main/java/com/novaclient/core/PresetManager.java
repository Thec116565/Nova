package com.novaclient.core;

import com.novaclient.modules.fps.*;
import net.minecraft.client.Minecraft;

public final class PresetManager {
    public enum Preset {
        ULTRA_FPS("Si\u00eau FPS"),
        BALANCED_PVP("PvP C\u00e2n B\u1eb1ng"),
        QUALITY("\u0110\u1ed3 H\u1ecda \u0110\u1eb9p");

        private final String label;
        Preset(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    private static Preset activePreset = Preset.BALANCED_PVP;

    private PresetManager() {}

    public static Preset getActivePreset() { return activePreset; }
    public static void setActivePreset(Preset preset) { if (preset != null) activePreset = preset; }

    public static void apply(Preset preset) {
        activePreset = preset;
        Minecraft mc = Minecraft.getInstance();

        FPSBoostModule fps = ModuleManager.get(FPSBoostModule.class);
        EntityCullingModule ent = ModuleManager.get(EntityCullingModule.class);
        TileEntityCullingModule tile = ModuleManager.get(TileEntityCullingModule.class);
        ParticleOptimizerModule part = ModuleManager.get(ParticleOptimizerModule.class);
        NoFogModule fog = ModuleManager.get(NoFogModule.class);

        if (preset == Preset.ULTRA_FPS) {
            fps.setEnabled(true);
            fps.disableEntityShadows.setValue(true);
            fps.fastClouds.setValue(true);
            fps.disableVSync.setValue(true);
            fps.applySettings();

            ent.setEnabled(true);
            ent.itemDistance.setValue(16.0);
            ent.armorStandDistance.setValue(14.0);
            ent.mobDistance.setValue(28.0);

            tile.setEnabled(true);
            tile.maxDistance.setValue(24.0);

            part.setEnabled(true);
            part.maxParticles.setValue(80.0);
            fog.setEnabled(true);

            if (mc.options != null) {
                mc.options.renderDistance().set(Math.min(mc.options.renderDistance().get(), 8));
                mc.options.save();
            }
        } else if (preset == Preset.BALANCED_PVP) {
            fps.setEnabled(true);
            fps.disableEntityShadows.setValue(true);
            fps.fastClouds.setValue(true);
            fps.disableVSync.setValue(true);
            fps.applySettings();

            ent.setEnabled(true);
            ent.itemDistance.setValue(24.0);
            ent.armorStandDistance.setValue(20.0);
            ent.mobDistance.setValue(42.0);

            tile.setEnabled(true);
            tile.maxDistance.setValue(36.0);

            part.setEnabled(true);
            part.maxParticles.setValue(200.0);
            fog.setEnabled(true);
        } else {
            fps.setEnabled(true);
            fps.disableEntityShadows.setValue(false);
            fps.fastClouds.setValue(false);
            ent.setEnabled(false);
            tile.setEnabled(false);
            part.setEnabled(false);
            fog.setEnabled(false);
            if (mc.options != null) {
                mc.options.entityShadows().set(true);
                mc.options.save();
            }
        }
        ProfileManager.setActiveProfileName("");
        ConfigManager.save();
    }
}
