package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.visual.FullbrightModule;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LightTexture.class)
public abstract class MixinLightTexture {
    @Redirect(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;"), require = 0)
    private Object novaclient$fullbrightGamma(OptionInstance<?> option) {
        Object val = option.get();
        if (val instanceof Double) {
            FullbrightModule mod = ModuleManager.get(FullbrightModule.class);
            if (mod != null && mod.isEnabled()) {
                return 15.0d;
            }
        }
        return val;
    }
}
