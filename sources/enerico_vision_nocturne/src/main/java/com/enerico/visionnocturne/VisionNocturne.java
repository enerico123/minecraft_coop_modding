package com.enerico.visionnocturne;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

import java.util.List;

/**
 * Vision nocturne permanente (sans particules) pour les joueurs de la liste, avec une touche
 * pour l'activer / la désactiver. La touche n'est pas assignée par défaut : le joueur la choisit
 * dans Options > Contrôles > « Enerico Vision Nocturne ».
 *
 * L'effet est purement visuel : il est appliqué côté client, le serveur n'est pas concerné.
 */
public class VisionNocturne {
    /** Pseudos autorisés (comparaison sans tenir compte des majuscules). */
    private static final List<String> JOUEURS = List.of("beveiche");

    /** Touche non assignée par défaut (InputConstants.UNKNOWN). */
    public static final KeyMapping TOUCHE = new KeyMapping(
            "key.enerico_vision_nocturne.basculer",
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            "key.categories.enerico_vision_nocturne");

    /** Activée au lancement du jeu ; la touche la bascule. */
    private static boolean actif = true;

    @EventBusSubscriber(modid = EnericoVisionNocturne.MOD_ID, value = Dist.CLIENT)
    public static class Touches {
        @SubscribeEvent
        public static void enregistrer(RegisterKeyMappingsEvent event) {
            event.register(TOUCHE);
        }
    }

    @EventBusSubscriber(modid = EnericoVisionNocturne.MOD_ID, value = Dist.CLIENT)
    public static class Tick {
        @SubscribeEvent
        public static void apresTick(ClientTickEvent.Post event) {
            LocalPlayer joueur = Minecraft.getInstance().player;
            if (joueur == null) return;

            boolean autorise = JOUEURS.contains(joueur.getGameProfile().getName().toLowerCase());

            while (TOUCHE.consumeClick()) {
                if (!autorise) {
                    joueur.displayClientMessage(Component.translatable("message.enerico_vision_nocturne.reserve"), true);
                    continue;
                }
                actif = !actif;
                if (!actif) joueur.removeEffect(MobEffects.NIGHT_VISION);
                joueur.displayClientMessage(Component.translatable(
                        actif ? "message.enerico_vision_nocturne.on" : "message.enerico_vision_nocturne.off"), true);
            }

            if (!autorise || !actif) return;
            // Renouvelé toutes les 5 s avec 30 s de durée : jamais de clignotement, pas de particules, pas d'icône.
            if (joueur.tickCount % 100 == 0 || !joueur.hasEffect(MobEffects.NIGHT_VISION)) {
                joueur.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 600, 0, true, false, false));
            }
        }
    }
}
