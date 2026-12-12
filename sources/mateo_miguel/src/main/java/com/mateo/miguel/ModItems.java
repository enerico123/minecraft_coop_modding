package com.mateo.miguel;

import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MateoMiguelMod.MODID);
    public static final DeferredItem<Item> MIGUEL_STICK = ITEMS.register(
            "baton_miguel",
            () -> new MiguelStickItem(new Item.Properties().stacksTo(1))
    );

    private ModItems() {}

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}
