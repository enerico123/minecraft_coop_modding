package com.enerico.horloge;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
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
    /** Duree provisoire du verrou pour tester l'etape 1 (10 s). */
    private static final int STEP1_LOCK_TICKS = 200;

    private static boolean active;
    private static int testTicksLeft;
    private static ServerLevel activeLevel;
    private static List<BlockPos> protectedBlocks = List.of();
    private static int scanCounter;

    private Invocation() {}

    public static boolean isActive() {
        return active;
    }

    /** Lance manuellement l'evenement (commande /horloge start). */
    public static boolean startManual(ServerLevel level, BlockPos origin) {
        if (active) return false;
        activate(level, origin, List.of());
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();

        if (active) {
            if (--testTicksLeft <= 0) {
                releaseLock(server);
            }
            return;
        }

        if (++scanCounter % SCAN_INTERVAL_TICKS != 0) return;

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
            activate(level, totem.center(), totem.blocks());
            return true;
        }
        return false;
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

    private static void activate(ServerLevel level, BlockPos origin, List<BlockPos> blocks) {
        active = true;
        testTicksLeft = STEP1_LOCK_TICKS;
        activeLevel = level;
        protectedBlocks = blocks;

        level.playSound(null, origin, SoundEvents.BELL_RESONATE, SoundSource.MASTER, 2.0F, 0.8F);
        level.sendParticles(ParticleTypes.END_ROD,
                origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5,
                30, 0.8, 0.8, 0.8, 0.05);
        level.getServer().getPlayerList().broadcastSystemMessage(
                Component.literal("[Horloge] Rituel valide — verrou actif (10s test)."), false);
    }

    private static void releaseLock(MinecraftServer server) {
        active = false;
        activeLevel = null;
        protectedBlocks = List.of();
        server.getPlayerList().broadcastSystemMessage(
                Component.literal("[Horloge] Verrou libere."), false);
    }

    private static boolean isProtected(LevelAccessor level, BlockPos pos) {
        return active && activeLevel == level && protectedBlocks.contains(pos);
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
        active = false;
        testTicksLeft = 0;
        activeLevel = null;
        protectedBlocks = List.of();
    }
}
