package com.novaclient.core;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record BadlionModsPayload(byte[] rawBytes) implements CustomPacketPayload {
    public static final Type<BadlionModsPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath("badlion", "mods"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BadlionModsPayload> STREAM_CODEC = StreamCodec.of(
        (buf, payload) -> {
            if (payload.rawBytes() != null) {
                buf.writeBytes(payload.rawBytes());
            }
        },
        buf -> {
            int len = buf.readableBytes();
            byte[] bytes = new byte[len];
            buf.readBytes(bytes);
            return new BadlionModsPayload(bytes);
        }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
