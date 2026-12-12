package com.enerico.ko;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Côté client uniquement : met couchés tous les joueurs KO (le sien et ceux des autres).
 * Le client recalcule sa propre pose à chaque tick ; on la réimpose juste après.
 */
@EventBusSubscriber(modid = EnericoKo.MOD_ID, value = Dist.CLIENT)
public class KoClient {
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() && KoHandler.hasKoMarker(player)) {
            player.setPose(Pose.SWIMMING);
        }
    }
}
