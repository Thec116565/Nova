package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.NoEnchantGlintModule;
import com.novaclient.modules.visual.OldAnimationsModule;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LayerArmorBase.class)
public abstract class MixinLayerArmorBase {
    @Inject(method = "func_177183_a", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$disableArmorGlint(EntityLivingBase entitylivingbaseIn, ModelBase modelbaseIn, float p_177183_3_, float p_177183_4_, float p_177183_5_, float p_177183_6_, float p_177183_7_, float p_177183_8_, float p_177183_9_, CallbackInfo ci) {
        NoEnchantGlintModule mod = ModuleManager.get(NoEnchantGlintModule.class);
        if (mod != null && mod.isEnabled() && mod.disableArmor.isEnabled()) {
            ci.cancel();
        }
    }

    @Inject(method = "shouldCombineTextures", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$armorDamageTint17(CallbackInfoReturnable<Boolean> cir) {
        OldAnimationsModule mod = ModuleManager.get(OldAnimationsModule.class);
        if (mod != null && mod.isEnabled() && mod.armorDamageTint.isEnabled()) {
            cir.setReturnValue(true);
        }
    }
}
