package com.enerico.concert;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Point d'entrée du mod enerico_concert : le serveur synchronise, les clients font le spectacle. */
@Mod(EnericoConcert.MOD_ID)
public class EnericoConcert {
    public static final String MOD_ID = "enerico_concert";

    public EnericoConcert(IEventBus modBus) {
        ModSounds.register(modBus);
        modBus.addListener(EnericoConcert::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // ConcertClient n'est chargée que quand un paquet arrive : jamais sur un serveur dédié.
        event.registrar("1").playToClient(ConcertPayload.TYPE, ConcertPayload.CODEC,
                (payload, context) -> ConcertClient.recevoir(payload));
    }
}
