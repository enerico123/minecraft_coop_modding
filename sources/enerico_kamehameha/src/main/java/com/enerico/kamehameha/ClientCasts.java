package com.enerico.kamehameha;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Côté client : suit chaque lancement visible (le sien et ceux des autres) grâce au marqueur,
 * et enchaîne les animations. Les visuels des étapes suivantes s'appuieront sur ces compteurs.
 */
@EventBusSubscriber(modid = EnericoKamehameha.MOD_ID, value = Dist.CLIENT)
public class ClientCasts {
    private static final ResourceLocation CHARGE = id("charge");
    private static final ResourceLocation FIRE = id("tir");

    /** Ticks écoulés depuis le début du lancement, par joueur. */
    private static final Map<UUID, Integer> TICKS = new HashMap<>();

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EnericoKamehameha.MOD_ID, path);
    }

    public static int ticks(UUID player) {
        return TICKS.getOrDefault(player, 0);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            TICKS.clear();
            return;
        }
        if (Minecraft.getInstance().isPaused()) return;
        for (AbstractClientPlayer player : level.players()) {
            if (Casting.isCasting(player)) {
                int tick = TICKS.merge(player.getUUID(), 1, Integer::sum);
                if (tick == 1) play(player, CHARGE);
                if (tick == Timeline.FIRE) play(player, FIRE);
                // Le corps fait face à la direction visée (sinon seule la tête tourne).
                player.yBodyRot = player.yHeadRot;
            } else if (TICKS.remove(player.getUUID()) != null) {
                var controller = controller(player);
                if (controller != null) controller.stopTriggeredAnimation();
            }
        }
    }

    private static void play(AbstractClientPlayer player, ResourceLocation animation) {
        var controller = controller(player);
        if (controller != null) controller.triggerAnimation(animation);
    }

    private static PlayerAnimationController controller(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAnimationLayer(player, AnimationSetup.LAYER)
                instanceof PlayerAnimationController controller ? controller : null;
    }
}
