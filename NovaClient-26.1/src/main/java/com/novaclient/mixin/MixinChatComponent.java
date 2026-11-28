package com.novaclient.mixin;

import com.novaclient.core.ModuleManager;
import com.novaclient.modules.visual.ChatTweaksModule;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatComponent.class)
public abstract class MixinChatComponent {
    @Unique private String novaclient$lastText = "";
    @Unique private int novaclient$repeatCount = 1;

    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V", at = @At("HEAD"), argsOnly = true, require = 0)
    private Component novaclient$compactDuplicate(Component msg) {
        ChatTweaksModule mod = ModuleManager.get(ChatTweaksModule.class);
        if (mod == null || !mod.isEnabled() || !mod.compactChat.isEnabled() || msg == null) {
            novaclient$lastText = "";
            novaclient$repeatCount = 1;
            return msg;
        }
        String raw = msg.getString();
        if (!raw.isEmpty() && raw.equals(novaclient$lastText)) {
            novaclient$repeatCount++;
            return msg.copy().append(Component.literal(" \u00a77[x" + novaclient$repeatCount + "]"));
        }
        novaclient$lastText = raw;
        novaclient$repeatCount = 1;
        return msg;
    }
}
