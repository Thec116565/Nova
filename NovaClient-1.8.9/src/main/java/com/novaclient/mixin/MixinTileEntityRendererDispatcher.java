package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.TileEntityCullingModule;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TileEntityRendererDispatcher.class)
public abstract class MixinTileEntityRendererDispatcher {
    @Inject(method = "renderTileEntity", at = @At("HEAD"), cancellable = true)
    private void novaclient$cullTileEntity(TileEntity tileentityIn, float partialTicks, int destroyStage, CallbackInfo ci) {
        TileEntityCullingModule mod = ModuleManager.get(TileEntityCullingModule.class);
        if (mod != null && mod.shouldCullTileEntity(tileentityIn)) {
            ci.cancel();
        }
    }
}
