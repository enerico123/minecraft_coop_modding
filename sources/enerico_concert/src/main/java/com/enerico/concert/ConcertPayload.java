package com.enerico.concert;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Du serveur vers les joueurs : début (ou reprise) du concert, ou arrêt.
 * « maintenant » et « debut » sont des horodatages de l'horloge du SERVEUR : le client en déduit
 * le temps écoulé sans dépendre de sa propre horloge.
 */
public record ConcertPayload(boolean demarrer, String dimension, double x, double y, double z,
                             float faceYaw, long maintenant, long debut) implements CustomPacketPayload {
    public static final Type<ConcertPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EnericoConcert.MOD_ID, "concert"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ConcertPayload> CODEC =
            StreamCodec.of(ConcertPayload::ecrire, ConcertPayload::lire);

    private static void ecrire(RegistryFriendlyByteBuf buf, ConcertPayload p) {
        buf.writeBoolean(p.demarrer);
        buf.writeUtf(p.dimension);
        buf.writeDouble(p.x);
        buf.writeDouble(p.y);
        buf.writeDouble(p.z);
        buf.writeFloat(p.faceYaw);
        buf.writeLong(p.maintenant);
        buf.writeLong(p.debut);
    }

    private static ConcertPayload lire(RegistryFriendlyByteBuf buf) {
        return new ConcertPayload(buf.readBoolean(), buf.readUtf(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readFloat(), buf.readLong(), buf.readLong());
    }

    static ConcertPayload arret() {
        return new ConcertPayload(false, "", 0, 0, 0, 0, 0, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
