package com.novaclient.mixin;

import com.novaclient.modules.ui.GuiScaleHandler;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiIngame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Arms surgical hotbar GL scaling only when GuiIngame actually begins drawing the 182x22 hotbar bar,
 * keeping injected overlays hooked at GuiIngame.renderTooltip HEAD completely unaffected.
 */
@Mixin(Gui.class)
public abstract class MixinGui {
    @Inject(method = "drawTexturedModalRect(IIIIII)V", at = @At("HEAD"), require = 0)
    private void novaclient$onDrawTexturedModalRect(int x, int y, int textureX, int textureY, int width, int height, CallbackInfo ci) {
        if (textureX == 0 && textureY == 0 && width == 182 && height == 22 && ((Object) this) instanceof GuiIngame) {
            GuiScaleHandler.onHotbarDrawBegin();
        }
    }
}
