package com.novaclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.pvp.ZoomModule;
import com.novaclient.modules.visual.NoHurtCamModule;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer {
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$noHurtCam(CameraRenderState state, PoseStack poseStack, CallbackInfo ci) {
        NoHurtCamModule mod = ModuleManager.get(NoHurtCamModule.class);
        if (mod != null && mod.isEnabled()) {
            ci.cancel();
        }
    }

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void novaclient$zoomFov(float partialTick, CallbackInfoReturnable<Float> cir) {
        ZoomModule mod = ModuleManager.get(ZoomModule.class);
        if (mod != null && mod.isEnabled()) {
            cir.setReturnValue(mod.adjustFov(cir.getReturnValue()));
        }
    }
}
