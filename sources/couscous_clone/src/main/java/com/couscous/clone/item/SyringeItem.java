package com.couscous.clone.item;

import java.util.List;

import com.couscous.clone.data.DnaData;
import com.couscous.clone.logic.DnaSampling;
import com.couscous.clone.registry.ModComponents;
import com.couscous.clone.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public class SyringeItem extends Item {
    private final boolean filled;

    public SyringeItem(Properties properties, boolean filled) {
        super(properties);
        this.filled = filled;
    }

    /**
     * Seringue vide + Maj + clic droit dans le vide : se prélever soi-même.
     * Seringue d'ADN + clic droit : copie l'ADN (consomme une seringue vide de l'inventaire).
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (filled) {
            if (!level.isClientSide) {
                copyDna(player, stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                DnaSampling.sample(sp, sp, hand);
            }
            // Renvoyer la pile ACTUELLEMENT en main (elle a changé), pas l'ancienne
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    private void copyDna(Player player, ItemStack filledStack) {
        DnaData dna = filledStack.get(ModComponents.DNA.get());
        ItemStack empty = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.is(ModItems.EMPTY_SYRINGE.get())) {
                empty = s;
                break;
            }
        }
        if (dna == null || empty.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.couscous_clone.copy_needs_empty"), true);
            return;
        }
        empty.shrink(1);
        ItemStack copy = filledStack.copy();
        copy.setCount(1);
        if (!player.getInventory().add(copy)) {
            player.drop(copy, false);
        }
        player.getCooldowns().addCooldown(this, 10);
        player.displayClientMessage(Component.translatable("message.couscous_clone.dna_copied", dna.displayName()), true);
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
                tooltip.add(Component.translatable("tooltip.couscous_clone.dna", dna.displayName()).withStyle(ChatFormatting.GREEN));
            }
            tooltip.add(Component.translatable("tooltip.couscous_clone.dna_copy_hint").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.couscous_clone.syringe_empty").withStyle(ChatFormatting.GRAY));
        }
    }
}
