package com.enerico.horloge;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Point d'entree du mod enerico_horloge. */
@Mod(EnericoHorloge.MOD_ID)
public class EnericoHorloge {
    public static final String MOD_ID = "enerico_horloge";

    public EnericoHorloge(IEventBus modBus) {
        ModSounds.register(modBus);
        modBus.addListener(EnericoHorloge::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // HorlogeClient n'est chargée que lorsqu'un paquet arrive, donc jamais sur le serveur.
        event.registrar("4")
                .playToClient(HorlogePayload.TYPE, HorlogePayload.CODEC,
                        (payload, context) -> HorlogeClient.recevoir(payload))
                .playToClient(TimelinePayload.TYPE, TimelinePayload.CODEC,
                        (payload, context) -> HorlogeClient.recevoir(payload))
                .playToClient(RevePayload.TYPE, RevePayload.CODEC,
                        (payload, context) -> ReveClient.recevoir(payload))
                .playToServer(PasserPayload.TYPE, PasserPayload.CODEC,
                        (payload, context) -> Invocation.passer((ServerPlayer) context.player()));
    }
}
