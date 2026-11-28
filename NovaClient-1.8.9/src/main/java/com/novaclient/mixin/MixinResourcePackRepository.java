package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import com.novaclient.pack.PackFolderHelper;
import net.minecraft.client.resources.ResourcePackRepository;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.io.FileFilter;
import java.util.List;

@Mixin(ResourcePackRepository.class)
public abstract class MixinResourcePackRepository {
    @Shadow @Final private File dirResourcepacks;
    @Shadow @Final private static FileFilter resourcePackFilter;

    @Inject(method = "getResourcePackFiles", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$recursivePackFiles(CallbackInfoReturnable<List<File>> cir) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled() && mod.folderBrowser.isEnabled()
                && PackFolderHelper.shouldUseBuiltinFolderBrowser()
                && dirResourcepacks != null && dirResourcepacks.isDirectory()) {
            cir.setReturnValue(PackFolderHelper.collectAllPackFilesRecursive(dirResourcepacks, resourcePackFilter));
        }
    }
}
