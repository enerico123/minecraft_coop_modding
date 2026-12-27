package com.enerico.coffeeshop;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items OBJETS = DeferredRegister.createItems(EnericoCoffeeShop.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> ONGLETS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, EnericoCoffeeShop.MOD_ID);

    public static final Map<Produit, DeferredItem<Item>> PAR_PRODUIT = new EnumMap<>(Produit.class);

    static {
        for (Produit p : Produit.values()) {
            PAR_PRODUIT.put(p, OBJETS.register(p.id, () -> new FumableItem(p, new Item.Properties())));
        }
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> ONGLET = ONGLETS.register("coffee_shop",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + EnericoCoffeeShop.MOD_ID))
                    .icon(() -> new ItemStack(PAR_PRODUIT.get(Produit.JOINT).get()))
                    .displayItems((parametres, sortie) -> {
                        for (Produit p : Produit.values()) sortie.accept(PAR_PRODUIT.get(p).get());
                    })
                    .build());

    private ModItems() {}

    public static ItemStack pile(Produit p) {
        return new ItemStack(PAR_PRODUIT.get(p).get());
    }
}
