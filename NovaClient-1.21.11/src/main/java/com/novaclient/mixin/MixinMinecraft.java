package com.novaclient.mixin;

import com.novaclient.core.CrashPatchHelper;
import com.novaclient.core.ModuleManager;
import com.novaclient.modules.fps.PackOptimizerModule;
import com.novaclient.pack.PackFolderHelper;
import net.minecraft.CrashReport;
import net.minecraft.ReportedException;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {
    @Shadow protected abstract void runTick(boolean renderLevel);

    @Redirect(
        method = "run",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"),
        require = 0
    )
    private void novaclient$crashPatchRunTick(Minecraft instance, boolean renderLevel) {
        try {
            this.runTick(renderLevel);
        } catch (OutOfMemoryError oom) {
            throw oom;
        } catch (Throwable t) {
            if (!CrashPatchHelper.tryRecoverFromCrash((Minecraft) (Object) this, t)) {
                if (t instanceof RuntimeException re) throw re;
                if (t instanceof Error err) throw err;
                throw new ReportedException(CrashReport.forThrowable(t, "Uncaught runtime exception"));
            }
        }
    }
    @Inject(method = "reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$guardReloadStart(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled() && mod.antiOomReload.isEnabled()) {
            if (!PackFolderHelper.tryBeginReload()) {
                cir.setReturnValue(CompletableFuture.completedFuture(null));
                return;
            }
            PackFolderHelper.cleanupMemoryAfterReload();
        }
    }

    @Inject(method = "reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;", at = @At("RETURN"), require = 0)
    private void novaclient$guardReloadFinish(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        CompletableFuture<Void> future = cir.getReturnValue();
        if (future != null) {
            future.whenComplete((v, err) -> {
                PackFolderHelper.endReload();
                PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
                if (mod != null && mod.isEnabled() && mod.antiOomReload.isEnabled()) {
                    PackFolderHelper.cleanupMemoryAfterReload();
                }
            });
        } else {
            PackFolderHelper.endReload();
        }
    }
}
