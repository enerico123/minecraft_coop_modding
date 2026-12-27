package com.enerico.coffeeshop;

import com.enerico.coffeeshop.client.FumeeClient;

import net.minecraft.world.entity.Entity;

/**
 * Pont "sûr" entre le code commun et le code client : ces méthodes ne sont appelées que du côté client
 * (le serveur dédié ne charge donc jamais les classes de com.enerico.coffeeshop.client).
 */
public final class CoteClient {
    private CoteClient() {}

    public static void souffle(int idEntite, int produit, float force) {
        Produit p = Produit.parIndex(produit);
        if (p != null) FumeeClient.demarrerSouffle(idEntite, p, force);
    }

    public static void volute(Entity entite, Produit produit) {
        FumeeClient.volute(entite, produit);
    }
}
