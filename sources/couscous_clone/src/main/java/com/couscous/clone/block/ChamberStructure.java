package com.couscous.clone.block;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

import com.couscous.clone.Balance;
import com.couscous.clone.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Compte les modules de chambre reliés (par une face) au contrôleur. */
public final class ChamberStructure {
    private ChamberStructure() {}

    public static int count(Level level, BlockPos controller) {
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(controller);
        for (Direction d : Direction.values()) {
            BlockPos n = controller.relative(d);
            if (isModule(level, n) && seen.add(n)) {
                queue.add(n);
            }
        }
        int count = 0;
        while (!queue.isEmpty() && count < Balance.MAX_STRUCTURE_SCAN) {
            BlockPos p = queue.poll();
            count++;
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (isModule(level, n) && seen.add(n)) {
                    queue.add(n);
                }
            }
        }
        return count;
    }

    private static boolean isModule(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(ModBlocks.CHAMBER_MODULE.get());
    }
}
