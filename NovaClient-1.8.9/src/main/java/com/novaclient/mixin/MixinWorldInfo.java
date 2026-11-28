package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.visual.TimeChangerModule;
import net.minecraft.world.storage.WorldInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldInfo.class)
public abstract class MixinWorldInfo {
    @Inject(method = "getWorldTime", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$overrideWorldTime(CallbackInfoReturnable<Long> cir) {
        TimeChangerModule mod = ModuleManager.get(TimeChangerModule.class);
        if (mod != null && mod.isEnabled()) {
            cir.setReturnValue(mod.getOverrideTime());
        }
    }
}
