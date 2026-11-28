package com.novaclient.mixin;

import com.novaclient.modules.ui.GuiScaleModule;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.IOException;

/**
 * Remaps mouse coordinates inside handleMouseInput() when a GuiContainer is scaled by GuiScaleModule.
 */
@Mixin(GuiScreen.class)
public abstract class MixinGuiScreen {
    @Shadow
    protected abstract void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException;

    @Shadow
    protected abstract void mouseReleased(int mouseX, int mouseY, int state);

    @Shadow
    protected abstract void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick);

    @Redirect(
        method = "handleMouseInput",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;mouseClicked(III)V"),
        require = 0
    )
    private void novaclient$redirectMouseClicked(GuiScreen instance, int mouseX, int mouseY, int mouseButton) throws IOException {
        GuiScreen self = (GuiScreen) (Object) this;
        int rx = GuiScaleModule.remapMouseX(self, mouseX);
        int ry = GuiScaleModule.remapMouseY(self, mouseY);
        this.mouseClicked(rx, ry, mouseButton);
    }

    @Redirect(
        method = "handleMouseInput",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;mouseReleased(III)V"),
        require = 0
    )
    private void novaclient$redirectMouseReleased(GuiScreen instance, int mouseX, int mouseY, int state) {
        GuiScreen self = (GuiScreen) (Object) this;
        int rx = GuiScaleModule.remapMouseX(self, mouseX);
        int ry = GuiScaleModule.remapMouseY(self, mouseY);
        this.mouseReleased(rx, ry, state);
    }

    @Redirect(
        method = "handleMouseInput",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;mouseClickMove(IIIJ)V"),
        require = 0
    )
    private void novaclient$redirectMouseClickMove(GuiScreen instance, int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        GuiScreen self = (GuiScreen) (Object) this;
        int rx = GuiScaleModule.remapMouseX(self, mouseX);
        int ry = GuiScaleModule.remapMouseY(self, mouseY);
        this.mouseClickMove(rx, ry, clickedMouseButton, timeSinceLastClick);
    }
}
