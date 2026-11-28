package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.EntityCullingModule;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Render.class)
public abstract class MixinRender<T extends Entity> {
    @Inject(method = "renderLivingLabel", at = @At("HEAD"), cancellable = true)
    private void novaclient$cullNametag(T entityIn, String str, double x, double y, double z, int maxDistance, CallbackInfo ci) {
        EntityCullingModule mod = ModuleManager.get(EntityCullingModule.class);
        if (mod != null && mod.shouldCullNametag(entityIn)) {
            ci.cancel();
        }
    }
}
