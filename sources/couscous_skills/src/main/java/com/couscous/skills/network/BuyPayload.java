package com.couscous.skills.network;

import com.couscous.skills.CouscousSkills;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> serveur : "je veux acheter le niveau suivant de ce skill". */
public record BuyPayload(int skill) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<BuyPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(CouscousSkills.MODID, "buy"));

    public static final StreamCodec<ByteBuf, BuyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BuyPayload::skill,
            BuyPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
