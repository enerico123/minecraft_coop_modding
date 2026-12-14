package com.couscous.clone.event;

import com.couscous.clone.Balance;
import com.couscous.clone.entity.PlayerCloneEntity;
import com.couscous.clone.logic.DnaSampling;
import com.couscous.clone.registry.ModAttachments;
import com.couscous.clone.registry.ModEntities;
import com.couscous.clone.registry.ModItems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class ModEvents {
    private ModEvents() {}

    public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.PLAYER_CLONE.get(), PlayerCloneEntity.createAttributes().build());
    }

    /** Seringue vide + clic droit sur une entité : prélèvement. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        ItemStack held = event.getItemStack();
        if (!held.is(ModItems.EMPTY_SYRINGE.get())) {
            return;
        }
        boolean client = event.getLevel().isClientSide;
        event.setCancellationResult(InteractionResult.sidedSuccess(client));
        event.setCanceled(true);
        if (!client && event.getEntity() instanceof ServerPlayer player) {
            DnaSampling.sample(player, event.getTarget(), event.getHand());
        }
    }

    /** Anti-farm : les mobs clonés ne lâchent ni loot ni XP. */
    public static void onLivingDrops(LivingDropsEvent event) {
        if (!Balance.CLONES_DROP_LOOT && event.getEntity().hasData(ModAttachments.CLONED)
                && event.getEntity().getData(ModAttachments.CLONED)) {
            event.setCanceled(true);
        }
    }

    public static void onLivingXp(LivingExperienceDropEvent event) {
        if (!Balance.CLONES_DROP_XP && event.getEntity().hasData(ModAttachments.CLONED)
                && event.getEntity().getData(ModAttachments.CLONED)) {
            event.setDroppedExperience(0);
        }
    }
}
