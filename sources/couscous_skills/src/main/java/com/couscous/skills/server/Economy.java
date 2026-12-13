package com.couscous.skills.server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.couscous.skills.skills.PlayerSkills;

import net.minecraft.server.level.ServerPlayer;

/** Donne de l'argent aux joueurs, avec un plafond par minute pour les gains répétables. */
public final class Economy {
    private static final long WINDOW_TICKS = 1200; // 1 minute

    // joueur -> source -> {début de la fenêtre (tick), argent gagné dans la fenêtre}
    private static final Map<UUID, Map<String, double[]>> WINDOWS = new HashMap<>();

    private Economy() {}

    /**
     * @param capPerMinute plafond par minute pour cette source (0 = pas de plafond)
     */
    public static void give(ServerPlayer player, double amount, String source, double capPerMinute) {
        if (amount <= 0) return;

        if (capPerMinute > 0) {
            long now = player.level().getGameTime();
            Map<String, double[]> perSource = WINDOWS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
            double[] window = perSource.computeIfAbsent(source, s -> new double[] {now, 0.0});
            if (now - (long) window[0] >= WINDOW_TICKS) {
                window[0] = now;
                window[1] = 0.0;
            }
            amount = Math.min(amount, Math.max(0.0, capPerMinute - window[1]));
            if (amount <= 0) return;
            window[1] += amount;
        }

        PlayerSkills data = SkillManager.data(player);
        data.money += amount;
        data.dirty = true; // synchronisé avec le client dans les 0,5 s
    }

    public static void forget(UUID id) {
        WINDOWS.remove(id);
    }
}
