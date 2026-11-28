package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import com.novaclient.pack.PackFolderHelper;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.resources.IResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundHandler.class)
public abstract class MixinSoundHandler {
    @Shadow @Final private SoundManager sndManager;
    @Shadow public abstract void stopSounds();

    @Unique private boolean novaclient$initialSoundLoaded = false;
    @Unique private boolean novaclient$hadCustomSoundsJson = false;

    @Inject(method = "onResourceManagerReload", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$fastPackSoundReload(IResourceManager resourceManager, CallbackInfo ci) {
        boolean hasCustomJson = PackFolderHelper.hasCustomSoundsJson(resourceManager);
        if (!this.novaclient$initialSoundLoaded) {
            this.novaclient$initialSoundLoaded = true;
            this.novaclient$hadCustomSoundsJson = hasCustomJson;
            return;
        }

        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled() && mod.fastPackSwitch.isEnabled()
                && !hasCustomJson && !this.novaclient$hadCustomSoundsJson) {
            this.stopSounds();
            PackFolderHelper.flushCachedSoundBuffers(this.sndManager);
            ci.cancel();
            return;
        }

        this.novaclient$hadCustomSoundsJson = hasCustomJson;
    }
}
