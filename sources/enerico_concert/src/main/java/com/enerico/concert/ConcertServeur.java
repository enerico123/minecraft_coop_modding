package com.enerico.concert;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Côté serveur, le concert n'est qu'un chronomètre : où est la scène, quand ça a commencé, quand ça finit.
 * Tout le reste (lumières, son) se passe chez les joueurs. Un seul concert à la fois.
 */
@EventBusSubscriber(modid = EnericoConcert.MOD_ID)
public final class ConcertServeur {
    /** Distance entre le joueur qui lance le concert et la scène, en blocs. */
    private static final double DISTANCE_SCENE = 28.0D;

    private static boolean actif;
    private static long debutMs;
    private static double duree;
    private static String dimension = "";
    private static Vec3 scene = Vec3.ZERO;
    private static float faceYaw;

    private ConcertServeur() {}

    @SubscribeEvent
    public static void commandes(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("concert")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("start")
                        .executes(c -> demarrer(c, null, 0.0D))
                        .then(Commands.argument("position", Vec3Argument.vec3())
                                .executes(c -> demarrer(c, Vec3Argument.getVec3(c, "position"), 0.0D))))
                .then(Commands.literal("stop").executes(ConcertServeur::arreter))
                .then(Commands.literal("seek")
                        .then(Commands.argument("secondes", DoubleArgumentType.doubleArg(0.0D))
                                .executes(ConcertServeur::seek))));
    }

    private static int demarrer(CommandContext<CommandSourceStack> c, Vec3 position, double depuis) {
        CommandSourceStack source = c.getSource();
        if (actif) {
            source.sendFailure(Component.literal("Un concert est déjà en cours (/concert stop pour l'arrêter)."));
            return 0;
        }
        ServerPlayer joueur = source.getPlayer();
        if (joueur == null) {
            source.sendFailure(Component.literal("Il faut être un joueur pour placer la scène."));
            return 0;
        }
        if (position == null) {
            // Scène devant le joueur, face à lui.
            double yaw = Math.toRadians(joueur.getYRot());
            Vec3 devant = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
            scene = joueur.position().add(devant.scale(DISTANCE_SCENE));
            faceYaw = joueur.getYRot() + 180.0F;
        } else {
            scene = position;
            Vec3 vers = joueur.position().subtract(position);
            faceYaw = (float) Math.toDegrees(Math.atan2(-vers.x, vers.z));
        }
        dimension = joueur.level().dimension().location().toString();
        duree = Spectacle.dureeTotale();
        debutMs = System.currentTimeMillis() - (long) (depuis * 1000.0D);
        actif = true;
        diffuser();
        source.sendSuccess(() -> Component.literal("Concert lancé."), true);
        return 1;
    }

    private static int seek(CommandContext<CommandSourceStack> c) {
        double secondes = DoubleArgumentType.getDouble(c, "secondes");
        if (!actif) return demarrer(c, null, secondes);
        debutMs = System.currentTimeMillis() - (long) (secondes * 1000.0D);
        diffuser();
        c.getSource().sendSuccess(() -> Component.literal("Concert à " + secondes + " s."), true);
        return 1;
    }

    private static int arreter(CommandContext<CommandSourceStack> c) {
        if (!actif) {
            c.getSource().sendFailure(Component.literal("Aucun concert en cours."));
            return 0;
        }
        fin();
        c.getSource().sendSuccess(() -> Component.literal("Concert arrêté."), true);
        return 1;
    }

    private static void fin() {
        actif = false;
        PacketDistributor.sendToAllPlayers(ConcertPayload.arret());
    }

    private static ConcertPayload etat() {
        return new ConcertPayload(true, dimension, scene.x, scene.y, scene.z, faceYaw,
                System.currentTimeMillis(), debutMs);
    }

    private static void diffuser() {
        PacketDistributor.sendToAllPlayers(etat());
    }

    @SubscribeEvent
    public static void tic(ServerTickEvent.Post event) {
        // Un peu après la fin de la musique, tout s'éteint chez tout le monde.
        if (actif && (System.currentTimeMillis() - debutMs) / 1000.0D > duree + 1.0D) fin();
    }

    @SubscribeEvent
    public static void connexion(PlayerEvent.PlayerLoggedInEvent event) {
        // Un joueur qui arrive en cours de route est calé sur le concert.
        if (actif && event.getEntity() instanceof ServerPlayer joueur) {
            PacketDistributor.sendToPlayer(joueur, etat());
        }
    }

    @SubscribeEvent
    public static void arretServeur(ServerStoppedEvent event) {
        actif = false;   // un autre monde ne doit pas hériter du concert
    }
}
