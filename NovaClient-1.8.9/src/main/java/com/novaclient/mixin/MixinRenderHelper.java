package com.novaclient.mixin;

import com.novaclient.modules.ui.GuiScaleHandler;
import net.minecraft.client.renderer.RenderHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pops surgical hotbar GL scaling immediately after vanilla item rendering disables standard lighting,
 * before any injected overlays hooked at GuiIngame.renderTooltip RETURN execute.
 */
@Mixin(RenderHelper.class)
public abstract class MixinRenderHelper {
    @Inject(method = "disableStandardItemLighting", at = @At("RETURN"), require = 0)
    private static void novaclient$onDisableStandardItemLighting(CallbackInfo ci) {
        GuiScaleHandler.onHotbarDrawEnd();
    }
}
