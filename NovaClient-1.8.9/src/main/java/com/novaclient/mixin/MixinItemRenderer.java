package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.visual.LowFireModule;
import com.novaclient.modules.visual.OldAnimationsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer {
    @Shadow @Final private Minecraft mc;
    @Shadow private ItemStack itemToRender;

    @Shadow
    protected abstract void transformFirstPersonItem(float equipProgress, float swingProgress);

    @Unique
    private float novaclient$partialTicks = 1.0f;

    @Inject(method = "renderFireInFirstPerson", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;pushMatrix()V", shift = At.Shift.AFTER), require = 0)
    private void novaclient$lowerFire(float partialTicks, CallbackInfo ci) {
        LowFireModule mod = ModuleManager.get(LowFireModule.class);
        if (mod != null && mod.isEnabled()) {
            GlStateManager.translate(0.0f, -mod.offset.getFloat(), 0.0f);
        }
    }

    @Inject(method = "renderItemInFirstPerson", at = @At("HEAD"), require = 0)
    private void novaclient$capturePartialTicks(float partialTicks, CallbackInfo ci) {
        this.novaclient$partialTicks = partialTicks;
    }

    @Redirect(method = "renderItemInFirstPerson", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemRenderer;transformFirstPersonItem(FF)V"), require = 0)
    private void novaclient$blockHit17(ItemRenderer instance, float equipProgress, float swingProgress) {
        OldAnimationsModule mod = ModuleManager.get(OldAnimationsModule.class);
        if (mod != null && mod.isEnabled() && mod.blockHit.isEnabled()
            && swingProgress == 0.0f && mc.thePlayer != null && mc.thePlayer.isUsingItem()) {
            float realSwing = mc.thePlayer.getSwingProgress(novaclient$partialTicks);
            this.transformFirstPersonItem(equipProgress, realSwing);
            return;
        }
        this.transformFirstPersonItem(equipProgress, swingProgress);
    }

    @Inject(method = "transformFirstPersonItem", at = @At("RETURN"), require = 0)
    private void novaclient$classicRodBow17(float equipProgress, float swingProgress, CallbackInfo ci) {
        OldAnimationsModule mod = ModuleManager.get(OldAnimationsModule.class);
        if (mod != null && mod.isEnabled() && mod.bowRodTransform.isEnabled() && itemToRender != null) {
            if (itemToRender.getItem() instanceof ItemFishingRod || itemToRender.getItem() instanceof ItemBow) {
                OldAnimationsModule.applyClassicRodOffset(true);
            }
        }
    }
}
