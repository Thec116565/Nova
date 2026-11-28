package com.novaclient.core;

import com.novaclient.modules.fps.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;

public final class PresetManager {
    public enum Preset {
        ULTRA_FPS("Si\u00eau FPS"),
        BALANCED_PVP("PvP C\u00e2n B\u1eb1ng"),
        QUALITY("\u0110\u1ed3 H\u1ecda \u0110\u1eb9p");

        private final String label;

        Preset(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private static Preset activePreset = Preset.BALANCED_PVP;

    private PresetManager() {}

    public static Preset getActivePreset() { return activePreset; }
    public static void setActivePreset(Preset preset) { if (preset != null) activePreset = preset; }

    public static void apply(Preset preset) {
        activePreset = preset;
        Minecraft mc = Minecraft.getMinecraft();
        GameSettings gs = mc.gameSettings;

        FPSBoostModule fps = ModuleManager.get(FPSBoostModule.class);
        MemoryFixModule mem = ModuleManager.get(MemoryFixModule.class);
        EntityCullingModule ent = ModuleManager.get(EntityCullingModule.class);
        TileEntityCullingModule tile = ModuleManager.get(TileEntityCullingModule.class);
        ParticleOptimizerModule part = ModuleManager.get(ParticleOptimizerModule.class);
        NoEnchantGlintModule glint = ModuleManager.get(NoEnchantGlintModule.class);
        NoFogModule fog = ModuleManager.get(NoFogModule.class);
        WeatherChangerModule weather = ModuleManager.get(WeatherChangerModule.class);

        if (preset == Preset.ULTRA_FPS) {
            fps.setEnabled(true);
            fps.disableEntityShadows.setValue(true);
            fps.fastClouds.setValue(true);
            fps.disableVSync.setValue(true);
            fps.fastGraphics.setValue(true);
            fps.applySettings();

            mem.setEnabled(true);
            ent.setEnabled(true);
            ent.itemDistance.setValue(16.0);
            ent.armorStandDistance.setValue(14.0);
            ent.mobDistance.setValue(28.0);
            ent.nametagDistance.setValue(24.0);
            ent.hideInvisibleStands.setValue(true);
            ent.occlusionCulling.setValue(true);

            tile.setEnabled(true);
            tile.maxDistance.setValue(24.0);
            tile.cullSignsCloser.setValue(true);
            tile.occlusionCulling.setValue(true);

            part.setEnabled(true);
            part.maxParticles.setValue(80.0);
            part.keepCrits.setValue(true);
            part.skipExplosions.setValue(true);
            part.skipBlockBreak.setValue(true);
            part.skipAmbient.setValue(true);

            glint.setEnabled(true);
            fog.setEnabled(true);
            weather.setEnabled(true);
            weather.mode.setValue("Quang \u0110\u00e3ng");

            if (gs != null) {
                gs.renderDistanceChunks = Math.min(gs.renderDistanceChunks, 6);
                gs.particleSetting = 2;
                gs.mipmapLevels = 0;
                gs.useVbo = true;
                gs.saveOptions();
            }
        } else if (preset == Preset.BALANCED_PVP) {
            fps.setEnabled(true);
            fps.disableEntityShadows.setValue(true);
            fps.fastClouds.setValue(true);
            fps.disableVSync.setValue(true);
            fps.fastGraphics.setValue(false);
            fps.applySettings();

            mem.setEnabled(true);
            ent.setEnabled(true);
            ent.itemDistance.setValue(24.0);
            ent.armorStandDistance.setValue(20.0);
            ent.mobDistance.setValue(42.0);
            ent.nametagDistance.setValue(32.0);
            ent.hideInvisibleStands.setValue(true);
            ent.occlusionCulling.setValue(true);

            tile.setEnabled(true);
            tile.maxDistance.setValue(36.0);
            tile.cullSignsCloser.setValue(true);
            tile.occlusionCulling.setValue(false);

            part.setEnabled(true);
            part.maxParticles.setValue(180.0);
            part.keepCrits.setValue(true);
            part.skipExplosions.setValue(true);
            part.skipBlockBreak.setValue(false);
            part.skipAmbient.setValue(true);

            glint.setEnabled(false);
            fog.setEnabled(true);
            weather.setEnabled(true);
            weather.mode.setValue("Quang \u0110\u00e3ng");

            if (gs != null) {
                gs.renderDistanceChunks = Math.min(gs.renderDistanceChunks, 8);
                gs.particleSetting = 1;
                gs.useVbo = true;
                gs.saveOptions();
            }
        } else {
            fps.setEnabled(true);
            fps.disableEntityShadows.setValue(false);
            fps.fastClouds.setValue(false);
            fps.disableVSync.setValue(true);
            fps.fastGraphics.setValue(false);
            fps.applySettings();

            ent.setEnabled(false);
            tile.setEnabled(false);
            part.setEnabled(false);
            glint.setEnabled(false);
            fog.setEnabled(false);
            weather.setEnabled(false);

            if (gs != null) {
                gs.entityShadows = true;
                gs.fancyGraphics = true;
                gs.particleSetting = 0;
                gs.saveOptions();
            }
        }
        ProfileManager.setActiveProfileName("");
        ConfigManager.save();
    }
}
