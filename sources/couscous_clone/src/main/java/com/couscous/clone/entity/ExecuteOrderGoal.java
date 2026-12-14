package com.couscous.clone.entity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.couscous.clone.Balance;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

/**
 * Exécute l'ordre courant du clone : creuser un tunnel 1x2 devant lui (en vidant entièrement
 * les filons de minerai rencontrés) ou suivre son propriétaire.
 */
public class ExecuteOrderGoal extends Goal {
    private final PlayerCloneEntity clone;
    private int seenVersion = -1;

    private final List<BlockPos> vein = new ArrayList<>();
    @Nullable
    private BlockPos target;
    private float progress;
    private int stuck;
    private int swingCooldown;

    public ExecuteOrderGoal(PlayerCloneEntity clone) {
        this.clone = clone;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        OrderType t = clone.getOrderType();
        return t == OrderType.MINE_FORWARD || t == OrderType.FOLLOW;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        clearTarget();
        clone.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!(clone.level() instanceof ServerLevel level)) {
            return;
        }
        if (clone.getOrderVersion() != seenVersion) {
            seenVersion = clone.getOrderVersion();
            clearTarget();
            vein.clear();
            stuck = 0;
        }
        switch (clone.getOrderType()) {
            case MINE_FORWARD -> tickMine(level);
            case FOLLOW -> tickFollow();
            default -> { }
        }
    }

    // ===== Suivi =====
    private void tickFollow() {
        ServerPlayer owner = clone.getOwnerPlayer();
        clone.setStatus(CloneStatus.FOLLOWING);
        if (owner == null || owner.level() != clone.level()) {
            clone.getNavigation().stop();
            return;
        }
        double d = clone.distanceToSqr(owner);
        if (d > 24.0 * 24.0) {
            clone.teleportTo(owner.getX(), owner.getY(), owner.getZ());
            clone.getNavigation().stop();
        } else if (d > 9.0) {
            clone.getNavigation().moveTo(owner, 1.1);
        } else {
            clone.getNavigation().stop();
        }
        clone.getLookControl().setLookAt(owner, 30.0F, 30.0F);
    }

    // ===== Minage =====
    private void tickMine(ServerLevel level) {
        if (clone.getRemaining() <= 0) {
            clone.finishOrder(Component.translatable("message.couscous_clone.order_done"));
            return;
        }

        if (target != null && level.getBlockState(target).isAir()) {
            clearTarget();
        }
        if (target == null) {
            target = pickTarget(level);
            progress = 0.0F;
            if (target == null) {
                return; // pickTarget a avancé, attend, ou a stoppé l'ordre
            }
        }

        BlockState state = level.getBlockState(target);
        float hardness = state.getDestroySpeed(level, target);
        if (hardness < 0.0F) {
            dropTarget(Component.translatable("message.couscous_clone.blocked_unbreakable"));
            return;
        }

        // Bon outil : on prend le meilleur disponible (main ou stockage)
        ItemStack tool = clone.equipBestToolFor(state);
        boolean canHarvest = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        if (!canHarvest) {
            clone.setStatus(CloneStatus.NEEDS_TOOL);
            clone.getNavigation().stop();
            return;
        }

        boolean inVein = vein.contains(target);
        clone.setStatus(inVein ? CloneStatus.MINING_VEIN : CloneStatus.MINING);

        // Portée
        double dist = Math.sqrt(target.distToCenterSqr(clone.getEyePosition()));
        if (dist > Balance.REACH) {
            clone.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
            if (++stuck > Balance.STUCK_TIMEOUT_TICKS) {
                if (inVein) {
                    vein.remove(target);
                    clearTarget();
                    stuck = 0;
                } else {
                    dropTarget(Component.translatable("message.couscous_clone.blocked_stuck"));
                }
            }
            return;
        }
        stuck = 0;
        clone.getNavigation().stop();
        clone.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);

        // Progression façon vanilla : vitesse / dureté / 30 (100 sans le bon outil)
        if (hardness <= 0.0F) {
            progress = 1.0F;
        } else {
            progress += tool.getDestroySpeed(state) * Balance.MINING_SPEED_MULTIPLIER / hardness / 30.0F;
        }
        if (++swingCooldown >= 6) {
            swingCooldown = 0;
            clone.swing(InteractionHand.MAIN_HAND);
        }
        level.destroyBlockProgress(clone.getId(), target, Math.min(9, (int) (progress * 10.0F)));
        if (progress >= 1.0F) {
            breakBlock(level, target, state, tool, inVein);
        }
    }

    /** Choisit le prochain bloc à miner, ou null (avance, attend ou stoppe l'ordre). */
    @Nullable
    private BlockPos pickTarget(ServerLevel level) {
        // 1) Filon en cours : le plus proche d'abord
        vein.removeIf(p -> level.getBlockState(p).isAir());
        if (!vein.isEmpty()) {
            Vec3 eye = clone.getEyePosition();
            BlockPos best = null;
            double bestDist = Double.MAX_VALUE;
            for (BlockPos p : vein) {
                double d = p.distToCenterSqr(eye);
                if (d < bestDist) {
                    bestDist = d;
                    best = p;
                }
            }
            return best;
        }

        // 2) Tunnel 1x2 devant
        BlockPos col = clone.getNextColumn();
        Direction dir = clone.getOrderDir();
        if (col == null) {
            clone.finishOrder(Component.translatable("message.couscous_clone.order_done"));
            return null;
        }
        BlockPos head = col.above();

        if (!level.getFluidState(col).isEmpty() || !level.getFluidState(head).isEmpty()
                || !level.getFluidState(head.above()).isEmpty()) {
            clone.blockOrder(Component.translatable("message.couscous_clone.blocked_fluid"));
            return null;
        }
        if (!level.getBlockState(col).isAir()) {
            return col;
        }
        if (!level.getBlockState(head).isAir()) {
            return head;
        }
        // Colonne dégagée : le sol doit tenir (pas de trou, pas de liquide)
        BlockPos floor = col.below();
        if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) {
            clone.blockOrder(Component.translatable("message.couscous_clone.blocked_hole"));
            return null;
        }

        double cx = col.getX() + 0.5;
        double cz = col.getZ() + 0.5;
        if (clone.position().distanceToSqr(cx, col.getY(), cz) < 0.9) {
            clone.setNextColumn(col.relative(dir));
            clone.setRemaining(clone.getRemaining() - 1);
            stuck = 0;
            return null;
        }
        clone.getNavigation().moveTo(cx, col.getY(), cz, 1.0);
        if (clone.getNavigation().isDone()) {
            clone.getMoveControl().setWantedPosition(cx, col.getY(), cz, 1.0);
        }
        if (++stuck > Balance.STUCK_TIMEOUT_TICKS) {
            clone.blockOrder(Component.translatable("message.couscous_clone.blocked_stuck"));
        }
        return null;
    }

    private void breakBlock(ServerLevel level, BlockPos pos, BlockState state, ItemStack tool, boolean wasInVein) {
        List<ItemStack> drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos), clone, tool);
        boolean ore = state.is(Tags.Blocks.ORES);
        level.destroyBlockProgress(clone.getId(), pos, -1);
        level.destroyBlock(pos, false, clone);
        for (ItemStack drop : drops) {
            ItemStack rest = clone.addToStorage(drop);
            if (!rest.isEmpty()) {
                Block.popResource(level, pos, rest);
            }
        }
        clone.damageTool(1);
        vein.remove(pos);
        target = null;
        progress = 0.0F;
        if (ore && !wasInVein) {
            collectVein(level, pos, state.getBlock());
        }
    }

    /** Repère tout le filon connecté (même famille de minerai) pour le vider avant de continuer. */
    private void collectVein(ServerLevel level, BlockPos origin, Block block) {
        String family = family(block);
        Deque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        seen.add(origin);
        queue.add(origin);
        while (!queue.isEmpty() && vein.size() < Balance.MAX_VEIN_BLOCKS) {
            BlockPos p = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        BlockPos n = p.offset(dx, dy, dz);
                        if (!seen.add(n)) {
                            continue;
                        }
                        if (Math.abs(n.getX() - origin.getX()) > Balance.MAX_VEIN_RADIUS
                                || Math.abs(n.getY() - origin.getY()) > Balance.MAX_VEIN_RADIUS
                                || Math.abs(n.getZ() - origin.getZ()) > Balance.MAX_VEIN_RADIUS) {
                            continue;
                        }
                        BlockState s = level.getBlockState(n);
                        if (s.is(Tags.Blocks.ORES) && family(s.getBlock()).equals(family)) {
                            vein.add(n);
                            queue.add(n);
                        }
                    }
                }
            }
        }
    }

    /** diamond_ore et deepslate_diamond_ore sont de la même famille. */
    private static String family(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath().replace("deepslate_", "");
    }

    private void dropTarget(Component reason) {
        clearTarget();
        clone.blockOrder(reason);
    }

    private void clearTarget() {
        if (target != null && clone.level() instanceof ServerLevel level) {
            level.destroyBlockProgress(clone.getId(), target, -1);
        }
        target = null;
        progress = 0.0F;
    }
}
