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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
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
    private int scanTimer;
    private final Set<BlockPos> ignored = new HashSet<>();

    public ExecuteOrderGoal(PlayerCloneEntity clone) {
        this.clone = clone;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        OrderType t = clone.getOrderType();
        return t == OrderType.MINE_FORWARD || t == OrderType.FOLLOW || t == OrderType.RETURN;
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
            ignored.clear();
            stuck = 0;
        }
        switch (clone.getOrderType()) {
            case MINE_FORWARD -> tickMine(level);
            case FOLLOW -> tickFollow();
            case RETURN -> tickReturn();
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

    // ===== Retour au point de départ =====
    private void tickReturn() {
        BlockPos home = clone.getHomePos();
        clone.setStatus(CloneStatus.RETURNING);
        if (home == null) {
            clone.finishOrder(Component.translatable("message.couscous_clone.arrived"));
            return;
        }
        double hx = home.getX() + 0.5;
        double hz = home.getZ() + 0.5;
        if (clone.position().distanceToSqr(hx, home.getY(), hz) < 2.25) {
            clone.finishOrder(Component.translatable("message.couscous_clone.arrived"));
            return;
        }
        if (clone.getNavigation().isDone() && !clone.getNavigation().moveTo(hx, home.getY(), hz, 1.0)) {
            clone.getMoveControl().setWantedPosition(hx, home.getY(), hz, 1.0);
        }
        if (++stuck > Balance.RETURN_TIMEOUT_TICKS) {
            clone.finishOrder(Component.translatable("message.couscous_clone.blocked_stuck"));
        }
    }

    // ===== Minage =====
    private void tickMine(ServerLevel level) {
        if (clone.getRemaining() <= 0) {
            clone.startReturn(Component.translatable("message.couscous_clone.order_done_return"));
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
        boolean inVein = vein.contains(target);
        if (hardness < 0.0F) {
            if (inVein) {
                skipTarget();
            } else {
                dropTarget(Component.translatable("message.couscous_clone.blocked_unbreakable"));
            }
            return;
        }

        // Meilleur outil disponible (main ou stockage). Plus d'outil adapté : on revient sur ses pas.
        ItemStack tool = clone.equipBestToolFor(state);
        boolean canHarvest = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
        if (!canHarvest) {
            if (inVein) {
                skipTarget(); // minerai trop dur pour l'outil actuel : on l'ignore
            } else {
                clone.startReturn(Component.translatable("message.couscous_clone.needs_tool_return"));
            }
            return;
        }

        clone.setStatus(inVein ? CloneStatus.MINING_VEIN : CloneStatus.MINING);

        double reach = inVein ? Balance.VEIN_REACH : Balance.REACH;
        double dist = Math.sqrt(target.distToCenterSqr(clone.getEyePosition()));
        if (dist > reach) {
            if (clone.getNavigation().isDone() || clone.tickCount % 20 == 0) {
                clone.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
            }
            if (++stuck > Balance.STUCK_TIMEOUT_TICKS) {
                if (inVein) {
                    skipTarget();
                } else {
                    dropTarget(Component.translatable("message.couscous_clone.blocked_stuck"));
                }
            }
            return;
        }
        stuck = 0;
        clone.getNavigation().stop();
        clone.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);

        // Progression façon vanilla : vitesse / dureté / 30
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
            breakBlock(level, target, state, tool);
        }
    }

    /** Choisit le prochain bloc à miner : filon détecté, sinon tunnel 1x2 devant. Null = avance/attend/stoppe. */
    @Nullable
    private BlockPos pickTarget(ServerLevel level) {
        vein.removeIf(p -> level.getBlockState(p).isAir());

        // 1) Filon en cours : uniquement les blocs à portée (jamais de balade pour un minerai lointain)
        BlockPos veinTarget = nearestVeinTarget();
        if (veinTarget != null) {
            return veinTarget;
        }

        // 2) Tunnel 1x2 devant
        BlockPos col = clone.getNextColumn();
        Direction dir = clone.getOrderDir();
        if (col == null) {
            clone.startReturn(Component.translatable("message.couscous_clone.order_done_return"));
            return null;
        }
        BlockPos head = col.above();
        // Couche demandée : on monte ou descend d'un cran par colonne (escalier) jusqu'à l'atteindre
        int slope = clone.hasLayer() ? Integer.compare(clone.getLayerY(), col.getY()) : 0;
        BlockPos ahead = col.relative(dir).offset(0, slope, 0);

        if (!level.getFluidState(col).isEmpty() || !level.getFluidState(head).isEmpty()
                || !level.getFluidState(head.above()).isEmpty()
                || !level.getFluidState(ahead).isEmpty() || !level.getFluidState(ahead.above()).isEmpty()) {
            clone.blockOrder(Component.translatable("message.couscous_clone.blocked_fluid"));
            return null;
        }
        if (!level.getBlockState(col).isAir()) {
            return col;
        }
        if (!level.getBlockState(head).isAir()) {
            return head;
        }
        // Escalier : il faut aussi dégager la hauteur de passage (3e bloc en descente, au-dessus de soi en montée)
        int feetY = clone.blockPosition().getY();
        BlockPos extra = null;
        if (feetY > col.getY()) {
            extra = col.above(2);
        } else if (feetY < col.getY()) {
            extra = clone.blockPosition().above(2);
        }
        if (extra != null && !level.getBlockState(extra).isAir()) {
            return extra;
        }
        // Colonne dégagée : avant d'avancer, cherche un minerai à portée (les blocs du tunnel passent en premier)
        if (--scanTimer <= 0) {
            scanTimer = 5;
            scanForOre(level);
            BlockPos found = nearestVeinTarget();
            if (found != null) {
                return found;
            }
        }
        BlockPos floor = col.below();
        if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) {
            tryFillHole(level, floor); // pose un bloc (ou stoppe l'ordre s'il n'en a pas)
            return null;
        }

        double cx = col.getX() + 0.5;
        double cz = col.getZ() + 0.5;
        if (clone.position().distanceToSqr(cx, col.getY(), cz) < 0.9) {
            clone.setNextColumn(ahead);
            if (!clone.hasLayer() || col.getY() == clone.getLayerY()) {
                clone.setRemaining(clone.getRemaining() - 1); // l'escalier vers la couche ne compte pas
            }
            stuck = 0;
            return null;
        }
        if (clone.getNavigation().isDone() && !clone.getNavigation().moveTo(cx, col.getY(), cz, 1.0)) {
            clone.getMoveControl().setWantedPosition(cx, col.getY(), cz, 1.0);
        }
        if (++stuck > Balance.STUCK_TIMEOUT_TICKS) {
            clone.blockOrder(Component.translatable("message.couscous_clone.blocked_stuck"));
        }
        return null;
    }

    /** Bloc du filon le plus proche parmi ceux à portée ; si aucun, on oublie le filon (on le retrouvera en avançant). */
    @Nullable
    private BlockPos nearestVeinTarget() {
        if (vein.isEmpty()) {
            return null;
        }
        Vec3 eye = clone.getEyePosition();
        double max = Balance.VEIN_REACH * Balance.VEIN_REACH;
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : vein) {
            double d = p.distToCenterSqr(eye);
            if (d <= max && d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        if (best == null) {
            vein.clear();
        }
        return best;
    }

    /** Cherche le minerai le plus proche (tag c:ores : vanilla et modés) autour du clone et repère son filon. */
    private void scanForOre(ServerLevel level) {
        BlockPos center = clone.blockPosition();
        int r = Balance.ORE_SCAN_RADIUS;
        Vec3 eye = clone.getEyePosition();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
            if (ignored.contains(p) || !level.getBlockState(p).is(Tags.Blocks.ORES)) {
                continue;
            }
            double d = p.distToCenterSqr(eye);
            if (d <= Balance.VEIN_REACH * Balance.VEIN_REACH && d < bestDist) {
                bestDist = d;
                best = p.immutable();
            }
        }
        if (best != null) {
            collectVein(level, best);
        }
    }

    /** Filon = minerais connectés (26 voisins) de la même famille, origine incluse. Ignore ceux collés à un liquide. */
    private void collectVein(ServerLevel level, BlockPos origin) {
        if (touchesFluid(level, origin)) {
            ignored.add(origin);
            return;
        }
        String family = family(level.getBlockState(origin).getBlock());
        Deque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        seen.add(origin);
        vein.add(origin);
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
                        if (!seen.add(n) || ignored.contains(n)) {
                            continue;
                        }
                        if (Math.abs(n.getX() - origin.getX()) > Balance.MAX_VEIN_RADIUS
                                || Math.abs(n.getY() - origin.getY()) > Balance.MAX_VEIN_RADIUS
                                || Math.abs(n.getZ() - origin.getZ()) > Balance.MAX_VEIN_RADIUS) {
                            continue;
                        }
                        BlockState s = level.getBlockState(n);
                        if (s.is(Tags.Blocks.ORES) && family(s.getBlock()).equals(family)) {
                            if (touchesFluid(level, n)) {
                                ignored.add(n);
                            } else {
                                vein.add(n);
                                queue.add(n);
                            }
                        }
                    }
                }
            }
        }
    }

    /** Boucle un trou devant soi avec de la terre ou de la pierre du stockage. */
    private void tryFillHole(ServerLevel level, BlockPos floor) {
        if (!level.getBlockState(floor).canBeReplaced()) {
            clone.blockOrder(Component.translatable("message.couscous_clone.blocked_hole"));
            return;
        }
        int slot = clone.findFillBlock();
        if (slot < 0 || !(clone.getInventory().getItem(slot).getItem() instanceof BlockItem blockItem)) {
            clone.blockOrder(Component.translatable("message.couscous_clone.no_fill_blocks"));
            return;
        }
        level.setBlock(floor, blockItem.getBlock().defaultBlockState(), 3);
        clone.getInventory().getItem(slot).shrink(1);
        clone.getInventory().setChanged();
        clone.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, floor, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    private static boolean touchesFluid(ServerLevel level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (!level.getFluidState(pos.relative(d)).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void breakBlock(ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        List<ItemStack> drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos), clone, tool);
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
    }

    /** Abandonne ce bloc du filon (injoignable, trop dur...) sans arrêter l'ordre. */
    private void skipTarget() {
        if (target != null) {
            vein.remove(target);
            ignored.add(target);
        }
        clearTarget();
        stuck = 0;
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
