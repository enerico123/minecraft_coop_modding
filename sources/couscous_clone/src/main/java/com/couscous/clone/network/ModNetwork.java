package com.couscous.clone.network;

import com.couscous.clone.Balance;
import com.couscous.clone.entity.OrderType;
import com.couscous.clone.entity.PlayerCloneEntity;
import com.couscous.clone.menu.CloneMenu;
import com.couscous.clone.menu.CloningMenu;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Le serveur ne fait confiance à rien : tout est revérifié à partir du menu réellement ouvert. */
public final class ModNetwork {
    private ModNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(StartCloningPayload.TYPE, StartCloningPayload.STREAM_CODEC, ModNetwork::handleStart);
        registrar.playToServer(CloneOrderPayload.TYPE, CloneOrderPayload.STREAM_CODEC, ModNetwork::handleOrder);
    }

    private static void handleStart(StartCloningPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }
        if (player.containerMenu instanceof CloningMenu menu
                && menu.containerId == payload.containerId()
                && menu.getBlockEntity() != null
                && menu.stillValid(player)) {
            menu.getBlockEntity().tryStart(player);
        }
    }

    private static void handleOrder(CloneOrderPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.containerMenu instanceof CloneMenu menu) || menu.containerId != payload.containerId()) {
            return;
        }
        PlayerCloneEntity clone = menu.getClone();
        if (clone == null || !clone.isAlive() || !clone.isOwnedBy(player) || !menu.stillValid(player)) {
            return;
        }
        OrderType type = OrderType.byId(payload.orderType());
        int amount = Math.max(1, Math.min(payload.amount(), Balance.MAX_MINE_BLOCKS));
        // Direction = là où le joueur regarde (à l'horizontale) au moment de l'ordre
        Integer layer = null;
        if (payload.hasLayer()) {
            // borné aux limites réelles du monde
            layer = Math.max(player.level().getMinBuildHeight() + 1,
                    Math.min(payload.layerY(), player.level().getMaxBuildHeight() - 4));
        }
        clone.giveOrder(type, amount, player.getDirection(), layer);
    }
}
