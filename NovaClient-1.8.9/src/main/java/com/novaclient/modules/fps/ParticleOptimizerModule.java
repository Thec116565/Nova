package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.PerformanceStats;
import com.novaclient.core.Setting;
import net.minecraft.client.particle.EntityCrit2FX;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntityExplodeFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityHugeExplodeFX;
import net.minecraft.client.particle.EntityLargeExplodeFX;
import net.minecraft.client.particle.EntityPortalFX;
import net.minecraft.client.particle.EntityRainFX;
import net.minecraft.client.particle.EntitySmokeFX;
import net.minecraft.client.particle.EntitySpellParticleFX;

/**
 * Caps active particles and optionally filters heavy non-essential effects while preserving PvP crits.
 */
public class ParticleOptimizerModule extends Module {
    public final Setting.SliderSetting maxParticles = addSetting(
        new Setting.SliderSetting("max_particles", "S\u1ed1 H\u1ea1t T\u1ed1i \u0110a", "Gi\u1edbi h\u1ea1n t\u1ed5ng h\u1ea1t hi\u1ec7n c\u00f9ng l\u00fac (M\u1eb7c \u0111\u1ecbnh: 4000)", 180.0, 20.0, 1000.0, 20.0, ""));
    public final Setting.BooleanSetting keepCrits = addSetting(
        new Setting.BooleanSetting("keep_crits", "Gi\u1eef H\u1ea1t Crit PvP", "Lu\u00f4n gi\u1eef h\u1ea1t ch\u00ed m\u1ea1ng & Sharpness khi \u0111\u00e1nh", true));
    public final Setting.BooleanSetting skipExplosions = addSetting(
        new Setting.BooleanSetting("skip_explosions", "T\u1eaft Kh\u00f3i & N\u1ed5 L\u1edbn", "B\u1ecf h\u1ea1t kh\u00f3i TNT/c\u1ea7u l\u1eeda g\u00e2y t\u1ee5t FPS", true));
    public final Setting.BooleanSetting skipBlockBreak = addSetting(
        new Setting.BooleanSetting("skip_block_break", "Gi\u1ea3m H\u1ea1t V\u1ee1 Block", "Gi\u1ea3m m\u1ea3nh v\u1ee5n khi \u0111\u1eadp block", false));
    public final Setting.BooleanSetting skipAmbient = addSetting(
        new Setting.BooleanSetting("skip_ambient", "T\u1eaft H\u1ea1t M\u01b0a/C\u1ed5ng/Thu\u1ed1c", "B\u1ecf h\u1ea1t m\u01b0a, c\u1ed5ng Nether v\u00e0 xo\u00e1y thu\u1ed1c", true));

    public ParticleOptimizerModule() {
        super("particle_optimizer", "T\u1ed1i \u01b0u Hi\u1ec7u \u1ee8ng H\u1ea1t", "Gi\u1edbi h\u1ea1n h\u1ea1t v\u00e0 t\u1eaft kh\u00f3i n\u1ed5 g\u00e2y lag, gi\u1eef h\u1ea1t Crit PvP.", Category.FPS_BOOST, true);
    }

    public int shouldBlockQuick(EntityFX fx) {
        if (!isEnabled() || fx == null) return -1;

        if (keepCrits.isEnabled() && fx instanceof EntityCrit2FX) {
            return 0;
        }
        if (skipExplosions.isEnabled() && (fx instanceof EntitySmokeFX || fx instanceof EntityExplodeFX
                || fx instanceof EntityLargeExplodeFX || fx instanceof EntityHugeExplodeFX)) {
            PerformanceStats.incBlockedParticle();
            return 1;
        }
        if (skipBlockBreak.isEnabled() && fx instanceof EntityDiggingFX) {
            PerformanceStats.incBlockedParticle();
            return 1;
        }
        if (skipAmbient.isEnabled() && (fx instanceof EntityRainFX || fx instanceof EntityPortalFX || fx instanceof EntitySpellParticleFX)) {
            PerformanceStats.incBlockedParticle();
            return 1;
        }
        return -1;
    }

    public boolean shouldBlockParticle(EntityFX fx, int currentCount) {
        int quick = shouldBlockQuick(fx);
        if (quick >= 0) {
            return quick == 1;
        }
        if (currentCount >= maxParticles.getInt()) {
            PerformanceStats.incBlockedParticle();
            return true;
        }
        return false;
    }
}
