package com.novaclient.mixin;

import com.novaclient.gui.AccountPillButton;
import com.novaclient.gui.GuiNovaMenu;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;

@Mixin(GuiIngameMenu.class)
public abstract class MixinGuiIngameMenu extends GuiScreen {
    private static final int NOVACLIENT_BTN_ID = 9876;

    @Inject(method = "initGui", at = @At("RETURN"))
    private void novaclient$addPauseButton(CallbackInfo ci) {
        this.buttonList.add(new GuiButton(NOVACLIENT_BTN_ID, this.width / 2 - 100, this.height / 4 + 144 - 16, 200, 20, "\u00a7bMenu NovaClient & Ngo\u1ea1i trang 3D"));
    }

    @Inject(method = "drawScreen", at = @At("RETURN"), require = 0)
    private void novaclient$drawPauseAccountPill(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        AccountPillButton.drawTopLeftPill(this.fontRendererObj, this.mc, mouseX, mouseY);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (AccountPillButton.handleTopLeftClick(this.mc, this, mouseX, mouseY, mouseButton)) {
            return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void novaclient$handlePauseButton(GuiButton button, CallbackInfo ci) {
        if (button.id == NOVACLIENT_BTN_ID) {
            this.mc.displayGuiScreen(new GuiNovaMenu());
            ci.cancel();
        }
    }
}
