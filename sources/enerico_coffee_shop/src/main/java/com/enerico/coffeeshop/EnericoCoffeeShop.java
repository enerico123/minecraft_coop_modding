package com.enerico.coffeeshop;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** Point d'entrée commun (client ET serveur) : objets, sons, particules, réseau. */
@Mod(EnericoCoffeeShop.MOD_ID)
public class EnericoCoffeeShop {
    public static final String MOD_ID = "enerico_coffee_shop";

    public EnericoCoffeeShop(IEventBus busMod) {
        ModItems.OBJETS.register(busMod);
        ModItems.ONGLETS.register(busMod);
        ModSounds.SONS.register(busMod);
        ModParticles.PARTICULES.register(busMod);
        busMod.addListener(Reseau::enregistrer);
    }
}
