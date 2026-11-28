package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.ParticleOptimizerModule;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(EffectRenderer.class)
public abstract class MixinEffectRenderer {
    @Shadow
    private List<EntityFX>[][] fxLayers;

    @Unique
    private int novaclient$cachedParticleCount;
    @Unique
    private boolean novaclient$particleCountCached;
    @Unique
    private List<EntityFX> novaclient$pendingParticleList;
    @Unique
    private int novaclient$pendingParticleListSize;

    @Inject(method = "addEffect", at = @At("HEAD"), cancellable = true)
    private void novaclient$filterParticle(EntityFX effect, CallbackInfo ci) {
        novaclient$pendingParticleList = null;
        ParticleOptimizerModule mod = ModuleManager.get(ParticleOptimizerModule.class);
        if (mod == null || !mod.isEnabled()) {
            novaclient$particleCountCached = false;
            return;
        }

        if (!novaclient$particleCountCached) {
            novaclient$cachedParticleCount = novaclient$countParticles();
            novaclient$particleCountCached = true;
        }
        if (mod.shouldBlockParticle(effect, novaclient$cachedParticleCount)) {
            ci.cancel();
            return;
        }

        int layer = effect.getFXLayer();
        int alphaLayer = effect.getAlpha() == 1.0F ? 1 : 0;
        if (fxLayers != null && layer >= 0 && layer < fxLayers.length
                && fxLayers[layer] != null && alphaLayer < fxLayers[layer].length) {
            novaclient$pendingParticleList = fxLayers[layer][alphaLayer];
            if (novaclient$pendingParticleList != null) {
                novaclient$pendingParticleListSize = novaclient$pendingParticleList.size();
            }
        }
    }

    @Inject(method = "addEffect", at = @At("RETURN"))
    private void novaclient$updateParticleCount(EntityFX effect, CallbackInfo ci) {
        if (novaclient$particleCountCached && novaclient$pendingParticleList != null) {
            novaclient$cachedParticleCount += novaclient$pendingParticleList.size() - novaclient$pendingParticleListSize;
        }
        novaclient$pendingParticleList = null;
    }

    @Inject(method = "updateEffects", at = @At("RETURN"))
    private void novaclient$refreshParticleCount(CallbackInfo ci) {
        ParticleOptimizerModule mod = ModuleManager.get(ParticleOptimizerModule.class);
        if (mod == null || !mod.isEnabled()) {
            novaclient$particleCountCached = false;
            novaclient$pendingParticleList = null;
            return;
        }

        novaclient$cachedParticleCount = novaclient$countParticles();
        novaclient$particleCountCached = true;
    }

    @Unique
    private int novaclient$countParticles() {
        int total = 0;
        if (fxLayers == null) return total;

        for (List<EntityFX>[] layer : fxLayers) {
            if (layer == null) continue;
            for (List<EntityFX> list : layer) {
                if (list != null) total += list.size();
            }
        }
        return total;
    }
}
