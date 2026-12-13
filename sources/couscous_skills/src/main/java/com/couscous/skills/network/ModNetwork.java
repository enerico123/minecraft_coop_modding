package com.couscous.skills.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Déclare les 3 messages réseau du mod. */
public final class ModNetwork {
    private ModNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(SyncPayload.TYPE, SyncPayload.STREAM_CODEC, PayloadHandlers::handleSync);
        registrar.playToServer(BuyPayload.TYPE, BuyPayload.STREAM_CODEC, PayloadHandlers::handleBuy);
        registrar.playToServer(TogglePayload.TYPE, TogglePayload.STREAM_CODEC, PayloadHandlers::handleToggle);
    }
}
