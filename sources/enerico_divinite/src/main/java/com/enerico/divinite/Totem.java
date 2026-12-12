package com.enerico.divinite;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.level.block.state.pattern.BlockPatternBuilder;

/** La forme du totem, reconnue avec le même système que les golems de Minecraft. */
public final class Totem {
    private static final Block W = Blocks.WHITE_TERRACOTTA;
    private static final Block P = Blocks.PINK_TERRACOTTA;

    /** Vu de face, de haut en bas. '~' = case libre (n'importe quoi). */
    private static final BlockPattern PATTERN = BlockPatternBuilder.start()
            .aisle("~P~",
                   "~W~",
                   "WWW")
            .where('P', BlockInWorld.hasState(state -> state.is(P)))
            .where('W', BlockInWorld.hasState(state -> state.is(W)))
            .where('~', BlockInWorld.hasState(state -> true))
            .build();

    /** Les 5 blocs d'un totem trouvé, et le bloc central de sa base. */
    public record Found(BlockPos base, List<Part> parts) {}

    /** Un bloc du totem et le type attendu (pour ne retirer que les bonnes terracottas). */
    public record Part(BlockPos pos, Block block) {}

    public static boolean isTotemBlock(BlockState state) {
        return state.is(W) || state.is(P);
    }

    /** Cherche un totem debout contenant le bloc qui vient d'être posé. Renvoie null sinon. */
    public static Found find(LevelReader level, BlockPos placed) {
        BlockPattern.BlockPatternMatch match = PATTERN.find(level, placed);
        // Le système de Minecraft essaie aussi les totems couchés ou à l'envers : on les refuse.
        if (match == null || match.getUp() != Direction.UP) return null;

        List<Part> parts = new ArrayList<>();
        // getBlock(x, y, z) : x = colonne, y = ligne (0 = en haut)
        parts.add(new Part(match.getBlock(1, 0, 0).getPos(), P));
        parts.add(new Part(match.getBlock(1, 1, 0).getPos(), W));
        for (int x = 0; x < 3; x++) {
            parts.add(new Part(match.getBlock(x, 2, 0).getPos(), W));
        }
        return new Found(match.getBlock(1, 2, 0).getPos(), List.copyOf(parts));
    }
}
