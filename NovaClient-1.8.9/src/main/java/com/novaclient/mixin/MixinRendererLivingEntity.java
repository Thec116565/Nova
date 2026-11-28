package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.pvp.HitColorModule;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.FloatBuffer;

@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity {
    @Shadow
    protected FloatBuffer brightnessBuffer;

    @Inject(method = "setBrightness", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glTexEnv(IILjava/nio/FloatBuffer;)V", remap = false), require = 0)
    private void novaclient$customHitColor(EntityLivingBase entitylivingbaseIn, float partialTicks, boolean combineTextures, CallbackInfoReturnable<Boolean> cir) {
        HitColorModule mod = ModuleManager.get(HitColorModule.class);
        if (mod != null && mod.isEnabled() && brightnessBuffer != null) {
            brightnessBuffer.put(0, mod.getRed());
            brightnessBuffer.put(1, mod.getGreen());
            brightnessBuffer.put(2, mod.getBlue());
            brightnessBuffer.put(3, mod.getAlpha());
        }
    }
}
