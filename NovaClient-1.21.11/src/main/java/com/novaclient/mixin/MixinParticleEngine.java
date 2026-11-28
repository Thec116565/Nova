package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.ParticleOptimizerModule;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.ParticleGroup;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.Queue;

@Mixin(ParticleEngine.class)
public abstract class MixinParticleEngine {
    @Shadow @Final private Map<ParticleRenderType, ParticleGroup<?>> particles;
    @Shadow @Final private Queue<Particle> particlesToAdd;

    @Inject(method = "add", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$filterParticle(Particle particle, CallbackInfo ci) {
        ParticleOptimizerModule mod = ModuleManager.get(ParticleOptimizerModule.class);
        if (mod == null || !mod.isEnabled() || particle == null) return;

        int total = particlesToAdd != null ? particlesToAdd.size() : 0;
        if (particles != null) {
            for (ParticleGroup<?> group : particles.values()) {
                if (group != null) total += group.size();
            }
        }
        if (mod.shouldBlock(particle.getClass().getSimpleName(), total)) {
            ci.cancel();
        }
    }
}
