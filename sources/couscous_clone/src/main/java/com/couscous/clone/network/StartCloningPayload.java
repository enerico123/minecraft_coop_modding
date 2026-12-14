package com.couscous.clone.network;

import com.couscous.clone.CouscousClone;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> serveur : lancer le clonage dans la chambre dont le menu est ouvert. */
public record StartCloningPayload(int containerId) implements CustomPacketPayload {
    public static final Type<StartCloningPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CouscousClone.MODID, "start_cloning"));
    public static final StreamCodec<ByteBuf, StartCloningPayload> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(StartCloningPayload::new, StartCloningPayload::containerId);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
