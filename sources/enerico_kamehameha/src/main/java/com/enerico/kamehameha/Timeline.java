package com.enerico.kamehameha;

/** TOUS les réglages de temps, calés sur sounds/kamehameha.ogg (13,47 s). 20 ticks = 1 s. */
public final class Timeline {
    /** La boule apparaît dans les mains. */
    public static final int BALL_START = seconds(3.5);
    /** Tir : le « ...HAAA » (le volume du son bondit entre 8,75 s et 9 s). */
    public static final int FIRE = seconds(9.0);
    /** Le faisceau se dissipe et le joueur est libéré. */
    public static final int END = seconds(13.0);

    /** La caméra vient à l'épaule et le personnage relève la tête, un peu avant le tir. */
    public static final int AIM_START = FIRE - seconds(1.75);

    /** Temps mis par le faisceau pour atteindre sa portée maximale. */
    public static final int BEAM_GROW = seconds(0.7);
    /** Durée de la dissipation, à la fin (le faisceau s'amincit). */
    public static final int BEAM_FADE = seconds(0.8);

    /** Délai avant de pouvoir recommencer. */
    public static final int COOLDOWN = seconds(60);

    /** Portée du son en blocs (= "attenuation_distance" dans sounds.json). */
    public static final float SOUND_RANGE = 96.0F;

    private static int seconds(double s) {
        return (int) Math.round(s * 20);
    }

    private Timeline() {}
}
