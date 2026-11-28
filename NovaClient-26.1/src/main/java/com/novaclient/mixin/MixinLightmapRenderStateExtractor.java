package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.visual.FullbrightModule;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class MixinLightmapRenderStateExtractor {
    @Inject(method = "extract", at = @At("RETURN"), require = 0)
    private void novaclient$fullbright(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        FullbrightModule mod = ModuleManager.get(FullbrightModule.class);
        if (mod != null && mod.isEnabled() && state != null) {
            state.brightness = 15.0f;
        }
    }
}
