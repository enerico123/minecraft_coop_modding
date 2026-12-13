package com.couscous.skills.network;

import com.couscous.skills.client.ClientData;
import com.couscous.skills.server.SkillManager;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Ce qui se passe quand un message arrive. Le serveur ne fait JAMAIS confiance au client. */
public final class PayloadHandlers {
    private PayloadHandlers() {}

    /** Reçu par le client. (ClientData ne contient aucune classe client : sûr sur un serveur.) */
    public static void handleSync(SyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientData.update(payload.money(), payload.levels(), payload.speedOn()));
    }

    /** Reçu par le serveur : le serveur revérifie le prix et l'argent. */
    public static void handleBuy(BuyPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                SkillManager.buy(player, payload.skill());
            }
        });
    }

    public static void handleToggle(TogglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                SkillManager.toggleSpeed(player);
            }
        });
    }
}
