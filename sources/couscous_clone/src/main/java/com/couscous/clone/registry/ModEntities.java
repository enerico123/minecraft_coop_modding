package com.couscous.clone.registry;

import com.couscous.clone.CouscousClone;
import com.couscous.clone.entity.PlayerCloneEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, CouscousClone.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<PlayerCloneEntity>> PLAYER_CLONE =
            ENTITY_TYPES.register("player_clone", () -> EntityType.Builder
                    .of(PlayerCloneEntity::new, MobCategory.MISC).sized(0.6F, 1.8F).clientTrackingRange(10)
                    .build("player_clone"));

    private ModEntities() {}
}
