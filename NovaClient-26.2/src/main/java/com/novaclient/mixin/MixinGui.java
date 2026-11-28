package com.novaclient.mixin;

import com.novaclient.core.HudModule;
import com.novaclient.core.ModuleManager;
import com.novaclient.core.PerformanceStats;
import com.novaclient.gui.GuiHudEditor;
import com.novaclient.modules.pvp.CustomCrosshairModule;
import com.novaclient.modules.visual.BossBarModule;
import com.novaclient.modules.visual.ScoreboardModule;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class MixinGui {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void novaclient$renderHud(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        PerformanceStats.beginFrame();
        if (minecraft == null || minecraft.gui == null) return;
        if (minecraft.gui.screen() instanceof GuiHudEditor) return;
        int w = minecraft.getWindow().getGuiScaledWidth();
        int h = minecraft.getWindow().getGuiScaledHeight();

        for (HudModule hud : ModuleManager.getHudModules()) {
            if (hud.isEnabled()) {
                hud.draw(g, w, h, false);
            }
        }
    }

    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$customCrosshair(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        CustomCrosshairModule mod = ModuleManager.get(CustomCrosshairModule.class);
        if (mod != null && mod.isEnabled() && minecraft != null) {
            ci.cancel();
            mod.renderCrosshair(g, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
        }
    }

    @Inject(method = "extractBossOverlay", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$hideBossBar(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        BossBarModule mod = ModuleManager.get(BossBarModule.class);
        if (mod != null && mod.isEnabled()) {
            ci.cancel();
        }
    }

    @Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$hideScoreboard(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        ScoreboardModule mod = ModuleManager.get(ScoreboardModule.class);
        if (mod != null && mod.isEnabled()) {
            ci.cancel();
        }
    }
}
