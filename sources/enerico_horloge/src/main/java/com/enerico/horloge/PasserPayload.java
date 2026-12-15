package com.enerico.horloge;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Du joueur vers le serveur : « j'ai tenu la touche pour passer la scène ». */
public record PasserPayload() implements CustomPacketPayload {
    public static final Type<PasserPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(EnericoHorloge.MOD_ID, "passer"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PasserPayload> CODEC =
            StreamCodec.unit(new PasserPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
