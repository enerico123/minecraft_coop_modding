package com.enerico.coffeeshop;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Serveur -> clients : "cette entité souffle de la fumée" (produit + force 0..1). */
public record SouffleFumeePayload(int entite, int produit, float force) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SouffleFumeePayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(EnericoCoffeeShop.MOD_ID, "souffle"));

    public static final StreamCodec<ByteBuf, SouffleFumeePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SouffleFumeePayload::entite,
            ByteBufCodecs.VAR_INT, SouffleFumeePayload::produit,
            ByteBufCodecs.FLOAT, SouffleFumeePayload::force,
            SouffleFumeePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
