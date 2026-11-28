package com.novaclient.mixin;

import com.novaclient.core.BadlionApiManager;
import com.novaclient.modules.visual.CommandSuggestHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.network.play.server.S3APacketTabComplete;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fallback listener for BadlionClientModAPI ("badlion:mods") custom payload packets
 * and PolyPatcher-style guard against empty/invalid sound packets that stall Log4j on render thread.
 */
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinNetHandlerPlayClient {
    @Inject(method = "handleTabComplete", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$captureLiveTabComplete(S3APacketTabComplete packetIn, CallbackInfo ci) {
        if (packetIn == null || !CommandSuggestHelper.isPendingLiveResponse()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.isCallingFromMinecraftThread() && mc.currentScreen instanceof GuiChat) {
            CommandSuggestHelper.onLiveServerMatches(mc, packetIn.func_149630_c());
            ci.cancel();
        }
    }
    @Inject(method = "handleSoundEffect", at = @At("HEAD"), cancellable = true, require = 0)
    private void novaclient$filterBlankSoundPacket(S29PacketSoundEffect packetIn, CallbackInfo ci) {
        if (packetIn == null) return;
        String snd = packetIn.getSoundName();
        if (snd == null || snd.isEmpty() || "minecraft:".equals(snd)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), require = 0)
    private void novaclient$onCustomPayload(S3FPacketCustomPayload packetIn, CallbackInfo ci) {
        if (packetIn == null || !BadlionApiManager.CHANNEL.equals(packetIn.getChannelName())) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || !mc.isCallingFromMinecraftThread()) return;

        PacketBuffer buf = packetIn.getBufferData();
        if (buf == null) return;
        int idx = buf.readerIndex();
        byte[] data = new byte[buf.readableBytes()];
        buf.readBytes(data);
        buf.readerIndex(idx);
        BadlionApiManager.applyPayload(data);
    }
}
