package com.novaclient.mixin;

import com.novaclient.gui.AccountPillButton;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiMultiplayer.class)
public abstract class MixinGuiMultiplayer extends GuiScreen {
    @Inject(method = "drawScreen", at = @At("RETURN"), require = 0)
    private void novaclient$drawMultiplayerAccountPill(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        AccountPillButton.drawTopLeftPill(this.fontRendererObj, this.mc, mouseX, mouseY);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$clickMultiplayerAccountPill(int mouseX, int mouseY, int mouseButton, CallbackInfo ci) {
        if (AccountPillButton.handleTopLeftClick(this.mc, this, mouseX, mouseY, mouseButton)) {
            ci.cancel();
        }
    }
}
