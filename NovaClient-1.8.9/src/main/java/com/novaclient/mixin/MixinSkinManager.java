package com.novaclient.mixin;

import net.minecraft.client.resources.SkinManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Allows unsigned custom skin payloads on offline/cracked multiplayer servers (e.g. LuckyVN)
 * without flooding logs with "Textures payload has been tampered with (signature invalid)".
 */
@Mixin(SkinManager.class)
public abstract class MixinSkinManager {
    @ModifyVariable(method = "loadProfileTextures", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private boolean novaclient$allowUnsignedOfflineSkins(boolean requireSecure) {
        return false;
    }
}
