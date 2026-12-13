package com.enerico.horloge;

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

    private static int skip(CommandSourceStack source) {
        if (!Invocation.skipActive()) {
            source.sendFailure(Component.literal("Aucune horloge active."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Saut au prochain coup."), true);
        return 1;
    }
}
