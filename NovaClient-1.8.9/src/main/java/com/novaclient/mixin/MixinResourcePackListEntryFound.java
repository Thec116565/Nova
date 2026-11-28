package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import net.minecraft.client.resources.ResourcePackListEntryFound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResourcePackListEntryFound.class)
public abstract class MixinResourcePackListEntryFound {
    @Inject(method = "func_183019_a", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$ignorePackFormat(CallbackInfoReturnable<Integer> cir) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled() && mod.ignorePackFormat.isEnabled()) {
            cir.setReturnValue(1);
        }
    }
}
