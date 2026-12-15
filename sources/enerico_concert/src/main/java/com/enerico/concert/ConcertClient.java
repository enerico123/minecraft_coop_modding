package com.enerico.concert;

import com.mojang.brigadier.arguments.BoolArgumentType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/**
 * Le concert vu par un joueur : une horloge calée sur le serveur, la musique, et l'état de la scène.
 * Le dessin est dans ConcertRendu.
 */
@EventBusSubscriber(modid = EnericoConcert.MOD_ID, value = Dist.CLIENT)
public final class ConcertClient {
    private static boolean actif;
    private static Spectacle spectacle;
    private static String dimension = "";
    private static Vec3 scene = Vec3.ZERO;
    private static double faceX;
    private static double faceZ = 1.0D;

    private static long departNano;
    private static long pauseNano;           // temps passé en pause (solo) : le spectacle attend comme la musique
    private static long dernierTic;
    private static MusiqueInstance musique;
    private static long musiqueLancee;
    private static boolean stroboscopes = true;

    private ConcertClient() {}

    static void recevoir(ConcertPayload p) {
        Minecraft.getInstance().execute(() -> {
            if (!p.demarrer()) {
                arreter();
                return;
            }
            arreter();
            spectacle = Spectacle.charger();
            dimension = p.dimension();
            scene = new Vec3(p.x(), p.y(), p.z());
            double yaw = Math.toRadians(p.faceYaw());
            faceX = -Math.sin(yaw);
            faceZ = Math.cos(yaw);
            double ecoule = (p.maintenant() - p.debut()) / 1000.0D;
            long maintenant = System.nanoTime();
            departNano = maintenant - (long) (ecoule * 1.0E9D);
            pauseNano = 0L;
            dernierTic = maintenant;
            musiqueLancee = 0L;
            actif = true;
        });
    }

    static void arreter() {
        actif = false;
        spectacle = null;
        Minecraft mc = Minecraft.getInstance();
        if (musique != null) {
            mc.getSoundManager().stop(musique);
            musique = null;
        }
    }

    // ------------------------------------------------------------------ état pour le rendu

    static boolean actif() {
        return actif && spectacle != null;
    }

    static Spectacle spectacle() {
        return spectacle;
    }

    static Vec3 scene() {
        return scene;
    }

    static double faceX() {
        return faceX;
    }

    static double faceZ() {
        return faceZ;
    }

    static String dimension() {
        return dimension;
    }

    static boolean stroboscopes() {
        return stroboscopes;
    }

    /** Secondes depuis le début de la musique. */
    static double temps() {
        return (System.nanoTime() - departNano - pauseNano) / 1.0E9D;
    }

    // ------------------------------------------------------------------ événements

    @SubscribeEvent
    public static void tic(ClientTickEvent.Post event) {
        if (!actif || spectacle == null) return;
        Minecraft mc = Minecraft.getInstance();
        long maintenant = System.nanoTime();
        boolean pause = mc.isPaused();
        if (pause) pauseNano += maintenant - dernierTic;
        dernierTic = maintenant;

        LocalPlayer joueur = mc.player;
        if (joueur == null || mc.level == null) {
            arreter();
            return;
        }
        double t = temps();
        if (t > spectacle.duree + 3.0D) {
            arreter();
            return;
        }
        if (pause) return;

        // La musique n'est jouée que si on est à portée (Minecraft refuse de lancer un son trop lointain).
        boolean memeMonde = mc.level.dimension().location().toString().equals(dimension);
        boolean enPortee = memeMonde && joueur.position().distanceTo(scene) < spectacle.porteeSon;
        boolean joue = musique != null && mc.getSoundManager().isActive(musique);
        if (joue && !enPortee) {
            mc.getSoundManager().stop(musique);
            musique = null;
        } else if (!joue && enPortee && t < spectacle.duree - 1.0D && maintenant - musiqueLancee > 1.5E9D) {
            musique = new MusiqueInstance(scene.x, scene.y + 6.0D, scene.z, Math.max(0.0D, t + spectacle.decalageAudio));
            mc.getSoundManager().play(musique);
            mc.getMusicManager().stopPlaying();
            musiqueLancee = maintenant;
        }
    }

    @SubscribeEvent
    public static void deconnexion(ClientPlayerNetworkEvent.LoggingOut event) {
        arreter();
    }

    /** /concertfx strobes on|off : pour les yeux sensibles (client seulement). */
    @SubscribeEvent
    public static void commandes(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("concertfx")
                .then(Commands.literal("strobes")
                        .then(Commands.argument("actif", BoolArgumentType.bool()).executes(c -> {
                            stroboscopes = BoolArgumentType.getBool(c, "actif");
                            c.getSource().sendSuccess(() -> Component.literal(
                                    stroboscopes ? "Stroboscopes activés." : "Stroboscopes coupés (les lasers restent)."), false);
                            return 1;
                        }))));
    }
}
