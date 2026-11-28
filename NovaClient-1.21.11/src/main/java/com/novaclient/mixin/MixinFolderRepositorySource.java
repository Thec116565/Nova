package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import com.novaclient.pack.PackFolderHelper;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.BiConsumer;

@Mixin(FolderRepositorySource.class)
public abstract class MixinFolderRepositorySource {
    @Inject(method = "discoverPacks", at = @At("RETURN"), require = 0)
    private static void novaclient$discoverSubfolderPacks(Path folder, DirectoryValidator validator, BiConsumer<Path, Pack.ResourcesSupplier> output, CallbackInfo ci) {
        if (folder == null || !Files.isDirectory(folder)) return;
        // Record root packs first
        try (DirectoryStream<Path> rootStream = Files.newDirectoryStream(folder)) {
            for (Path p : rootStream) {
                PackFolderHelper.registerPackPath(p);
            }
        } catch (IOException ignored) {}

        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && (!mod.isEnabled() || !mod.folderBrowser.isEnabled())) return;

        novaclient$scanSubdirs(folder, output, 0);
    }

    private static void novaclient$scanSubdirs(Path dir, BiConsumer<Path, Pack.ResourcesSupplier> output, int depth) {
        if (depth > 4) return;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path child : stream) {
                if (!Files.isDirectory(child)) continue;
                String name = child.getFileName().toString();
                if (name.startsWith(".") || "__MACOSX".equals(name)) continue;
                if (Files.isRegularFile(child.resolve("pack.mcmeta"))) continue; // root pack already handled

                try (DirectoryStream<Path> inner = Files.newDirectoryStream(child)) {
                    for (Path entry : inner) {
                        String ename = entry.getFileName().toString();
                        if (ename.startsWith(".") || "__MACOSX".equals(ename)) continue;
                        if (Files.isRegularFile(entry) && ename.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                            PackFolderHelper.registerPackPath(entry);
                            output.accept(entry, new FilePackResources.FileResourcesSupplier(entry));
                        } else if (Files.isDirectory(entry) && Files.isRegularFile(entry.resolve("pack.mcmeta"))) {
                            PackFolderHelper.registerPackPath(entry);
                            output.accept(entry, new PathPackResources.PathResourcesSupplier(entry));
                        } else if (Files.isDirectory(entry)) {
                            novaclient$scanSubdirs(child, output, depth + 1);
                            break;
                        }
                    }
                } catch (IOException ignored) {}
            }
        } catch (IOException ignored) {}
    }
}
