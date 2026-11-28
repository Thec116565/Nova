package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.NoEnchantGlintModule;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.model.IBakedModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderItem.class)
public abstract class MixinRenderItem {
    @Inject(method = "renderEffect", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$disableItemGlint(IBakedModel model, CallbackInfo ci) {
        NoEnchantGlintModule mod = ModuleManager.get(NoEnchantGlintModule.class);
        if (mod != null && mod.isEnabled() && mod.disableItems.isEnabled()) {
            ci.cancel();
        }
    }
}
