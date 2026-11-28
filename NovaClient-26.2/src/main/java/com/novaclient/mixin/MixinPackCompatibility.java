package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import net.minecraft.server.packs.repository.PackCompatibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PackCompatibility.class)
public abstract class MixinPackCompatibility {
    @Inject(method = "isCompatible", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$ignoreCompatibilityWarning(CallbackInfoReturnable<Boolean> cir) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled() && mod.ignorePackFormat.isEnabled()) {
            cir.setReturnValue(true);
        }
    }
}
