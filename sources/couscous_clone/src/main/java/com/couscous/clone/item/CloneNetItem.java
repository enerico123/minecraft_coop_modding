package com.couscous.clone.item;

import java.util.List;

import com.couscous.clone.data.DnaData;
import com.couscous.clone.entity.PlayerCloneEntity;
import com.couscous.clone.logic.CloneSpawner;
import com.couscous.clone.registry.ModComponents;
import com.couscous.clone.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * Filet vide : clic droit sur un être vivant pour le capturer, ou sur une chambre de clonage terminée.
 * Filet occupé : clic droit sur un bloc pour libérer ce qu'il contient (animal capturé ou clone).
 */
public class CloneNetItem extends Item {
    private final boolean filled;

    public CloneNetItem(Properties properties, boolean filled) {
        super(properties);
        this.filled = filled;
    }

    // ===== Capture (serveur) =====
    public static boolean capture(ServerPlayer player, Entity rawTarget, InteractionHand hand) {
        Entity target = rawTarget instanceof PartEntity<?> part ? part.getParent() : rawTarget;
        if (!(target instanceof LivingEntity) || target instanceof Player || target instanceof ArmorStand
                || target.isVehicle() || target.isPassenger()) {
            player.displayClientMessage(Component.translatable("message.couscous_clone.cannot_capture"), true);
            return false;
        }
        if (target instanceof PlayerCloneEntity clone && !clone.isOwnedBy(player)) {
            player.displayClientMessage(Component.translatable("message.couscous_clone.not_yours"), true);
            return false;
        }
        CompoundTag tag = new CompoundTag();
        if (!target.save(tag)) {
            player.displayClientMessage(Component.translatable("message.couscous_clone.cannot_capture"), true);
            return false;
        }
        tag.remove("UUID"); // le relâché reçoit un nouvel UUID

        ItemStack held = player.getItemInHand(hand);
        ItemStack full = new ItemStack(ModItems.CLONE_NET_FULL.get());
        full.set(ModComponents.CAPTURED.get(), tag);
        held.shrink(1);
        if (held.isEmpty()) {
            player.setItemInHand(hand, full);
        } else if (!player.getInventory().add(full)) {
            player.drop(full, false);
        }
        Component name = target.getName();
        target.discard();
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.2F);
        player.displayClientMessage(Component.translatable("message.couscous_clone.captured", name), true);
        return true;
    }

    // ===== Libération =====
    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!filled) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.FAIL;
        }
        ItemStack stack = context.getItemInHand();
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());

        boolean ok = false;
        CompoundTag captured = stack.get(ModComponents.CAPTURED.get());
        DnaData dna = stack.get(ModComponents.DNA.get());
        if (captured != null) {
            ok = releaseCaptured(serverLevel, pos, captured.copy());
        } else if (dna != null) {
            ok = CloneSpawner.spawn(serverLevel, pos, dna, player);
        }
        if (!ok) {
            return InteractionResult.FAIL;
        }
        if (player != null) {
            player.setItemInHand(context.getHand(), new ItemStack(ModItems.CLONE_NET.get()));
        }
        return InteractionResult.CONSUME;
    }

    private static boolean releaseCaptured(ServerLevel level, BlockPos pos, CompoundTag tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
        EntityType<?> type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null) {
            return false;
        }
        Entity entity = type.create(level);
        if (entity == null) {
            return false;
        }
        entity.load(tag);
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, entity.getYRot(), entity.getXRot());
        entity.fallDistance = 0.0F;
        return level.addFreshEntity(entity);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return filled;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (!filled) {
            tooltip.add(Component.translatable("tooltip.couscous_clone.net_empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        CompoundTag captured = stack.get(ModComponents.CAPTURED.get());
        DnaData dna = stack.get(ModComponents.DNA.get());
        if (captured != null) {
            ResourceLocation id = ResourceLocation.tryParse(captured.getString("id"));
            Component name = id == null ? Component.literal("?")
                    : BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(EntityType::getDescription).orElse(Component.literal(id.toString()));
            tooltip.add(Component.translatable("tooltip.couscous_clone.captured", name).withStyle(ChatFormatting.GREEN));
        } else if (dna != null) {
            tooltip.add(Component.translatable("tooltip.couscous_clone.clone_inside", dna.displayName()).withStyle(ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("tooltip.couscous_clone.net_full").withStyle(ChatFormatting.GRAY));
    }
}
