package com.enerico.kamehameha;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Point d'entrée : déclare l'orbe. La séquence est dans {@link KameSequence}. */
@Mod(EnericoKamehameha.MOD_ID)
public class EnericoKamehameha {
    public static final String MOD_ID = "enerico_kamehameha";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

    /** Une simple orbe non empilable : elle n'est pas consommée, c'est le chat qui déclenche. */
    public static final DeferredItem<Item> ORB =
            ITEMS.registerSimpleItem("kamehameha", new Item.Properties().stacksTo(1));

    public EnericoKamehameha(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.COMBAT) event.accept(ORB);
        });
    }
}
