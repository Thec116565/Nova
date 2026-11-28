package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.EntityCullingModule;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderManager.class)
public abstract class MixinRenderManager {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void novaclient$cullEntity(Entity entityIn, ICamera camera, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
        EntityCullingModule mod = ModuleManager.get(EntityCullingModule.class);
        if (mod == null || !mod.isEnabled()) return;
        boolean inFrustum = camera == null || entityIn == null || camera.isBoundingBoxInFrustum(entityIn.getEntityBoundingBox());
        if (mod.shouldCullEntity(entityIn, inFrustum)) {
            cir.setReturnValue(false);
        }
    }
}
