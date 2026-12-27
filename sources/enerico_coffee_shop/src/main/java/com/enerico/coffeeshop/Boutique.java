package com.enerico.coffeeshop;

import java.util.Locale;

import com.couscous.skills.server.SkillManager;
import com.couscous.skills.skills.PlayerSkills;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/** Achat côté serveur : on paie avec l'argent du mod couscous_skills (celui de Malik). */
public final class Boutique {
    private Boutique() {}

    public static void acheter(ServerPlayer joueur, int index) {
        Produit produit = Produit.parIndex(index);
        if (produit == null) return;   // le client ne fait jamais autorité

        PlayerSkills donnees = SkillManager.data(joueur);
        if (donnees.money + 1e-9 < produit.prix) {
            joueur.displayClientMessage(Component.translatable("message.enerico_coffee_shop.pas_assez",
                    String.format(Locale.ROOT, "%.2f", produit.prix - donnees.money)).withStyle(ChatFormatting.RED), true);
            return;
        }

        donnees.money -= produit.prix;
        ItemStack pile = ModItems.pile(produit);
        if (!joueur.getInventory().add(pile)) {
            joueur.drop(pile, false);          // inventaire plein : l'objet tombe aux pieds
        }
        SkillManager.sync(joueur);             // le client voit tout de suite son nouveau solde

        joueur.level().playSound(null, joueur.getX(), joueur.getY(), joueur.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.5f);
        joueur.displayClientMessage(Component.translatable("message.enerico_coffee_shop.achete",
                pile.getHoverName()).withStyle(ChatFormatting.GREEN), true);
    }
}
