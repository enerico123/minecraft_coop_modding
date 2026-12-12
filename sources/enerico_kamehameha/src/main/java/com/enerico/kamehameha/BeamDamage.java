package com.enerico.kamehameha;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Effets d'UN tir sur le monde (côté serveur). Toutes les valeurs de jeu sont ici. */
final class BeamDamage {
    private static final double HIT_RADIUS = 1.0;
    private static final int HIT_EVERY = 10;             // un coup toutes les 0,5 s

    private static final float MOB_DAMAGE = 12.0F;       // par coup (6 coeurs)
    private static final double MOB_KNOCKBACK = 1.4;
    private static final float PLAYER_DAMAGE = 3.0F;     // une seule fois par tir (1,5 coeur, ignore l'armure)
    private static final double PLAYER_KNOCKBACK = 1.6;

    private static final int MAX_ERODED = 6;             // blocs détruits au maximum par tir
    private static final int ERODE_EVERY = 8;
    private static final float MAX_HARDNESS = 4.0F;      // épargne obsidienne et autres blocs très durs

    private final Set<UUID> burnedPlayers = new HashSet<>();
    private int eroded;

    void tick(ServerPlayer caster, int tick) {
        HitResult hit = Beam.trace(caster, 1.0F, tick);
        if ((tick - Timeline.FIRE) % HIT_EVERY == 2) hurtAlong(caster, Beam.origin(caster, 1.0F), hit.getLocation());
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
                && eroded < MAX_ERODED && tick % ERODE_EVERY == 0) {
            erode(caster, block.getBlockPos());
        }
    }

    private void hurtAlong(ServerPlayer caster, Vec3 from, Vec3 to) {
        ServerLevel level = caster.serverLevel();
        Vec3 direction = caster.getViewVector(1.0F);
        AABB area = new AABB(from, to).inflate(HIT_RADIUS + 1.0);

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != caster && e.isAlive())) {
            // La cible est touchée si sa boîte, élargie du rayon du faisceau, croise l'axe.
            AABB box = target.getBoundingBox().inflate(HIT_RADIUS);
            if (!box.contains(from) && box.clip(from, to).isEmpty()) continue;

            if (target instanceof ServerPlayer player) {
                if (player.isSpectator() || player.isCreative() || Casting.isKo(player)) continue;
                if (burnedPlayers.add(player.getUUID())) {
                    player.hurt(caster.damageSources().indirectMagic(caster, caster), PLAYER_DAMAGE);
                }
                push(player, direction, PLAYER_KNOCKBACK);
            } else {
                target.hurt(caster.damageSources().indirectMagic(caster, caster), MOB_DAMAGE);
                push(target, direction, MOB_KNOCKBACK);
            }
        }
    }

    private static void push(LivingEntity target, Vec3 direction, double strength) {
        target.setDeltaMovement(direction.x * strength, Math.max(0.35, direction.y * strength), direction.z * strength);
        target.hurtMarked = true; // envoie la nouvelle vitesse au client
    }

    /** Détruit un bloc autour du point d'impact, sans butin ni feu. */
    private void erode(ServerPlayer caster, BlockPos impact) {
        ServerLevel level = caster.serverLevel();
        if (!caster.mayBuild()) return;
        for (int attempt = 0; attempt < 8; attempt++) {
            BlockPos pos = attempt == 0 ? impact : impact.offset(
                    level.random.nextInt(3) - 1, level.random.nextInt(3) - 1, level.random.nextInt(3) - 1);
            BlockState state = level.getBlockState(pos);
            float hardness = state.getDestroySpeed(level, pos);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            if (state.hasBlockEntity()) continue;                    // coffres, fours...
            if (hardness < 0 || hardness > MAX_HARDNESS) continue;   // incassables (bedrock...) et très durs
            if (!level.mayInteract(caster, pos)) continue;           // zone de spawn protégée
            // Laisse les autres mods refuser (ex. le totem de la divinité).
            if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, caster)).isCanceled()) continue;
            level.destroyBlock(pos, false);
            eroded++;
            return;
        }
    }
}
