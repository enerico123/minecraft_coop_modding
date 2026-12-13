package com.couscous.skills.network;

import com.couscous.skills.CouscousSkills;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> serveur : active / désactive le skill de vitesse. */
public record TogglePayload() implements CustomPacketPayload {
    public static final TogglePayload INSTANCE = new TogglePayload();

    public static final CustomPacketPayload.Type<TogglePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(CouscousSkills.MODID, "toggle"));

    public static final StreamCodec<ByteBuf, TogglePayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
