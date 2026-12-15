package com.couscous.clone.event;

import com.couscous.clone.Balance;
import com.couscous.clone.entity.PlayerCloneEntity;
import com.couscous.clone.item.CloneNetItem;
import com.couscous.clone.logic.DnaSampling;
import com.couscous.clone.registry.ModAttachments;
import com.couscous.clone.registry.ModEntities;
import com.couscous.clone.registry.ModItems;

import com.couscous.clone.CouscousClone;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class ModEvents {
    private ModEvents() {}

    /** Charge les chunks autour d'un clone au travail, même sans joueur à proximité. */
    public static final TicketController CHUNKS =
            new TicketController(ResourceLocation.fromNamespaceAndPath(CouscousClone.MODID, "clone_chunks"));

    public static void onTickets(RegisterTicketControllersEvent event) {
        event.register(CHUNKS);
    }

    public static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.PLAYER_CLONE.get(), PlayerCloneEntity.createAttributes().build());
    }

    /** Seringue vide : prélèvement d'ADN. Filet vide : capture de l'être vivant. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        ItemStack held = event.getItemStack();
        boolean syringe = held.is(ModItems.EMPTY_SYRINGE.get());
        boolean net = held.is(ModItems.CLONE_NET.get());
        if (!syringe && !net) {
            return;
        }
        boolean client = event.getLevel().isClientSide;
        event.setCancellationResult(InteractionResult.sidedSuccess(client));
        event.setCanceled(true);
        if (!client && event.getEntity() instanceof ServerPlayer player) {
            if (syringe) {
                DnaSampling.sample(player, event.getTarget(), event.getHand());
            } else {
                CloneNetItem.capture(player, event.getTarget(), event.getHand());
            }
        }
    }

    /** Réglable dans Balance : par défaut les mobs clonés lâchent loot et XP normalement. */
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
