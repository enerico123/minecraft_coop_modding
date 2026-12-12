package com.enerico.relance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Après une relance, le serveur n'est pas forcément prêt : on réessaie pendant 3 minutes.
 * Seulement pour les échecs de réseau : un refus du serveur (whitelist, mods) n'est pas réessayé.
 */
@EventBusSubscriber(modid = EnericoRelance.MOD_ID, value = Dist.CLIENT)
class Retry {
    static final String MARKER_FILE = "derniere-relance.txt";
    private static final Duration LIMIT = Duration.ofMinutes(3);
    private static final Duration MARKER_LIFETIME = Duration.ofMinutes(10);
    private static final Set<String> NETWORK_FAILURES = Set.of(
            "disconnect.genericReason",               // connexion refusée ou expirée
            "disconnect.timeout",
            "disconnect.endOfStream",
            "multiplayer.disconnect.server_shutdown");

    private static boolean active;      // on vient d'être relancé et on n'est pas encore connecté
    private static boolean gaveUp;
    private static Instant firstFailure;

    /** Au démarrage : le fichier laissé avant la relance active les nouvelles tentatives, une seule fois. */
    static void readMarker() {
        Path marker = FMLPaths.GAMEDIR.get().resolve("config").resolve("enerico_relance").resolve(MARKER_FILE);
        try {
            if (!Files.exists(marker)) return;
            Instant written = Files.getLastModifiedTime(marker).toInstant();
            active = written.isAfter(Instant.now().minus(MARKER_LIFETIME));
            Files.delete(marker);
        } catch (IOException e) {
            LogUtils.getLogger().warn("Marqueur de relance illisible", e);
        }
    }

    static boolean shouldRetry(Component reason) {
        if (!active || Relauncher.lastServer() == null) return false;
        if (!(reason.getContents() instanceof TranslatableContents contents)
                || !NETWORK_FAILURES.contains(contents.getKey())) {
            return false;
        }
        if (firstFailure == null) firstFailure = Instant.now();
        if (Instant.now().isAfter(firstFailure.plus(LIMIT))) {
            gaveUp = true;
            active = false;
            return false;
        }
        return true;
    }

    static boolean gaveUp() {
        return gaveUp;
    }

    static void stop() {
        active = false;
    }

    static void connect() {
        Minecraft minecraft = Minecraft.getInstance();
        String address = Relauncher.lastServer();
        if (address == null) return;
        ServerList list = new ServerList(minecraft);
        list.load();
        ServerData server = list.get(address);   // garde les réglages de la liste multijoueur
        if (server == null) server = new ServerData("Serveur", address, ServerData.Type.OTHER);
        ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), minecraft,
                ServerAddress.parseString(address), server, false, null);
    }

    /** Connecté : la mission est terminée. */
    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        active = false;
        gaveUp = false;
    }

    /** Le joueur est retourné aux menus de lui-même : on n'insiste pas. */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        var screen = Minecraft.getInstance().screen;
        if (active && firstFailure != null
                && (screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen)) {
            active = false;
        }
    }
}
