package com.novaclient.modules.fps;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.PerformanceStats;
import com.novaclient.core.Setting;

public class ParticleOptimizerModule extends Module {
    public final Setting.SliderSetting maxParticles = addSetting(
        new Setting.SliderSetting("max_particles", "Gi\u1edbi H\u1ea1n S\u1ed1 H\u1ea1t", "T\u1ed5ng s\u1ed1 h\u1ea1t hi\u1ec7u \u1ee9ng t\u1ed1i \u0111a c\u00f9ng l\u00fac", 200.0, 20.0, 1000.0, 20.0, ""));
    public final Setting.BooleanSetting keepCrits = addSetting(
        new Setting.BooleanSetting("keep_crits", "Gi\u1eef H\u1ea1t \u0110\u00e1nh PvP", "Lu\u00f4n gi\u1eef h\u1ea1t Ch\u00ed M\u1ea1ng & S\u1eafc B\u00e9n khi PvP", true));
    public final Setting.BooleanSetting skipSmokeExplosion = addSetting(
        new Setting.BooleanSetting("skip_smoke", "L\u1ecdc H\u1ea1t Kh\u00f3i & N\u1ed5", "B\u1ecf b\u1edbt h\u1ea1t kh\u00f3i/n\u1ed5 g\u00e2y gi\u1eadt lag n\u1eb7ng", true));

    public ParticleOptimizerModule() {
        super("particle_optimizer", "T\u1ed1i \u01afu H\u1ea1t Hi\u1ec7u \u1ee8ng", "Gi\u1edbi h\u1ea1n t\u1ed5ng h\u1ea1t v\u00e0 l\u1ecdc b\u1ecf kh\u00f3i/n\u1ed5 g\u00e2y t\u1ee5t FPS.", Category.FPS_BOOST, true);
    }

    public boolean shouldBlock(String className, int activeCount) {
        if (!isEnabled()) return false;
        if (keepCrits.isEnabled() && className.contains("Crit")) {
            return false;
        }
        if (skipSmokeExplosion.isEnabled() && (className.contains("Smoke") || className.contains("Explo"))) {
            PerformanceStats.incBlockedParticle();
            return true;
        }
        if (activeCount >= maxParticles.getInt()) {
            PerformanceStats.incBlockedParticle();
            return true;
        }
        return false;
    }
}
