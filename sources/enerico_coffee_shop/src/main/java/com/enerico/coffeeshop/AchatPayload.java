package com.enerico.coffeeshop;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> serveur : "je veux acheter ce produit". Le serveur revérifie TOUT (prix, argent). */
public record AchatPayload(int produit) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<AchatPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(EnericoCoffeeShop.MOD_ID, "achat"));

    public static final StreamCodec<ByteBuf, AchatPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, AchatPayload::produit,
            AchatPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
