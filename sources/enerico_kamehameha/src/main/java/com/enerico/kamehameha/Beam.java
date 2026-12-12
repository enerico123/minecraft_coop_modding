package com.enerico.kamehameha;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Géométrie du faisceau, identique côté serveur (dégâts) et côté client (dessin). */
public final class Beam {
    public static final double RANGE = 40.0;

    /** Le bout des mains tendues. */
    public static Vec3 origin(Player player, float partialTick) {
        return player.getPosition(partialTick).add(0, 1.17, 0)
                .add(player.getViewVector(partialTick).scale(0.85));
    }

    /** Longueur que le faisceau a « poussé » à cet instant, sans tenir compte des blocs. */
    public static double reach(float time) {
        return RANGE * Mth.clamp((time - Timeline.FIRE) / Timeline.BEAM_GROW, 0.0F, 1.0F);
    }

    /** Extrémité du faisceau : il s'arrête sur le premier bloc solide. */
    public static HitResult trace(Player player, float partialTick, float time) {
        // On part des yeux : on ne peut pas tirer à travers un mur collé devant soi.
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 end = origin(player, partialTick).add(player.getViewVector(partialTick).scale(reach(time)));
        return player.level().clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }

    private Beam() {}
}
