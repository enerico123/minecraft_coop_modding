package com.couscous.clone.logic;

import java.util.Optional;

import com.couscous.clone.Balance;
import com.couscous.clone.data.DnaData;
import com.couscous.clone.entity.PlayerCloneEntity;
import com.couscous.clone.registry.ModAttachments;
import com.couscous.clone.registry.ModComponents;
import com.couscous.clone.registry.ModItems;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.entity.PartEntity;

/** Prélèvement d'ADN avec une seringue vide. Serveur uniquement. */
public final class DnaSampling {
    private DnaSampling() {}

    public static boolean sample(ServerPlayer sampler, Entity rawTarget, InteractionHand hand) {
        ItemStack held = sampler.getItemInHand(hand);
        if (!held.is(ModItems.EMPTY_SYRINGE.get())) {
            return false;
        }
        boolean multipart = rawTarget instanceof PartEntity<?>;
        Entity target = rawTarget instanceof PartEntity<?> part ? part.getParent() : rawTarget;

        if (!(target instanceof LivingEntity living) || target instanceof ArmorStand || !isAllowed(living)) {
            sampler.displayClientMessage(Component.translatable("message.couscous_clone.invalid_target"), true);
            return false;
        }

        boolean human = living instanceof Player || living instanceof PlayerCloneEntity;
        long now = sampler.level().getGameTime();
        long cooldown = human ? Balance.SAMPLE_COOLDOWN_PLAYER_TICKS : Balance.SAMPLE_COOLDOWN_MOB_TICKS;
        long last = target.getData(ModAttachments.LAST_SAMPLED);
        if (now - last < cooldown) {
            long seconds = (cooldown - (now - last)) / 20 + 1;
            sampler.displayClientMessage(Component.translatable("message.couscous_clone.cooldown", seconds), true);
            return false;
        }

        DnaData dna = buildDna(living);

        // Petit coût pour la cible (pas pour les mobs multi-parties comme le dragon), jamais mortel.
        if (!multipart && living.getHealth() > Balance.SAMPLE_DAMAGE + 1.0F) {
            living.hurt(sampler.damageSources().generic(), Balance.SAMPLE_DAMAGE);
        }
        target.setData(ModAttachments.LAST_SAMPLED, now);

        held.shrink(1);
        ItemStack filled = new ItemStack(ModItems.DNA_SYRINGE.get());
        filled.set(ModComponents.DNA.get(), dna);
        if (held.isEmpty()) {
            sampler.setItemInHand(hand, filled);
        } else if (!sampler.getInventory().add(filled)) {
            sampler.drop(filled, false);
        }

        sampler.level().playSound(null, sampler.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
        sampler.displayClientMessage(Component.translatable("message.couscous_clone.sampled", dna.displayName()), true);
        return true;
    }

    private static boolean isAllowed(LivingEntity living) {
        if (living instanceof Player || living instanceof PlayerCloneEntity) {
            return true;
        }
        if (Balance.SAMPLE_BLACKLIST.contains(EntityType.getKey(living.getType()).toString())) {
            return false;
        }
        return living.getType().canSummon();
    }

    private static DnaData buildDna(LivingEntity living) {
        if (living instanceof ServerPlayer player) {
            return new DnaData(EntityType.getKey(EntityType.PLAYER), Optional.of(player.getUUID()), player.getGameProfile().getName());
        }
        if (living instanceof PlayerCloneEntity clone) {
            return clone.getDna();
        }
        return new DnaData(EntityType.getKey(living.getType()), Optional.empty(), "");
    }
}
