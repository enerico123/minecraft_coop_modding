package com.enerico.kamehameha;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Où se trouvent les mains, dans le monde. Suit les poses de player_animations/kamehameha.json. */
public final class Hands {
    public static Vec3 position(AbstractClientPlayer player, float partialTick, float time) {
        Vec3 feet = player.getPosition(partialTick);
        float yaw = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot) * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));

        // Charge : en coupe à la hanche droite.
        Vec3 charge = feet.add(right.scale(0.30)).add(forward.scale(0.05)).add(0, 0.74, 0);
        // Tir : bras tendus devant, dans la direction du regard.
        Vec3 fire = Beam.origin(player, partialTick);

        double blend = Mth.clamp((time - Timeline.FIRE) / 3.0F, 0.0F, 1.0F);
        return charge.lerp(fire, blend);
    }

    private Hands() {}
}
