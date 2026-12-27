package com.enerico.coffeeshop.client;

import com.enerico.coffeeshop.EnericoCoffeeShop;
import com.enerico.coffeeshop.ModItems;
import com.enerico.coffeeshop.ModParticles;
import com.enerico.coffeeshop.Produit;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Chargée uniquement sur le client : particules, état "braise allumée", animation de la main. */
@Mod(value = EnericoCoffeeShop.MOD_ID, dist = Dist.CLIENT)
public class CoffeeShopClient {
    /** Propriété de modèle : 1 quand on est en train d'inspirer (le modèle "_lit" s'affiche). */
    public static final ResourceLocation PROP_FUMEE = ResourceLocation.fromNamespaceAndPath(EnericoCoffeeShop.MOD_ID, "fumee");

    public CoffeeShopClient(IEventBus busMod) {
        busMod.addListener(CoffeeShopClient::particules);
        busMod.addListener(CoffeeShopClient::preparation);
        busMod.addListener(CoffeeShopClient::extensions);
    }

    private static void particules(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.FUMEE.get(), FumeeParticule.Fournisseur::new);
    }

    private static void preparation(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (Produit p : Produit.values()) {
                Item objet = ModItems.PAR_PRODUIT.get(p).get();
                ItemProperties.register(objet, PROP_FUMEE, (pile, niveau, entite, graine) ->
                        entite != null && entite.isUsingItem()
                                && (entite.getUseItem() == pile || entite.getItemInHand(entite.getUsedItemHand()) == pile) ? 1.0f : 0.0f);
            }
        });
    }

    private static void extensions(RegisterClientExtensionsEvent event) {
        Item[] objets = ModItems.PAR_PRODUIT.values().stream().map(h -> (Item) h.get()).toArray(Item[]::new);
        event.registerItem(new MainTenue(), objets);
    }
}
