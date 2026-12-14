package com.couscous.clone.item;

import java.util.List;

import com.couscous.clone.data.DnaData;
import com.couscous.clone.logic.DnaSampling;
import com.couscous.clone.registry.ModComponents;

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

    /** Maj + clic droit dans le vide avec une seringue vide : se prélever soi-même. (Les autres cibles passent par ModEvents.) */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!filled && player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                DnaSampling.sample(sp, sp, hand);
            }
            // Important : renvoyer la pile ACTUELLEMENT en main (elle a changé), pas l'ancienne
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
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
        } else {
            tooltip.add(Component.translatable("tooltip.couscous_clone.syringe_empty").withStyle(ChatFormatting.GRAY));
        }
    }
}
