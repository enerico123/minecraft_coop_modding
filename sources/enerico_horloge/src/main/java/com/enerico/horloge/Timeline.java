package com.enerico.horloge;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;

import net.neoforged.fml.loading.FMLPaths;

/**
 * Réglages de la phase 2, lus dans un JSON. Le serveur le relit à chaque lancement
 * (config/enerico_horloge/phase2.json s'il existe, sinon celui du mod) et l'envoie aux joueurs.
 */
record Timeline(String json, double delayAfterTahhh, double duration, double radius,
                double tremble, boolean showTime, double[][] speed) {

    private static final String BUILT_IN = "/data/enerico_horloge/phase2_timeline.json";

    static Path configFile() {
        return FMLPaths.CONFIGDIR.get().resolve(EnericoHorloge.MOD_ID).resolve("phase2.json");
    }

    static Timeline load() {
        Path file = configFile();
        if (Files.exists(file)) {
            try {
                return parse(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                LogUtils.getLogger().error("{} illisible, réglages d'origine utilisés", file, e);
            }
        }
        return parse(builtIn());
    }

    static String builtIn() {
        try (InputStream in = Timeline.class.getResourceAsStream(BUILT_IN)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Timeline du mod introuvable", e);
        }
    }

    static Timeline parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonArray points = root.getAsJsonArray("vitesse_aiguilles");
        double[][] speed = new double[points.size()][2];
        for (int i = 0; i < speed.length; i++) {
            JsonArray point = points.get(i).getAsJsonArray();
            speed[i][0] = point.get(0).getAsDouble();
            speed[i][1] = point.get(1).getAsDouble();
        }
        return new Timeline(json,
                root.get("attente_apres_tahhh").getAsDouble(),
                root.get("duree").getAsDouble(),
                root.get("rayon_spectateurs").getAsDouble(),
                root.get("tremblement_initial").getAsDouble(),
                root.get("afficher_chrono").getAsBoolean(),
                speed);
    }

    /** Nombre de tours faits à l'envers par la grande aiguille à l'instant t (aire sous la courbe de vitesse). */
    double turnsAt(double t) {
        double turns = 0.0D;
        for (int i = 1; i < speed.length; i++) {
            double start = speed[i - 1][0], end = speed[i][0];
            if (t <= start) break;
            double until = Math.min(t, end);
            double at = speed[i - 1][1] + (speed[i][1] - speed[i - 1][1]) * (until - start) / (end - start);
            turns += (speed[i - 1][1] + at) / 2.0D * (until - start);
        }
        return turns;
    }
}
