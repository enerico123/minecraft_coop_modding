package com.couscous.clone.item;

import java.util.List;

import com.couscous.clone.data.DnaData;
import com.couscous.clone.logic.CloneSpawner;
import com.couscous.clone.registry.ModComponents;
import com.couscous.clone.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Filet vide : s'utilise sur la chambre de clonage (voir CloningControllerBlock).
 * Filet plein : clic droit sur un bloc pour libérer le clone.
 */
public class CloneNetItem extends Item {
    private final boolean filled;

    public CloneNetItem(Properties properties, boolean filled) {
        super(properties);
        this.filled = filled;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!filled) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = context.getItemInHand();
        DnaData dna = stack.get(ModComponents.DNA.get());
        Player player = context.getPlayer();
        if (dna == null || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.FAIL;
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        if (CloneSpawner.spawn(serverLevel, pos, dna, player)) {
            if (player != null) {
                player.setItemInHand(context.getHand(), new ItemStack(ModItems.CLONE_NET.get()));
            }
            return InteractionResult.CONSUME;
        }
        return InteractionResult.FAIL;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return filled;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (filled) {
            DnaData dna = stack.get(ModComponents.DNA.get());
            if (dna != null) {
                tooltip.add(Component.translatable("tooltip.couscous_clone.clone_inside", dna.displayName()).withStyle(ChatFormatting.GREEN));
            }
            tooltip.add(Component.translatable("tooltip.couscous_clone.net_full").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.couscous_clone.net_empty").withStyle(ChatFormatting.GRAY));
        }
    }
}
