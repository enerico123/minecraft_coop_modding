package com.enerico.horloge;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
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

    private static HorlogeEntity current;
    private static List<BlockPos> protectedBlocks = List.of();
    private static int scanCounter;

    private Invocation() {}

    public static boolean isActive() {
        return current != null && !current.isRemoved();
    }

    /** Lance manuellement l'horloge (commande /horloge start). */
    public static boolean startManual(ServerLevel level, BlockPos origin, float yaw) {
        if (isActive()) return false;
        return spawnClock(level, origin, yaw, List.of());
    }

    /** Saute au prochain coup (/horloge skip). */
    public static boolean skipActive() {
        if (!isActive() || !(current.level() instanceof ServerLevel server)) return false;
        current.skipToNext(server);
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (isActive()) return;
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

    private static float totemYaw(ServerLevel level, Totem.Found totem) {
        BlockPos c = totem.center();
        Player nearest = level.getNearestPlayer(c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 32.0D, false);
        if (totem.axis() == Direction.Axis.X) {
            return (nearest != null && nearest.getZ() < c.getZ() + 0.5) ? 180.0F : 0.0F;
        }
        return (nearest != null && nearest.getX() < c.getX() + 0.5) ? 90.0F : -90.0F;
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

    private static boolean spawnClock(ServerLevel level, BlockPos origin, float yaw, List<BlockPos> blocks) {
        HorlogeEntity horloge = EnericoHorloge.HORLOGE.get().create(level);
        if (horloge == null) return false;

        double targetY = origin.getY() + HorlogeEntity.CENTER_HEIGHT_ABOVE_ORIGIN;
        double spawnY = targetY + HorlogeEntity.SPAWN_HEIGHT;
        if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            targetY = Math.min(targetY, HorlogeEntity.MAX_Y_BELOW_CLOUDS - 30.0D);
            spawnY = Math.min(spawnY, HorlogeEntity.MAX_Y_BELOW_CLOUDS);
        }
        horloge.moveTo(origin.getX() + 0.5D, spawnY, origin.getZ() + 0.5D, yaw, 0.0F);
        horloge.configure(spawnY, targetY);
        if (!level.addFreshEntity(horloge)) return false;

        current = horloge;
        protectedBlocks = blocks;
        level.playSound(null, origin, SoundEvents.BELL_RESONATE, SoundSource.MASTER, 2.0F, 0.8F);
        level.sendParticles(ParticleTypes.END_ROD,
                origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                30, 0.8, 0.8, 0.8, 0.05);
        return true;
    }

    private static boolean isProtected(LevelAccessor level, BlockPos pos) {
        return isActive() && current.level() == level && protectedBlocks.contains(pos);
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
