package com.enerico.horloge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Etat de l'horloge, envoyé à chaque tick aux joueurs de la dimension (quelle que soit la distance).
 * x/y/z = centre du cadran ; solY = hauteur du totem ; beat = coups déjà frappés ;
 * beatAge = ticks depuis le dernier coup ; departAge = ticks depuis le début du départ, -1 avant ;
 * phase2Age = ticks depuis le début du rembobinage, -1 avant.
 */
public record HorlogePayload(double x, double y, double z, double solY, float yaw,
                             int age, int beat, int beatAge, int departAge, int phase2Age) implements CustomPacketPayload {
    public static final Type<HorlogePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "etat"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HorlogePayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeDouble(p.solY);
                buf.writeFloat(p.yaw);
                buf.writeVarInt(p.age);
                buf.writeVarInt(p.beat);
                buf.writeVarInt(p.beatAge);
                buf.writeVarInt(p.departAge + 1);
                buf.writeVarInt(p.phase2Age + 1);
            },
            buf -> new HorlogePayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt() - 1,
                    buf.readVarInt() - 1));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
