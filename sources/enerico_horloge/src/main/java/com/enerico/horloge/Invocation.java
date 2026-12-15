package com.enerico.horloge;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Detection du rituel (diamant + nether star sur le totem) et verrou serveur unique. */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID)
public final class Invocation {
    private static final int SCAN_INTERVAL_TICKS = 4;
    private static final double ITEM_PAIR_RADIUS = 2.5D;

    private static HorlogeEvenement current;   // l'horloge en cours, null s'il n'y en a pas
    private static List<BlockPos> protectedBlocks = List.of();
    private static int scanCounter;

    private Invocation() {}

    public static boolean isActive() {
        return current != null;
    }

    /** Lance manuellement l'horloge (commande /horloge start). */
    public static boolean startManual(ServerLevel level, BlockPos origin, float yaw) {
        if (isActive()) return false;
        spawnClock(level, origin, yaw, List.of());
        return true;
    }

    /** Lance ou déplace le rembobinage (/horloge phase2 et /horloge seek). */
    public static void rewindAt(ServerLevel level, BlockPos origin, float yaw, double seconds) {
        if (!isActive()) spawnClock(level, origin, yaw, List.of());
        current.allerA(seconds);
    }

    /** Commandes /horloge phase3, reveil et seek : la phase 3, à l'instant voulu. */
    public static void dreamAt(ServerLevel level, BlockPos origin, float yaw, double seconds) {
        if (!isActive()) spawnClock(level, origin, yaw, List.of());
        current.rever(seconds);
    }

    public static boolean isDreamRunning() {
        return isActive() && Reve.hasSleepers();
    }

    public static double wakeTime() {
        return isActive() ? current.wakeAt() : Timeline.load().wakeAt();
    }

    /** Un joueur a passé la scène. */
    static void passer(ServerPlayer player) {
        if (isActive()) current.passer(player);
    }

    /** Saute au prochain coup (/horloge skip). */
    public static boolean skipActive() {
        if (!isActive()) return false;
        current.skipToNext();
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (isActive()) {
            if (!current.tick()) {
                current = null;
                protectedBlocks = List.of();
            }
            return;
        }
        if (++scanCounter % SCAN_INTERVAL_TICKS != 0) return;

        MinecraftServer server = event.getServer();
        for (ServerLevel level : server.getAllLevels()) {
            if (tryTriggerInLevel(level)) return;
        }
    }

    private static boolean tryTriggerInLevel(ServerLevel level) {
        List<? extends ItemEntity> stars = level.getEntities(
                EntityType.ITEM,
                item -> item.isAlive() && item.getItem().is(Items.NETHER_STAR)
        );
        if (stars.isEmpty()) return false;

        for (ItemEntity star : stars) {
            List<ItemEntity> diamonds = level.getEntitiesOfClass(
                    ItemEntity.class,
                    star.getBoundingBox().inflate(ITEM_PAIR_RADIUS),
                    item -> item.isAlive() && item.getItem().is(Items.DIAMOND)
            );
            if (diamonds.isEmpty()) continue;

            Totem.Found totem = findTotemNear(level, star.blockPosition());
            if (totem == null) continue;

            consumeOne(diamonds.getFirst());
            consumeOne(star);
            float yaw = totemYaw(level, totem);
            spawnClock(level, totem.base(), yaw, totem.blocks());
            return true;
        }
        return false;
    }

    /** Direction du regard du joueur face au totem : le 12 h de l'horloge se lit à l'endroit pour lui. */
    private static float totemYaw(ServerLevel level, Totem.Found totem) {
        BlockPos c = totem.center();
        Player nearest = level.getNearestPlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 32.0D, false);
        if (totem.axis() == Direction.Axis.X) {
            return (nearest != null && nearest.getZ() < c.getZ() + 0.5) ? 0.0F : 180.0F;
        }
        return (nearest != null && nearest.getX() < c.getX() + 0.5) ? -90.0F : 90.0F;
    }

    private static Totem.Found findTotemNear(ServerLevel level, BlockPos origin) {
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-2, -3, -2),
                origin.offset(2, 1, 2))) {
            if (!Totem.isCenterBlock(level.getBlockState(pos))) continue;
            Totem.Found found = Totem.findFromCenter(level, pos);
            if (found != null) return found;
        }
        return null;
    }

    private static void consumeOne(ItemEntity entity) {
        ItemStack stack = entity.getItem();
        stack.shrink(1);
        if (stack.isEmpty()) {
            entity.discard();
        } else {
            entity.setItem(stack);
        }
    }

    private static void spawnClock(ServerLevel level, BlockPos origin, float yaw, List<BlockPos> blocks) {
        current = new HorlogeEvenement(level, origin, yaw);
        protectedBlocks = blocks;
        level.playSound(null, origin, SoundEvents.BELL_RESONATE, SoundSource.MASTER, 2.0F, 0.8F);
        level.sendParticles(ParticleTypes.END_ROD,
                origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                30, 0.8, 0.8, 0.8, 0.05);
    }

    private static boolean isProtected(LevelAccessor level, BlockPos pos) {
        return isActive() && current.level == level && protectedBlocks.contains(pos);
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (isProtected(event.getLevel(), event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos -> isProtected(event.getLevel(), pos));
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        current = null;
        protectedBlocks = List.of();
    }
}
