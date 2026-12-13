package com.enerico.horloge;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Motif du totem de l'horloge (croix debout, dans les deux orientations horizontales) :
 *   ~ D ~
 *   D G D
 *   ~ D ~
 * D = ardoise des abimes polie (polished_deepslate), G = bloc d'or (gold_block).
 */
public final class Totem {
    private static final Block D = Blocks.POLISHED_DEEPSLATE;
    private static final Block G = Blocks.GOLD_BLOCK;

    public record Found(BlockPos center, BlockPos base, Direction.Axis axis, List<BlockPos> blocks) {}

    private Totem() {}

    public static boolean isCenterBlock(BlockState state) {
        return state.is(G);
    }

    /** Verifie si `center` est le coeur en or d'un totem debout (axe X ou axe Z). */
    public static Found findFromCenter(LevelReader level, BlockPos center) {
        if (!level.getBlockState(center).is(G)) return null;

        BlockPos top = center.above();
        BlockPos bottom = center.below();
        if (!isFrame(level, top) || !isFrame(level, bottom)) return null;

        if (isFrame(level, center.west()) && isFrame(level, center.east())) {
            return buildFound(center, bottom, Direction.Axis.X, top, center.west(), center.east());
        }
        if (isFrame(level, center.north()) && isFrame(level, center.south())) {
            return buildFound(center, bottom, Direction.Axis.Z, top, center.north(), center.south());
        }
        return null;
    }

    private static boolean isFrame(LevelReader level, BlockPos pos) {
        return level.getBlockState(pos).is(D);
    }

    private static Found buildFound(BlockPos center, BlockPos bottom, Direction.Axis axis,
                                    BlockPos top, BlockPos sideA, BlockPos sideB) {
        BlockPos c = center.immutable();
        BlockPos b = bottom.immutable();
        return new Found(c, b, axis, List.of(top.immutable(), sideA.immutable(), c, sideB.immutable(), b));
    }
}
