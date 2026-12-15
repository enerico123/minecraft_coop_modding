package com.couscous.clone.network;

import com.couscous.clone.CouscousClone;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> serveur : donner un ordre au clone dont le menu est ouvert (hasLayer : miner à la couche Y donnée). */
public record CloneOrderPayload(int containerId, int orderType, int amount, boolean hasLayer, int layerY)
        implements CustomPacketPayload {
    public static final Type<CloneOrderPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CouscousClone.MODID, "clone_order"));
    public static final StreamCodec<ByteBuf, CloneOrderPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CloneOrderPayload::containerId,
            ByteBufCodecs.VAR_INT, CloneOrderPayload::orderType,
            ByteBufCodecs.VAR_INT, CloneOrderPayload::amount,
            ByteBufCodecs.BOOL, CloneOrderPayload::hasLayer,
            ByteBufCodecs.VAR_INT, CloneOrderPayload::layerY,
            CloneOrderPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
