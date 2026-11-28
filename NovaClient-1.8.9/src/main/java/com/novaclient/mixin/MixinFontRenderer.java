package com.novaclient.mixin;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Avoids redundant TextureManager.bindTexture() calls per character within the same string
 * (especially Unicode nametags & Vietnamese chat), eliminating FontRenderer bindTexture stalls.
 */
@Mixin(FontRenderer.class)
public abstract class MixinFontRenderer {
    @Unique private boolean novaclient$inStringRender = false;
    @Unique private ResourceLocation novaclient$lastBoundTex = null;

    @Inject(method = "renderStringAtPos", at = @At("HEAD"), require = 0)
    private void novaclient$beginStringBindCache(String text, boolean shadow, CallbackInfo ci) {
        this.novaclient$inStringRender = true;
        this.novaclient$lastBoundTex = null;
    }

    @Inject(method = "renderStringAtPos", at = @At("RETURN"), require = 0)
    private void novaclient$endStringBindCache(String text, boolean shadow, CallbackInfo ci) {
        this.novaclient$inStringRender = false;
        this.novaclient$lastBoundTex = null;
    }

    @Inject(method = "bindTexture", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void novaclient$dedupFontTextureBind(ResourceLocation location, CallbackInfo ci) {
        if (!this.novaclient$inStringRender || location == null) return;
        if (location.equals(this.novaclient$lastBoundTex)) {
            ci.cancel();
            return;
        }
        this.novaclient$lastBoundTex = location;
    }
}
