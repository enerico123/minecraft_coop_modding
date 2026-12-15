package com.enerico.horloge;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import com.mojang.logging.LogUtils;

/** Le relevé de la musique (volume et attaques, 20 valeurs par seconde) : les lumières la suivent. */
final class ReveMusique {
    private static final float[] LEVEL, ACCENT;

    static {
        String[] lines = read().split("\n");
        LEVEL = new float[lines.length];
        ACCENT = new float[lines.length];
        for (int i = 0; i < lines.length; i++) {
            String[] parts = lines[i].trim().split(" ");
            if (parts.length < 2) continue;
            LEVEL[i] = Integer.parseInt(parts[0]) / 100.0F;
            ACCENT[i] = Integer.parseInt(parts[1]) / 100.0F;
        }
    }

    private ReveMusique() {}

    private static String read() {
        try (InputStream in = ReveMusique.class
                .getResourceAsStream("/assets/enerico_horloge/music_dream_niveaux.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | NullPointerException e) {
            LogUtils.getLogger().error("Relevé de la musique introuvable", e);
            return "0 0";
        }
    }

    /** Intensité de la musique, de 0 à 1 ; « seconds » : position dans le morceau. */
    static float level(double seconds) {
        return at(LEVEL, seconds);
    }

    /** Coup de lumière à chaque note marquée, de 0 à 1. */
    static float accent(double seconds) {
        return at(ACCENT, seconds);
    }

    private static float at(float[] values, double seconds) {
        double index = seconds * 20.0D;
        int i = (int) index;
        if (index < 0.0D || i + 1 >= values.length) return 0.0F;
        return values[i] + (values[i + 1] - values[i]) * (float) (index - i);
    }
}
