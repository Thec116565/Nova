package com.novaclient.mixin;

import com.novaclient.modules.ui.GuiScaleHandler;
import net.minecraftforge.client.GuiIngameForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Dynamically shifts Forge's Action Bar (record/action message overlay) upward when
 * status bars (health, armor, exp) are scaled, preventing HUD collisions on Bedwars trackers.
 */
@Mixin(value = GuiIngameForge.class, remap = false)
public abstract class MixinGuiIngameForge {
    @ModifyVariable(method = "renderRecordOverlay", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int novaclient$shiftRecordOverlayY(int height) {
        return height - GuiScaleHandler.getRecordOverlayYShift();
    }
}
