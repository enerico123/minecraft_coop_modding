package com.couscous.clone.registry;

import com.couscous.clone.CouscousClone;
import com.couscous.clone.block.CloningControllerBlock;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CouscousClone.MODID);

    public static final DeferredBlock<CloningControllerBlock> CLONING_CONTROLLER = BLOCKS.registerBlock(
            "cloning_controller", CloningControllerBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F).requiresCorrectToolForDrops()
                    .sound(SoundType.METAL));

    public static final DeferredBlock<Block> CHAMBER_MODULE = BLOCKS.registerBlock(
            "chamber_module", Block::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(2.5F)
                    .requiresCorrectToolForDrops().sound(SoundType.GLASS));

    private ModBlocks() {}
}
