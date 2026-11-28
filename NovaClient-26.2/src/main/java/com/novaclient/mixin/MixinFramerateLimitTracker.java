package com.novaclient.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.FPSBoostModule;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public abstract class MixinFramerateLimitTracker {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$unfocusedLimit(CallbackInfoReturnable<Integer> cir) {
        FPSBoostModule mod = ModuleManager.get(FPSBoostModule.class);
        if (mod != null && mod.isEnabled() && minecraft != null && !minecraft.isWindowActive()) {
            cir.setReturnValue(mod.unfocusedFps.getInt());
        }
    }
}
