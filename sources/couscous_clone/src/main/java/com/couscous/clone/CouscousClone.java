package com.couscous.clone;

import org.slf4j.Logger;

import com.couscous.clone.event.ModEvents;
import com.couscous.clone.network.ModNetwork;
import com.couscous.clone.registry.ModAttachments;
import com.couscous.clone.registry.ModBlockEntities;
import com.couscous.clone.registry.ModBlocks;
import com.couscous.clone.registry.ModComponents;
import com.couscous.clone.registry.ModEntities;
import com.couscous.clone.registry.ModItems;
import com.couscous.clone.registry.ModMenus;
import com.couscous.clone.registry.ModTabs;
import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(CouscousClone.MODID)
public class CouscousClone {
    public static final String MODID = "couscous_clone";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CouscousClone(IEventBus modBus) {
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModEntities.ENTITY_TYPES.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModComponents.COMPONENTS.register(modBus);
        ModAttachments.ATTACHMENT_TYPES.register(modBus);
        ModTabs.TABS.register(modBus);

        modBus.addListener(ModEvents::onAttributes);
        modBus.addListener(ModNetwork::register);
        modBus.addListener(ModEvents::onTickets);
        NeoForge.EVENT_BUS.addListener(ModEvents::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(ModEvents::onLivingDrops);
        NeoForge.EVENT_BUS.addListener(ModEvents::onLivingXp);
    }
}
