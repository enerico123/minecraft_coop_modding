package com.enerico.horloge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Du serveur vers un dormeur, à chaque tick : où en est SON rêve (« age » en ticks). */
public record RevePayload(int age) implements CustomPacketPayload {
    public static final Type<RevePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "reve"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RevePayload> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeVarInt(p.age),
            buf -> new RevePayload(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
