package com.novaclient.mixin;

import com.novaclient.core.BadlionApiManager;
import com.novaclient.core.CrashPatchHelper;
import com.novaclient.core.ISessionSetter;
import com.novaclient.core.ModuleManager;
import com.novaclient.core.PerformanceStats;
import com.novaclient.modules.fps.MemoryFixModule;
import com.novaclient.modules.fps.PackOptimizerModule;
import com.novaclient.modules.fps.UnfocusedFPSModule;
import com.novaclient.modules.pvp.HitDelayFixModule;
import com.novaclient.pack.PackFolderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.crash.CrashReport;
import net.minecraft.util.ReportedException;
import net.minecraft.util.Session;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft implements ISessionSetter {
    @Shadow private int leftClickCounter;
    @Shadow @Mutable private Session session;
    @Shadow private void runGameLoop() throws java.io.IOException {}
    @org.spongepowered.asm.mixin.Unique private boolean novaclient$wasDisplayActive = true;
    @org.spongepowered.asm.mixin.Unique private boolean novaclient$hasFrameStart;
    @org.spongepowered.asm.mixin.Unique private long novaclient$lastFrameStartNanos;

    @Redirect(
        method = "run",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runGameLoop()V"),
        require = 0
    )
    private void novaclient$crashPatchRunGameLoop(Minecraft instance) throws java.io.IOException {
        long frameStartNanos = System.nanoTime();
        if (novaclient$hasFrameStart) {
            PerformanceStats.recordFrameTime(frameStartNanos - novaclient$lastFrameStartNanos);
        }
        novaclient$lastFrameStartNanos = frameStartNanos;
        novaclient$hasFrameStart = true;

        try {
            this.runGameLoop();
        } catch (OutOfMemoryError oom) {
            throw oom;
        } catch (Throwable t) {
            if (!CrashPatchHelper.tryRecoverFromCrash((Minecraft) (Object) this, t)) {
                if (t instanceof java.io.IOException) throw (java.io.IOException) t;
                if (t instanceof RuntimeException) throw (RuntimeException) t;
                if (t instanceof Error) throw (Error) t;
                throw new ReportedException(CrashReport.makeCrashReport(t, "Uncaught runtime exception"));
            }
        }
    }

    @Override
    public void novaclient$setSession(Session session) {
        this.session = session;
    }

    @Inject(method = "getLimitFramerate", at = @At("HEAD"), cancellable = true)
    private void novaclient$unfocusedFpsLimit(CallbackInfoReturnable<Integer> cir) {
        boolean active = Display.isActive();
        if (active && !this.novaclient$wasDisplayActive) {
            try {
                org.lwjgl.opengl.GL11.glFlush();
            } catch (Throwable ignored) {}
        }
        this.novaclient$wasDisplayActive = active;
        UnfocusedFPSModule mod = ModuleManager.get(UnfocusedFPSModule.class);
        if (mod != null && mod.isEnabled() && !active) {
            cir.setReturnValue(mod.fpsLimit.getInt());
        }
    }

    @Inject(method = "clickMouse", at = @At("RETURN"), require = 0)
    private void novaclient$hitDelayFix(CallbackInfo ci) {
        HitDelayFixModule mod = ModuleManager.get(HitDelayFixModule.class);
        if (((mod != null && mod.isEnabled()) || BadlionApiManager.isHitDelayForced()) && this.leftClickCounter == 10) {
            this.leftClickCounter = 0;
        }
    }

    @Inject(method = "refreshResources", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$beforeRefreshResources(CallbackInfo ci) {
        PackFolderHelper.syncRepositoryFieldsForOptiFine();
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled() && mod.antiOomReload.isEnabled()) {
            if (!PackFolderHelper.tryBeginReload()) {
                ci.cancel();
                return;
            }
        }
    }

    @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"), require = 0)
    private void novaclient$onWorldLoadStart(WorldClient worldClientIn, String loadingMessage, CallbackInfo ci) {
        MemoryFixModule.onWorldTransitionStart();
    }

    @Redirect(
        method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V",
        at = @At(value = "INVOKE", target = "Ljava/lang/System;gc()V"),
        require = 0
    )
    private void novaclient$skipBlockingWorldSwitchGc() {
        if (!MemoryFixModule.shouldSkipWorldSwitchGc()) {
            System.gc();
        }
    }

    @Inject(method = "refreshResources", at = @At("RETURN"), require = 0)
    private void novaclient$afterRefreshResources(CallbackInfo ci) {
        PackFolderHelper.endReload();
        Minecraft self = (Minecraft) (Object) this;
        if (self.gameSettings != null) {
            PackFolderHelper.recordActivePacksIfNonEmpty(self.gameSettings.resourcePacks);
        }
        PackOptimizerModule mod = ModuleManager.get(PackOptimizerModule.class);
        if (mod != null && mod.isEnabled()) {
            if (mod.fastPackSwitch.isEnabled()) {
                PackFolderHelper.prewarmCommonFontGlyphs();
            }
            if (mod.antiOomReload.isEnabled()) {
                PackFolderHelper.cleanupMemoryAfterReload();
            }
        }
    }
}
