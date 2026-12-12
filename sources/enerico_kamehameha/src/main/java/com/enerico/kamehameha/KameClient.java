package com.enerico.kamehameha;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** Côté client : pendant la séquence, les touches de déplacement sont ignorées. */
@EventBusSubscriber(modid = EnericoKamehameha.MOD_ID, value = Dist.CLIENT)
public class KameClient {
    /** Vitesse de rotation pendant le tir, par rapport à la normale (0,12 = 8 fois plus lent). */
    private static final double AIM_SPEED_WHILE_FIRING = 0.12;

    /** Souris bloquée pendant la charge ; pendant le tir, lourde et lente, comme si on retenait la puissance. */
    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent event) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int ticks = ClientCasts.ticks(player.getUUID());
        if (ticks <= 0) return;

        // Minecraft calcule la rotation avec (sensibilité * 0,6 + 0,2) au cube.
        double base = 0.0; // 0 = aucune rotation
        if (ticks >= Timeline.FIRE) {
            base = (event.getMouseSensitivity() * 0.6 + 0.2) * Math.cbrt(AIM_SPEED_WHILE_FIRING);
            event.setCinematicCameraEnabled(true); // ajoute de l'inertie au mouvement
        }
        event.setMouseSensitivity((base - 0.2) / 0.6);
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!Casting.isCasting(event.getEntity())) return;
        var input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }
}
