package com.enerico.kamehameha;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Éclairage réel du décor : des blocs « minecraft:light » (invisibles) posés seulement dans l'air,
 * déplacés avec le faisceau puis retirés. Leurs positions sont sauvegardées avec le monde :
 * même après un crash, ils sont nettoyés au démarrage suivant.
 */
@EventBusSubscriber(modid = EnericoKamehameha.MOD_ID)
public class LightTrail {
    private static final double SPACING = 4.0;

    private record Trail(ServerLevel level, Set<BlockPos> blocks) {}

    private static final Map<UUID, Trail> TRAILS = new HashMap<>();

    static void update(ServerPlayer caster, int tick) {
        ServerLevel level = caster.serverLevel();
        Set<BlockPos> wanted = new HashSet<>();
        if (tick < Timeline.FIRE) {
            // La boule éclaire autour des mains.
            wanted.add(BlockPos.containing(caster.position().add(0, 1.0, 0)));
        } else {
            Vec3 from = Beam.origin(caster, 1.0F);
            Vec3 to = Beam.trace(caster, 1.0F, tick).getLocation();
            Vec3 step = to.subtract(from);
            double length = step.length();
            Vec3 direction = step.normalize();
            for (double d = 0; d < length; d += SPACING) wanted.add(BlockPos.containing(from.add(direction.scale(d))));
            wanted.add(BlockPos.containing(to.subtract(direction.scale(0.5))));
        }

        Trail old = TRAILS.get(caster.getUUID());
        if (old != null && old.level() != level) {
            clear(caster);
            old = null;
        }
        Set<BlockPos> placed = old == null ? new HashSet<>() : old.blocks();
        Data data = data(level);
        placed.removeIf(pos -> {
            if (wanted.contains(pos)) return false;
            remove(level, data, pos);
            return true;
        });
        for (BlockPos pos : wanted) {
            if (level.isLoaded(pos) && level.getBlockState(pos).isAir()) { // jamais à la place d'un bloc
                level.setBlock(pos, Blocks.LIGHT.defaultBlockState(), 3);
                placed.add(pos);
                data.positions.add(pos.asLong());
                data.setDirty();
            }
        }
        TRAILS.put(caster.getUUID(), new Trail(level, placed));
    }

    static void clear(ServerPlayer caster) {
        Trail trail = TRAILS.remove(caster.getUUID());
        if (trail == null) return;
        Data data = data(trail.level());
        trail.blocks().forEach(pos -> remove(trail.level(), data, pos));
    }

    private static void remove(ServerLevel level, Data data, BlockPos pos) {
        if (level.getBlockState(pos).is(Blocks.LIGHT)) level.removeBlock(pos, false);
        if (data.positions.remove(pos.asLong())) data.setDirty();
    }

    /** Avant la sauvegarde finale : on retire tout. */
    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        TRAILS.values().forEach(trail -> {
            Data data = data(trail.level());
            trail.blocks().forEach(pos -> remove(trail.level(), data, pos));
        });
        TRAILS.clear();
    }

    /** Restes d'un arrêt brutal (crash) : on les retire. */
    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            Data data = data(level);
            for (long packed : data.positions.stream().mapToLong(Long::longValue).toArray()) {
                remove(level, data, BlockPos.of(packed));
            }
        }
    }

    private static Data data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(Data::new, Data::load), "enerico_kamehameha_lights");
    }

    private static final class Data extends SavedData {
        private final Set<Long> positions = new HashSet<>();

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            Data data = new Data();
            for (long packed : tag.getLongArray("positions")) data.positions.add(packed);
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLongArray("positions", positions.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
    }
}
