package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.pvp.MouseDelayFixModule;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBase extends Entity {
    public MixinEntityLivingBase() {
        super(null);
    }

    @Inject(method = "getLook", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$mouseDelayFix(float partialTicks, CallbackInfoReturnable<Vec3> cir) {
        if ((Object) this instanceof EntityPlayerSP) {
            MouseDelayFixModule mod = ModuleManager.get(MouseDelayFixModule.class);
            if (mod != null && mod.isEnabled()) {
                cir.setReturnValue(this.getVectorForRotation(this.rotationPitch, this.rotationYaw));
            }
        }
    }
}
