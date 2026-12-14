package com.couscous.clone.registry;

import com.couscous.clone.CouscousClone;
import com.couscous.clone.block.CloningControllerBlockEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CouscousClone.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CloningControllerBlockEntity>> CLONING_CONTROLLER =
            BLOCK_ENTITIES.register("cloning_controller", () -> BlockEntityType.Builder
                    .of(CloningControllerBlockEntity::new, ModBlocks.CLONING_CONTROLLER.get()).build(null));

    private ModBlockEntities() {}
}
