package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import com.novaclient.pack.PackFolderHelper;
import net.minecraft.client.resources.ResourcePackRepository;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.awt.image.BufferedImage;
import java.io.File;

@Mixin(ResourcePackRepository.Entry.class)
public abstract class MixinResourcePackRepositoryEntry {
    @Shadow @Final private File resourcePackFile;
    @Shadow private BufferedImage texturePackIcon;
    @Unique private String novaclient$cachedToString;

    @Inject(method = "updateResourcePack", at = @At("HEAD"), require = 0)
    private void novaclient$invalidateCachedIdentity(CallbackInfo ci) {
        this.novaclient$cachedToString = null;
    }

    @Inject(method = "toString", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$fastCachedToString(CallbackInfoReturnable<String> cir) {
        String cached = this.novaclient$cachedToString;
        if (cached == null && this.resourcePackFile != null) {
            cached = String.format(
                "%s:%s:%d",
                this.resourcePackFile.getName(),
                this.resourcePackFile.isDirectory() ? "folder" : "zip",
                Long.valueOf(this.resourcePackFile.lastModified())
            );
            this.novaclient$cachedToString = cached;
        }
        if (cached != null) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "updateResourcePack", at = @At("RETURN"), require = 0)
    private void novaclient$downscaleIcon(CallbackInfo ci) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled() && mod.antiOomReload.isEnabled() && texturePackIcon != null) {
            texturePackIcon = PackFolderHelper.downscaleIconIfLarge(texturePackIcon);
        }
    }
}
