package com.couscous.clone.logic;

import com.couscous.clone.data.DnaData;
import com.couscous.clone.entity.PlayerCloneEntity;
import com.couscous.clone.registry.ModAttachments;
import com.couscous.clone.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;

import org.jetbrains.annotations.Nullable;

/** Fait apparaître un clone à partir d'un génome. Serveur uniquement. */
public final class CloneSpawner {
    private CloneSpawner() {}

    public static boolean spawn(ServerLevel level, BlockPos pos, DnaData dna, @Nullable Player owner) {
        if (dna.isPlayer()) {
            PlayerCloneEntity clone = ModEntities.PLAYER_CLONE.get().create(level);
            if (clone == null) {
                return false;
            }
            clone.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, owner != null ? owner.getYRot() + 180.0F : 0.0F, 0.0F);
            clone.setSkin(dna.playerUuid().orElse(null), dna.playerName());
            if (owner != null) {
                clone.setOwner(owner);
            }
            return level.addFreshEntity(clone);
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(dna.entityType()).orElse(null);
        if (type == null) {
            return false;
        }
        Entity entity = type.spawn(level, null, owner, pos, MobSpawnType.SPAWN_EGG, true, false);
        if (entity == null) {
            return false;
        }
        entity.setData(ModAttachments.CLONED, true);
        if (entity instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        return true;
    }
}
