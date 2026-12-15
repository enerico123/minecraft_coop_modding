package com.enerico.horloge;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
                double tremble, boolean showTime, int tint,
                Map<String, double[][]> curves, double[] lightning, double riserStart, List<Shot> shots,
                double dreamDuration, double wakeAt, Shot implosion,
                double revealAt, double cameraAt, double swimSpeed,
                double[] pulses, double bloomAt, double musicAt) {

    /** Un plan de caméra ; « from » et « to » : angle (degrés), distance, hauteur. */
    record Shot(double start, boolean aroundPlayer, double[] from, double[] to, boolean lookAtPlayer,
                double lookHeight, double[] fov, double[] roll) {}

    private static final String[] CURVES =
            {"vitesse_aiguilles", "jours_par_seconde", "pluie", "orage", "neige", "teinte",
                    "son_wind", "son_rain", "son_birds", "son_drone",
                    "tics_par_seconde", "volume_tics", "hauteur_tics",
                    "vignette", "secousse", "pulsations", "vibration"};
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

    /** Les réglages absents du fichier (ancienne copie dans config/) prennent la valeur du mod. */
    static Timeline parse(String json) {
        JsonObject root = JsonParser.parseString(builtIn()).getAsJsonObject();
        JsonParser.parseString(json).getAsJsonObject().entrySet()
                .forEach(entry -> root.add(entry.getKey(), entry.getValue()));

        Map<String, double[][]> curves = new HashMap<>();
        for (String name : CURVES) {
            JsonArray points = root.getAsJsonArray(name);
            double[][] curve = new double[points.size()][2];
            for (int i = 0; i < curve.length; i++) {
                JsonArray point = points.get(i).getAsJsonArray();
                curve[i][0] = point.get(0).getAsDouble();
                curve[i][1] = point.get(1).getAsDouble();
            }
            curves.put(name, curve);
        }
        JsonArray strikes = root.getAsJsonArray("eclairs");
        double[] lightning = new double[strikes.size()];
        for (int i = 0; i < lightning.length; i++) lightning[i] = strikes.get(i).getAsDouble();

        List<Shot> shots = new ArrayList<>();
        for (var element : root.getAsJsonArray("plans")) shots.add(shot(element.getAsJsonObject()));

        return new Timeline(root.toString(),
                root.get("attente_apres_tahhh").getAsDouble(),
                root.get("duree").getAsDouble(),
                root.get("rayon_spectateurs").getAsDouble(),
                root.get("tremblement_initial").getAsDouble(),
                root.get("afficher_chrono").getAsBoolean(),
                Integer.parseInt(root.get("couleur_teinte").getAsString(), 16),
                curves, lightning, root.get("montee_a").getAsDouble(), shots,
                root.get("phase3_duree").getAsDouble(), root.get("phase3_reveil").getAsDouble(),
                shot(root.getAsJsonObject("plan_implosion")),
                root.get("phase3_etoile").getAsDouble(), root.get("phase3_camera").getAsDouble(),
                root.get("vitesse_nage").getAsDouble(),
                numbers(root, "phase3_pulsations"), root.get("phase3_eclosion").getAsDouble(),
                root.get("phase3_eclosion").getAsDouble() - root.get("musique_a_l_eclosion").getAsDouble());
    }

    private static Shot shot(JsonObject shot) {
        return new Shot(shot.get("a").getAsDouble(),
                shot.get("autour").getAsString().equals("joueur"),
                numbers(shot, "de"), numbers(shot, "vers"),
                shot.get("vise").getAsString().equals("joueur"),
                shot.get("vise_hauteur").getAsDouble(),
                numbers(shot, "fov"), numbers(shot, "roulis"));
    }

    private static double[] numbers(JsonObject object, String name) {
        JsonArray array = object.getAsJsonArray(name);
        double[] values = new double[array.size()];
        for (int i = 0; i < values.length; i++) values[i] = array.get(i).getAsDouble();
        return values;
    }

    /** Valeur d'une courbe à l'instant t (en ligne droite entre deux points). */
    double value(String name, double t) {
        double[][] curve = curves.get(name);
        for (int i = 1; i < curve.length; i++) {
            if (t < curve[i][0]) {
                double part = Math.max(0.0D, (t - curve[i - 1][0]) / (curve[i][0] - curve[i - 1][0]));
                return curve[i - 1][1] + (curve[i][1] - curve[i - 1][1]) * part;
            }
        }
        return curve[curve.length - 1][1];
    }

    /** Aire sous une courbe jusqu'à t : par exemple le nombre de tours faits depuis le début. */
    double total(String name, double t) {
        double[][] curve = curves.get(name);
        double total = 0.0D;
        for (int i = 1; i < curve.length; i++) {
            double start = curve[i - 1][0], end = curve[i][0];
            if (t <= start) break;
            double until = Math.min(t, end);
            double at = curve[i - 1][1] + (curve[i][1] - curve[i - 1][1]) * (until - start) / (end - start);
            total += (curve[i - 1][1] + at) / 2.0D * (until - start);
        }
        return total;
    }
}
