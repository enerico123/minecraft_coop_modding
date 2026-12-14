package com.enerico.horloge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.brigadier.arguments.DoubleArgumentType;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Commandes d'administration pour tester l'horloge. */
@EventBusSubscriber(modid = EnericoHorloge.MOD_ID)
public final class HorlogeCommands {
    private HorlogeCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("horloge")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("start").executes(ctx -> start(ctx.getSource())))
                        .then(Commands.literal("skip").executes(ctx -> skip(ctx.getSource())))
                        .then(Commands.literal("phase2").executes(ctx -> rewind(ctx.getSource(), 0.0D)))
                        .then(Commands.literal("phase3").executes(ctx -> dream(ctx.getSource(), 0.0D)))
                        .then(Commands.literal("reveil")
                                .executes(ctx -> dream(ctx.getSource(), Invocation.wakeTime())))
                        .then(Commands.literal("seek")
                                .then(Commands.argument("secondes", DoubleArgumentType.doubleArg(0.0D, 600.0D))
                                        .executes(ctx -> seek(ctx.getSource(),
                                                DoubleArgumentType.getDouble(ctx, "secondes")))))
                        .then(Commands.literal("timeline").executes(ctx -> exportTimeline(ctx.getSource())))
        );
    }

    private static int start(CommandSourceStack source) {
        BlockPos origin = BlockPos.containing(source.getPosition());
        if (!Invocation.startManual(source.getLevel(), origin, source.getRotation().y)) {
            source.sendFailure(Component.literal("Une horloge est deja active sur le serveur."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Horloge lancee manuellement."), true);
        return 1;
    }

    private static int rewind(CommandSourceStack source, double seconds) {
        BlockPos origin = BlockPos.containing(source.getPosition());
        Invocation.rewindAt(source.getLevel(), origin, source.getRotation().y, seconds);
        source.sendSuccess(() -> Component.literal("Rembobinage a " + seconds + " s."), true);
        return 1;
    }

    /** Pendant le rêve, « seek » vise la phase 3 ; sinon la phase 2. */
    private static int seek(CommandSourceStack source, double seconds) {
        return Invocation.isDreamRunning() ? dream(source, seconds) : rewind(source, seconds);
    }

    private static int dream(CommandSourceStack source, double seconds) {
        BlockPos origin = BlockPos.containing(source.getPosition());
        Invocation.dreamAt(source.getLevel(), origin, source.getRotation().y, seconds);
        source.sendSuccess(() -> Component.literal("Reve a " + seconds + " s."), true);
        return 1;
    }

    /** Copie les réglages du mod dans config/ pour pouvoir les modifier (sans écraser les tiens). */
    private static int exportTimeline(CommandSourceStack source) {
        Path file = Timeline.configFile();
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, Timeline.builtIn(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            source.sendFailure(Component.literal("Ecriture impossible : " + e.getMessage()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Reglages : " + file.toAbsolutePath()), false);
        return 1;
    }

    private static int skip(CommandSourceStack source) {
        if (!Invocation.skipActive()) {
            source.sendFailure(Component.literal("Aucune horloge active."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Saut au prochain coup."), true);
        return 1;
    }
}
