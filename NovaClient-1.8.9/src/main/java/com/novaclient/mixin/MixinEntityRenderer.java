package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.WeatherChangerModule;
import com.novaclient.modules.pvp.PerspectiveModule;
import com.novaclient.modules.visual.MotionBlurModule;
import com.novaclient.modules.visual.NoHurtCamModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {
    @Inject(method = "hurtCameraEffect", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$noHurtCam(float partialTicks, CallbackInfo ci) {
        NoHurtCamModule mod = ModuleManager.get(NoHurtCamModule.class);
        if (mod != null && mod.isEnabled() && mod.intensity.getValue() <= 0.0) {
            ci.cancel();
        }
    }

    @Inject(method = "loadEntityShader", at = @At("RETURN"), require = 0)
    private void novaclient$restoreMotionBlurAfterF5(Entity entityIn, CallbackInfo ci) {
        MotionBlurModule blur = ModuleManager.get(MotionBlurModule.class);
        if (blur != null && blur.isEnabled()) {
            blur.syncShader(Minecraft.getMinecraft());
        }
    }

    @Inject(method = "renderRainSnow", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$skipClearWeather(float partialTicks, CallbackInfo ci) {
        WeatherChangerModule mod = ModuleManager.get(WeatherChangerModule.class);
        if (mod != null && mod.isEnabled() && mod.isClearWeather()) {
            ci.cancel();
        }
    }

    @Redirect(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;setAngles(FF)V"), require = 0)
    private void novaclient$freelookTurn(EntityPlayerSP player, float yaw, float pitch) {
        PerspectiveModule mod = ModuleManager.get(PerspectiveModule.class);
        if (mod != null && mod.isFreelooking()) {
            mod.addCameraAngles(yaw, pitch);
        } else {
            player.setAngles(yaw, pitch);
        }
    }

    @Redirect(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;rotationYaw:F", opcode = Opcodes.GETFIELD), require = 0)
    private float novaclient$freelookYaw(Entity entity) {
        PerspectiveModule mod = ModuleManager.get(PerspectiveModule.class);
        return (mod != null && mod.isFreelooking()) ? mod.getCameraYaw() : entity.rotationYaw;
    }

    @Redirect(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevRotationYaw:F", opcode = Opcodes.GETFIELD), require = 0)
    private float novaclient$freelookPrevYaw(Entity entity) {
        PerspectiveModule mod = ModuleManager.get(PerspectiveModule.class);
        return (mod != null && mod.isFreelooking()) ? mod.getCameraYaw() : entity.prevRotationYaw;
    }

    @Redirect(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;rotationPitch:F", opcode = Opcodes.GETFIELD), require = 0)
    private float novaclient$freelookPitch(Entity entity) {
        PerspectiveModule mod = ModuleManager.get(PerspectiveModule.class);
        return (mod != null && mod.isFreelooking()) ? mod.getCameraPitch() : entity.rotationPitch;
    }

    @Redirect(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevRotationPitch:F", opcode = Opcodes.GETFIELD), require = 0)
    private float novaclient$freelookPrevPitch(Entity entity) {
        PerspectiveModule mod = ModuleManager.get(PerspectiveModule.class);
        return (mod != null && mod.isFreelooking()) ? mod.getCameraPitch() : entity.prevRotationPitch;
    }
}
