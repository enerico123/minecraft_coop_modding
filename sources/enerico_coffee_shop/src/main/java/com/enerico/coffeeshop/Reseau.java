package com.enerico.coffeeshop;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Les 2 messages réseau du mod. */
public final class Reseau {
    private Reseau() {}

    public static void enregistrer(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(AchatPayload.TYPE, AchatPayload.STREAM_CODEC, Reseau::recevoirAchat);
        registrar.playToClient(SouffleFumeePayload.TYPE, SouffleFumeePayload.STREAM_CODEC, Reseau::recevoirSouffle);
    }

    private static void recevoirAchat(AchatPayload message, IPayloadContext contexte) {
        contexte.enqueueWork(() -> {
            if (contexte.player() instanceof ServerPlayer joueur) {
                Boutique.acheter(joueur, message.produit());
            }
        });
    }

    private static void recevoirSouffle(SouffleFumeePayload message, IPayloadContext contexte) {
        contexte.enqueueWork(() -> CoteClient.souffle(message.entite(), message.produit(), message.force()));
    }
}
