package com.enerico.horloge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** La timeline de la phase 2 (texte JSON), pour que tous les joueurs suivent celle du serveur. */
public record TimelinePayload(String json) implements CustomPacketPayload {
    public static final Type<TimelinePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "timeline"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TimelinePayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeUtf(p.json),
            buf -> new TimelinePayload(buf.readUtf()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
